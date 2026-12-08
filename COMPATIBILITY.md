# Mi TV 4A compatibility report

Verified against a Xiaomi Mi TV 4A "dangal" (MiTV-AXSO0), Android 9, 1280x720,
BT address `E0:B6:55:28:00:46`, with a realme GT 6T phone over Bluetooth Classic.

## Working

| Feature | Transport | Evidence |
| --- | --- | --- |
| Pair once, auto-reconnect | Classic BT bonding | Phone reconnects HID on app open |
| D-pad / OK | HID keyboard | TV logcat: keyCode 19/20/21/22/23 |
| VOL+ / VOL- | HID consumer | TV volume 40 -> 41 -> 42 via phone taps |
| MUTE | HID consumer | TV logcat keyCode 164 |
| MENU | HID keyboard | TV logcat keyCode 82 |
| HOME, BACK | HID consumer | Corrected to 0x0223 / 0x0224 after measuring real events |
| Play/pause, prev, next | HID consumer | Report usages 0xCD / 0xB6 / 0xB5 |
| Keyboard text (ASCII) | HID keyboard | Keymap unit tests; live HID report |
| Number pad | HID keyboard | 1-9, comma, backspace via 123 page |
| Companion link / PIN | RFCOMM | `FULL LINK` on phone, `Hello from AETHER REMOTE` on TV |
| App list + launch | RFCOMM companion | `APPS` / `APP.LAUNCH` answered by TV |
| Foreground app status | RFCOMM companion | `STATE` shown on phone |
| HID survives app background | Foreground service | TV host state `2` after phone HOME + return |
| Low-latency keys | synchronous HID KEY-DOWN | TV logcat DPAD_UP down→up 28 ms, `deviceId=28` |
| Dark + light UI | Compose `NeuPalette` | Both themes vision-checked; light text readable |

## Needs the physical headset / manual confirmation

- Haptics on the phone (verified via vibrator logcat: the runaway repeat bug
  was fixed; idle vibration events are now zero).
- Companion accessibility actions (BACK/HOME from the TV side) must be enabled
  once in AETHER TV → Settings → Remote link for TV-side status.
- Companion IME must be selected in Android input settings for companion text
  to appear in TV search boxes.

## Known gaps

- TV power on/off is not possible over Bluetooth HID; the header power button
  opens the TV picker instead.
- Casting is intentionally absent (would require Wi-Fi).
- Non-ASCII text cannot be sent through HID; the companion IME is the honest
  path for it.
- The stock `com.google.android.tvlauncher` is disabled on this TV so AETHER TV
  is the home app. Revert with `adb shell pm enable com.google.android.tvlauncher`.
