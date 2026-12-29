package local.selfdisc.app;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;

/**
 * Watches which app is in front. It uses only the package name from each event.
 * If it crashes or is switched off, nothing is blocked.
 */
public final class LockService extends AccessibilityService {
    static boolean connected;
    static boolean takingPhoto;

    private Data data;
    private Set<String> device = Set.of();
    private Set<String> cameras = Set.of();
    private BroadcastReceiver unlockReceiver;

    @Override
    protected void onServiceConnected() {
        data = new Data(this);
        findDeviceApps();
        if (unlockReceiver == null) {
            unlockReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    onUnlocked();
                }
            };
            registerReceiver(unlockReceiver, new IntentFilter(Intent.ACTION_USER_PRESENT),
                    Context.RECEIVER_NOT_EXPORTED);
        }
        connected = true;
        // After a reboot the service can start just after the unlock, missing that broadcast.
        onUnlocked();
    }

    private void onUnlocked() {
        if (mustNotInterrupt()) return;
        findDeviceApps();
        Flow flow = flow();
        flow.update(System.currentTimeMillis());
        Flow.Phase phase = flow.phase();
        // While working, unlocking to use Chrome or WhatsApp shouldn't be interrupted.
        if (flow.locked() && phase != Flow.Phase.WORK) showApp();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (data == null || event.getPackageName() == null) return;
        if (mustNotInterrupt()) return;

        Flow flow = flow();
        flow.update(System.currentTimeMillis());
        if (!flow.locked()) return;

        String app = event.getPackageName().toString();
        if (app.equals(getPackageName())) return;
        if (Policy.allows(flow.phase(), app, device, data.essentials(), cameras, takingPhoto)) return;
        // Only apps with an icon. System dialogs and overlays are left alone.
        if (getPackageManager().getLaunchIntentForPackage(app) == null) return;

        performGlobalAction(GLOBAL_ACTION_HOME);
        showApp();
    }

    /** Never act over the lock screen (alarms, SOS) or during any kind of call. */
    private boolean mustNotInterrupt() {
        return getSystemService(KeyguardManager.class).isKeyguardLocked()
                || getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL;
    }

    private Flow flow() {
        return new Flow(data, ZoneId.systemDefault());
    }

    private void showApp() {
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    private void findDeviceApps() {
        PackageManager pm = getPackageManager();
        Set<String> found = new HashSet<>();
        found.add(getPackageName());

        String dialer = getSystemService(TelecomManager.class).getDefaultDialerPackage();
        if (dialer != null) found.add(dialer);
        String sms = Telephony.Sms.getDefaultSmsPackage(this);
        if (sms != null) found.add(sms);

        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo info : pm.queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            found.add(info.activityInfo.packageName);
        }
        for (InputMethodInfo info : getSystemService(InputMethodManager.class).getEnabledInputMethodList()) {
            found.add(info.getPackageName());
        }
        device = found;

        Set<String> cams = new HashSet<>();
        Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        for (ResolveInfo info : pm.queryIntentActivities(capture, PackageManager.MATCH_DEFAULT_ONLY)) {
            cams.add(info.activityInfo.packageName);
        }
        cameras = cams;
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        connected = false;
        if (unlockReceiver != null) unregisterReceiver(unlockReceiver);
        super.onDestroy();
    }
}
