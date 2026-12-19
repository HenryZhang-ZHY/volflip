package zone.shuzhi.volflip;

import java.util.List;

/** Plain-JVM checks for the pure page-turn protocol logic (no test framework needed). */
public final class VolFlipProtocolCheck {
    private static int checks = 0;

    public static void main(String[] args) {
        check("default mapping", VolFlipProtocol.resolve(true, false) == VolFlipProtocol.PageAction.NEXT
                && VolFlipProtocol.resolve(false, false) == VolFlipProtocol.PageAction.PREVIOUS);
        check("reversed mapping", VolFlipProtocol.resolve(true, true) == VolFlipProtocol.PageAction.PREVIOUS
                && VolFlipProtocol.resolve(false, true) == VolFlipProtocol.PageAction.NEXT);

        check("page keys", VolFlipProtocol.usage(VolFlipProtocol.PageAction.NEXT, "page")
                == VolFlipProtocol.USAGE_PAGE_DOWN
                && VolFlipProtocol.usage(VolFlipProtocol.PageAction.PREVIOUS, "page")
                == VolFlipProtocol.USAGE_PAGE_UP);
        check("arrow keys", VolFlipProtocol.usage(VolFlipProtocol.PageAction.NEXT, "arrows")
                == VolFlipProtocol.USAGE_ARROW_RIGHT
                && VolFlipProtocol.usage(VolFlipProtocol.PageAction.PREVIOUS, "arrows")
                == VolFlipProtocol.USAGE_ARROW_LEFT);

        byte[] down = VolFlipProtocol.keyDown(VolFlipProtocol.USAGE_PAGE_DOWN);
        check("report size", down.length == VolFlipProtocol.REPORT_SIZE);
        check("report bytes", down[0] == 0 && down[1] == 0 && down[2] == 0x4E
                && down[3] == 0 && down[7] == 0);
        byte[] up = VolFlipProtocol.keyUp();
        check("release bytes", up.length == 8 && up[0] == 0 && up[2] == 0 && up[7] == 0);
        down[2] = 0;
        check("fresh arrays", VolFlipProtocol.keyDown(VolFlipProtocol.USAGE_PAGE_DOWN)[2] == 0x4E);

        VolFlipProtocol.KeyDecision pass =
                VolFlipProtocol.evaluateKey(true, 0, false);
        check("disconnected passes key", !pass.consumed && !pass.turnPage);
        VolFlipProtocol.KeyDecision first =
                VolFlipProtocol.evaluateKey(true, 0, true);
        check("key down turns page", first.consumed && first.turnPage);
        VolFlipProtocol.KeyDecision repeat =
                VolFlipProtocol.evaluateKey(true, 2, true);
        check("repeat is consumed but ignored", repeat.consumed && !repeat.turnPage);
        VolFlipProtocol.KeyDecision release =
                VolFlipProtocol.evaluateKey(false, 0, true);
        check("key up is consumed", release.consumed && !release.turnPage);

        VolFlipProtocol.KeyQueue queue = new VolFlipProtocol.KeyQueue();
        List<VolFlipProtocol.Command> firstCmds = queue.enqueue(VolFlipProtocol.USAGE_PAGE_DOWN);
        check("first key sends down immediately", firstCmds.size() == 2
                && firstCmds.get(0).isSend()
                && firstCmds.get(0).report[2] == (byte) VolFlipProtocol.USAGE_PAGE_DOWN
                && !firstCmds.get(1).isSend()
                && firstCmds.get(1).delayMillis == VolFlipProtocol.KEY_HOLD_MILLIS);

        check("second key queues behind", queue.enqueue(VolFlipProtocol.USAGE_PAGE_UP).isEmpty());
        List<VolFlipProtocol.Command> afterHold = queue.onTimer();
        check("hold releases and schedules gap", afterHold.size() == 2
                && afterHold.get(0).isSend() && afterHold.get(0).report[2] == 0
                && !afterHold.get(1).isSend()
                && afterHold.get(1).delayMillis == VolFlipProtocol.INTER_KEY_GAP_MILLIS);

        List<VolFlipProtocol.Command> secondDown = queue.onTimer();
        check("gap starts next key", secondDown.size() == 2
                && secondDown.get(0).isSend()
                && secondDown.get(0).report[2] == (byte) VolFlipProtocol.USAGE_PAGE_UP
                && secondDown.get(1).delayMillis == VolFlipProtocol.KEY_HOLD_MILLIS);
        List<VolFlipProtocol.Command> finalUp = queue.onTimer();
        check("last release returns to idle", finalUp.size() == 1
                && finalUp.get(0).isSend() && finalUp.get(0).report[2] == 0 && queue.isIdle());

        queue.enqueue(VolFlipProtocol.USAGE_ARROW_RIGHT);
        List<VolFlipProtocol.Command> cleared = queue.clear();
        check("clear releases a held key", cleared.size() == 1
                && cleared.get(0).isSend() && cleared.get(0).report[2] == 0 && queue.isIdle());
        check("clear before a key sends nothing", queue.enqueue(VolFlipProtocol.USAGE_ARROW_LEFT).size() == 2
                && queue.clear().size() == 1);

        check("usage names", "PAGE_DOWN".equals(VolFlipProtocol.usageName(0x4E))
                && "PAGE_UP".equals(VolFlipProtocol.usageName(0x4B))
                && "RIGHT_ARROW".equals(VolFlipProtocol.usageName(0x4F))
                && "LEFT_ARROW".equals(VolFlipProtocol.usageName(0x50)));

        System.out.println("VolFlipProtocolCheck: " + checks + " checks passed");
    }

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            throw new AssertionError("failed: " + name);
        }
    }
}
