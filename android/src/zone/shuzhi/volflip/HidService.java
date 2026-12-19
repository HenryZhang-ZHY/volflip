package zone.shuzhi.volflip;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.Set;

/**
 * Foreground service that owns the Bluetooth HID keyboard profile. It keeps
 * the connection alive while reading, serializes HID reports and retries
 * failed or dropped connections with a capped backoff. Every step is written
 * to {@link Diagnostics} for developer mode.
 */
public final class HidService extends Service {
    public static final String ACTION_CONNECT = "zone.shuzhi.volflip.action.CONNECT";
    public static final String ACTION_DISCONNECT = "zone.shuzhi.volflip.action.DISCONNECT";
    public static final String ACTION_PAIRING = "zone.shuzhi.volflip.action.PAIRING";
    public static final String ACTION_STOP_PAIRING = "zone.shuzhi.volflip.action.STOP_PAIRING";
    public static final String EXTRA_ADDRESS = "address";
    public static final String EXTRA_NAME = "name";

    private static final String CHANNEL_ID = "volflip_connection";
    private static final int NOTIFICATION_ID = 4201;
    private static final int CONNECTION_TIMEOUT_MILLIS = 12_000;
    private static final int MAX_RECONNECT_ATTEMPTS = 6;
    private static final long[] RECONNECT_DELAYS = {1_000L, 2_000L, 4_000L, 6_000L, 10_000L, 15_000L};

    private static final byte[] REPORT_DESCRIPTOR = buildReportDescriptor();

    /** The running service, so the bond receiver can hand it a newly paired host. */
    public static volatile HidService active;

    private Handler mainHandler;
    private BluetoothManager bluetoothManager;
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice hostDevice;
    private String desiredAddress;
    private String desiredName;
    private boolean registered;
    private boolean profileRequestInFlight;
    private boolean manualDisconnect;
    private boolean destroying;
    private boolean foregroundStarted;
    private boolean pairingMode;
    private int reconnectAttempts;
    private Runnable timeoutRunnable;
    private Runnable reconnectRunnable;
    private String ignoreDisconnectAddress;
    private long ignoreDisconnectAt;

    @Override
    public void onCreate() {
        super.onCreate();
        PlatformBridge.init(getApplicationContext());
        mainHandler = new Handler(Looper.getMainLooper());
        bluetoothManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bluetoothManager == null ? null : bluetoothManager.getAdapter();
        active = this;
        VolFlipSession.setServiceRunning(true);
        VolFlipSession.attachSender(mainHandler, this::sendReportNow);
        createNotificationChannel();
        Diagnostics.log("service", "created sdk=" + Build.VERSION.SDK_INT
                + " adapter=" + (adapter != null));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundCompat();
        if (intent == null || intent.getAction() == null) {
            Diagnostics.log("service", "started without action");
            updateNotification();
            return START_NOT_STICKY;
        }
        String action = intent.getAction();
        if (ACTION_CONNECT.equals(action)) {
            String address = intent.getStringExtra(EXTRA_ADDRESS);
            String name = intent.getStringExtra(EXTRA_NAME);
            handleConnect(address, name);
        } else if (ACTION_DISCONNECT.equals(action)) {
            Diagnostics.log("service", "disconnect action");
            handleDisconnect(true);
        } else if (ACTION_PAIRING.equals(action)) {
            handleStartPairing();
        } else if (ACTION_STOP_PAIRING.equals(action)) {
            handleStopPairing();
        } else {
            Diagnostics.log("service", "unknown action=" + action);
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void handleConnect(String address, String name) {
        if (address == null || address.trim().isEmpty()) {
            VolFlipSession.setFailed("missing_address", 0);
            updateNotification();
            stopSelf();
            return;
        }
        if (Build.VERSION.SDK_INT < 28) {
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PROFILE_UNAVAILABLE);
            Diagnostics.log("service", "Bluetooth HID requires Android 9 or newer");
            updateNotification();
            stopSelf();
            return;
        }
        manualDisconnect = false;
        pairingMode = false;
        VolFlipSession.setPairingMode(false);
        reconnectAttempts = 0;
        desiredAddress = address;
        desiredName = name == null ? "" : name;
        ignoreDisconnectAddress = null;
        removeCallbacks();
        VolFlipSession.setDesiredHost(desiredAddress, desiredName);
        Diagnostics.log("service", "connect requested host=" + desiredAddress
                + " name=" + desiredName);
        if (!hasBluetoothPermission()) {
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PERMISSION_REQUIRED);
            Diagnostics.log("service", "missing BLUETOOTH_CONNECT permission");
            updateNotification();
            stopSelf();
            return;
        }
        if (adapter == null) {
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PROFILE_UNAVAILABLE);
            Diagnostics.log("service", "no Bluetooth adapter");
            updateNotification();
            stopSelf();
            return;
        }
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PERMISSION_REQUIRED);
            Diagnostics.log("service", "isEnabled denied: " + e);
            updateNotification();
            stopSelf();
            return;
        }
        if (!enabled) {
            VolFlipSession.setUnavailable(VolFlipSession.REASON_BLUETOOTH_OFF);
            Diagnostics.log("service", "Bluetooth is off");
            updateNotification();
            stopSelf();
            return;
        }
        if (!isBonded(address)) {
            Diagnostics.log("service", "device is not paired: " + address);
            onConnectFailed("not_paired");
            return;
        }
        if (hostDevice != null) {
            if (address.equals(hostDevice.getAddress()) && VolFlipSession.isConnected()) {
                Diagnostics.log("service", "already connected to " + address);
                updateNotification();
                return;
            }
            if (!address.equals(hostDevice.getAddress())) {
                String previous = hostDevice.getAddress();
                Diagnostics.log("service", "switching host from " + previous + " to " + address);
                removeCallbacks();
                VolFlipSession.cancelKeyQueue();
                hostDevice = null;
                try {
                    if (hid != null) hid.disconnect(adapter.getRemoteDevice(previous));
                } catch (Throwable throwable) {
                    Diagnostics.log("service", "disconnect previous host failed: " + throwable);
                }
                VolFlipSession.setConnecting(desiredAddress, desiredName, reconnectAttempts);
                updateNotification();
                mainHandler.postDelayed(() -> {
                    if (!destroying && !manualDisconnect && desiredAddress != null) {
                        ensureProfileAndConnect();
                    }
                }, 500L);
                return;
            }
        }
        VolFlipSession.setConnecting(desiredAddress, desiredName, reconnectAttempts);
        updateNotification();
        ensureProfileAndConnect();
    }

    /** Queues a connect request from the bond broadcast on the service thread. */
    public void connectFromBridge(String address, String name) {
        if (mainHandler == null) return;
        mainHandler.post(() -> handleConnect(address, name));
    }

    private void handleStartPairing() {
        pairingMode = true;
        VolFlipSession.setPairingMode(true);
        if (VolFlipSession.isConnected()) {
            Diagnostics.log("service", "already connected; leaving pairing wait");
            pairingMode = false;
            VolFlipSession.setPairingMode(false);
            updateNotification();
            return;
        }
        manualDisconnect = false;
        reconnectAttempts = 0;
        desiredAddress = null;
        desiredName = null;
        removeCallbacks();
        VolFlipSession.clearDesiredHost();
        VolFlipSession.setReady();
        VolFlipSession.setPairingMode(true);
        Diagnostics.log("service", "pairing mode requested");
        if (!hasBluetoothPermission()) {
            pairingMode = false;
            VolFlipSession.setPairingMode(false);
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PERMISSION_REQUIRED);
            Diagnostics.log("service", "missing BLUETOOTH_CONNECT permission");
            updateNotification();
            stopSelf();
            return;
        }
        if (adapter == null) {
            pairingMode = false;
            VolFlipSession.setPairingMode(false);
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PROFILE_UNAVAILABLE);
            Diagnostics.log("service", "no Bluetooth adapter");
            updateNotification();
            stopSelf();
            return;
        }
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            pairingMode = false;
            VolFlipSession.setPairingMode(false);
            VolFlipSession.setUnavailable(VolFlipSession.REASON_PERMISSION_REQUIRED);
            Diagnostics.log("service", "isEnabled denied: " + e);
            updateNotification();
            stopSelf();
            return;
        }
        if (!enabled) {
            pairingMode = false;
            VolFlipSession.setPairingMode(false);
            VolFlipSession.setUnavailable(VolFlipSession.REASON_BLUETOOTH_OFF);
            Diagnostics.log("service", "Bluetooth is off");
            updateNotification();
            stopSelf();
            return;
        }
        updateNotification();
        ensureProfileAndConnect();
    }

    private void handleStopPairing() {
        Diagnostics.log("service", "stop pairing requested");
        pairingMode = false;
        VolFlipSession.setPairingMode(false);
        if (VolFlipSession.isConnected()
                || VolFlipSession.STATE_CONNECTING.equals(VolFlipSession.state())) {
            updateNotification();
            return;
        }
        removeCallbacks();
        desiredAddress = null;
        desiredName = null;
        VolFlipSession.clearDesiredHost();
        VolFlipSession.setReady();
        updateNotification();
        stopSelf();
    }

    private void ensureProfileAndConnect() {
        if (manualDisconnect || (desiredAddress == null && !pairingMode)) return;
        if (!hasBluetoothPermission()) {
            onConnectFailed("permission_required");
            return;
        }
        if (adapter == null) {
            onConnectFailed("bluetooth_unavailable");
            return;
        }
        boolean enabled;
        try {
            enabled = adapter.isEnabled();
        } catch (SecurityException e) {
            onConnectFailed("permission_required");
            return;
        }
        if (!enabled) {
            onConnectFailed("bluetooth_off");
            return;
        }
        if (registered && hid != null) {
            if (desiredAddress == null) {
                if (pairingMode) {
                    Diagnostics.log("service", "HID profile ready; waiting for host to pair/connect");
                    updateNotification();
                }
                return;
            }
            connectNow();
            return;
        }
        if (profileRequestInFlight) {
            Diagnostics.log("service", "waiting for HID profile proxy");
            return;
        }
        profileRequestInFlight = true;
        Diagnostics.log("service", "requesting HID profile proxy");
        try {
            boolean requested = adapter.getProfileProxy(
                    this, profileListener, BluetoothProfile.HID_DEVICE);
            Diagnostics.log("service", "getProfileProxy -> " + requested);
            if (!requested) {
                profileRequestInFlight = false;
                onConnectFailed("profile_proxy_failed");
            }
        } catch (SecurityException e) {
            profileRequestInFlight = false;
            Diagnostics.log("service", "getProfileProxy denied: " + e);
            onConnectFailed("permission_required");
        } catch (Throwable throwable) {
            profileRequestInFlight = false;
            Diagnostics.log("service", "getProfileProxy error: " + throwable);
            onConnectFailed("profile_proxy_error");
        }
    }

    private final BluetoothProfile.ServiceListener profileListener =
            new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    profileRequestInFlight = false;
                    if (!(proxy instanceof BluetoothHidDevice)) {
                        Diagnostics.log("service", "HID proxy has unexpected type");
                        onConnectFailed("profile_unavailable");
                        return;
                    }
                    hid = (BluetoothHidDevice) proxy;
                    Diagnostics.log("service", "HID profile connected");
                    try {
                        BluetoothHidDeviceAppSdpSettings sdp =
                                new BluetoothHidDeviceAppSdpSettings(
                                        "VolFlip",
                                        "Bluetooth page turner",
                                        "VolFlip",
                                        BluetoothHidDevice.SUBCLASS1_KEYBOARD,
                                        REPORT_DESCRIPTOR);
                        boolean accepted = hid.registerApp(
                                sdp, null, null, getMainExecutor(), hidCallback);
                        Diagnostics.log("service", "registerApp -> " + accepted);
                        if (!accepted) {
                            onConnectFailed("registration_rejected");
                        }
                    } catch (SecurityException e) {
                        Diagnostics.log("service", "registerApp denied: " + e);
                        onConnectFailed("permission_required");
                    } catch (Throwable throwable) {
                        Diagnostics.log("service", "registerApp error: " + throwable);
                        onConnectFailed("registration_error");
                    }
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    Diagnostics.log("service", "HID profile disconnected");
                    profileRequestInFlight = false;
                    registered = false;
                    hid = null;
                    hostDevice = null;
                    VolFlipSession.setProfileRegistered(false);
                    if (destroying || manualDisconnect) return;
                    VolFlipSession.cancelKeyQueue();
                    onConnectFailed("profile_lost");
                }
            };

    private final BluetoothHidDevice.Callback hidCallback =
            new BluetoothHidDevice.Callback() {
                @Override
                public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean isRegistered) {
                    String plugged = pluggedDevice == null ? "null" : pluggedDevice.getAddress();
                    Diagnostics.log("hid", "onAppStatusChanged registered=" + isRegistered
                            + " plugged=" + plugged);
                    registered = isRegistered;
                    VolFlipSession.setProfileRegistered(isRegistered);
                    if (destroying) return;
                    if (isRegistered) {
                        if (desiredAddress != null && !manualDisconnect) {
                            if (!VolFlipSession.isConnected()) {
                                connectNow();
                            }
                        } else if (pairingMode && !VolFlipSession.isConnected()) {
                            Diagnostics.log("service", "HID registered; waiting for host to pair/connect");
                            VolFlipSession.setReady();
                            VolFlipSession.setPairingMode(true);
                            updateNotification();
                        } else if (!VolFlipSession.isConnected()) {
                            VolFlipSession.setReady();
                            updateNotification();
                        }
                    } else if (!manualDisconnect && desiredAddress != null) {
                        registered = false;
                        if (hid != null) {
                            BluetoothHidDevice stale = hid;
                            hid = null;
                            if (adapter != null) {
                                try {
                                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, stale);
                                } catch (Throwable ignored) {}
                            }
                        }
                        onConnectFailed("profile_unregistered");
                    } else {
                        if (pairingMode) {
                            pairingMode = false;
                            VolFlipSession.setPairingMode(false);
                        }
                        VolFlipSession.setUnavailable(VolFlipSession.REASON_PROFILE_UNAVAILABLE);
                        updateNotification();
                    }
                }

                @Override
                public void onConnectionStateChanged(BluetoothDevice device, int state) {
                    if (device == null) return;
                    String address = device.getAddress();
                    Diagnostics.log("hid", "host " + address + " state=" + stateName(state));
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        if (ignoreDisconnectAddress != null
                                && ignoreDisconnectAddress.equals(address)) {
                            ignoreDisconnectAddress = null;
                        }
                        if (desiredAddress == null || desiredAddress.equals(address)) {
                            onHostConnected(device);
                        } else {
                            Diagnostics.log("hid", "ignored unexpected host " + address
                                    + " (expected " + desiredAddress + ")");
                        }
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        if (ignoreDisconnectAddress != null
                                && ignoreDisconnectAddress.equals(address)
                                && System.currentTimeMillis() - ignoreDisconnectAt < 8_000L) {
                            Diagnostics.log("hid", "ignored disconnect from timed-out attempt");
                            ignoreDisconnectAddress = null;
                            return;
                        }
                        onHostDisconnected(device);
                    } else if (state == BluetoothProfile.STATE_CONNECTING) {
                        if (desiredAddress != null && desiredAddress.equals(address)
                                && !VolFlipSession.STATE_CONNECTING.equals(VolFlipSession.state())
                                && !VolFlipSession.isConnected()) {
                            VolFlipSession.setConnecting(desiredAddress, desiredName, reconnectAttempts);
                            updateNotification();
                        }
                    }
                }

                @Override
                public void onGetReport(BluetoothDevice device, byte type, byte id, int bufferSize) {
                    byte[] response = null;
                    if (type == BluetoothHidDevice.REPORT_TYPE_INPUT) {
                        response = new byte[VolFlipProtocol.REPORT_SIZE];
                    } else if (type == BluetoothHidDevice.REPORT_TYPE_OUTPUT) {
                        response = new byte[1];
                    }
                    try {
                        if (response == null) {
                            if (hid != null) hid.reportError(
                                    device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
                        } else {
                            if (hid != null) hid.replyReport(device, type, id, response);
                        }
                    } catch (Throwable throwable) {
                        Diagnostics.log("hid", "onGetReport failed: " + throwable);
                    }
                }

                @Override
                public void onSetReport(BluetoothDevice device, byte type, byte id, byte[] data) {
                    try {
                        if (hid != null) {
                            hid.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS);
                        }
                    } catch (Throwable throwable) {
                        Diagnostics.log("hid", "onSetReport failed: " + throwable);
                    }
                }

                @Override
                public void onSetProtocol(BluetoothDevice device, byte protocol) {
                    Diagnostics.log("hid", "onSetProtocol protocol=" + protocol);
                }

                @Override
                public void onInterruptData(BluetoothDevice device, byte reportId, byte[] data) {
                    Diagnostics.log("hid", "onInterruptData id=" + reportId
                            + " bytes=" + (data == null ? 0 : data.length));
                }

                @Override
                public void onVirtualCableUnplug(BluetoothDevice device) {
                    Diagnostics.log("hid", "onVirtualCableUnplug "
                            + (device == null ? "null" : device.getAddress()));
                }
            };

    private void connectNow() {
        if (destroying || manualDisconnect || desiredAddress == null) return;
        if (!registered || hid == null) {
            ensureProfileAndConnect();
            return;
        }
        if (!hasBluetoothPermission()) {
            onConnectFailed("permission_required");
            return;
        }
        BluetoothDevice device;
        try {
            device = adapter.getRemoteDevice(desiredAddress);
        } catch (Throwable throwable) {
            Diagnostics.log("service", "getRemoteDevice failed: " + throwable);
            onConnectFailed("invalid_address");
            return;
        }
        if (!isBonded(desiredAddress)) {
            onConnectFailed("not_paired");
            return;
        }
        final String address = desiredAddress;
        removeTimeout();
        ignoreDisconnectAddress = null;
        VolFlipSession.setConnecting(address, desiredName, reconnectAttempts);
        updateNotification();
        timeoutRunnable = () -> {
            if (VolFlipSession.STATE_CONNECTING.equals(VolFlipSession.state())
                    && address.equals(desiredAddress)) {
                Diagnostics.log("service", "connection timed out host=" + address
                        + " after " + CONNECTION_TIMEOUT_MILLIS + "ms");
                ignoreDisconnectAddress = address;
                ignoreDisconnectAt = System.currentTimeMillis();
                onConnectFailed("connection_timeout");
                try {
                    if (hid != null) hid.disconnect(device);
                } catch (Throwable throwable) {
                    Diagnostics.log("service", "disconnect after timeout failed: " + throwable);
                }
            }
        };
        mainHandler.postDelayed(timeoutRunnable, CONNECTION_TIMEOUT_MILLIS);
        boolean accepted;
        try {
            accepted = hid.connect(device);
        } catch (SecurityException e) {
            Diagnostics.log("service", "hid.connect denied: " + e);
            removeTimeout();
            onConnectFailed("permission_required");
            return;
        } catch (Throwable throwable) {
            Diagnostics.log("service", "hid.connect error: " + throwable);
            removeTimeout();
            onConnectFailed("connect_error");
            return;
        }
        Diagnostics.log("service", "hid.connect(" + address + ") -> " + accepted
                + " attempt=" + reconnectAttempts);
        if (!accepted) {
            removeTimeout();
            onConnectFailed("connect_rejected");
        }
    }

    private void onHostConnected(BluetoothDevice device) {
        String address = device.getAddress();
        String name;
        try {
            name = device.getName();
        } catch (SecurityException e) {
            name = null;
        }
        if (name == null || name.trim().isEmpty()) {
            name = VolFlipSession.desiredName();
        }
        if (name == null || name.trim().isEmpty()) name = "Bluetooth device";
        removeTimeout();
        removeReconnect();
        ignoreDisconnectAddress = null;
        hostDevice = device;
        desiredAddress = address;
        desiredName = name;
        reconnectAttempts = 0;
        manualDisconnect = false;
        pairingMode = false;
        VolFlipSession.setPairingMode(false);
        VolFlipSession.setConnected(address, name);
        SettingsStore.rememberHost(this, address, name);
        Diagnostics.log("service", "connected host=" + address + " name=" + name);
        updateNotification();
    }

    private void onHostDisconnected(BluetoothDevice device) {
        String address = device.getAddress();
        boolean isHost = hostDevice != null && address.equals(hostDevice.getAddress());
        boolean isDesired = desiredAddress != null && address.equals(desiredAddress);
        boolean wasConnecting = VolFlipSession.STATE_CONNECTING.equals(VolFlipSession.state());
        if (!isHost && !(wasConnecting && isDesired)) {
            Diagnostics.log("service", "disconnect for inactive host ignored: " + address);
            return;
        }
        Diagnostics.log("service", "host disconnected " + address);
        removeTimeout();
        VolFlipSession.cancelKeyQueue();
        hostDevice = null;
        if (manualDisconnect) {
            VolFlipSession.setReady();
            updateNotification();
            stopSelf();
            return;
        }
        if (wasConnecting && isDesired) {
            onConnectFailed("disconnected");
            return;
        }
        if (shouldAutoReconnect()) {
            scheduleReconnect("disconnected");
        } else {
            VolFlipSession.setReady();
            updateNotification();
            stopSelf();
        }
    }

    private void onConnectFailed(String error) {
        removeTimeout();
        Diagnostics.log("service", "connect failed error=" + error
                + " attempt=" + reconnectAttempts);
        VolFlipSession.setFailed(error, reconnectAttempts);
        updateNotification();
        boolean retryable = !("not_paired".equals(error)
                || "permission_required".equals(error)
                || "bluetooth_off".equals(error)
                || "bluetooth_unavailable".equals(error)
                || "invalid_address".equals(error)
                || "missing_address".equals(error));
        if (retryable && shouldAutoReconnect()) {
            scheduleReconnect(error);
        } else {
            Diagnostics.log("service", "not retrying (" + error + ")");
            stopSelf();
        }
    }

    private boolean shouldAutoReconnect() {
        return !manualDisconnect
                && desiredAddress != null
                && SettingsStore.autoConnect(this)
                && hasBluetoothPermission();
    }

    private void scheduleReconnect(String reason) {
        if (!shouldAutoReconnect()) {
            stopSelf();
            return;
        }
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            Diagnostics.log("service", "auto reconnect limit reached");
            updateNotification();
            stopSelf();
            return;
        }
        reconnectAttempts++;
        long delay = RECONNECT_DELAYS[Math.min(
                reconnectAttempts - 1, RECONNECT_DELAYS.length - 1)];
        Diagnostics.log("service", "auto reconnect #" + reconnectAttempts + "/"
                + MAX_RECONNECT_ATTEMPTS + " in " + delay + "ms reason=" + reason);
        VolFlipSession.setConnecting(desiredAddress, desiredName, reconnectAttempts);
        updateNotification();
        removeReconnect();
        reconnectRunnable = () -> {
            reconnectRunnable = null;
            if (destroying || manualDisconnect || desiredAddress == null) return;
            Diagnostics.log("service", "auto reconnect attempt #" + reconnectAttempts);
            ensureProfileAndConnect();
        };
        mainHandler.postDelayed(reconnectRunnable, delay);
    }

    private void handleDisconnect(boolean userInitiated) {
        Diagnostics.log("service", "disconnect requested user=" + userInitiated);
        manualDisconnect = true;
        pairingMode = false;
        VolFlipSession.setPairingMode(false);
        removeCallbacks();
        ignoreDisconnectAddress = null;
        String address = hostDevice != null ? hostDevice.getAddress()
                : (desiredAddress != null ? desiredAddress : "");
        desiredAddress = null;
        desiredName = null;
        reconnectAttempts = 0;
        VolFlipSession.cancelKeyQueue();
        hostDevice = null;
        if (hid != null && !address.isEmpty() && hasBluetoothPermission()) {
            try {
                BluetoothDevice device = adapter.getRemoteDevice(address);
                boolean accepted = hid.disconnect(device);
                Diagnostics.log("service", "hid.disconnect(" + address + ") -> " + accepted);
            } catch (Throwable throwable) {
                Diagnostics.log("service", "hid.disconnect failed: " + throwable);
            }
        }
        VolFlipSession.clearDesiredHost();
        VolFlipSession.setReady();
        updateNotification();
        stopSelf();
    }

    private void removeCallbacks() {
        removeTimeout();
        removeReconnect();
    }

    private void removeTimeout() {
        if (mainHandler != null && timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
        }
        timeoutRunnable = null;
    }

    private void removeReconnect() {
        if (mainHandler != null && reconnectRunnable != null) {
            mainHandler.removeCallbacks(reconnectRunnable);
        }
        reconnectRunnable = null;
    }

    private boolean sendReportNow(byte[] report) {
        if (!registered || hid == null || hostDevice == null) {
            Diagnostics.log("hid", "sendReport skipped: no connected host");
            return false;
        }
        try {
            return hid.sendReport(hostDevice, VolFlipProtocol.REPORT_ID, report);
        } catch (Throwable throwable) {
            Diagnostics.log("hid", "sendReport error: " + throwable);
            return false;
        }
    }

    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isBonded(String address) {
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded == null) return false;
            for (BluetoothDevice device : bonded) {
                if (address.equals(device.getAddress())) return true;
            }
            return false;
        } catch (SecurityException e) {
            Diagnostics.log("service", "getBondedDevices denied: " + e);
            return false;
        }
    }

    private static String stateName(int state) {
        switch (state) {
            case BluetoothProfile.STATE_DISCONNECTED: return "DISCONNECTED";
            case BluetoothProfile.STATE_CONNECTING: return "CONNECTING";
            case BluetoothProfile.STATE_CONNECTED: return "CONNECTED";
            case BluetoothProfile.STATE_DISCONNECTING: return "DISCONNECTING";
            default: return "UNKNOWN(" + state + ")";
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                stringResText("notification_channel_name", "Reading connection"),
                NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private void startForegroundCompat() {
        try {
            Notification notification = buildNotification();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foregroundStarted = true;
        } catch (Throwable throwable) {
            Diagnostics.log("service", "startForeground failed: " + throwable);
            stopSelf();
        }
    }

    private void updateNotification() {
        if (!foregroundStarted) return;
        try {
            NotificationManager manager = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
        } catch (Throwable throwable) {
            Diagnostics.log("service", "notify failed: " + throwable);
        }
    }

    private Notification buildNotification() {
        String state = VolFlipSession.state();
        String text;
        if (VolFlipSession.isConnected()) {
            String template = stringResText("notification_connected", "Connected to %1$s");
            String name = VolFlipSession.hostName();
            text = String.format(template, name == null ? "Bluetooth device" : name);
        } else if (VolFlipSession.STATE_CONNECTING.equals(state)) {
            text = stringResText("notification_connecting", "Connecting…");
        } else if (VolFlipSession.isPairingMode()) {
            text = stringResText("notification_pairing", "Waiting for pairing…");
        } else if (VolFlipSession.STATE_FAILED.equals(state)) {
            text = stringResText("notification_failed", "Connection failed");
        } else {
            text = stringResText("notification_ready", "Ready to connect");
        }
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(notificationIcon())
                .setContentTitle("VolFlip")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(contentIntent());
        String actionLabel = stringResText("notification_disconnect", "Disconnect");
        PendingIntent disconnectIntent = PendingIntent.getService(
                this,
                2,
                new Intent(this, HidService.class).setAction(ACTION_DISCONNECT),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        builder.addAction(new Notification.Action.Builder(
                Icon.createWithResource(this, notificationIcon()),
                actionLabel,
                disconnectIntent).build());
        return builder.build();
    }

    private PendingIntent contentIntent() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch == null) {
            launch = new Intent();
            launch.setClassName(getPackageName(), "com.longbridge.nsh.AppActivity");
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
                this,
                1,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private int notificationIcon() {
        int icon = getResources().getIdentifier("ic_stat_volflip", "drawable", getPackageName());
        return icon == 0 ? android.R.drawable.ic_media_play : icon;
    }

    private String stringResText(String name, String fallback) {
        int id = getResources().getIdentifier(name, "string", getPackageName());
        return id == 0 ? fallback : getString(id);
    }

    @Override
    public void onDestroy() {
        destroying = true;
        removeCallbacks();
        VolFlipSession.cancelKeyQueue();
        if (active == this) active = null;
        pairingMode = false;
        VolFlipSession.setPairingMode(false);
        if (hid != null) {
            try {
                if (registered) hid.unregisterApp();
            } catch (Throwable throwable) {
                Diagnostics.log("service", "unregisterApp failed: " + throwable);
            }
            if (adapter != null) {
                try {
                    adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
                } catch (Throwable ignored) {}
            }
        }
        hid = null;
        registered = false;
        hostDevice = null;
        desiredAddress = null;
        desiredName = null;
        VolFlipSession.setProfileRegistered(false);
        VolFlipSession.detachSender();
        VolFlipSession.setServiceRunning(false);
        String state = VolFlipSession.state();
        if (VolFlipSession.STATE_CONNECTED.equals(state)
                || VolFlipSession.STATE_CONNECTING.equals(state)) {
            VolFlipSession.setReady();
        }
        if (foregroundStarted) {
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Throwable ignored) {}
        }
        Diagnostics.log("service", "destroyed");
        super.onDestroy();
    }

    private static byte[] buildReportDescriptor() {
        int[] values = {
                0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, 0x85, 0x01,
                0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0x00,
                0x25, 0x01, 0x75, 0x01, 0x95, 0x08, 0x81, 0x02,
                0x75, 0x08, 0x95, 0x01, 0x81, 0x01,
                0x75, 0x08, 0x95, 0x06, 0x15, 0x00, 0x25, 0x65,
                0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81, 0x00,
                0x95, 0x05, 0x75, 0x01, 0x05, 0x08, 0x19, 0x01,
                0x29, 0x05, 0x91, 0x02, 0x95, 0x01, 0x75, 0x03,
                0x91, 0x01, 0xC0,
        };
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }
}
