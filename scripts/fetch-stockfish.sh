#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_DIR="${ROOT_DIR}/app/src/main/jniLibs/arm64-v8a"
TARGET_BIN="${TARGET_DIR}/libstockfish.so"
VERSION="${STOCKFISH_VERSION:-sf_18}"
FALLBACK_VERSION="sf_17.1"

if [[ -f "${TARGET_BIN}" && "${FORCE_DOWNLOAD:-0}" != "1" ]]; then
  echo "Stockfish binary already present at ${TARGET_BIN}"
  ls -lh "${TARGET_BIN}"
  exit 0
fi

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/stockfish-fetch.XXXXXX")"
trap 'rm -rf "${TMP_DIR}"' EXIT

download_archive() {
  local ver="$1"
  local url="https://github.com/official-stockfish/Stockfish/releases/download/${ver}/stockfish-android-arm64-universal.tar.gz"
  local out="${TMP_DIR}/stockfish.tar.gz"
  echo "Downloading Stockfish (${ver}) from ${url}..."
  if curl -fL --retry 3 --retry-delay 2 -o "${out}" "${url}"; then
    echo "${out}"
    return 0
  fi
  return 1
}

ARCHIVE=""
if ARCHIVE="$(download_archive "${VERSION}")"; then
  echo "Downloaded ${VERSION}"
elif ARCHIVE="$(download_archive "${FALLBACK_VERSION}")"; then
  echo "Downloaded fallback ${FALLBACK_VERSION}"
else
  echo "ERROR: Failed to download Stockfish Android ARM64 archive (${VERSION} or ${FALLBACK_VERSION})." >&2
  echo "You can manually download from https://github.com/official-stockfish/Stockfish/releases" >&2
  echo "and place the ARM64 executable at: ${TARGET_BIN}" >&2
  exit 1
fi

mkdir -p "${TMP_DIR}/extracted" "${TARGET_DIR}"
tar -xzf "${ARCHIVE}" -C "${TMP_DIR}/extracted"

# Find the largest executable/stockfish binary inside the extracted directory
BINARY=""
while IFS= read -r candidate; do
  if [[ -f "${candidate}" ]]; then
    if command -v file >/dev/null 2>&1; then
      if file "${candidate}" | grep -qiE "ELF.*(aarch64|ARM aarch64|64-bit)"; then
        BINARY="${candidate}"
        break
      fi
    else
      BINARY="${candidate}"
      break
    fi
  fi
done < <(find "${TMP_DIR}/extracted" -type f -name 'stockfish*' ! -name '*.tar*' ! -name '*.txt' ! -name '*.md' ! -name '*.nnue' -exec ls -S {} +)

if [[ -z "${BINARY}" ]]; then
  echo "ERROR: Could not locate ARM64 Stockfish executable inside archive." >&2
  find "${TMP_DIR}/extracted" -maxdepth 4 -ls >&2
  exit 1
fi

cp "${BINARY}" "${TARGET_BIN}"
chmod 755 "${TARGET_BIN}"
echo "Installed Stockfish binary to ${TARGET_BIN}"
ls -lh "${TARGET_BIN}"
if command -v file >/dev/null 2>&1; then
  file "${TARGET_BIN}"
fi
