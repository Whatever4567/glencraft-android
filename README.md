# Glencraft Android (native)

Pure Java + OpenGL ES 2.0 Highland block world. No WebView.

## Install
Download [Glencraft-Android-v0.1.apk](./Glencraft-Android-v0.1.apk) on your phone (Chrome → Downloads → tap to install).

## Controls
- Left stick: walk
- Right drag / right stick: look
- JUMP / FLY / BREAK / PLACE buttons
- Hotbar at bottom
- Gamepad: left stick move, right stick look, A jump, X/LT break, B/RT place, LB/RB hotbar, Y fly
- SOUND mute + UPDATE pack loader (top right)

## Update packs
Tap **UPDATE** → Install Update Pack (.zip). A pack can include:
- `pack.json` — version, skyTop, skyBottom, fogColor, moveSpeed, jumpPower, gravity, cloudHeight, tint colours
- `textures/*.png` — grass_top, grass_side, dirt, stone, brick, wood, leaves, water, sand, snow, crystal

Reset to Built-In Default clears the pack if something goes wrong.

## Build
```bash
./build.sh
```
Uses the Android SDK tools under `/tmp/gta-apk-tools/android-sdk/`.
