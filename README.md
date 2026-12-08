# AETHER REMOTE

A Bluetooth-only remote control for the Xiaomi Mi TV 4A (Android 9), built as a
Kotlin + Jetpack Compose phone app with an optional companion service inside
AETHER TV on the TV itself.

**No Wi-Fi, no LAN, no cloud.** Every control travels over Bluetooth Classic
(HID keyboard/pointer and an RFCOMM link to the companion). The phone manifest
has no `INTERNET` permission.

## UI

The phone UI follows the supplied Samsung Smart TV remote reference mockups:

- Samsung-style neumorphic surfaces on **every** screen (Remote, Apps, Voice,
  Settings, Keyboard, Touchpad, PIN dialog, TV picker). A light theme is
  available in Settings and uses the same raised-panel language with dark,
  high-contrast text — not white-on-white.
- Header: power (opens TV pairing), a device pill with an online dot, mute.
- `SETUP / SOURCE`, a large circular D-pad with `OK`, `EXIT / CH-LIST`.
- A segmented `refresh / pointer / 123` switch. `123` opens a number pad that
  types digits into the TV through the HID keyboard.
- `VOL` and `CH` rockers, plus `Home`, play/pause and `Back`.
- Two page dots (D-pad and number pad).
- Three app tiles: **YouTube**, **JioHotstar**, **NetMirror**. Netflix and
  Prime Video were removed per request. The tiles resolve against the TV's
  real installed-app list by name, so they work regardless of the exact package
  name. Tapping a missing tile refreshes the list and explains why.
- Bottom bar (reference layout): **Remote, Apps, Voice, Settings**. The
  reference "Cast" tab was replaced with **Voice** because casting requires
  Wi-Fi and this app is Bluetooth-only. Keyboard and Touchpad stay reachable
  from buttons on the Remote pane.

## Transports

| Transport | Used for |
| --- | --- |
| Bluetooth Classic HID (`BluetoothHidDevice`) | D-pad, OK, volume, mute, media, HOME/BACK, keyboard text, pointer |
| HID GATT (BLE) fallback | Same keys on phones without the HID_DEVICE system role |
| RFCOMM to AETHER TV companion | App list, app launch, foreground-app status, companion IME text |

## Verified on real hardware

- Phone: realme GT 6T (Android 16), BT `88:AE:35:0E:97:5E`.
- TV: Xiaomi Mi TV 4A "dangal" (Android 9), BT `E0:B6:55:28:00:46`.
- Pair once, auto-reconnect on app open, BT recovery and TV reboot.
- HID link survives leaving the app / screen-off: a foreground service keeps the
  registration alive against realme/ColorOS background freezing; phone-side
  self-healing re-arms a ghost link. Verified TV host stays at state `2` across
  app HOME and return.
- HID keys verified with TV `dumpsys input`/logcat: d-pad, OK, volume, mute,
  menu, media, and (after correcting the consumer-page usages) HOME/BACK.
  KEY-DOWN is sent synchronously for minimum latency.
- The remote works with **no TV companion installed** — HID is the primary and
  sufficient transport. The companion is optional bonus (app list/launch, status).
- Companion link verified: `FULL LINK`, app list, `APP.LAUNCH`, foreground status.
- All 28 unit tests pass; phone + TV debug and release APKs build cleanly with
  `--no-daemon`.

## Not supported (honestly)

- **TV power on/off** — Bluetooth HID has no power control. The power button in
  the header opens TV connection settings.
- **Casting / screen mirroring** — requires Wi-Fi; deliberately absent.
- **HID text outside printable ASCII** — reported as unsupported instead of
  being typed as garbage. Use the companion IME for arbitrary Unicode.
- Non-ASCII glyphs in the number pad: only digits, comma and backspace are sent.

## Pairing

1. Install `AetherRemote-1.0.0-release.apk` on the phone and AETHER TV on the TV.
2. In AETHER TV → Settings → Remote link, note the pairing PIN.
3. In the phone app, tap the TV pill or power button, scan, pick the TV and
   confirm the system Bluetooth pairing prompt.
4. Enter the PIN when asked. It is stored in the Android Keystore and only
   needs to be entered once per phone.

## Build

Toolchain lives in `D:\tv\.toolchain` (JDK 17, Gradle 8.7, Android SDK).
Nothing needs to be installed globally.

```powershell
$env:JAVA_HOME="D:\tv\.toolchain\jdk\jdk-17.0.21+9"
$env:PATH="$env:JAVA_HOME\bin;$env:PATH"
D:\tv\.toolchain\gradle-8.7\bin\gradle.bat :app:assembleDebug :app:assembleRelease --console=plain --no-daemon
```

`--no-daemon` is required: daemon reuse causes R8 dex-lock errors.

Run the same command in `D:\tv` to build the **optional** AETHER TV companion
(`D:\tv\dist`). It is not required for the remote to work.

Outputs are copied to `dist/`. Debug uses `applicationIdSuffix = ".debug"`, so
launch it with `com.aetherremote.debug/com.aetherremote.MainActivity`.
