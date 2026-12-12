#!/usr/bin/env bash
# Builds the Stockfish UCI engine for Android and fetches its NNUE network.
#
# Outputs (git-ignored, regenerated on demand):
#   core/engine/src/main/jniLibs/<abi>/libstockfish.so   engine executable
#   core/engine/src/main/assets/nnue/<net>.nnue          evaluation network
#
# The engine is a standalone executable named lib*.so so that Android installs
# it in nativeLibraryDir, the only app location that may be executed. It runs
# in its own process, so an engine crash can never take the app down.
#
# Stockfish is GPL-3.0. See docs/IMPLEMENTATION_ROADMAP.md risk R-1.
#
# Usage: build-stockfish.sh [--force]
# ABIs: arm64-v8a (phones), armeabi-v7a (older 32-bit phones), x86_64 (emulators).
# Needs: git, curl, make, an Android NDK (r27c or newer). The NDK is found via
#        ANDROID_NDK_HOME, or the newest one under $ANDROID_HOME/ndk.
set -euo pipefail

SF_TAG="sf_19"
SF_COMMIT="edb0d9db"            # prefix of the sf_19 tag commit, checked after clone
NET="nn-1a298aa575a0.nnue"      # must equal EvalFileDefaultName in src/evaluate.h
API_LEVEL=29                    # Stockfish's NDK toolchain prefix; output is static

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MODULE="$(dirname "$HERE")"
WORK="$MODULE/build/stockfish"
JNI="$MODULE/src/main/jniLibs"
ASSETS="$MODULE/src/main/assets/nnue"

FORCE=0
[[ "${1:-}" == "--force" ]] && FORCE=1

ABIS=(arm64-v8a armeabi-v7a x86_64)
built=1
for abi in "${ABIS[@]}"; do [[ -f "$JNI/$abi/libstockfish.so" ]] || built=0; done
[[ -f "$ASSETS/$NET" ]] || built=0
if [[ $FORCE -eq 0 && $built -eq 1 ]]; then
  echo "Stockfish already built (pass --force to rebuild)."
  exit 0
fi

# ---- NDK -------------------------------------------------------------------
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  if [[ -n "$SDK" && -d "$SDK/ndk" ]]; then
    ANDROID_NDK_HOME="$SDK/ndk/$(ls "$SDK/ndk" | sort -V | tail -1)"
  else
    echo "No NDK found. Set ANDROID_NDK_HOME or install one with sdkmanager 'ndk;<version>'." >&2
    exit 1
  fi
fi
case "$(uname -s)" in
  Linux)  HOST=linux-x86_64 ;;
  Darwin) HOST=darwin-x86_64 ;;
  *) echo "Unsupported host $(uname -s); build on Linux, macOS or WSL." >&2; exit 1 ;;
esac
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST/bin:$PATH"
echo "Using NDK $ANDROID_NDK_HOME"

# ---- Sources ---------------------------------------------------------------
mkdir -p "$WORK"
if [[ ! -d "$WORK/src/.git" ]]; then
  rm -rf "$WORK/src"
  GIT_LFS_SKIP_SMUDGE=1 git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$SF_TAG" \
    https://github.com/official-stockfish/Stockfish.git "$WORK/src"
fi
actual="$(git -C "$WORK/src" rev-parse HEAD)"
if [[ "$actual" != "$SF_COMMIT"* ]]; then
  echo "Stockfish $SF_TAG resolved to $actual, expected $SF_COMMIT…; refusing to build." >&2
  exit 1
fi
grep -q "\"$NET\"" "$WORK/src/src/evaluate.h" || { echo "Net name mismatch with $SF_TAG" >&2; exit 1; }

# ---- Network -----------------------------------------------------------------
# The file name carries the first 12 hex digits of its SHA-256, so it verifies
# itself.
verify_net() { [[ "$(sha256sum "$1" 2>/dev/null || shasum -a 256 "$1")" == "${NET:3:12}"* ]]; }
if ! verify_net "$WORK/$NET" 2>/dev/null; then
  for url in "https://tests.stockfishchess.org/api/nn/$NET" \
             "https://media.githubusercontent.com/media/official-stockfish/networks/master/$NET"; do
    echo "Downloading $NET from ${url%%/api*}…"
    if curl -fsSL --retry 3 -o "$WORK/$NET.part" "$url" && { mv "$WORK/$NET.part" "$WORK/$NET"; verify_net "$WORK/$NET"; }; then
      break
    fi
    rm -f "$WORK/$NET" "$WORK/$NET.part"
  done
  verify_net "$WORK/$NET" || { echo "Could not fetch a valid $NET" >&2; exit 1; }
fi
# The Makefile validates a net already present instead of downloading one.
cp "$WORK/$NET" "$WORK/src/src/$NET"

# ---- Build -------------------------------------------------------------------
JOBS="$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo 4)"
build_abi() {
  local abi="$1" arch="$2"
  echo "Building $abi (ARCH=$arch)…"
  make -C "$WORK/src/src" clean >/dev/null
  # The net ships once as an app asset instead of being embedded in every ABI.
  make -C "$WORK/src/src" -j"$JOBS" build ARCH="$arch" COMP=ndk \
    EXTRACXXFLAGS="-DNNUE_EMBEDDING_OFF" >"$WORK/build-$abi.log" 2>&1 \
    || { tail -40 "$WORK/build-$abi.log" >&2; exit 1; }
  make -C "$WORK/src/src" strip COMP=ndk ARCH="$arch" >/dev/null
  mkdir -p "$JNI/$abi"
  cp "$WORK/src/src/stockfish" "$JNI/$abi/libstockfish.so"
}
build_abi arm64-v8a armv8
build_abi armeabi-v7a armv7-neon
build_abi x86_64 x86-64-sse41-popcnt

mkdir -p "$ASSETS"
cp "$WORK/$NET" "$ASSETS/$NET"
echo "Done:"
ls -la "$JNI"/*/libstockfish.so "$ASSETS/$NET"
