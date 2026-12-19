package zone.shuzhi.volflip;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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
import java.util.List;
import java.util.Locale;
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
                case "connect": {
                    String address = args.optString("address", "");
                    String hostName = args.optString("name", "");
                    if (address.isEmpty()) {
                        return error("missing_address").toString();
                    }
                    if (Build.VERSION.SDK_INT < 28) {
                        return error("unsupported_android").toString();
                    }
                    Intent intent = new Intent(appContext, HidService.class);
                    intent.setAction(HidService.ACTION_CONNECT);
                    intent.putExtra(HidService.EXTRA_ADDRESS, address);
                    intent.putExtra(HidService.EXTRA_NAME, hostName);
                    Diagnostics.log("bridge", "connect requested host=" + address);
                    appContext.startForegroundService(intent);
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
        if (adapter != null && hasBluetoothPermission()) {
            try {
                enabled = adapter.isEnabled();
            } catch (SecurityException ignored) {}
        }
        out.put("available", available);
        out.put("enabled", enabled);
        return out;
    }

    private static JSONObject service(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("running", VolFlipSession.isServiceRunning());
        out.put("profileRegistered", VolFlipSession.isProfileRegistered());
        out.put("connected", VolFlipSession.isConnected());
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
        String version = "3.0.0";
        long build = 3;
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
