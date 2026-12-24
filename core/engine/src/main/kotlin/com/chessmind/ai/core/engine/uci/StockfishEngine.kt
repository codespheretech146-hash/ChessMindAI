package com.chessmind.ai.core.engine.uci

import android.content.Context
import android.util.Log
import com.chessmind.ai.core.chess.codec.FenParser
import com.chessmind.ai.core.chess.codec.SanFormatter
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.chess.tactics.TacticalAnalyzer
import com.chessmind.ai.core.engine.model.AnalysisSnapshot
import com.chessmind.ai.core.engine.model.CandidateLine
import com.chessmind.ai.core.engine.model.EngineConfig
import com.chessmind.ai.core.engine.model.EngineState
import com.chessmind.ai.core.engine.model.EngineStatus
import com.chessmind.ai.core.engine.model.ScoreType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicLong

/**
 * Production UCI Stockfish engine manager.
 *
 * Locates the packaged ARM64 Stockfish executable inside [android.content.pm.ApplicationInfo.nativeLibraryDir]
 * (extracted via `packaging.jniLibs.useLegacyPackaging = true` as `libstockfish.so`), spawns it over
 * stdin/stdout UCI pipes, and streams multi-PV evaluations enriched with deterministic tactical analysis.
 */
class StockfishEngine(
    private val context: Context,
) {
    private val tag = "StockfishEngine"
    private val ioMutex = Mutex()
    private val writeLock = Any()
    private val searchGeneration = AtomicLong(0L)

    private val _state = MutableStateFlow(EngineState(status = EngineStatus.INITIALIZING, message = "Locating Stockfish binary..."))
    val state: StateFlow<EngineState> = _state.asStateFlow()

    private var process: Process? = null
    private var reader: BufferedReader? = null
    @Volatile private var writer: BufferedWriter? = null
    private var engineName: String = "Stockfish"
    private var activeConfig: EngineConfig = EngineConfig()
    private var binaryPath: String? = null

    fun resolveBinaryFile(): File? {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val candidates = listOf(
            File(nativeDir, "libstockfish.so"),
            File(nativeDir, "stockfish"),
            File(context.filesDir, "engines/stockfish"),
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
    }

    suspend fun initialize(config: EngineConfig = activeConfig): Result<EngineState> = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            runCatching {
                activeConfig = config.clamped()
                if (isProcessAlive()) {
                    applyOptionsLocked(activeConfig)
                    return@runCatching _state.value.copy(status = EngineStatus.READY, message = "Ready (${activeConfig.threads} threads, ${activeConfig.hashMb} MB)")
                }

                _state.value = EngineState(status = EngineStatus.INITIALIZING, message = "Starting Stockfish...")
                val bin = resolveBinaryFile()
                    ?: throw IllegalStateException(
                        "Stockfish binary (libstockfish.so) not found in nativeLibraryDir. " +
                            "Run scripts/fetch-stockfish.sh or build via GitHub Actions CI."
                    )

                if (!bin.canExecute()) {
                    bin.setExecutable(true, false)
                }
                binaryPath = bin.absolutePath

                val pb = ProcessBuilder(bin.absolutePath)
                    .directory(context.filesDir)
                    .redirectErrorStream(true)
                val proc = pb.start()
                process = proc
                reader = BufferedReader(InputStreamReader(proc.inputStream))
                writer = BufferedWriter(OutputStreamWriter(proc.outputStream))

                sendCommandLocked("uci")
                val deadlineMs = System.currentTimeMillis() + 8_000L
                var uciReady = false
                while (System.currentTimeMillis() < deadlineMs) {
                    val line = reader?.readLine() ?: break
                    when (val event = UciProtocolParser.parseLine(line)) {
                        is UciEvent.IdName -> engineName = event.name
                        UciEvent.UciOk -> {
                            uciReady = true
                            break
                        }
                        else -> Unit
                    }
                }
                if (!uciReady) {
                    shutdownLocked()
                    throw IllegalStateException("Stockfish process did not respond with uciok.")
                }

                applyOptionsLocked(activeConfig)
                waitReadyLocked(timeoutMs = 8_000L)

                val readyState = EngineState(
                    status = EngineStatus.READY,
                    engineName = engineName,
                    binaryPath = binaryPath,
                    message = "Ready · Depth ${activeConfig.depth} · MultiPV ${activeConfig.multiPv}",
                    isUsingNnue = activeConfig.useNnue,
                )
                _state.value = readyState
                readyState
            }.onFailure { err ->
                Log.e(tag, "Stockfish init failed", err)
                val status = if (err.message?.contains("not found") == true) {
                    EngineStatus.UNAVAILABLE
                } else {
                    EngineStatus.ERROR
                }
                _state.value = EngineState(
                    status = status,
                    engineName = engineName,
                    binaryPath = binaryPath,
                    message = err.message ?: "Failed to start Stockfish",
                    isUsingNnue = activeConfig.useNnue,
                )
            }
        }
    }

    /**
     * Streams live [AnalysisSnapshot] updates for [fen].
     * Automatically cancels previous search when a new search starts or flow collection ends.
     */
    fun analyzePosition(
        fen: String,
        userSide: Side,
        config: EngineConfig,
    ): Flow<AnalysisSnapshot> = callbackFlow {
        val myGen = searchGeneration.incrementAndGet()
        val cfg = config.clamped()
        val position = FenParser.tryParse(fen).getOrElse { err ->
            close(err)
            return@callbackFlow
        }

        val startTime = System.currentTimeMillis()
        val initialReport = TacticalAnalyzer.analyze(position, userSide)

        // Immediately emit deterministic tactical baseline so UI renders instantaneously
        trySend(
            AnalysisSnapshot(
                fen = fen,
                userSide = userSide,
                sideToMove = position.sideToMove,
                engineName = engineName,
                isSearching = true,
                isComplete = false,
                currentDepth = 0,
                targetDepth = cfg.depth,
                bestMoveUci = null,
                bestMoveSan = null,
                candidateLines = emptyList(),
                tactics = initialReport.tactics,
                threats = initialReport.threats,
                defenses = initialReport.defenses,
                material = initialReport.material,
                elapsedMs = 0L,
            )
        )

        val initResult = initialize(cfg)
        if (initResult.isFailure) {
            trySend(
                AnalysisSnapshot(
                    fen = fen,
                    userSide = userSide,
                    sideToMove = position.sideToMove,
                    engineName = "$engineName (Unavailable)",
                    isSearching = false,
                    isComplete = true,
                    currentDepth = 0,
                    targetDepth = cfg.depth,
                    bestMoveUci = null,
                    bestMoveSan = null,
                    candidateLines = emptyList(),
                    tactics = initialReport.tactics,
                    threats = initialReport.threats,
                    defenses = initialReport.defenses,
                    material = initialReport.material,
                    elapsedMs = System.currentTimeMillis() - startTime,
                )
            )
            close()
            return@callbackFlow
        }

        val linesMap = LinkedHashMap<Int, CandidateLine>()
        var latestDepth = 0
        var lastEmitAt = 0L

        ioMutex.withLock {
            if (searchGeneration.get() != myGen) {
                close()
                return@withLock
            }
            try {
                _state.value = _state.value.copy(
                    status = EngineStatus.ANALYZING,
                    message = "Analyzing depth 1/${cfg.depth}...",
                )
                stopCurrentSearchLocked()
                applyOptionsLocked(cfg)
                sendCommandLocked("position fen $fen")
                val goCmd = if (cfg.moveTimeMs > 0) {
                    "go movetime ${cfg.moveTimeMs}"
                } else {
                    "go depth ${cfg.depth}"
                }
                sendCommandLocked(goCmd)

                val r = reader ?: throw IllegalStateException("Engine stream closed")
                while (searchGeneration.get() == myGen) {
                    val raw = r.readLine() ?: break
                    val event = UciProtocolParser.parseLine(raw) ?: continue
                    when (event) {
                        is UciEvent.Info -> {
                            val scoreSideToMove = event.scoreSideToMove ?: continue
                            if (event.pvUci.isEmpty()) continue
                            val scoreWhite = if (position.sideToMove == Side.WHITE) {
                                scoreSideToMove
                            } else {
                                scoreSideToMove.flipped()
                            }
                            val pvSan = SanFormatter.pvUciToSan(position, event.pvUci, maxPlies = 10)
                            val firstUci = event.pvUci.firstOrNull()
                            val candidate = CandidateLine(
                                multiPv = event.multiPv,
                                depth = event.depth,
                                selDepth = event.selDepth,
                                scoreWhite = scoreWhite,
                                nodes = event.nodes,
                                nps = event.nps,
                                timeMs = event.timeMs,
                                pvUci = event.pvUci,
                                pvSan = pvSan,
                                formattedLine = SanFormatter.formatLineWithMoveNumbers(position, pvSan),
                                firstMoveFrom = firstUci?.take(2),
                                firstMoveTo = firstUci?.drop(2)?.take(2),
                            )
                            linesMap[event.multiPv] = candidate
                            if (event.depth > latestDepth) latestDepth = event.depth

                            val now = System.currentTimeMillis()
                            if (!event.isBound && (now - lastEmitAt >= 90L || event.depth >= cfg.depth)) {
                                lastEmitAt = now
                                val sortedLines = linesMap.values.sortedBy { it.multiPv }
                                val bestLine = sortedLines.firstOrNull()
                                val mateForToMove = bestLine?.scoreWhite?.let { sw ->
                                    if (sw.type == ScoreType.MATE) {
                                        if (position.sideToMove == Side.WHITE) sw.value else -sw.value
                                    } else null
                                }
                                val report = TacticalAnalyzer.analyze(
                                    position = position,
                                    userSide = userSide,
                                    candidateMovesUci = sortedLines.mapNotNull { it.pvUci.firstOrNull() },
                                    mateScore = mateForToMove,
                                )
                                _state.value = _state.value.copy(
                                    status = EngineStatus.ANALYZING,
                                    message = "Depth $latestDepth/${cfg.depth} · ${bestLine?.scoreFor(userSide)?.format() ?: "..."}",
                                )
                                trySend(
                                    AnalysisSnapshot(
                                        fen = fen,
                                        userSide = userSide,
                                        sideToMove = position.sideToMove,
                                        engineName = engineName,
                                        isSearching = true,
                                        isComplete = false,
                                        currentDepth = latestDepth,
                                        targetDepth = cfg.depth,
                                        bestMoveUci = bestLine?.pvUci?.firstOrNull(),
                                        bestMoveSan = bestLine?.pvSan?.firstOrNull(),
                                        candidateLines = sortedLines,
                                        tactics = report.tactics,
                                        threats = report.threats,
                                        defenses = report.defenses,
                                        material = report.material,
                                        elapsedMs = now - startTime,
                                    )
                                )
                            }
                        }
                        is UciEvent.BestMove -> {
                            val sortedLines = linesMap.values.sortedBy { it.multiPv }
                            val bestLine = sortedLines.firstOrNull()
                            val mateForToMove = bestLine?.scoreWhite?.let { sw ->
                                if (sw.type == ScoreType.MATE) {
                                    if (position.sideToMove == Side.WHITE) sw.value else -sw.value
                                } else null
                            }
                            val finalReport = TacticalAnalyzer.analyze(
                                position = position,
                                userSide = userSide,
                                candidateMovesUci = sortedLines.mapNotNull { it.pvUci.firstOrNull() },
                                mateScore = mateForToMove,
                            )
                            val elapsed = System.currentTimeMillis() - startTime
                            trySend(
                                AnalysisSnapshot(
                                    fen = fen,
                                    userSide = userSide,
                                    sideToMove = position.sideToMove,
                                    engineName = engineName,
                                    isSearching = false,
                                    isComplete = true,
                                    currentDepth = latestDepth,
                                    targetDepth = cfg.depth,
                                    bestMoveUci = event.bestMove ?: bestLine?.pvUci?.firstOrNull(),
                                    bestMoveSan = bestLine?.pvSan?.firstOrNull(),
                                    candidateLines = sortedLines,
                                    tactics = finalReport.tactics,
                                    threats = finalReport.threats,
                                    defenses = finalReport.defenses,
                                    material = finalReport.material,
                                    elapsedMs = elapsed,
                                )
                            )
                            _state.value = _state.value.copy(
                                status = EngineStatus.READY,
                                message = "Ready · Last depth $latestDepth (${elapsed}ms)",
                            )
                            break
                        }
                        else -> Unit
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(tag, "Analysis error", t)
                _state.value = _state.value.copy(
                    status = EngineStatus.ERROR,
                    message = "Engine error: ${t.message ?: "unknown"}",
                )
            }
        }

        awaitClose {
            if (searchGeneration.get() == myGen) {
                searchGeneration.incrementAndGet()
                synchronized(writeLock) {
                    runCatching {
                        writer?.apply {
                            write("stop\n")
                            flush()
                        }
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun stopAnalysis() = withContext(Dispatchers.IO) {
        searchGeneration.incrementAndGet()
        synchronized(writeLock) {
            runCatching {
                writer?.apply {
                    write("stop\n")
                    flush()
                }
            }
        }
        if (_state.value.status == EngineStatus.ANALYZING) {
            _state.value = _state.value.copy(status = EngineStatus.READY, message = "Analysis paused")
        }
    }

    suspend fun shutdown() = withContext(Dispatchers.IO) {
        searchGeneration.incrementAndGet()
        ioMutex.withLock {
            shutdownLocked()
            _state.value = EngineState(status = EngineStatus.UNAVAILABLE, message = "Engine stopped")
        }
    }

    private fun isProcessAlive(): Boolean {
        val p = process ?: return false
        return try {
            p.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }

    private fun applyOptionsLocked(config: EngineConfig) {
        activeConfig = config
        sendCommandLocked("setoption name Threads value ${config.threads}")
        sendCommandLocked("setoption name Hash value ${config.hashMb}")
        sendCommandLocked("setoption name MultiPV value ${config.multiPv}")
        sendCommandLocked("setoption name Use NNUE value ${config.useNnue}")
        waitReadyLocked(timeoutMs = 3_000L)
    }

    private fun stopCurrentSearchLocked() {
        runCatching {
            sendCommandLocked("stop")
            waitReadyLocked(timeoutMs = 2_000L)
        }
    }

    private fun waitReadyLocked(timeoutMs: Long) {
        sendCommandLocked("isready")
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val line = reader?.readLine() ?: break
            if (line.trim() == "readyok") return
        }
    }

    private fun sendCommandLocked(command: String) {
        synchronized(writeLock) {
            val w = writer ?: throw IllegalStateException("Engine writer unavailable")
            w.write(command)
            w.write("\n")
            w.flush()
        }
    }

    private fun shutdownLocked() {
        runCatching {
            writer?.write("quit\n")
            writer?.flush()
        }
        runCatching { reader?.close() }
        runCatching { writer?.close() }
        runCatching { process?.destroy() }
        reader = null
        writer = null
        process = null
    }
}
