package zone.shuzhi.volflip;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The single Java entry point the NSH Rust bridge calls. Everything Android
 * specific that TSX needs goes through {@link #call(String, String)}: a JSON
 * action in and a JSON reply out. Kept deliberately small and boring.
 */
public final class PlatformBridge {
    private static Context appContext;
    private static volatile Activity currentActivity;
    private static volatile boolean focusMode;
    private static boolean lifecycleRegistered;
    private static boolean receiversRegistered;
    private static final Map<String, Discovered> DISCOVERED = new LinkedHashMap<>();
    private static volatile int bondVersion;
    private static volatile String pairingAddress = "";
    private static volatile String pairingName = "";

    private static final class Discovered {
        String address;
        String name;
        short rssi;
        int bondState;
        long seenAt;
    }

    private PlatformBridge() {}

    public static synchronized void init(Context context) {
        if (appContext != null) return;
        appContext = context.getApplicationContext();
        Diagnostics.init(appContext);
        VolFlipSession.init(appContext);
        if (!lifecycleRegistered) {
            lifecycleRegistered = true;
            if (appContext instanceof Application) {
                ((Application) appContext).registerActivityLifecycleCallbacks(
                        new Application.ActivityLifecycleCallbacks() {
                            @Override
                            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}

                            @Override
                            public void onActivityStarted(Activity activity) {}

                            @Override
                            public void onActivityResumed(Activity activity) {
                                currentActivity = activity;
                                installKeyHook(activity);
                                if (focusMode) applyFocusMode(activity, true);
                                Diagnostics.log("activity", "resumed "
                                        + activity.getClass().getSimpleName());
                            }

                            @Override
                            public void onActivityPaused(Activity activity) {
                                if (currentActivity == activity) currentActivity = null;
                            }

                            @Override
                            public void onActivityStopped(Activity activity) {}

                            @Override
                            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}

                            @Override
                            public void onActivityDestroyed(Activity activity) {
                                if (currentActivity == activity) currentActivity = null;
                            }
                        });
            }
        }
        registerBluetoothReceivers();
        Diagnostics.log("app", "platform bridge initialized");
    }

    /** Called from Rust on the NSH engine thread. Never throws. */
    public static String call(String action, String payload) {
        JSONObject out = new JSONObject();
        try {
            if (appContext == null) {
                out.put("ok", false);
                out.put("error", "not_initialized");
                return out.toString();
            }
            JSONObject args = payload == null || payload.trim().isEmpty()
                    ? new JSONObject() : new JSONObject(payload);
            String name = action == null ? "" : action;
            switch (name) {
                case "snapshot":
                    return snapshot().toString();
                case "hosts":
                    return pairedHosts().toString();
                case "discovered":
                    return discovered().toString();
                case "startScan":
                    return startScan().toString();
                case "stopScan":
                    return stopScan().toString();
                case "pairDevice":
                    return pairDevice(
                            args.optString("address", ""),
                            args.optString("name", "")).toString();
                case "startPairing":
                    return startPairing().toString();
                case "stopPairing":
                    return stopPairing().toString();
                case "connect": {
                    String address = args.optString("address", "");
                    String hostName = args.optString("name", "");
                    if (address.isEmpty()) {
                        return error("missing_address").toString();
                    }
                    if (Build.VERSION.SDK_INT < 28) {
                        return error("unsupported_android").toString();
                    }
                    cancelDiscoveryQuietly();
                    pairingAddress = "";
                    pairingName = "";
                    startConnectService(address, hostName);
                    out.put("ok", true);
                    return out.toString();
                }
                case "disconnect": {
                    Intent intent = new Intent(appContext, HidService.class);
                    intent.setAction(HidService.ACTION_DISCONNECT);
                    Diagnostics.log("bridge", "disconnect requested");
                    try {
                        appContext.startService(intent);
                    } catch (Exception e) {
                        VolFlipSession.cancelKeyQueue();
                        VolFlipSession.setReady();
                        VolFlipSession.setServiceRunning(false);
                    }
                    out.put("ok", true);
                    return out.toString();
                }
                case "setSetting": {
                    String key = args.optString("key", "");
                    SettingsStore.set(appContext, key, args);
                    out.put("ok", true);
                    return out.toString();
                }
                case "setFocusMode": {
                    setFocusMode(args.optBoolean("enabled", false));
                    out.put("ok", true);
                    return out.toString();
                }
                case "requestEnableBluetooth": {
                    if (!hasBluetoothPermission()) {
                        return error("permission_required").toString();
                    }
                    startActivitySafe(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                    Diagnostics.log("bridge", "bluetooth enable prompt requested");
                    out.put("ok", true);
                    return out.toString();
                }
                case "openBluetoothSettings": {
                    startActivitySafe(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                    Diagnostics.log("bridge", "opened bluetooth settings");
                    out.put("ok", true);
                    return out.toString();
                }
                case "openAccessibilitySettings": {
                    startActivitySafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    Diagnostics.log("bridge", "opened accessibility settings");
                    out.put("ok", true);
                    return out.toString();
                }
                case "openAppSettings": {
                    Intent intent = new Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + appContext.getPackageName()));
                    startActivitySafe(intent);
                    Diagnostics.log("bridge", "opened app settings");
                    out.put("ok", true);
                    return out.toString();
                }
                case "logs": {
                    JSONArray lines = new JSONArray();
                    for (String line : Diagnostics.lines()) lines.put(line);
                    out.put("ok", true);
                    out.put("lines", lines);
                    return out.toString();
                }
                case "clearLogs": {
                    Diagnostics.clear();
                    out.put("ok", true);
                    return out.toString();
                }
                case "copyLogs": {
                    ClipboardManager manager = (ClipboardManager)
                            appContext.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (manager == null) return error("clipboard_unavailable").toString();
                    String text = Diagnostics.text();
                    manager.setPrimaryClip(ClipData.newPlainText("VolFlip diagnostics", text));
                    Diagnostics.log("diag", "log copied to clipboard");
                    out.put("ok", true);
                    return out.toString();
                }
                case "shareLogs": {
                    Activity activity = currentActivity;
                    if (activity == null) return error("no_activity").toString();
                    String text = Diagnostics.text();
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT, "VolFlip connection diagnostics");
                    send.putExtra(Intent.EXTRA_TEXT, text);
                    startActivitySafe(Intent.createChooser(send, "VolFlip diagnostics"));
                    Diagnostics.log("diag", "log shared");
                    out.put("ok", true);
                    return out.toString();
                }
                case "testTurn": {
                    String direction = args.optString("action", "next");
                    boolean sent = VolFlipSession.requestPageTurnAction(direction, "developer-test");
                    out.put("ok", sent);
                    if (!sent) out.put("error", "not_connected");
                    return out.toString();
                }
                case "refresh":
                    out.put("ok", true);
                    return out.toString();
                default:
                    return error("unknown_action:" + name).toString();
            }
        } catch (Throwable throwable) {
            Diagnostics.log("bridge", "action=" + action + " failed: " + throwable);
            try {
                out.put("ok", false);
                out.put("error", throwable.getClass().getSimpleName()
                        + (throwable.getMessage() == null ? "" : ":" + throwable.getMessage()));
            } catch (JSONException ignored) {}
            return out.toString();
        }
    }

    private static JSONObject error(String message) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("ok", false);
        out.put("error", message);
        return out;
    }

    private static void startActivitySafe(Intent intent) {
        Activity activity = currentActivity;
        if (activity != null) {
            activity.runOnUiThread(() -> {
                try {
                    activity.startActivity(intent);
                } catch (Throwable throwable) {
                    Diagnostics.log("bridge", "startActivity failed: " + throwable);
                }
            });
        } else if (appContext != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    appContext.startActivity(intent);
                } catch (Throwable throwable) {
                    Diagnostics.log("bridge", "startActivity failed: " + throwable);
                }
            });
        }
    }

    private static JSONObject snapshot() throws JSONException {
        Context context = appContext;
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("state", VolFlipSession.state());
        out.put("reason", nullable(VolFlipSession.reason()));
        out.put("host", host(VolFlipSession.hostAddress(), VolFlipSession.hostName()));
        out.put("desiredHost", host(VolFlipSession.desiredAddress(), VolFlipSession.desiredName()));
        out.put("lastError", nullable(VolFlipSession.lastError()));
        out.put("attempt", VolFlipSession.attempt());
        out.put("settings", SettingsStore.toJson(context));
        out.put("permissions", permissions(context));
        out.put("bluetooth", bluetooth(context));
        out.put("service", service(context));
        out.put("lastAction", lastAction());
        out.put("device", device());
        out.put("app", appInfo(context));
        out.put("locale", Locale.getDefault().getLanguage()
                .toLowerCase(Locale.ROOT).startsWith("zh") ? "zh" : "en");
        out.put("logCount", Diagnostics.count());
        return out;
    }

    private static Object nullable(String value) {
        return value == null ? JSONObject.NULL : value;
    }

    private static Object host(String address, String name) throws JSONException {
        if (address == null || address.isEmpty()) return JSONObject.NULL;
        JSONObject out = new JSONObject();
        out.put("address", address);
        out.put("name", name == null || name.isEmpty() ? "Bluetooth device" : name);
        return out;
    }

    private static JSONObject lastAction() throws JSONException {
        JSONObject out = new JSONObject();
        out.put("seq", VolFlipSession.actionSeq());
        out.put("action", nullable(VolFlipSession.lastAction()));
        out.put("usage", VolFlipProtocol.usageName(VolFlipSession.lastUsage()));
        out.put("at", VolFlipSession.lastActionAt());
        return out;
    }

    private static JSONObject permissions(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        boolean bluetooth;
        if (Build.VERSION.SDK_INT >= 31) {
            bluetooth = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            bluetooth = hasBluetoothPermission();
        }
        out.put("bluetooth", bluetooth ? "granted" : "missing");
        boolean scan;
        if (Build.VERSION.SDK_INT >= 31) {
            scan = context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            scan = true;
        }
        out.put("scan", scan ? "granted" : "missing");
        boolean advertise;
        if (Build.VERSION.SDK_INT >= 31) {
            advertise = context.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            advertise = true;
        }
        out.put("advertise", advertise ? "granted" : "missing");
        boolean notifications;
        if (Build.VERSION.SDK_INT >= 33) {
            notifications = context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            notifications = true;
        }
        out.put("notifications", notifications ? "granted" : "missing");
        return out;
    }

    private static JSONObject bluetooth(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        BluetoothManager manager = (BluetoothManager)
                context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        boolean available = adapter != null;
        boolean enabled = false;
        boolean discoverable = false;
        boolean scanning = false;
        if (adapter != null && hasBluetoothPermission()) {
            try {
                enabled = adapter.isEnabled();
            } catch (SecurityException ignored) {}
            try {
                discoverable = adapter.getScanMode()
                        == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE;
            } catch (Throwable ignored) {}
        }
        if (adapter != null && hasBluetoothPermission() && hasScanPermission()) {
            try {
                scanning = adapter.isDiscovering();
            } catch (Throwable ignored) {}
        }
        out.put("available", available);
        out.put("enabled", enabled);
        out.put("discoverable", discoverable);
        out.put("scanning", scanning);
        return out;
    }

    private static JSONObject service(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("running", VolFlipSession.isServiceRunning());
        out.put("profileRegistered", VolFlipSession.isProfileRegistered());
        out.put("connected", VolFlipSession.isConnected());
        out.put("pairing", VolFlipSession.isPairingMode());
        out.put("accessibilityEnabled", isAccessibilityEnabled(context));
        return out;
    }

    private static JSONObject device() throws JSONException {
        JSONObject out = new JSONObject();
        out.put("model", (Build.MANUFACTURER + " " + Build.MODEL).trim());
        out.put("android", Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE);
        out.put("sdk", Build.VERSION.SDK_INT);
        return out;
    }

    private static JSONObject appInfo(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        String version = "3.1.2";
        long build = 5;
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (info.versionName != null) version = info.versionName;
            build = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception ignored) {}
        out.put("version", version);
        out.put("build", build);
        return out;
    }

    private static boolean isAccessibilityEnabled(Context context) {
        try {
            int enabled = Settings.Secure.getInt(
                    context.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (enabled != 1) return false;
            String list = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (list == null) return false;
            String full = context.getPackageName() + "/"
                    + VolumeKeyAccessibilityService.class.getName();
            String shortName = context.getPackageName() + "/."
                    + VolumeKeyAccessibilityService.class.getSimpleName();
            return list.contains(full) || list.contains(shortName)
                    || list.contains(VolumeKeyAccessibilityService.class.getName());
        } catch (Exception ignored) {
            return false;
        }
    }

    private static JSONObject pairedHosts() throws JSONException {
        JSONObject out = new JSONObject();
        Context context = appContext;
        BluetoothManager manager = (BluetoothManager)
                context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null) return error("bluetooth_unavailable");
        if (!hasBluetoothPermission()) return error("permission_required");
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            return error("permission_required");
        }
        if (!enabled) return error("bluetooth_off");
        JSONArray array = new JSONArray();
        List<BluetoothDevice> devices;
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            devices = bonded == null ? new ArrayList<>() : new ArrayList<>(bonded);
        } catch (SecurityException e) {
            return error("permission_required");
        }
        Collections.sort(devices, new Comparator<BluetoothDevice>() {
            @Override
            public int compare(BluetoothDevice a, BluetoothDevice b) {
                String an = a.getName() == null ? "" : a.getName();
                String bn = b.getName() == null ? "" : b.getName();
                return an.compareToIgnoreCase(bn);
            }
        });
        for (BluetoothDevice device : devices) {
            JSONObject item = new JSONObject();
            String address = device.getAddress();
            String name;
            try {
                name = device.getName();
            } catch (SecurityException e) {
                name = null;
            }
            item.put("address", address);
            item.put("name", name == null || name.trim().isEmpty()
                    ? "Bluetooth device" : name);
            array.put(item);
        }
        out.put("ok", true);
        out.put("hosts", array);
        Diagnostics.log("bridge", "listed " + array.length() + " paired device(s)");
        return out;
    }

    private static BluetoothAdapter bluetoothAdapter() {
        if (appContext == null) return null;
        BluetoothManager manager = (BluetoothManager)
                appContext.getSystemService(Context.BLUETOOTH_SERVICE);
        return manager == null ? null : manager.getAdapter();
    }

    private static boolean hasScanPermission() {
        if (appContext == null) return false;
        if (Build.VERSION.SDK_INT < 31) return true;
        return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean hasAdvertisePermission() {
        if (appContext == null) return false;
        if (Build.VERSION.SDK_INT < 31) return true;
        return appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static String deviceName(BluetoothDevice device, String fallback) {
        if (device == null) return fallback;
        try {
            String name = device.getName();
            if (name != null && !name.trim().isEmpty()) return name;
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static String bondStateName(int state) {
        switch (state) {
            case BluetoothDevice.BOND_NONE: return "NONE";
            case BluetoothDevice.BOND_BONDING: return "BONDING";
            case BluetoothDevice.BOND_BONDED: return "BONDED";
            default: return "UNKNOWN(" + state + ")";
        }
    }

    private static String bluetoothStateName(int state) {
        switch (state) {
            case BluetoothAdapter.STATE_OFF: return "OFF";
            case BluetoothAdapter.STATE_ON: return "ON";
            case BluetoothAdapter.STATE_TURNING_ON: return "TURNING_ON";
            case BluetoothAdapter.STATE_TURNING_OFF: return "TURNING_OFF";
            default: return "UNKNOWN(" + state + ")";
        }
    }

    private static void registerBluetoothReceivers() {
        if (receiversRegistered || appContext == null) return;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothDevice.ACTION_FOUND);
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                appContext.registerReceiver(
                        bluetoothReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                appContext.registerReceiver(bluetoothReceiver, filter);
            }
            receiversRegistered = true;
        } catch (Throwable throwable) {
            Diagnostics.log("pairing", "register receiver failed: " + throwable);
        }
    }

    private static void addDiscovered(BluetoothDevice device, short rssi) {
        if (device == null) return;
        String address;
        try {
            address = device.getAddress();
        } catch (Throwable throwable) {
            return;
        }
        if (address == null || address.isEmpty()) return;
        try {
            // HID Device in Android works over Classic Bluetooth; skip BLE-only devices.
            if (device.getType() == BluetoothDevice.DEVICE_TYPE_LE) return;
        } catch (Throwable ignored) {}
        String name = deviceName(device, "Bluetooth device");
        int bondState = BluetoothDevice.BOND_NONE;
        try {
            bondState = device.getBondState();
        } catch (Throwable ignored) {}
        Discovered item = new Discovered();
        item.address = address;
        item.name = name;
        item.rssi = rssi;
        item.bondState = bondState;
        item.seenAt = System.currentTimeMillis();
        boolean logLine;
        synchronized (DISCOVERED) {
            Discovered previous = DISCOVERED.get(address);
            logLine = previous == null
                    || previous.bondState != bondState
                    || !previous.name.equals(name);
            DISCOVERED.put(address, item);
            if (DISCOVERED.size() > 80) {
                String oldest = null;
                long oldestAt = Long.MAX_VALUE;
                for (Map.Entry<String, Discovered> entry : DISCOVERED.entrySet()) {
                    if (entry.getValue().seenAt < oldestAt) {
                        oldestAt = entry.getValue().seenAt;
                        oldest = entry.getKey();
                    }
                }
                if (oldest != null) DISCOVERED.remove(oldest);
            }
        }
        if (logLine) {
            Diagnostics.log("pairing", "found " + name + " " + address
                    + " rssi=" + rssi + " bond=" + bondStateName(bondState));
        }
    }

    private static void updateDiscoveredBond(BluetoothDevice device, int bondState) {
        if (device == null) return;
        String address;
        try {
            address = device.getAddress();
        } catch (Throwable throwable) {
            return;
        }
        if (address == null || address.isEmpty()) return;
        synchronized (DISCOVERED) {
            Discovered item = DISCOVERED.get(address);
            if (item == null) {
                item = new Discovered();
                item.address = address;
                item.name = deviceName(device, "Bluetooth device");
                item.rssi = Short.MIN_VALUE;
                DISCOVERED.put(address, item);
            }
            item.name = deviceName(device, item.name);
            item.bondState = bondState;
            item.seenAt = System.currentTimeMillis();
        }
    }

    private static final BroadcastReceiver bluetoothReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            try {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    short rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE);
                    addDiscovered(device, rssi);
                } else if (BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(action)) {
                    Diagnostics.log("pairing", "discovery started");
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                    Diagnostics.log("pairing", "discovery finished");
                } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (device == null) return;
                    String address = device.getAddress();
                    String name = deviceName(device, "Bluetooth device");
                    int state = intent.getIntExtra(
                            BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
                    int previous = intent.getIntExtra(
                            BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.BOND_NONE);
                    updateDiscoveredBond(device, state);
                    Diagnostics.log("pairing", "bond " + name + " " + address
                            + " " + bondStateName(previous) + " -> " + bondStateName(state));
                    if (state == BluetoothDevice.BOND_BONDING) {
                        pairingAddress = address;
                        pairingName = name;
                    } else if (state == BluetoothDevice.BOND_BONDED) {
                        pairingAddress = "";
                        pairingName = "";
                        bondVersion++;
                        Diagnostics.log("pairing", "bonded; connecting " + address);
                        connectAfterBond(address, name);
                    } else if (state == BluetoothDevice.BOND_NONE
                            && previous == BluetoothDevice.BOND_BONDING) {
                        pairingAddress = "";
                        pairingName = "";
                        bondVersion++;
                        Diagnostics.log("pairing", "bonding failed for " + address);
                    }
                } else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                    int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                    Diagnostics.log("bluetooth", "adapter state=" + bluetoothStateName(state));
                    if (state == BluetoothAdapter.STATE_OFF) {
                        synchronized (DISCOVERED) {
                            DISCOVERED.clear();
                        }
                        pairingAddress = "";
                        pairingName = "";
                    }
                }
            } catch (Throwable throwable) {
                Diagnostics.log("pairing", "receiver error: " + throwable);
            }
        }
    };

    private static JSONObject discovered() throws JSONException {
        JSONObject out = new JSONObject();
        BluetoothAdapter adapter = bluetoothAdapter();
        boolean scanning = false;
        boolean discoverable = false;
        if (adapter != null && hasBluetoothPermission()) {
            try {
                discoverable = adapter.getScanMode()
                        == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE;
            } catch (Throwable ignored) {}
            if (hasScanPermission()) {
                try {
                    scanning = adapter.isDiscovering();
                } catch (Throwable ignored) {}
            }
        }
        List<Discovered> items;
        synchronized (DISCOVERED) {
            items = new ArrayList<>(DISCOVERED.values());
        }
        Collections.sort(items, new Comparator<Discovered>() {
            @Override
            public int compare(Discovered a, Discovered b) {
                int rssi = Short.compare(b.rssi, a.rssi);
                if (rssi != 0) return rssi;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        JSONArray array = new JSONArray();
        for (Discovered item : items) {
            JSONObject device = new JSONObject();
            device.put("address", item.address);
            device.put("name", item.name);
            device.put("rssi", item.rssi == Short.MIN_VALUE ? -127 : (int) item.rssi);
            device.put("bondState", item.bondState);
            array.put(device);
        }
        out.put("ok", true);
        out.put("scanning", scanning);
        out.put("discoverable", discoverable);
        out.put("pairing", VolFlipSession.isPairingMode());
        out.put("pairingAddress", pairingAddress);
        out.put("pairingName", pairingName);
        out.put("bondVersion", bondVersion);
        out.put("devices", array);
        return out;
    }

    private static JSONObject startScan() throws JSONException {
        if (Build.VERSION.SDK_INT < 31) return error("scan_requires_android_12");
        if (!hasBluetoothPermission() || !hasScanPermission()) {
            return error("permission_required");
        }
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null) return error("bluetooth_unavailable");
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            return error("permission_required");
        }
        if (!enabled) return error("bluetooth_off");
        cancelDiscoveryQuietly();
        synchronized (DISCOVERED) {
            DISCOVERED.clear();
        }
        pairingAddress = "";
        pairingName = "";
        boolean started;
        try {
            started = adapter.startDiscovery();
        } catch (SecurityException e) {
            Diagnostics.log("pairing", "startDiscovery denied: " + e);
            return error("permission_required");
        } catch (Throwable throwable) {
            Diagnostics.log("pairing", "startDiscovery error: " + throwable);
            return error("discovery_start_failed");
        }
        Diagnostics.log("pairing", "startDiscovery -> " + started);
        JSONObject out = new JSONObject();
        out.put("ok", started);
        if (!started) out.put("error", "discovery_start_failed");
        return out;
    }

    private static JSONObject stopScan() throws JSONException {
        cancelDiscoveryQuietly();
        Diagnostics.log("pairing", "stop discovery");
        JSONObject out = new JSONObject();
        out.put("ok", true);
        return out;
    }

    private static JSONObject pairDevice(String address, String name) throws JSONException {
        if (address == null || address.isEmpty()) return error("missing_address");
        if (!hasBluetoothPermission()) return error("permission_required");
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null) return error("bluetooth_unavailable");
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            return error("permission_required");
        }
        if (!enabled) return error("bluetooth_off");
        BluetoothDevice device;
        try {
            device = adapter.getRemoteDevice(address);
        } catch (Throwable throwable) {
            return error("invalid_address");
        }
        int bondState = BluetoothDevice.BOND_NONE;
        try {
            bondState = device.getBondState();
        } catch (Throwable ignored) {}
        String hostName = name == null || name.isEmpty()
                ? deviceName(device, "Bluetooth device") : name;
        Diagnostics.log("pairing", "pair requested " + hostName + " " + address
                + " bond=" + bondStateName(bondState));
        JSONObject out = new JSONObject();
        if (bondState == BluetoothDevice.BOND_BONDED) {
            pairingAddress = "";
            pairingName = "";
            cancelDiscoveryQuietly();
            startConnectService(address, hostName);
            out.put("ok", true);
            return out;
        }
        if (bondState == BluetoothDevice.BOND_BONDING) {
            pairingAddress = address;
            pairingName = hostName;
            out.put("ok", true);
            return out;
        }
        boolean started;
        try {
            started = device.createBond();
        } catch (SecurityException e) {
            Diagnostics.log("pairing", "createBond denied: " + e);
            return error("permission_required");
        } catch (Throwable throwable) {
            Diagnostics.log("pairing", "createBond error: " + throwable);
            return error("bond_request_failed");
        }
        Diagnostics.log("pairing", "createBond(" + address + ") -> " + started);
        if (!started) return error("bond_request_failed");
        pairingAddress = address;
        pairingName = hostName;
        updateDiscoveredBond(device, BluetoothDevice.BOND_BONDING);
        out.put("ok", true);
        return out;
    }

    private static JSONObject startPairing() throws JSONException {
        if (!hasBluetoothPermission() || !hasAdvertisePermission()) {
            return error("permission_required");
        }
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null) return error("bluetooth_unavailable");
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            return error("permission_required");
        }
        if (!enabled) return error("bluetooth_off");
        if (currentActivity == null) return error("no_activity");
        cancelDiscoveryQuietly();
        pairingAddress = "";
        pairingName = "";
        try {
            Intent service = new Intent(appContext, HidService.class);
            service.setAction(HidService.ACTION_PAIRING);
            appContext.startForegroundService(service);
        } catch (Throwable throwable) {
            Diagnostics.log("pairing", "start pairing service failed: " + throwable);
            return error("pairing_start_failed");
        }
        Intent discoverable = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        discoverable.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120);
        startActivitySafe(discoverable);
        Diagnostics.log("pairing", "discoverable prompt requested (120s)");
        JSONObject out = new JSONObject();
        out.put("ok", true);
        return out;
    }

    private static JSONObject stopPairing() throws JSONException {
        pairingAddress = "";
        pairingName = "";
        try {
            if (VolFlipSession.isServiceRunning()) {
                Intent service = new Intent(appContext, HidService.class);
                service.setAction(HidService.ACTION_STOP_PAIRING);
                appContext.startService(service);
            } else {
                VolFlipSession.setPairingMode(false);
            }
        } catch (Throwable throwable) {
            Diagnostics.log("pairing", "stop pairing failed: " + throwable);
            VolFlipSession.setPairingMode(false);
        }
        Diagnostics.log("pairing", "stop pairing requested");
        JSONObject out = new JSONObject();
        out.put("ok", true);
        return out;
    }

    private static void startConnectService(String address, String name) {
        Intent intent = new Intent(appContext, HidService.class);
        intent.setAction(HidService.ACTION_CONNECT);
        intent.putExtra(HidService.EXTRA_ADDRESS, address);
        intent.putExtra(HidService.EXTRA_NAME, name);
        Diagnostics.log("bridge", "connect requested host=" + address);
        appContext.startForegroundService(intent);
    }

    private static void cancelDiscoveryQuietly() {
        BluetoothAdapter adapter = bluetoothAdapter();
        if (adapter == null || !hasScanPermission()) return;
        try {
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
        } catch (Throwable ignored) {}
    }

    private static void connectAfterBond(String address, String name) {
        cancelDiscoveryQuietly();
        if (HidService.active != null) {
            HidService.active.connectFromBridge(address, name);
            return;
        }
        if (currentActivity != null) {
            try {
                startConnectService(address, name);
                return;
            } catch (Throwable throwable) {
                Diagnostics.log("pairing", "auto connect after bond failed: " + throwable);
            }
        }
        Diagnostics.log("pairing", "app in background; waiting for host connection");
    }

    private static boolean hasBluetoothPermission() {
        Context context = appContext;
        if (context == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            return context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.BLUETOOTH)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void setFocusMode(boolean enabled) {
        focusMode = enabled;
        Activity activity = currentActivity;
        if (activity != null) {
            activity.runOnUiThread(() -> applyFocusMode(activity, enabled));
        }
        Diagnostics.log("focus", "focus mode " + (enabled ? "on" : "off"));
    }

    private static void applyFocusMode(Activity activity, boolean enabled) {
        Window window = activity.getWindow();
        if (window == null) return;
        WindowManager.LayoutParams params = window.getAttributes();
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            params.screenBrightness = 0.02f;
            window.setAttributes(params);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController controller = window.getInsetsController();
                if (controller != null) {
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.statusBars()
                            | WindowInsets.Type.navigationBars());
                }
            } else {
                window.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            window.setAttributes(params);
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController controller = window.getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars()
                            | WindowInsets.Type.navigationBars());
                }
            } else {
                window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        }
    }

    private static void installKeyHook(Activity activity) {
        Window window = activity.getWindow();
        if (window == null) return;
        Window.Callback current = window.getCallback();
        if (current == null || current instanceof KeyHookCallback) return;
        window.setCallback(new KeyHookCallback(current));
        Diagnostics.log("keyhook", "installed on " + activity.getClass().getSimpleName());
    }

    /**
     * Wraps the activity window callback so volume keys reach VolFlip while
     * the app is in front, without requiring the accessibility service.
     */
    private static final class KeyHookCallback implements Window.Callback {
        private final Window.Callback delegate;

        KeyHookCallback(Window.Callback delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            int code = event.getKeyCode();
            boolean volumeUp = code == KeyEvent.KEYCODE_VOLUME_UP;
            boolean volumeDown = code == KeyEvent.KEYCODE_VOLUME_DOWN;
            if ((volumeUp || volumeDown) && VolFlipSession.isConnected()) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getRepeatCount() == 0) {
                    VolFlipSession.requestPageTurnByButton(volumeUp, "in-app");
                }
                return true;
            }
            return delegate.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchKeyShortcutEvent(KeyEvent event) {
            return delegate.dispatchKeyShortcutEvent(event);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            return delegate.dispatchTouchEvent(event);
        }

        @Override
        public boolean dispatchTrackballEvent(MotionEvent event) {
            return delegate.dispatchTrackballEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return delegate.dispatchGenericMotionEvent(event);
        }

        @Override
        public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) {
            return delegate.dispatchPopulateAccessibilityEvent(event);
        }

        @Override
        public View onCreatePanelView(int featureId) {
            return delegate.onCreatePanelView(featureId);
        }

        @Override
        public boolean onCreatePanelMenu(int featureId, Menu menu) {
            return delegate.onCreatePanelMenu(featureId, menu);
        }

        @Override
        public boolean onPreparePanel(int featureId, View view, Menu menu) {
            return delegate.onPreparePanel(featureId, view, menu);
        }

        @Override
        public boolean onMenuOpened(int featureId, Menu menu) {
            return delegate.onMenuOpened(featureId, menu);
        }

        @Override
        public boolean onMenuItemSelected(int featureId, MenuItem item) {
            return delegate.onMenuItemSelected(featureId, item);
        }

        @Override
        public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
            delegate.onWindowAttributesChanged(attrs);
        }

        @Override
        public void onContentChanged() {
            delegate.onContentChanged();
        }

        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            delegate.onWindowFocusChanged(hasFocus);
        }

        @Override
        public void onAttachedToWindow() {
            delegate.onAttachedToWindow();
        }

        @Override
        public void onDetachedFromWindow() {
            delegate.onDetachedFromWindow();
        }

        @Override
        public void onPanelClosed(int featureId, Menu menu) {
            delegate.onPanelClosed(featureId, menu);
        }

        @Override
        public boolean onSearchRequested() {
            return delegate.onSearchRequested();
        }

        @Override
        public boolean onSearchRequested(SearchEvent searchEvent) {
            return delegate.onSearchRequested(searchEvent);
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
            return delegate.onWindowStartingActionMode(callback);
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
            return delegate.onWindowStartingActionMode(callback, type);
        }

        @Override
        public void onActionModeStarted(ActionMode mode) {
            delegate.onActionModeStarted(mode);
        }

        @Override
        public void onActionModeFinished(ActionMode mode) {
            delegate.onActionModeFinished(mode);
        }
    }
}
