# Mi TV (PatchWall) Ultra-Lite Launcher — TX3 Mini Edition

An ultra-lightweight, native **Kotlin + XML (`RecyclerView`)** Android TV Home Launcher styled after **Xiaomi Mi TV PatchWall**, engineered specifically for low-spec Amlogic TV boxes like **TX3 Mini** (`S905W` / `Mali-450`, 1GB–2GB RAM, **Android 6.0+ / 7.0+**).

## Key Highlights
- **Tiny Signed Release APK (< 1 MB):** Zero AppCompat or Material bloat, R8 code shrinking + resource shrinking enabled, pre-configured with v1 (Android 6+) and v2 (Android 7+) APK signatures.
- **Ultra-Low RAM (~20–30 MB) & Zero GPU Blur Lag:** Smooth 60 FPS D-Pad navigation on Mali-450 using GPU hardware outlines and lightweight property scale animations.
- **Full TX3 Mini App Support:** Displays both Android TV (`LEANBACK_LAUNCHER`) 16:9 banners and sideloaded mobile APKs (`LAUNCHER`) inside rich PatchWall Studio Cards.
- **Remote-Friendly Controls:**
  - **OK / Enter:** Launch app
  - **Hold OK (Long-Press) or press `MENU` button:** Add/Remove Favorites, Move to Front, App Info / Uninstall, or Set Default Launcher
  - **Top Header:** `Home`, `Apps`, `Favorites` tabs + **Live Free RAM Cleaner**, **LAN / Wi-Fi indicator**, **Settings**, and **Clock**

## Building on GitHub Actions (No Laptop Needed!)
Push this repository (or upload `MiTV-Launcher-TX3Mini.zip` + `.github/workflows/build.yml`) to GitHub. GitHub Actions automatically builds and publishes:
- `MiTV-Launcher-TX3Mini-Release.apk` (Install this on your TX3 Mini!)
- `MiTV-Launcher-TX3Mini-Debug.apk`
