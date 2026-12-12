# 3D board assets

The piece and board meshes are generated in Kotlin (`app.chessmind.board3d.mesh`). Two kinds of binary asset are
committed in `src/main/assets/board3d` and rebuilt from this folder:

**Materials** (`overlay.filamat`, `shadow.filamat`): run `build-materials.sh` with `matc` from the Filament release
that matches `filament` in `gradle/libs.versions.toml`. A version mismatch makes Filament reject the material at runtime.
The pieces and board use gltfio's built-in ubershaders, so they need no compiled material.

**Lighting** (`room_ibl.ktx`): the prototype lights its board with three.js `RoomEnvironment`. `ibl/gen.js` renders
that room (three.js r147, `three.min.js` and `RoomEnvironment.js` next to `env.html`) to `room.hdr` in headless
Chromium. Then `cmgen --format=ktx --size=128 --deploy=room room.hdr` (also from the Filament release) prefilters it.
The image is centred on -Z, with +X to the right, which is the orientation Filament expects.
