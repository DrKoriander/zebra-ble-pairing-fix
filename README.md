# Zebra TC-Series to ZQ220 Bluetooth Pairing Fix

## Problem

Zebra TC-Series devices (TC26, TC52, TC72, etc.) **cannot pair** with the Zebra ZQ220 printer via Bluetooth using the standard Android Bluetooth settings.

### Symptoms

- Bluetooth scan finds the ZQ220
- A **PIN/Numeric Comparison dialog** appears on both devices
- After confirming the PIN on the TC device, pairing **fails** after ~30 seconds
- Error: `HCI AUTH_FAILURE (0x05)`, bond state returns to `BOND_NONE`
- The same ZQ220 pairs **without issues** with iOS devices (iPhone/iPad)

### Root Cause

Three issues contribute to this problem:

#### 1. Wrong Bluetooth Transport (Classic BT vs BLE)

The ZQ220 is a **Dual-Mode** Bluetooth device (Classic BR/EDR + BLE). Android defaults to **Classic Bluetooth** when pairing with dual-mode devices. Classic BT uses **SSP Numeric Comparison**, which requires both devices to display and confirm a 6-digit PIN.

The ZQ220 **has no button or mechanism** to confirm the Numeric Comparison on its side. After 30 seconds, it times out and terminates the connection.

**iOS devices pair via BLE**, which uses **Just Works** pairing (no PIN required) — that's why it works on iPhone but not on Android/TC-Series.

#### 2. com.zebraprinter App Interference

The `com.zebraprinter` app (if installed) registers a `PairingReceiver` BroadcastReceiver that intercepts `android.bluetooth.device.action.PAIRING_REQUEST`. It tries to call `setPairingConfirmation()` but lacks the `BLUETOOTH_PRIVILEGED` permission, causing a `SecurityException` that disrupts the pairing process.

#### 3. ZQ220 Link-OS Lite Limitations

The ZQ220 runs **Link-OS Lite**, which does **not support** the full SGD command set. Commands like `bluetooth.ssp_io_cap`, `bluetooth.authentication`, and `bluetooth.minimum_security_mode` are silently ignored — the Bluetooth configuration cannot be changed via SGD.

## Solution

Force **BLE transport** (TRANSPORT_LE = 2) when calling `BluetoothDevice.createBond()`. This bypasses the Numeric Comparison issue entirely and uses Just Works pairing, the same method iOS uses.

This repository contains a minimal Android app that does exactly this.

## Building

### Prerequisites

- JDK 11+ (e.g., OpenJDK 17)
- Android SDK with:
  - `platforms;android-30`
  - `build-tools;34.0.0`
- ADB (Android Debug Bridge)

### Build Steps

```bash
# Set environment
export JAVA_HOME=/path/to/jdk
export ANDROID_SDK=/path/to/android-sdk
export PATH=$JAVA_HOME/bin:$PATH

# Compile
javac -source 11 -target 11 \
  -cp "$ANDROID_SDK/platforms/android-30/android.jar" \
  -d build/classes \
  src/com/blepair/tool/MainActivity.java

# Create DEX
$ANDROID_SDK/build-tools/34.0.0/d8 \
  --output build/apk/ \
  build/classes/com/blepair/tool/*.class

# Package APK
$ANDROID_SDK/build-tools/34.0.0/aapt package -f \
  -M AndroidManifest.xml \
  -I "$ANDROID_SDK/platforms/android-30/android.jar" \
  -F build/blepair-unsigned.apk \
  build/apk/

# Align
$ANDROID_SDK/build-tools/34.0.0/zipalign -f 4 \
  build/blepair-unsigned.apk \
  build/blepair-aligned.apk

# Sign (generate keystore first if needed)
keytool -genkeypair -v -keystore debug.keystore \
  -alias debug -keyalg RSA -keysize 2048 -validity 365 \
  -storepass android -keypass android -dname "CN=Debug"

$ANDROID_SDK/build-tools/34.0.0/apksigner sign \
  --ks debug.keystore --ks-pass pass:android \
  --out build/blepair.apk \
  build/blepair-aligned.apk
```

### Install & Run

```bash
# Install on TC device
adb install -r build/blepair.apk

# Launch
adb shell am start -n com.blepair.tool/.MainActivity
```

## Pre-built APK

A pre-built APK is available in the [`releases`](releases/) directory for convenience.

## Configuration

To pair with a different printer, edit the `ZQ220_MAC` constant in `MainActivity.java`:

```java
private static final String ZQ220_MAC = "F4:60:77:45:F4:3D";
```

Replace with your printer's Bluetooth MAC address.

## Additional Fix: Disable com.zebraprinter Interference

If the `com.zebraprinter` app is installed on the TC device, disable it to prevent pairing interference:

```bash
adb shell pm disable-user --user 0 com.zebraprinter
```

To re-enable later:

```bash
adb shell pm enable com.zebraprinter
```

## Technical Details

### Bluetooth Log Analysis

**Failed Classic BT pairing:**
```
btif_dm_ssp_cfm_req_evt cod is 0, set as unclassified
sspRequestCallback: pairingVariant 0 passkey: 465978
bta_dm_authentication_complete_cback deleting f4:60:77:45:f4:3d - result: 0x05
bondStateChangeCallback: Status: 9 Address: F4:60:77:45:F4:3D newState: 0
btm_sec_disconnected reason:22
```

**Successful BLE pairing:**
```
createBond(TRANSPORT_LE) = true
bondStateChangeCallback: Status: 0 Address: F4:60:77:45:F4:3D newState: 1
pinRequestCallback (auto-handled)
bondStateChangeCallback: Status: 0 Address: F4:60:77:45:F4:3D newState: 2
F4:60:77:45:F4:3D is bonded
```

### Key Difference

| | Classic BT (fails) | BLE (works) |
|---|---|---|
| Transport | TRANSPORT_BREDR (1) | TRANSPORT_LE (2) |
| Pairing method | SSP Numeric Comparison | Just Works |
| PIN required | Yes (on both sides) | No |
| ZQ220 can confirm | No (no button) | N/A |
| Result | AUTH_FAILURE (0x05) | BONDED |

## Affected Devices

- **Initiators:** Zebra TC26, TC52, TC72, and likely all TC-Series Android devices
- **Printers:** Zebra ZQ220 (Link-OS Lite), possibly other low-end Zebra printers without confirmation UI
- **Android versions:** Tested on Android 11, likely affects all versions

## License

MIT
