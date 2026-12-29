# Lumio TV Remote (Smart Dual-Mode — IR + Wi-Fi)

Built for **OnePlus 12 5G (`CPH2573`)** controlling **Lumio Vision 9 Google TV / Android TV**.

## Modules
- `:ir-diagnostics` — Real `ConsumerIrManager` hardware detection, `hasIrEmitter()`, carrier frequency range readout, strict Raw & Pronto Hex parser/validator, off-main-thread transmission, and separate **Phone TX Status** vs **Actual TV Response** logging. **No Lumio IR codes are invented or preloaded.**
- `:wifi-remote` — Real mDNS (`NsdManager`) discovery for `_androidtvremote2._tcp.`, IP/hostname validator, real TCP reachability probe on Android TV Remote Protocol V2 ports (`6467` pairing, `6466` control), and honest pairing state machine.
- `:core-recovery` — `CommandGuard` (duplicate suppression & 1.5s accidental Power cooldown), `RecoveryEngine` (bounded exponential backoff; never auto-retries non-idempotent commands), `HealthMonitor` (real JVM memory, error counts, recovery attempts, logs), and `ConnectionManager` (persists IR/Wi-Fi preference without auto double-sending).
- `:app` — Jetpack Compose Material 3 Dark Theme UI with 5 tabs: **IR Lab** (default launch screen), **Remote**, **Wi-Fi**, **Health**, and **Tests** (15-item real-device `PASS / FAIL / NOT TESTED` checklist).

## Current Honest Status
- **IR Diagnostics:** Ready for real OnePlus 12 hardware testing. Power, Volume Up, Volume Down, and Mute remain locked until verified Lumio Vision 9 IR codes are provided.
- **Wi-Fi Remote V2:** Discovery and port `6466`/`6467` reachability probing are implemented. Full TLS client-certificate + protobuf `PairingMessage` / `RemoteMessage` exchange is intentionally not faked and remains marked UNPAIRED until live Lumio Vision 9 verification.
- **Release APK:** Not created yet — only debug APK builds are configured until real-device testing is approved.

## Mobile-Friendly Build (GitHub Actions)
Push this repository to GitHub and open **Actions → Build Debug APK → Artifacts → `lumio-tv-remote-debug-apk`** on your OnePlus 12 to download and install the debug APK without a desktop computer.
