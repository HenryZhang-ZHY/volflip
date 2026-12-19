package zone.shuzhi.volflip;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import java.util.List;

/**
 * Shared, process-local connection state and page-turn dispatch. Both the
 * foreground HID service and the optional accessibility service live in the
 * same process, so this is the single place where buttons become HID reports.
 */
public final class VolFlipSession {
    public static final String STATE_IDLE = "idle";
    public static final String STATE_READY = "ready";
    public static final String STATE_CONNECTING = "connecting";
    public static final String STATE_CONNECTED = "connected";
    public static final String STATE_FAILED = "failed";
    public static final String STATE_UNAVAILABLE = "unavailable";

    public static final String REASON_INITIALIZING = "initializing";
    public static final String REASON_PERMISSION_REQUIRED = "permissionRequired";
    public static final String REASON_BLUETOOTH_OFF = "bluetoothOff";
    public static final String REASON_PROFILE_UNAVAILABLE = "profileUnavailable";

    /** Sends one 8-byte keyboard report to the connected host. */
    public interface Sender {
        boolean send(byte[] report);
    }

    private static Context appContext;
    private static String state = STATE_IDLE;
    private static String reason;
    private static String hostAddress;
    private static String hostName;
    private static String desiredAddress;
    private static String desiredName;
    private static String lastError;
    private static int attempt;
    private static boolean serviceRunning;
    private static boolean profileRegistered;
    private static boolean pairingMode;

    private static long actionSeq;
    private static String lastAction;
    private static int lastUsage;
    private static long lastActionAt;

    private static Sender sender;
    private static Handler handler;
    private static VolFlipProtocol.KeyQueue queue = new VolFlipProtocol.KeyQueue();
    private static Runnable timerRunnable;

    private VolFlipSession() {}

    public static synchronized void init(Context context) {
        appContext = context.getApplicationContext();
    }

    public static synchronized void setServiceRunning(boolean running) {
        serviceRunning = running;
    }

    public static synchronized void setProfileRegistered(boolean registered) {
        profileRegistered = registered;
    }

    public static synchronized void setPairingMode(boolean pairing) {
        pairingMode = pairing;
    }

    public static synchronized boolean isPairingMode() {
        return pairingMode;
    }

    public static synchronized void setUnavailable(String nextReason) {
        state = STATE_UNAVAILABLE;
        reason = nextReason;
        hostAddress = null;
        hostName = null;
        Diagnostics.log("state", "unavailable: " + nextReason);
    }

    public static synchronized void setReady() {
        state = STATE_READY;
        reason = null;
        hostAddress = null;
        hostName = null;
        lastError = null;
        attempt = 0;
        Diagnostics.log("state", "ready");
    }

    public static synchronized void setConnecting(String address, String name, int nextAttempt) {
        state = STATE_CONNECTING;
        reason = null;
        hostAddress = null;
        hostName = null;
        desiredAddress = address;
        desiredName = name;
        lastError = null;
        attempt = nextAttempt;
        Diagnostics.log("state", "connecting host=" + address + " attempt=" + nextAttempt);
    }

    public static synchronized void setConnected(String address, String name) {
        state = STATE_CONNECTED;
        reason = null;
        hostAddress = address;
        hostName = name;
        desiredAddress = address;
        desiredName = name;
        lastError = null;
        attempt = 0;
        Diagnostics.log("state", "connected host=" + address + " name=" + name);
    }

    public static synchronized void setFailed(String error, int nextAttempt) {
        state = STATE_FAILED;
        reason = null;
        hostAddress = null;
        hostName = null;
        lastError = error;
        attempt = nextAttempt;
        Diagnostics.log("state", "failed error=" + error + " attempt=" + nextAttempt);
    }

    public static synchronized void clearDesiredHost() {
        desiredAddress = null;
        desiredName = null;
        attempt = 0;
    }

    public static synchronized void setDesiredHost(String address, String name) {
        desiredAddress = address;
        desiredName = name;
    }

    public static synchronized String state() { return state; }
    public static synchronized String reason() { return reason; }
    public static synchronized String hostAddress() { return hostAddress; }
    public static synchronized String hostName() { return hostName; }
    public static synchronized String desiredAddress() { return desiredAddress; }
    public static synchronized String desiredName() { return desiredName; }
    public static synchronized String lastError() { return lastError; }
    public static synchronized int attempt() { return attempt; }
    public static synchronized boolean isServiceRunning() { return serviceRunning; }
    public static synchronized boolean isProfileRegistered() { return profileRegistered; }
    public static synchronized boolean isConnected() { return STATE_CONNECTED.equals(state); }
    public static synchronized long actionSeq() { return actionSeq; }
    public static synchronized String lastAction() { return lastAction; }
    public static synchronized int lastUsage() { return lastUsage; }
    public static synchronized long lastActionAt() { return lastActionAt; }

    public static synchronized void attachSender(Handler mainHandler, Sender reportSender) {
        handler = mainHandler;
        sender = reportSender;
        queue = new VolFlipProtocol.KeyQueue();
        cancelTimerLocked();
        Diagnostics.log("hid", "report sender attached");
    }

    public static synchronized void detachSender() {
        cancelTimerLocked();
        List<VolFlipProtocol.Command> release = queue.clear();
        if (sender != null) {
            for (VolFlipProtocol.Command command : release) {
                if (command.isSend()) sender.send(command.report);
            }
        }
        queue = new VolFlipProtocol.KeyQueue();
        sender = null;
        handler = null;
        Diagnostics.log("hid", "report sender detached");
    }

    public static synchronized void cancelKeyQueue() {
        cancelTimerLocked();
        List<VolFlipProtocol.Command> release = queue.clear();
        if (sender != null) {
            for (VolFlipProtocol.Command command : release) {
                if (command.isSend()) sender.send(command.report);
            }
        }
        queue = new VolFlipProtocol.KeyQueue();
        Diagnostics.log("hid", "key queue cleared");
    }

    public static boolean requestPageTurnByButton(boolean volumeUp, String source) {
        Context context;
        synchronized (VolFlipSession.class) {
            if (!isConnectedLocked() || sender == null || appContext == null) return false;
            context = appContext;
        }
        boolean reversed = SettingsStore.reverse(context);
        VolFlipProtocol.PageAction action = VolFlipProtocol.resolve(volumeUp, reversed);
        String keyMode = SettingsStore.keyMode(context);
        int usage = VolFlipProtocol.usage(action, keyMode);
        String label = action == VolFlipProtocol.PageAction.NEXT ? "next" : "previous";
        boolean haptic = SettingsStore.haptics(context);
        Diagnostics.log("key", source + " " + (volumeUp ? "VOLUME_UP" : "VOLUME_DOWN")
                + " -> " + label + " " + VolFlipProtocol.usageName(usage));
        boolean sent = requestPageTurn(label, usage, haptic);
        if (sent && haptic) vibrate(context);
        return sent;
    }

    public static boolean requestPageTurnAction(String actionName, String source) {
        Context context;
        synchronized (VolFlipSession.class) {
            if (!isConnectedLocked() || sender == null || appContext == null) return false;
            context = appContext;
        }
        boolean next = "next".equals(actionName);
        VolFlipProtocol.PageAction action =
                next ? VolFlipProtocol.PageAction.NEXT : VolFlipProtocol.PageAction.PREVIOUS;
        int usage = VolFlipProtocol.usage(action, SettingsStore.keyMode(context));
        Diagnostics.log("key", source + " -> " + (next ? "next" : "previous")
                + " " + VolFlipProtocol.usageName(usage));
        boolean sent = requestPageTurn(next ? "next" : "previous", usage, SettingsStore.haptics(context));
        if (sent && SettingsStore.haptics(context)) vibrate(context);
        return sent;
    }

    private static synchronized boolean requestPageTurn(String actionName, int usage, boolean haptic) {
        if (!isConnectedLocked() || sender == null) {
            Diagnostics.log("key", "ignored: no connected host");
            return false;
        }
        actionSeq++;
        lastAction = actionName;
        lastUsage = usage;
        lastActionAt = System.currentTimeMillis();
        List<VolFlipProtocol.Command> commands = queue.enqueue(usage);
        processLocked(commands);
        return true;
    }

    private static void processLocked(List<VolFlipProtocol.Command> commands) {
        for (VolFlipProtocol.Command command : commands) {
            if (command.isSend()) {
                if (sender != null) {
                    boolean ok = sender.send(command.report);
                    boolean isKeyDown = command.report.length > 2 && command.report[2] != 0;
                    if (!ok) {
                        Diagnostics.log("hid", "sendReport failed usage="
                                + VolFlipProtocol.usageName(command.report[2] & 0xFF));
                    } else if (isKeyDown) {
                        Diagnostics.log("hid", "sendReport ok "
                                + VolFlipProtocol.usageName(command.report[2] & 0xFF));
                    }
                }
            } else {
                scheduleTimerLocked(command.delayMillis);
            }
        }
    }

    private static void scheduleTimerLocked(long delayMillis) {
        if (handler == null) return;
        cancelTimerLocked();
        timerRunnable = () -> {
            List<VolFlipProtocol.Command> commands;
            synchronized (VolFlipSession.class) {
                timerRunnable = null;
                if (!isConnectedLocked() || sender == null) return;
                commands = queue.onTimer();
                processLocked(commands);
            }
        };
        handler.postDelayed(timerRunnable, delayMillis);
    }

    private static void cancelTimerLocked() {
        if (handler != null && timerRunnable != null) {
            handler.removeCallbacks(timerRunnable);
        }
        timerRunnable = null;
    }

    private static boolean isConnectedLocked() {
        return STATE_CONNECTED.equals(state);
    }

    private static void vibrate(Context context) {
        try {
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager manager = (VibratorManager)
                        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = manager == null ? null : manager.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator == null || !vibrator.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(12L, 90));
            }
        } catch (Exception ignored) {
            // Feedback is optional.
        }
    }
}
