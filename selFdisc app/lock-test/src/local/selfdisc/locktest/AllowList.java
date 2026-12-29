package local.selfdisc.locktest;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class AllowList {
    private AllowList() {}

    static Set<String> build(Context context) {
        Set<String> allowed = new HashSet<>(Arrays.asList(
                context.getPackageName(),
                "com.android.chrome",
                "com.whatsapp",
                "com.sirma.mobile.bible.android", // YouVersion
                // Always reachable: calls, emergency, alarms.
                "com.android.phone",
                "com.android.incallui",
                "com.android.server.telecom",
                "com.android.emergency",
                "com.google.android.apps.safetyhub", // Personal Safety
                "com.google.android.dialer",
                "com.android.contacts",
                "com.android.deskclock",
                "com.google.android.deskclock",
                // Always reachable in the test, so it can be switched off or uninstalled.
                "com.android.settings",
                "com.miui.securitycenter",
                "com.android.systemui"));

        String dialer = context.getSystemService(TelecomManager.class).getDefaultDialerPackage();
        if (dialer != null) allowed.add(dialer);

        String sms = Telephony.Sms.getDefaultSmsPackage(context);
        if (sms != null) allowed.add(sms);

        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo info : context.getPackageManager()
                .queryIntentActivities(home, PackageManager.MATCH_ALL)) {
            allowed.add(info.activityInfo.packageName);
        }

        // Keyboards like Gboard have launcher icons and would otherwise be kicked while typing.
        for (InputMethodInfo info : context.getSystemService(InputMethodManager.class)
                .getEnabledInputMethodList()) {
            allowed.add(info.getPackageName());
        }
        return allowed;
    }
}
