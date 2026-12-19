package zone.shuzhi.volflip;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional accessibility service for using volume buttons while another app
 * (a reader) is in front. It only filters volume key events; it never reads
 * screen content or accessibility events.
 */
public final class VolumeKeyAccessibilityService extends AccessibilityService {
    @Override
    public void onServiceConnected() {
        Diagnostics.log("accessibility", "service connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Deliberately unused: no screen content is read.
    }

    @Override
    public void onInterrupt() {}

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean volumeUp = code == KeyEvent.KEYCODE_VOLUME_UP;
        boolean volumeDown = code == KeyEvent.KEYCODE_VOLUME_DOWN;
        if (!volumeUp && !volumeDown) return super.onKeyEvent(event);
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean connected = VolFlipSession.isConnected();
        VolFlipProtocol.KeyDecision decision =
                VolFlipProtocol.evaluateKey(down, event.getRepeatCount(), connected);
        if (!decision.consumed) return super.onKeyEvent(event);
        if (decision.turnPage) {
            VolFlipSession.requestPageTurnByButton(volumeUp, "accessibility");
        }
        return true;
    }
}
