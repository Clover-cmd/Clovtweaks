# ClovTweak

Open-source Android gaming tweak app with an original red-and-black identity. Real, reversible system tweaks — verified against actual system values, with one-tap rollback.

**Made by Fikri · TikTok [@gtfelaina](https://www.tiktok.com/@gtfelaina) · GitHub [Clover-cmd](https://github.com/Clover-cmd)**

> Not affiliated with Moha Lab or any other booster app. Original code and design, GPL-3.0.

## Features
- Dashboard: CPU, RAM, temperature, battery, storage, refresh rate
- Access center: Shizuku + Wireless ADB (pairing + connect), honest status
- Reversible tweaks: animation scale, window blur, max refresh rate, Do Not Disturb, private DNS, touch timeout — each verified after applying, originals saved, rollback all, history log
- Per-game profiles: Mobile Legends, PUBG Mobile, COD Mobile, Free Fire, Genshin Impact + add your own (Game Mode performance/battery/standard)
- Gaming overlay: FPS, RAM, temperature, one-tap Boost, quick network check, DND toggle, screenshot, screen record
- Performance Check: detects lag causes (heat, RAM, storage, battery, missing tweaks) with fix buttons
- Network test: ping, jitter, download, upload, DNS timing
- Battery & thermal guard warnings
- Indonesian + English

## How tweaks work
Tweaks write documented Android `settings` values through a shell (Shizuku UID 2000/root, or Wireless ADB). Before the first change, original values are saved. After applying, ClovTweak reads the value back and only marks the tweak active if it matches. Rollback restores the saved originals. No fake "RAM cleaner", no placebo boost claims: no app can make your chip faster.

## Requirements
- Android 8.0+ (Wireless ADB pairing needs Android 11+)
- Shizuku or Wireless Debugging for tweaks; dashboard/network test work without access

## Build
```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk` (debug-signed, sideload).

## License
GPL-3.0 — see [LICENSE](LICENSE).
