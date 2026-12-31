#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_DIR="${ROOT_DIR}/app/src/main/jniLibs/arm64-v8a"
TARGET_BIN="${TARGET_DIR}/libstockfish.so"
VERSION="${STOCKFISH_VERSION:-sf_19}"

if [[ -f "${TARGET_BIN}" && "${FORCE_DOWNLOAD:-0}" != "1" ]]; then
  echo "Stockfish binary already present at ${TARGET_BIN}"
  ls -lh "${TARGET_BIN}"
  exit 0
fi

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/stockfish-fetch.XXXXXX")"
trap 'rm -rf "${TMP_DIR}"' EXIT

download_url() {
  local url="$1"
  local out="$2"
  echo "Downloading Stockfish from ${url}..."
  if curl -fL --retry 3 --retry-delay 2 -o "${out}" "${url}"; then
    return 0
  fi
  return 1
}

ARCHIVE=""
if download_url "https://github.com/official-stockfish/Stockfish/releases/download/${VERSION}/stockfish-android-arm64-universal.tar.gz" "${TMP_DIR}/stockfish.tar.gz"; then
  ARCHIVE="${TMP_DIR}/stockfish.tar.gz"
  echo "Downloaded ${VERSION} (universal ARM64 .tar.gz)"
elif download_url "https://github.com/official-stockfish/Stockfish/releases/download/sf_18/stockfish-android-armv8.tar" "${TMP_DIR}/stockfish.tar"; then
  ARCHIVE="${TMP_DIR}/stockfish.tar"
  echo "Downloaded fallback sf_18 (armv8 .tar)"
elif download_url "https://github.com/official-stockfish/Stockfish/releases/download/sf_17.1/stockfish-android-armv8.tar" "${TMP_DIR}/stockfish.tar"; then
  ARCHIVE="${TMP_DIR}/stockfish.tar"
  echo "Downloaded fallback sf_17.1 (armv8 .tar)"
else
  echo "ERROR: Failed to download Stockfish Android ARM64 archive (${VERSION}, sf_18, or sf_17.1)." >&2
  echo "Check https://github.com/official-stockfish/Stockfish/releases and place the ARM64 ELF executable at: ${TARGET_BIN}" >&2
  exit 1
fi

mkdir -p "${TMP_DIR}/extracted" "${TARGET_DIR}"
if [[ "${ARCHIVE}" == *.tar.gz ]]; then
  tar -xzf "${ARCHIVE}" -C "${TMP_DIR}/extracted"
else
  tar -xf "${ARCHIVE}" -C "${TMP_DIR}/extracted"
fi

# Locate the largest ARM64 ELF executable inside the extracted archive
BINARY=""
while IFS= read -r candidate; do
  if [[ -f "${candidate}" ]]; then
    if command -v file >/dev/null 2>&1; then
      if file "${candidate}" | grep -qiE "ELF.*(aarch64|ARM aarch64|ARM64|64-bit)"; then
        BINARY="${candidate}"
        break
      fi
    else
      BINARY="${candidate}"
      break
    fi
  fi
done < <(find "${TMP_DIR}/extracted" -type f ! -name '*.tar*' ! -name '*.txt' ! -name '*.md' ! -name '*.nnue' ! -name '*.cpp' ! -name '*.h' ! -name '*.apk' -exec ls -S {} +)

if [[ -z "${BINARY}" ]]; then
  echo "ERROR: Could not locate ARM64 Stockfish executable inside archive." >&2
  find "${TMP_DIR}/extracted" -maxdepth 4 -ls >&2
  exit 1
fi

cp "${BINARY}" "${TARGET_BIN}"
chmod 755 "${TARGET_BIN}"
echo "Installed Stockfish binary from ${BINARY} -> ${TARGET_BIN}"
ls -lh "${TARGET_BIN}"
if command -v file >/dev/null 2>&1; then
  file "${TARGET_BIN}"
fi
