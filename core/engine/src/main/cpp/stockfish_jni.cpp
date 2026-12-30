#include <jni.h>
#include <string>

// JNI entry-point scaffold for source-compiled Stockfish NDK builds.
// When built via `-PenableStockfishJni=true` with official Stockfish sources
// under `stockfish/src/`, wire UCI command/response pipes to these hooks.
extern "C" JNIEXPORT jstring JNICALL
Java_com_chessmind_ai_core_engine_uci_StockfishJniBridge_nativeVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    return env->NewStringUTF("Stockfish JNI Bridge 1.0");
}
