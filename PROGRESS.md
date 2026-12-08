# AETHER REMOTE — progress

## 2026-11-17 (final)

### Reliability (HID must survive background / TV reboot)
- [x] Root cause of "dead remote": stale/ghost HID state (phone connected, TV
      HidHostService showed `... : 0` and no keyboard input device).
- [x] Phone-side self-healing: guarded rearm on `onLinkLost`, `registerApp()`
      retry after "refused the HID descriptor", no rearm during active registration.
- [x] Removed the periodic watchdog that caused a re-arm storm; delayed the
      post-connect check to 2000 ms and guarded with `connectionPending()`.
- [x] `MainViewModel.onCleared()` no longer stops the link — it is application-scoped.
- [x] Added `RemoteForegroundService` (persistent notification + battery-optimization
      request) so realme/ColorOS cannot freeze the app and tear down HID in background.
- [x] Verified: after app HOME/leave, HID host stayed `88:AE:35:0E:97:5E : 2`,
      phone PID alive, no disconnect logs. On return the link is still live.

### All screens converted to the Samsung/neumorphic UI
- [x] `NeuPalette` + `LocalNeuPalette` drive every surface from one place.
- [x] `GlassPanel`/`GlassCard` now render true neumorphic raised surfaces (shadow,
      diagonal gradient, hairline rim) instead of the old glass look. Settings,
      Apps, Voice, Keyboard, Touchpad, PIN dialog, TV picker and toast all use it.
- [x] Light mode fixed globally: palette-aware text on every screen (dark text on
      pale panels), dark rim + grey shadow so raised surfaces still read as raised.
      Vision check: "excellent contrast, all text clearly readable" on all panes.
- [x] App tiles: YouTube / JioHotstar / NetMirror, matched by name from the TV app list.
- [x] Bottom bar: Remote / Apps / Voice / Settings; Keyboard + Touchpad reachable from Remote.
- [x] 123 number pad page with digits, comma and backspace.

### Latency
- [x] HID KEY-DOWN report now sent synchronously on the calling thread (one-way
      binder call) — removes the coroutine dispatch hop in front of every key.
- [x] Haptics + click tone posted to the next frame (fire-and-forget) so they never
      block the HID send. 28 ms key hold / 14 ms text gap unchanged.
- [x] Verified on TV: DPAD_UP `keyCode=19`, down→up 28 ms, `deviceId=28`.

### Verification
- [x] 28/28 unit tests pass (CommandParser 8, CompanionProtocol 10, Hid 10).
- [x] Phone debug + release and TV debug + release all build with `--no-daemon`.
- [x] Debug installed on realme GT 6T; keys confirmed on TV logcat; light + dark
      screenshots vision-checked; leave/return keeps HID at state 2.
- [x] Final APKs copied to `dist/` (phone) and `D:\tv\dist` (TV).

## Still needs manual hardware confirmation
- TV companion accessibility service enabled on the TV for TV-side status.
- Companion IME selected for arbitrary Unicode text in TV search boxes.
- Physical haptic feel (logcat confirms zero idle vibration after the fix).

## Build outputs
- `dist/AetherRemote-1.0.0-debug.apk` (~57 MB, debuggable, `.debug` suffix).
- `dist/AetherRemote-1.0.0-release.apk` (~2.3 MB, signed).
- `D:\tv\dist\AetherTV-1.0.0-{debug,release}.apk` (optional companion).
