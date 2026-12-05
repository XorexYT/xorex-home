package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HomeRulesTest {
    private static final String SELF = "com.xorex.home";

    @Test
    public void stockLaunchersCount() {
        assertTrue(HomeRules.isRealLauncher("com.google.android.tvlauncher", "com.google.android.tvlauncher.MainActivity", SELF));
        assertTrue(HomeRules.isRealLauncher("com.google.android.apps.tv.launcherx", "x.Home", SELF));
    }

    @Test
    public void placeholdersAndThisAppDoNot() {
        assertFalse(HomeRules.isRealLauncher(SELF, "x.MainActivity", SELF));
        assertFalse(HomeRules.isRealLauncher("android", "com.android.internal.app.ResolverActivity", SELF));
        assertFalse(HomeRules.isRealLauncher("com.tcl.keycustomfunctionservice", "x.FallbackHome", SELF));
        assertFalse(HomeRules.isRealLauncher("com.android.tv.settings", "x.Other", SELF));
        assertFalse(HomeRules.isRealLauncher("com.google.android.tungsten.setupwraith", "x.RecoveryActivity", SELF));
        assertFalse(HomeRules.isRealLauncher("com.duokan.factorytest", "x.FactoryLauncher", SELF));
    }

    @Test
    public void placeholderSettingsScreensAreNotReal() {
        assertFalse(HomeRules.opensRealScreen("com.google.android.tv.frameworkpackagestubs", "x.Stubs$SettingsStub", true));
        assertFalse(HomeRules.opensRealScreen("com.google.android.permissioncontroller", "x.HomeSettingsActivity", true));
        assertFalse(HomeRules.opensRealScreen("com.amazon.tv.settings", "x.CTSDummyActivity", true));
        assertFalse(HomeRules.opensRealScreen(null, null, true));
        assertTrue(HomeRules.opensRealScreen("com.android.tv.settings", "x.MainSettings", true));
        assertTrue(HomeRules.opensRealScreen("com.google.android.permissioncontroller", "x.HomeSettingsActivity", false));
    }

    @Test
    public void pinsAreFourToEightDigits() {
        assertTrue(HomeRules.validPin("0119"));
        assertTrue(HomeRules.validPin("12345678"));
        assertFalse(HomeRules.validPin("123"));
        assertFalse(HomeRules.validPin("123456789"));
        assertFalse(HomeRules.validPin("12a4"));
        assertFalse(HomeRules.validPin(null));
    }
}
