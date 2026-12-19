package zone.shuzhi.volflip;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure page-turn protocol logic: hardware button mapping, HID keyboard
 * reports and serialized key strokes. Kept free of Android imports so it can
 * be tested on a desktop JVM as well.
 */
public final class VolFlipProtocol {
    public static final int REPORT_ID = 1;
    public static final int REPORT_SIZE = 8;

    public static final int USAGE_PAGE_UP = 0x4B;
    public static final int USAGE_PAGE_DOWN = 0x4E;
    public static final int USAGE_ARROW_RIGHT = 0x4F;
    public static final int USAGE_ARROW_LEFT = 0x50;

    public static final long KEY_HOLD_MILLIS = 45L;
    public static final long INTER_KEY_GAP_MILLIS = 25L;

    public enum PageAction {
        NEXT,
        PREVIOUS,
    }

    public enum KeyMode {
        PAGE_KEYS,
        ARROW_KEYS,
    }

    private VolFlipProtocol() {}

    public static KeyMode parseKeyMode(String value) {
        return "arrows".equals(value) ? KeyMode.ARROW_KEYS : KeyMode.PAGE_KEYS;
    }

    public static byte[] keyDown(int usage) {
        byte[] report = new byte[REPORT_SIZE];
        report[2] = (byte) usage;
        return report;
    }

    public static byte[] keyUp() {
        return new byte[REPORT_SIZE];
    }

    public static PageAction resolve(boolean volumeUp, boolean reversed) {
        if (volumeUp) {
            return reversed ? PageAction.PREVIOUS : PageAction.NEXT;
        }
        return reversed ? PageAction.NEXT : PageAction.PREVIOUS;
    }

    public static int usage(PageAction action, KeyMode mode) {
        if (mode == KeyMode.ARROW_KEYS) {
            return action == PageAction.NEXT ? USAGE_ARROW_RIGHT : USAGE_ARROW_LEFT;
        }
        return action == PageAction.NEXT ? USAGE_PAGE_DOWN : USAGE_PAGE_UP;
    }

    public static int usage(PageAction action, String keyMode) {
        return usage(action, parseKeyMode(keyMode));
    }

    public static String usageName(int usage) {
        switch (usage) {
            case USAGE_PAGE_UP: return "PAGE_UP";
            case USAGE_PAGE_DOWN: return "PAGE_DOWN";
            case USAGE_ARROW_RIGHT: return "RIGHT_ARROW";
            case USAGE_ARROW_LEFT: return "LEFT_ARROW";
            default: return String.format("0x%02X", usage & 0xFF);
        }
    }

    public static final class KeyDecision {
        public final boolean consumed;
        public final boolean turnPage;

        private KeyDecision(boolean consumed, boolean turnPage) {
            this.consumed = consumed;
            this.turnPage = turnPage;
        }
    }

    public static final KeyDecision PASS_THROUGH = new KeyDecision(false, false);

    public static KeyDecision evaluateKey(boolean down, int repeatCount, boolean connected) {
        if (!connected) return PASS_THROUGH;
        return new KeyDecision(true, down && repeatCount == 0);
    }

    /** A command produced by {@link KeyQueue}. */
    public static final class Command {
        public final byte[] report;
        public final long delayMillis;

        private Command(byte[] report, long delayMillis) {
            this.report = report;
            this.delayMillis = delayMillis;
        }

        public boolean isSend() {
            return report != null;
        }
    }

    /** Serializes rapid key strokes into legal press/hold/gap/release reports. */
    public static final class KeyQueue {
        private enum Phase { IDLE, PRESSED, GAP }

        private final ArrayDeque<Integer> pending = new ArrayDeque<>();
        private Phase phase = Phase.IDLE;

        public List<Command> enqueue(int usage) {
            pending.addLast(usage);
            if (phase == Phase.IDLE) return startNext();
            return new ArrayList<>();
        }

        public List<Command> onTimer() {
            switch (phase) {
                case IDLE:
                    return new ArrayList<>();
                case PRESSED: {
                    List<Command> commands = new ArrayList<>();
                    commands.add(send(keyUp()));
                    if (pending.isEmpty()) {
                        phase = Phase.IDLE;
                    } else {
                        phase = Phase.GAP;
                        commands.add(schedule(INTER_KEY_GAP_MILLIS));
                    }
                    return commands;
                }
                case GAP:
                default:
                    return startNext();
            }
        }

        public List<Command> clear() {
            pending.clear();
            List<Command> commands = new ArrayList<>();
            if (phase == Phase.PRESSED) commands.add(send(keyUp()));
            phase = Phase.IDLE;
            return commands;
        }

        public boolean isIdle() {
            return phase == Phase.IDLE && pending.isEmpty();
        }

        private List<Command> startNext() {
            Integer usage = pending.pollFirst();
            if (usage == null) {
                phase = Phase.IDLE;
                return new ArrayList<>();
            }
            phase = Phase.PRESSED;
            List<Command> commands = new ArrayList<>();
            commands.add(send(keyDown(usage)));
            commands.add(schedule(KEY_HOLD_MILLIS));
            return commands;
        }

        private static Command send(byte[] report) {
            return new Command(report, 0L);
        }

        private static Command schedule(long delayMillis) {
            return new Command(null, delayMillis);
        }
    }

    public static boolean reportsEqual(byte[] a, byte[] b) {
        return Arrays.equals(a, b);
    }
}
