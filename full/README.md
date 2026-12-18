# Glencraft Full Android App (v1.0-full)

Standalone offline Android app that contains the real full Glencraft game (Whatever4567/glencraft main, v1.2.320).

- Package: `com.glencraft.full`, versionCode 1, versionName 1.0-full, label Glencraft, real Glencraft icon.
  (The v0.1 app `com.glencraft.android` was signed with a key that is no longer on the build machine, so this build uses a new package name and installs alongside v0.1.)
- A small built-in local web server (127.0.0.1, random free port) serves the bundled game from `assets/www/`,
  checking `filesDir/updates/active/` first, so imported update packs override bundled files. Supports Range requests for audio seeking.
- Small `UPD` pill at the top: Install Update (.zip), Reset to Built-In, Reload Game. Zip files are unpacked safely (path traversal blocked, single top-level folder unwrapped, staged then swapped in).
- Fully offline: Three.js r128 is inlined in game.html and all loaders/decoders are local. Only the optional in-game TV "DS Game (load your own)" feature loads its emulator from cdn.emulatorjs.org when played.
- `tools/ServerTest.java`: desktop JVM test of the local server and the zip update installer (26 checks).
