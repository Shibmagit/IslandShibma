# Shibma Island

A clean, privacy-first, battery-optimized Dynamic Island & synced-lyrics overlay for **all Android 8+ phones** (API 26–35/36) — with **zero package-ID spoofing**, zero accounts, zero analytics, and zero ads.

## Key Highlights

- **Dual Mode + Cutout Engine**
  - **Companion Mode**: Leaves built-in OS islands (Origin Island, Live Alerts, One UI Now Bar, Android 16 Live Updates) completely untouched. Optional **Center Companion alerts over camera** centers OTP, quick-reply, calls, charging, Bluetooth & timers while keeping lyrics clear below the native OS island.
  - **Independent Floating Synced Lyrics Overlay**: Detached `WindowManager` lyrics pill with 7 placements (*Inside Pill*, *Below Island*, *Upper Left*, *Upper Right*, *Mid-Top Bar*, *Bottom Pill*, *Custom X / Y*), plus **Hide duplicate song info (Lyrics Only)** and separate album-art / soundwave toggles.
  - **Full Island Mode**: Wraps directly around any camera punch-hole or notch via Android `DisplayCutout` auto-detection + live X/Y/Width/Height/Corner calibration sliders and rotation docking.
  - **Ghost Touch (click-through)** & position lock options.
- **First-Launch Onboarding**: Choose Mode (*Companion* vs *Full Island*), Starting Preset (*Lyrics Only*, *Media & Calls*, *Full Experience*), and Theme (*Liquid Glass Dark*, *Liquid Glass Light*, *Material You Dynamic*).
- **Universal Media & Synced Lyrics Engine**
  - Works with any Android `MediaSession` player (`EXTRA_MEDIA_SESSION` token pickup + sticky `ActiveSessions` fallback + self-healing `requestRebind()`).
  - Parallel lyrics sources: **LRCLIB** primary + optional NetEase & KuGou fallbacks.
  - Local offline JSON cache (LRU-pruned, atomic writes), `.lrc`/`.txt` import, per-song timing offset memory, tap-to-seek, dynamic album-art tint, and full-screen OLED-friendly **Desk / Standby Mode**.
- **Single Deterministic Priority State Machine (`StateFlow<IslandState>`)**
  - Incoming Call > Ongoing Call > OTP / 2FA > Urgent Notification > Media & Synced Lyrics > Timer / Progress > Charging / Bluetooth > Idle.
  - Generation-token protection prevents stale async lyrics responses from overwriting rapid track skips.
- **Modular Activities (each toggleable)**
  - Inline Quick-Reply notifications + action buttons + per-app allow/deny picker with real app icons.
  - 1-Tap OTP / 2FA copy pill with optional auto-clear clipboard timer (default 45s).
  - Incoming/ongoing Call controls (Answer, Decline, Mute, Speaker — zero `CALL_PHONE`/`READ_CALL_LOG` permissions!).
  - Clock timers & download/delivery progress bars.
  - Charging wattage/speed banner + 20% / 10% low-battery warnings.
  - Bluetooth audio connect banner with device name & battery %.
- **Battery Optimizations**
  - Complete `WindowManager` overlay detachment when idle, screen-off, or in fullscreen landscape video/games.
  - Exact `delay(nextLineTimestamp - currentPosition)` lyric scheduling instead of busy polling.
  - Power-save mode aware animations and debounce intervals.
  - 16x16 downsampled album-art tint extraction cached per track.
  - Zero background alarms, zero periodic network polling, zero telemetry.

## Permissions & Privacy Table

| Permission | Purpose | Optional? |
|---|---|---|
| `SYSTEM_ALERT_WINDOW` | Draw standard Companion / Full Island overlay | Required (unless Accessibility overlay is enabled) |
| `BIND_ACCESSIBILITY_SERVICE` | Optional `TYPE_ACCESSIBILITY_OVERLAY` host so Full Island sits **above** status bar icons with zero bleed (`canRetrieveWindowContent="false"`, empty `onAccessibilityEvent` — zero screen reading!) | Optional |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keep overlay ready when enabled | Required |
| `POST_NOTIFICATIONS` | Low-priority ongoing service status notification | Required (API 33+) |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Fetch synced lyrics from public APIs (LRCLIB etc.) **only** — completely disabled by the in-app **Offline-Only** toggle | Can disable via Offline-Only |
| `VIBRATE` | Subtle haptic feedback | Toggleable |
| `BLUETOOTH_CONNECT` | Show Bluetooth headset name & battery % | Optional |
| `PACKAGE_USAGE_STATS` | Auto-hide overlay inside active music player | Optional |
| `QUERY_ALL_PACKAGES` | Show real installed app icons in notification filter picker | Optional |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevent aggressive OEM background kills | Optional |

**Zero accounts. Zero analytics. Zero ads. Zero telemetry.** OTPs and notifications are processed strictly on-device in memory.

## Building & Tests

```bash
gradle testDebugUnitTest
gradle lintDebug
gradle assembleDebug assembleRelease
```

Unit tests cover:
- `LrcParserTest`
- `TrackMatcherTest`
- `OtpDetectorTest`
- `IslandPriorityQueueTest`
- `CutoutMathTest`
- `WordSyncHelperTest`
- `DeviceCompatibilityTest` (10 Android phone/tablet form-factor profiles across `CutoutMath` & every `LyricPlacement`)
- `IslandSettingsLogicTest` (mode/theme/duplicate-info invariants)

## Inspiration & Credits

Built from scratch in Kotlin + Jetpack Compose, informed by open-source community work including `Dot-Island`, `SmartIsland`, `dynamic-island-android`, `Islandify`, `Droidbubble`, `FlashLyrics`, `auralis-live-lyrics`, `desktop-lyrics`, `AirLyrics`, and `livelyrics`.

## License

[MIT License](LICENSE)
