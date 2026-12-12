#!/usr/bin/env bash
# Compiles the 3D board's materials into app assets. Needs `matc` from the Filament release that matches
# `filament` in gradle/libs.versions.toml (https://github.com/google/filament/releases), e.g. MATC=/path/to/matc.
set -euo pipefail
cd "$(dirname "$0")"
MATC="${MATC:-matc}"
out=../src/main/assets/board3d
for m in overlay shadow; do
  "$MATC" --platform mobile --api opengl --api vulkan -o "$out/$m.filamat" "$m.mat"
done
