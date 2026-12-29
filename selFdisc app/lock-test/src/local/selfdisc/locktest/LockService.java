package local.selfdisc.locktest;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Collections;
import java.util.Set;

public final class LockService extends AccessibilityService {
    private Set<String> allowed = Collections.emptySet();

    @Override
    protected void onServiceConnected() {
        allowed = AllowList.build(this);
        LockState.serviceConnected = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        long left = LockState.secondsLeft();
        if (left == 0 || event.getPackageName() == null) return;

        String app = event.getPackageName().toString();
        if (allowed.contains(app)) return;

        // Only block things with an app icon; leave system dialogs and overlays alone.
        if (getPackageManager().getLaunchIntentForPackage(app) == null) return;

        performGlobalAction(GLOBAL_ACTION_HOME);
        LockState.blockedCount++;
        LockState.lastBlocked = app;
        Toast.makeText(this, "Locked for " + left + " more seconds", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        LockState.serviceConnected = false;
        LockState.stop();
        return super.onUnbind(intent);
    }
}
