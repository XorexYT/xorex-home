package com.gathin.tvhome;

import java.util.Locale;

/** Which apps answering Home are launchers a viewer uses, apart from Android so it can be tested. */
final class HomeRules {
    private HomeRules() {}

    /** Not this app, a settings fallback, the setup wizard or a factory-test screen. */
    static boolean isRealLauncher(String pkg, String activity, String self) {
        if (pkg == null || pkg.equals(self) || "android".equals(pkg)) return false;
        if (activity != null && activity.endsWith("FallbackHome")) return false;
        String lower = pkg.toLowerCase(Locale.ROOT);
        return !lower.contains("factory")
                && !pkg.equals("com.google.android.tungsten.setupwraith")
                && !pkg.equals("com.android.tv.settings")
                && !pkg.equals("com.android.settings")
                && !pkg.equals("com.android.provision");
    }

    /**
     * Whether the app answering a settings action shows a real screen. Android TV ships placeholders for pages it does
     * not have: frameworkpackagestubs for Accessibility, and the phone-style role screen for default home.
     */
    static boolean opensRealScreen(String pkg, String activity, boolean tv) {
        if (pkg == null) return false;
        if (pkg.contains("frameworkpackagestubs")) return false;
        if (activity != null && (activity.contains("Stub") || activity.contains("CTSDummy"))) return false;
        return !tv || !(pkg.contains("permissioncontroller") || pkg.contains("packageinstaller"));
    }

    /** PINs are 4 to 8 digits. */
    static boolean validPin(String pin) {
        return pin != null && pin.matches("[0-9]{4,8}");
    }
}
