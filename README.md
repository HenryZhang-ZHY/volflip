# VolFlip（蓝牙翻页器）

Turn your Android phone into a **Bluetooth page-turner remote**. Press volume buttons on your phone to send Page Up/Down keystrokes to your tablet — perfect for hands-free eBook reading.

---

## Table of Contents

- [Product Requirements Document (PRD)](#product-requirements-document-prd)
- [Architecture](#architecture)
- [Implemented Features (Phase 1)](#implemented-features-phase-1)
- [Planned Features (Phase 2)](#planned-features-phase-2)
- [Project Structure](#project-structure)
- [Build & Run](#build--run)
- [User Acceptance Test (UAT) Suite](#user-acceptance-test-uat-suite)

---

## Product Requirements Document (PRD)

### Problem Statement

eBook readers often hold their tablet at a comfortable viewing angle while resting their hands on their legs. Swiping the screen to turn pages breaks the relaxed posture. There is no simple, free, phone-based solution that turns an Android phone into a Bluetooth page-turner remote.

### Solution

Turn an Android phone into a **Bluetooth HID keyboard peripheral**. The user presses the phone's physical **volume buttons** to send **Page Up / Page Down** (or Left/Right arrow) keystrokes over Bluetooth to their Android tablet, allowing hands-free page turning without looking at the phone.

### Target Users

- Non-technical users who read eBooks daily on an Android tablet.
- Users who want a comfortable, eyes-free page-turning experience.

### Core User Flow

1. **Install & Launch** → App requests Bluetooth permissions → Main screen shown.
2. **First Use** → Tap "Select Device" → Pick tablet from device list → Connection established.
3. **Subsequent Use** → App auto-reconnects to last tablet → Status shows "Connected".
4. **Reading** → Lock screen → Hold phone blindly → Press volume buttons → Tablet turns pages.
5. **Settings** → Flip button mapping, switch to arrow keys, toggle vibration, etc.

### Non-Functional Requirements

| Category | Requirement |
|----------|-------------|
| **Battery** | Minimal battery impact via efficient Bluetooth HID profile |
| **Latency** | Keystroke delivery < 50ms from button press to HID report |
| **Reliability** | Auto-reconnect to last device on app launch |
| **Permissions** | Bluetooth only — no internet, no location tracking, no analytics |
| **Privacy** | Fully offline app — zero data collection |
| **Compatibility** | Any Bluetooth-capable device as host (Android tablets, iPads, PCs, Kindles) |

---

## Architecture

```
┌──────────────────────────────────────────────┐
│              Android Phone                   │
│                                              │
│  ┌─────────────┐  ┌───────────┐  ┌────────┐ │
│  │ MainActivity │  │ Connect   │  │Settings│ │
│  │ (status, vol │  │ Activity  │  │Activity│ │
│  │  key capture │  │ (device   │  │(config)│ │
│  │  lock screen)│  │  picker)  │  │        │ │
│  └──────┬───────┘  └───────────┘  └────────┘ │
│         │ bind                                │
│  ┌──────▼──────────────────────────────────┐  │
│  │   BleHidForegroundService               │  │
│  │   (notification, volume→key mapping)    │  │
│  │  ┌────────────────────────────────────┐ │  │
│  │  │  BleHidPeripheral                  │ │  │
│  │  │  (BluetoothHidDevice API)          │ │  │
│  │  │  • HID report descriptor           │ │  │
│  │  │  • sendReport(keycode)             │ │  │
│  │  └────────────────────────────────────┘ │  │
│  └─────────────────────────────────────────┘  │
│                                               │
└──────────── Classic Bluetooth HID ────────────┘
                     │
            ┌────────▼────────┐
            │  Android Tablet  │
            │  (HID Host)      │
            │  eBook App       │
            └─────────────────┘
```

### Technology Stack

| Component | Technology |
|-----------|-----------|
| Language | Kotlin |
| UI | Material Design 3 (XML layouts) |
| Bluetooth | `BluetoothHidDevice` API (Classic BT HID profile, API 28+) |
| Persistence | SharedPreferences |
| Min SDK | 29 (Android 10) |
| Target SDK | 36 (Android 16) |

### Key Technical Decisions

| Decision | Why |
|----------|-----|
| **Classic BT HID** over BLE GATT | BLE GATT (HOGP) requires the tablet to initiate connection. `BluetoothHidDevice` lets the phone actively scan, connect, and control the flow. |
| **BLE scan** for device discovery | `BluetoothAdapter.startDiscovery()` (Classic BT) conflicts with active `BluetoothHidDevice` proxy. BLE scanning works reliably alongside it. |
| **Report ID = 1** in HID descriptor | Many host devices require an explicit Report ID in the descriptor and matching ID in `sendReport()`. |
| **500ms settle delay** after connection | The HID interrupt channel needs time to initialize after `STATE_CONNECTED` before reports can be sent. |
| **Sticky immersive mode** for lock screen | `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` hides system bars and requires double-swipe for system gestures — same as games. |

### HID Report Descriptor

```
Report ID: 1
Input Report (8 bytes):
  Byte 0     — Modifier keys (Ctrl, Shift, Alt, GUI)
  Byte 1     — Reserved
  Bytes 2–7  — Up to 6 simultaneous key codes (USB HID usage table)

Output Report (1 byte):
  Bits 0–4   — LED indicators (Num Lock, Caps Lock, Scroll Lock, Compose, Kana)
  Bits 5–7   — Padding

Supported Key Codes:
  Page Up    = 0x4B
  Page Down  = 0x4E
  Right Arrow = 0x4F
  Left Arrow  = 0x50
```

---

## Implemented Features (Phase 1)

### ✅ F1 — Bluetooth HID Peripheral
- Phone registers as a HID keyboard via `BluetoothHidDevice` API.
- Sends Page Down/Up or Arrow Left/Right keystrokes.
- Foreground service keeps the connection alive with persistent notification.

### ✅ F2 — Connection Management
- **Device picker** (ConnectActivity): shows bonded devices + BLE-scanned nearby devices.
- **Auto-reconnect**: remembers last connected device, reconnects on launch.
- **Connection states**: IDLE → READY → CONNECTING → CONNECTED.
- **Manual disconnect** via button or connect page.

### ✅ F3 — Main Screen
- Large connection status indicator (icon + text).
- Connect/Disconnect toggle button.
- Connected device name display.
- Visual feedback text on volume key press ("▶ Next Page" / "◀ Previous Page").
- Connect icon (top-right) → opens device picker.
- Settings icon (top-right) → opens settings page.

### ✅ F4 — Settings Page
- **Flip volume buttons**: swap Vol Up / Vol Down behavior.
- **Use arrow keys**: send Left/Right Arrow instead of Page Up/Down.
- **Vibration toggle**: haptic feedback on key press.
- **Forget device**: clear saved device for fresh pairing.
- **Reset all settings**: developer feature, clears all preferences.
- **About section**: version info and usage instructions.

### ✅ F5 — Localization
- Chinese Simplified (`zh-rCN`) — primary.
- English (`en`) — secondary.

### ✅ F6 — Screen Lock
- **Lock button** on main screen activates lock mode.
- **Dark overlay** blocks all touch events.
- **Screen stays on** (`FLAG_KEEP_SCREEN_ON`) so volume key override persists.
- **Brightness dimmed** to minimum (0.01) to save battery.
- **Sticky immersive mode** hides status bar and navigation bar; system gestures require double-swipe.
- **Slide-to-unlock** iPhone-style slider: drag thumb right past 80% to unlock.
- **Back button blocked** while locked.
- **Lock state preserved** across screen rotation.
- **Volume keys still work** — key events bypass the touch overlay.

---

## Planned Features (Phase 2)

### 🔲 F7 — Accessibility Service Mode
- Optional Accessibility Service to intercept volume keys **globally** (even when screen is off or app is backgrounded).
- Opt-in advanced feature in Settings → Accessibility.

### 🔲 F8 — Additional Enhancements
- Screen-off keep-alive with wake-lock.
- Multiple device profiles (save mappings per tablet).
- Custom key mapping (arbitrary HID keycodes).
- Wear OS companion for wrist-based page turning.

---

## Project Structure

```
app/src/main/
├── java/zone/shuzhi/volflip/
│   ├── MainActivity.kt            # Main screen, volume key capture, lock screen
│   ├── ConnectActivity.kt         # Device discovery & selection
│   ├── SettingsActivity.kt        # App settings & preferences
│   ├── ble/
│   │   └── BleHidPeripheral.kt    # Bluetooth HID device implementation
│   ├── data/
│   │   └── PreferenceRepository.kt # SharedPreferences wrapper
│   └── service/
│       └── BleHidForegroundService.kt # Foreground service
├── res/
│   ├── layout/
│   │   ├── activity_main.xml       # Main screen layout + lock overlay
│   │   ├── activity_connect.xml    # Device picker layout
│   │   └── activity_settings.xml   # Settings layout
│   ├── drawable/                   # Vector icons and shape drawables
│   ├── values/
│   │   ├── strings.xml             # English strings
│   │   └── colors.xml, themes.xml
│   └── values-zh-rCN/
│       └── strings.xml             # Chinese Simplified strings
└── AndroidManifest.xml
```

### Stored Preferences

| Key | Type | Default | Purpose |
|-----|------|---------|---------|
| `button_mapping_flipped` | Boolean | `false` | Swap volume button directions |
| `use_arrow_keys` | Boolean | `false` | Arrow keys instead of Page Up/Down |
| `vibration_enabled` | Boolean | `true` | Haptic feedback on key press |
| `last_device_address` | String | `null` | Auto-reconnect target address |
| `last_device_name` | String | `null` | Display name for last device |

### Permissions

| Permission | When | Purpose |
|------------|------|---------|
| `BLUETOOTH_CONNECT` | API 31+ | Connect to Bluetooth devices |
| `BLUETOOTH_SCAN` | API 31+ | Discover nearby devices |
| `ACCESS_FINE_LOCATION` | API 29–30 | Required for BLE scanning on older Android |
| `FOREGROUND_SERVICE` | Always | Run background service |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Always | Foreground service type |
| `VIBRATE` | Always | Haptic feedback |
| `POST_NOTIFICATIONS` | API 33+ | Show foreground service notification |

---

## Build & Run

```bash
# Build debug APK
./gradlew assembleDebug

# Install on connected device
./gradlew installDebug
```

**Requirements**: Android Studio, JDK 11+, Android device with Bluetooth (minSdk 29).

---

## User Acceptance Test (UAT) Suite

### 1. Permissions & App Launch

#### UAT-1.1: First Launch Permission Request
```
GIVEN the app is freshly installed and has never been opened
WHEN the user launches the app for the first time
THEN the app should request Bluetooth permissions (BLUETOOTH_CONNECT, BLUETOOTH_SCAN on Android 12+; or ACCESS_FINE_LOCATION on Android 10-11)
  AND if on Android 13+, also request POST_NOTIFICATIONS permission
```

#### UAT-1.2: Permission Granted
```
GIVEN the permission dialog is shown
WHEN the user grants all requested permissions
THEN the foreground service should start
  AND the main screen should show "Ready to connect" status
  AND a persistent notification should appear
```

#### UAT-1.3: Permission Denied
```
GIVEN the permission dialog is shown
WHEN the user denies any permission
THEN a toast should appear: "Bluetooth permissions are required"
  AND the app should not crash
  AND the connect button should remain functional (will re-request on next action)
```

### 2. Device Discovery & Connection

#### UAT-2.1: Open Device Picker
```
GIVEN the app is on the main screen and status is "Ready to connect"
WHEN the user taps the "Select Device" button OR the connect icon (top-right)
THEN the ConnectActivity should open
  AND bonded (previously paired) devices should be listed immediately
  AND BLE scanning should auto-start
  AND a "Scanning…" indicator should appear
```

#### UAT-2.2: Bonded Devices Listed
```
GIVEN the device picker is open
WHEN there are previously bonded Bluetooth devices
THEN each bonded device should appear in the list with its name and "(Paired)" label
  AND bonded devices should appear before discovered devices
```

#### UAT-2.3: Discover New Devices via BLE Scan
```
GIVEN the device picker is open and BLE scan is running
WHEN a nearby Bluetooth device is discoverable
THEN the device should appear in the list with its name (or MAC address if name is unavailable)
  AND the scan should auto-stop after 12 seconds
  AND the status should change to "Scan complete"
```

#### UAT-2.4: Rescan
```
GIVEN the device picker is open and scan has completed
WHEN the user taps the "Rescan" button
THEN a new BLE scan should start
  AND the "Scanning…" indicator should reappear
  AND newly discovered devices should be added to the list
```

#### UAT-2.5: Select Device to Connect
```
GIVEN the device picker shows a list of devices
WHEN the user taps on a device in the list
THEN the picker should close
  AND the main screen should show "Connecting…" status
  AND the Bluetooth searching icon should display
```

#### UAT-2.6: Successful Connection
```
GIVEN a device has been selected for connection
WHEN the Bluetooth HID connection is established successfully
THEN the main screen should show "Connected" status
  AND the connected device's name should appear below the status
  AND the button should change to "Disconnect"
  AND the notification should update to "Connected to [device name]"
```

#### UAT-2.7: Connection Failure
```
GIVEN a device has been selected for connection
WHEN the Bluetooth connection fails (device out of range, incompatible, etc.)
THEN the main screen should revert to "Ready to connect" or show an error
  AND the app should not crash
```

#### UAT-2.8: No Auto-Connect on First Launch
```
GIVEN the app has never connected to any device (no saved device)
WHEN the app launches and the HID profile becomes ready
THEN the app should NOT auto-connect to any device
  AND should wait for the user to explicitly select a device
```

### 3. Auto-Reconnect

#### UAT-3.1: Auto-Reconnect to Last Device
```
GIVEN the user has previously connected to a device (address saved in preferences)
WHEN the app is launched and the HID profile becomes ready
THEN the app should automatically attempt to reconnect to the last device
  AND the status should briefly show "Connecting…"
```

#### UAT-3.2: Auto-Reconnect After Forget
```
GIVEN the user has tapped "Forget device" in settings
WHEN the app is relaunched
THEN the app should NOT auto-reconnect
  AND should show "Ready to connect" status
```

### 4. Page Turning (Volume Key Capture)

#### UAT-4.1: Volume Up Sends Next Page (Default)
```
GIVEN the phone is connected to a tablet via HID
  AND button mapping is NOT flipped
  AND "use arrow keys" is OFF
WHEN the user presses the Volume Up button
THEN the phone should send a Page Down HID keystroke to the tablet
  AND the feedback text should show "▶ Next Page"
  AND the phone should vibrate briefly (if vibration is enabled)
```

#### UAT-4.2: Volume Down Sends Previous Page (Default)
```
GIVEN the phone is connected to a tablet via HID
  AND button mapping is NOT flipped
  AND "use arrow keys" is OFF
WHEN the user presses the Volume Down button
THEN the phone should send a Page Up HID keystroke to the tablet
  AND the feedback text should show "◀ Previous Page"
```

#### UAT-4.3: Flipped Button Mapping
```
GIVEN the phone is connected to a tablet via HID
  AND button mapping IS flipped
WHEN the user presses Volume Up
THEN the phone should send a Page Up (or Left Arrow) keystroke — i.e., previous page
  AND the feedback text should show "◀ Previous Page"
```

#### UAT-4.4: Arrow Keys Mode
```
GIVEN the phone is connected to a tablet via HID
  AND "use arrow keys" is ON
WHEN the user presses Volume Up (with default mapping)
THEN the phone should send a Right Arrow HID keystroke (not Page Down)
```

#### UAT-4.5: Volume Keys Do Nothing When Disconnected
```
GIVEN the phone is NOT connected to any device
WHEN the user presses Volume Up or Volume Down
THEN the system volume should change normally (no interception)
  AND no HID keystroke should be sent
```

#### UAT-4.6: Feedback Text Auto-Hides
```
GIVEN the phone is connected and a volume key was pressed
WHEN 500ms have passed since the last key press
THEN the feedback text should fade out over 300ms
```

### 5. Settings

#### UAT-5.1: Flip Buttons Toggle
```
GIVEN the user is on the settings page
WHEN the user toggles "Flip volume buttons" ON
THEN the preference should be saved immediately
  AND subsequent Volume Up presses should send previous-page keystrokes
```

#### UAT-5.2: Arrow Keys Toggle
```
GIVEN the user is on the settings page
WHEN the user toggles "Use arrow keys" ON
THEN the preference should be saved immediately
  AND subsequent key presses should send Arrow Left/Right instead of Page Up/Down
```

#### UAT-5.3: Vibration Toggle
```
GIVEN the user is on the settings page
WHEN the user toggles "Vibrate on key press" OFF
THEN the preference should be saved immediately
  AND subsequent volume key presses should NOT trigger vibration
```

#### UAT-5.4: Forget Device
```
GIVEN the user is on the settings page and a device was previously connected
WHEN the user taps "Forget device"
THEN the saved device name and address should be cleared
  AND the settings should show "No paired device"
  AND on next app launch, auto-reconnect should NOT occur
```

#### UAT-5.5: Reset All Settings
```
GIVEN the user is on the settings page
WHEN the user taps "Reset All Settings"
THEN a confirmation dialog should appear
  AND if confirmed, all preferences should be reset to defaults
  AND the last device should be forgotten
  AND a toast should show "All settings have been reset"
```

#### UAT-5.6: Reset All Settings — Cancel
```
GIVEN the confirmation dialog for "Reset All Settings" is shown
WHEN the user taps "Cancel"
THEN no preferences should change
  AND the dialog should dismiss
```

### 6. Screen Lock

#### UAT-6.1: Lock Screen Activation
```
GIVEN the user is on the main screen
WHEN the user taps the "Lock Screen" button
THEN a dark overlay should cover the entire screen
  AND the screen brightness should dim to minimum
  AND a lock icon and "Screen Locked" text should appear centered
  AND a "Slide to unlock »" slider should appear at the bottom
  AND the system status bar and navigation bar should be hidden
```

#### UAT-6.2: Volume Keys Work While Locked
```
GIVEN the screen is locked
  AND the phone is connected to a tablet
WHEN the user presses Volume Up or Volume Down
THEN HID keystrokes should be sent to the tablet as normal
  AND vibration feedback should occur (if enabled)
```

#### UAT-6.3: Screen Stays On While Locked
```
GIVEN the screen is locked
WHEN no user interaction occurs for an extended period (e.g., 5 minutes)
THEN the screen should NOT turn off (FLAG_KEEP_SCREEN_ON is active)
  AND the Activity should remain alive
  AND volume key capture should continue working
```

#### UAT-6.4: Touch Events Blocked While Locked
```
GIVEN the screen is locked
WHEN the user taps anywhere on the dark overlay (not on the slider thumb)
THEN nothing should happen (touch is consumed by the overlay)
  AND no underlying buttons or controls should be triggered
```

#### UAT-6.5: System Gestures Require Double-Swipe (Immersive Mode)
```
GIVEN the screen is locked (sticky immersive mode active)
WHEN the user swipes down from the top edge (notification shade)
THEN the system bars should appear transiently but auto-hide
  AND the notification shade should NOT fully open on a single swipe
```

#### UAT-6.6: Back Button Blocked While Locked
```
GIVEN the screen is locked
WHEN the user presses the back button (or back gesture)
THEN nothing should happen
  AND the app should NOT navigate back or close
```

#### UAT-6.7: Slide to Unlock — Successful
```
GIVEN the screen is locked and the slider is visible
WHEN the user drags the slider thumb from left to right past 80% of the track width
THEN the lock overlay should disappear
  AND the screen brightness should restore to normal
  AND the system status bar and navigation bar should reappear
  AND the back button should work normally again
```

#### UAT-6.8: Slide to Unlock — Incomplete Drag
```
GIVEN the screen is locked and the slider is visible
WHEN the user drags the slider thumb partway (less than 80%) and releases
THEN the thumb should animate back to the start position
  AND the hint text should fade back to full opacity
  AND the screen should remain locked
```

#### UAT-6.9: Lock State Preserved on Rotation
```
GIVEN the screen is locked
WHEN the device is rotated (configuration change)
THEN the lock overlay should remain visible after Activity recreation
  AND the screen should still be locked
  AND the slide-to-unlock slider should be functional
```

### 7. Foreground Service & Notification

#### UAT-7.1: Foreground Notification Active
```
GIVEN the app has been launched and permissions are granted
WHEN the foreground service starts
THEN a persistent notification should appear in the notification shade
  AND the notification should show the current connection status
```

#### UAT-7.2: Notification Updates on State Change
```
GIVEN the foreground service is running
WHEN the connection state changes (e.g., READY → CONNECTING → CONNECTED)
THEN the notification text should update to reflect the current state
  AND when connected, the notification should include the device name
```

### 8. Manual Disconnect

#### UAT-8.1: Disconnect via Button
```
GIVEN the phone is connected to a tablet
WHEN the user taps the "Disconnect" button on the main screen
THEN the HID connection should be terminated
  AND the status should return to "Ready to connect"
  AND the button should change back to "Select Device"
  AND volume keys should stop being intercepted
```

### 9. Localization

#### UAT-9.1: Chinese Language Display
```
GIVEN the phone's system language is set to Chinese Simplified
WHEN the user opens any screen in the app
THEN all UI text should display in Chinese
  AND feedback messages should show "▶ 下一页" / "◀ 上一页"
```

#### UAT-9.2: English Language Fallback
```
GIVEN the phone's system language is set to English (or any non-Chinese language)
WHEN the user opens any screen in the app
THEN all UI text should display in English
```

### 10. Edge Cases & Error Handling

#### UAT-10.1: Bluetooth Disabled
```
GIVEN Bluetooth is disabled on the phone
WHEN the app is launched
THEN the status should show "Disconnected" or prompt the user to enable Bluetooth
  AND the app should not crash
```

#### UAT-10.2: Device Goes Out of Range
```
GIVEN the phone is connected to a tablet
WHEN the tablet moves out of Bluetooth range
THEN the connection should drop
  AND the status should update to reflect disconnection
  AND on next launch, auto-reconnect should be attempted
```

#### UAT-10.3: Multiple Rapid Volume Presses
```
GIVEN the phone is connected to a tablet
WHEN the user rapidly presses volume buttons (e.g., 5 presses in 1 second)
THEN each press should send a separate HID keystroke
  AND the feedback text should update for each press
  AND no keystrokes should be lost or duplicated
```

#### UAT-10.4: Lock While Disconnected
```
GIVEN the phone is NOT connected to any device
WHEN the user taps "Lock Screen"
THEN the lock overlay should still activate
  AND the screen should stay on
  AND the slide-to-unlock should work normally
  AND volume keys should change system volume (no interception)
```

#### UAT-10.5: App Kill and Restart
```
GIVEN the app was connected to a tablet and then force-killed
WHEN the user relaunches the app
THEN the app should auto-reconnect to the last device (if address is saved)
  AND the foreground service should restart properly
```

---

## Known Issues & Workarounds

| Issue | Details | Workaround |
|-------|---------|------------|
| `startDiscovery()` fails with active HID proxy | Classic BT discovery conflicts with `BluetoothHidDevice` profile | Use BLE scanning as primary discovery; Classic BT as silent backup |
| Android 14+ `registerReceiver` crash | Missing `RECEIVER_EXPORTED` flag for system broadcasts | Added `ContextCompat.RECEIVER_EXPORTED` flag |
| Auto-connect on first launch | `onAppStatusChanged(pluggedDevice)` auto-accepts bonded devices | Removed auto-accept; user must explicitly choose |
| HID report delivery timing | Reports fail if sent immediately after `STATE_CONNECTED` | Added 500ms settle delay before marking as connected |

---

## License

[To be determined]
