package local.selfdisc.app;

import java.util.Set;

/** The complete list of what is allowed, and when. */
final class Policy {
    static final String YOUVERSION = "com.sirma.mobile.bible.android";
    static final String CHROME = "com.android.chrome";
    static final String WHATSAPP = "com.whatsapp";

    static final Set<String> ALWAYS = Set.of(
            // Calls and emergencies
            "com.android.phone",
            "com.android.incallui",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
            "com.google.android.dialer",
            "com.android.contacts",
            // Alarms
            "com.android.deskclock",
            "com.google.android.deskclock",
            // The off switch
            "com.android.settings",
            "com.miui.securitycenter",
            "com.android.systemui");

    private Policy() {}

    /**
     * @param device    this app, default phone and SMS apps, home screen, keyboards
     * @param picked    apps the user marked as essential
     * @param cameras   camera apps, allowed only while a proof photo is being taken
     */
    static boolean allows(Flow.Phase phase, String app, Set<String> device, Set<String> picked,
                          Set<String> cameras, boolean takingPhoto) {
        if (phase == Flow.Phase.IDLE || phase == Flow.Phase.DONE) return true;
        if (ALWAYS.contains(app) || device.contains(app) || picked.contains(app)) return true;
        if (takingPhoto && cameras.contains(app)) return true;
        if (phase == Flow.Phase.BIBLE) return app.equals(YOUVERSION);
        if (phase == Flow.Phase.WORK) {
            return app.equals(YOUVERSION) || app.equals(CHROME) || app.equals(WHATSAPP);
        }
        return false;
    }
}
