# AETHER REMOTE — decisions

## UI (2026-11-17)
- Rebuilt the phone UI to match the supplied Samsung Smart TV remote mockups
  exactly: dark neumorphic surface, power/device-pill/mute header,
  SETUP/SOURCE, circular D-pad with OK, EXIT/CH-LIST, a refresh/pointer/123
  segmented switch, VOL/CH rockers, Home/play-pause/Back, page dots, three app
  tiles, and a four-item bottom bar.
- Reference app tiles were YouTube / NETFLIX / prime video. Per request,
  **Netflix and Prime Video were removed and replaced with JioHotstar and
  NetMirror**. Tiles resolve by name from the TV's real installed-app list (no
  hardcoded package names), so they work on any TV build.
- Reference bottom tab "Cast" was replaced with **Voice** (user-approved):
  casting needs Wi-Fi and the app is Bluetooth-only. Keyboard and Touchpad are
  reachable from buttons on the Remote pane instead of bottom tabs.
- Header power button cannot toggle the TV (Bluetooth HID has no power usage);
  it opens TV connection settings and the UI says so.

## All-screen UI + light mode (2026-11-17)
- Introduced `NeuPalette` + `LocalNeuPalette` as the single source of surface and
  text colour. `GlassPanel`/`GlassCard` were rewritten to render neumorphic raised
  surfaces, so Settings/Apps/Voice/Keyboard/Touchpad/PIN/picker/toast now match the
  Remote pane instead of using the old glass look with hardcoded white text.
- Light mode's unreadable text came from those screens painting white
  (`AetherColors.TextPrimary`) on pale glass panels. Every screen now reads text
  from the palette. The light rim was changed from white to a soft dark tone and a
  grey shadow added so raised surfaces still read as raised on a pale base.
- Vision-checked both themes on device: dark text on light panels, "excellent
  contrast, all text clearly readable".

## Latency (2026-11-17)
- HID KEY-DOWN is now sent synchronously on the UI thread (a one-way
  `BluetoothHidDevice.sendReport` binder call); only the timed KEY-UP runs on a
  background dispatcher. Removes the coroutine dispatch hop from the key path.
- Haptics + click tone are posted to the next frame (fire-and-forget) so the
  vibrator/audio binder calls cannot delay the HID report. 28 ms hold / 14 ms gap
  kept so keys still register reliably on the Mi TV 4A.

## Reliability (2026-11-17)
- Remote must work with **no TV app installed**: HID is primary and sufficient;
  companion checks are optional bonus, never a gate for key delivery.
- A persistent `RemoteForegroundService` keeps the HID registration alive when the
  app is backgrounded (realme/ColorOS otherwise freeze it). Battery optimization
  is requested on first run. Verified HID host stays at state 2 across app
  HOME/leave and return.

## HID mappings (2026-11-17)
- HOME/BACK consumer-page usages corrected to `0x0223` (HOME) and `0x0224`
  (BACK) after measuring real key events on the Mi TV 4A. The generic spec-table
  values were off by one on this TV.

## Bug fix (2026-11-17)
- `RoundKey` repeat coroutine could outlive its gesture when the lambda was used
  as the `pointerInput` key, causing ~12 vibrations/second forever. Fixed with a
  stable `Unit` key, `rememberUpdatedState`, and a `coroutineScope` around the
  release wait. Idle haptic events measured at zero after the fix.

## Debug harness
- `DebugTestReceiver` is registered only in debug builds (gated on
  `BuildConfig.DEBUG`). OEM broadcast restrictions prevented adb-drive tests, so
  final verification used real UI taps plus fresh `uiautomator dump` coordinates.
