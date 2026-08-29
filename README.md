---
outline: |
  - L1 VolFlip turns a phone into an honest, focused Bluetooth page-turning remote
    - L2 It reuses physical volume buttons and the standard HID keyboard profile
      - L3 The phone sends Page Up, Page Down, Left Arrow, or Right Arrow reports to a paired host
    - L2 It does not claim that every Bluetooth device or reading app is compatible
      - L3 Android's HID Device API connects only to paired hosts, and readers differ in accepted keys
  - L1 The product is designed around one reading session
    - L2 Setup uses Android's trusted pairing UI and a short in-app device list
      - L3 VolFlip requests Bluetooth and notification access only when the user starts setup
    - L2 Focused reading keeps the activity alive, dim, and resistant to accidental touches
      - L3 An optional accessibility service handles volume keys outside the activity without reading screen content
  - L1 The implementation separates testable behavior from Android integration
    - L2 Pure Kotlin owns mapping, HID reports, connection transitions, and keystroke serialization
      - L3 Unit tests cover default and reversed mapping, report bytes, stale events, rapid input, and balanced key streams
    - L2 Android adapters own Bluetooth, foreground-service, DataStore, Compose, and accessibility APIs
      - L3 CI-equivalent commands build debug and release variants, run unit tests, and run Android Lint
---

# VolFlip

VolFlip turns an Android phone into a Bluetooth page-turning remote. Press the phone's volume buttons to send keyboard commands to a paired tablet, computer, or e-reader.

The point is simple: keep your reading posture and attention instead of reaching for the other screen on every page.

## What it does

- Volume Up turns forward; Volume Down turns back.
- The mapping can be reversed.
- Output can be Page Up/Down or Left/Right Arrow.
- The last successful host can reconnect when the app opens.
- Focused reading mode keeps the screen dim and awake while blocking casual navigation.
- An optional assistive service can receive volume keys outside VolFlip.
- The interface is available in English and Simplified Chinese.

VolFlip registers the phone as a standard Bluetooth HID keyboard using Android's [`BluetoothHidDevice`](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice) API. The receiving device does not need a VolFlip app; it does need to accept Bluetooth keyboards, and its reading app must respond to one of the supported keys.

## Product boundaries

These are constraints, not bugs hidden behind optimistic wording:

- The sending phone must run Android 10 or later.
- The receiving device must be paired in Android settings before VolFlip can connect. The HID API only initiates connections to paired hosts.
- Seeing a device in Bluetooth settings does not prove that it accepts the HID Device profile.
- Reading apps disagree about which keyboard command turns a page. Try Arrow Keys in Settings if Page Up/Down does not work.
- Focused reading works by keeping VolFlip's activity alive. It does not pretend that Android delivers Activity key events after the screen is truly off.
- The optional accessibility service is intended for people who cannot keep VolFlip open while reading. OEM behavior can still differ, especially around screen-off key handling.

No compatibility claim is considered proven until it has passed a real-device test.

## Set up a reading session

1. Pair the phone and receiving device in Android's Bluetooth settings.
2. Open VolFlip and choose **Set up my remote**.
3. Grant Nearby Devices access when Android asks. Notification access is optional.
4. Select the paired receiving device.
5. Open a book on the receiving device and test both volume buttons.
6. If the reader ignores them, switch the output to Arrow Keys in Settings.
7. Start Focused Reading when the mapping is correct.

The device page deliberately lists paired devices instead of running a custom BLE scan. A BLE advertisement does not mean that the same device can accept a Classic Bluetooth HID connection.

## Assistive volume controls

By default, VolFlip handles volume keys only while its activity is active. This preserves normal system-volume behavior whenever no reading session is connected.

Users who need control outside VolFlip can enable **VolFlip assistive volume controls** in Android Accessibility settings. The service:

- requests key-event filtering;
- handles only Volume Up and Volume Down while a VolFlip host is connected;
- consumes both down and up events to keep the key stream well formed;
- ignores repeated key-down events, so holding a button does not skip many pages;
- declares `canRetrieveWindowContent="false"` and does not inspect other apps.

Do not enable the service if the normal Focused Reading mode meets your needs.

## Architecture

```text
Physical volume key
        │
        ▼
PageTurnMapping ──────► PageAction (next / previous)
        │
        ▼
HID usage (page / arrow)
        │
        ▼
KeyStrokeQueue ───────► key down → gap → key up
        │
        ▼
PageTurnService ──────► HidDeviceController
        │                       │
        ▼                       ▼
Compose UI state       Android Bluetooth HID API
```

| Layer | Responsibility |
| --- | --- |
| `core/` | Pure Kotlin mapping, reports, connection reducer, key filtering, and serialized keystrokes |
| `bluetooth/` | HID descriptor, profile registration, paired-host connection, and report transport |
| `service/` | Connected-device foreground service, notification, session lifetime, and settings application |
| `session/` | Process-wide state and page-action streams shared by UI and assistive controls |
| `data/` | Transactional local settings through Preferences DataStore |
| `ui/` | Compose Material 3 onboarding, home, devices, settings, and focused-reading experience |
| `accessibility/` | Optional, minimal volume-key bridge; no window-content access |

### Why reports are serialized

A keyboard press is two reports: key down and key up. Sending several delayed releases independently can release a newer key and lose rapid input. `KeyStrokeQueue` therefore completes one press before starting the next. The timing is explicit and covered by unit tests.

### Connection states

The UI consumes a single state machine:

```text
Unavailable → Ready → Connecting(host) → Connected(host)
                    ↘ Failed
```

Late connection callbacks are accepted only when they match the requested host. Losing HID registration overrides every in-flight state.

## Privacy

VolFlip has no internet permission, account system, advertising SDK, or analytics SDK.

It stores only:

- page-key mode;
- reversed-button preference;
- haptic and reconnect preferences;
- onboarding completion;
- the name and Bluetooth address of the last successful host.

Android cloud backup and device-transfer extraction are disabled for all app data. Bluetooth addresses can still appear in Android system logs and settings because Bluetooth itself is managed by the operating system.

## Permissions

| Permission | Reason |
| --- | --- |
| `BLUETOOTH_CONNECT` | Read paired devices and manage the HID connection on Android 12+ |
| `BLUETOOTH` | Equivalent Bluetooth access on Android 10–11 |
| `FOREGROUND_SERVICE` | Keep an active reading connection visible to the user |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Required service type for Bluetooth interaction on modern Android |
| `POST_NOTIFICATIONS` | Show connection state and a disconnect action on Android 13+ |
| `VIBRATE` | Optional page-turn confirmation |

VolFlip does not request Bluetooth scan or location permission because it does not scan for nearby devices.

## Build and verify

Requirements:

- JDK 17
- Android SDK Platform 36
- Android SDK Build Tools 35

Run the complete local verification:

```bash
bash gradlew testDebugUnitTest lintDebug assembleDebug
bash gradlew build
```

Install the debug build on a connected phone:

```bash
bash gradlew installDebug
```

Generated artifacts and reports:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release-unsigned.apk`
- `app/build/reports/tests/testDebugUnitTest/index.html`
- `app/build/reports/lint-results-debug.html`

The release APK is intentionally unsigned until a release keystore is configured outside the repository.

## Test status

Automated tests currently prove:

- normal and reversed button mapping;
- Page and Arrow HID usage selection;
- exact 8-byte key-down and key-up reports;
- valid connection state transitions and stale-host rejection;
- lossless serialization of rapid button presses;
- balanced filtering of accessibility key-down and key-up events.

Automated tests do not prove radio compatibility. Before a release, test at least:

- one Android tablet;
- one desktop operating system;
- reconnect after either device sleeps;
- rapid alternating button presses;
- both output modes in the target reading apps;
- focused and assistive modes on the target phone model.

Record verified combinations here instead of turning guesses into promises:

| Sender | Host | Reading app | Mode | Result |
| --- | --- | --- | --- | --- |
| _Not recorded yet_ | | | | |

## License

Apache License 2.0. See [`LICENSE.txt`](LICENSE.txt).
