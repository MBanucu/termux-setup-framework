/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class SetupVersionTextTest {

    @Test
    public void appVersionFormatsNameAndCode() {
        assertEquals("1.2.3 (42)", SetupVersionText.appVersion("1.2.3", 42L));
    }

    @Test
    public void appVersionKeepsTheKnownPartWhenTheOtherIsUnknown() {
        assertEquals("1.2.3 (unknown)", SetupVersionText.appVersion("1.2.3", -1L));
        assertEquals("unknown (42)", SetupVersionText.appVersion(" ", 42L));
    }

    @Test
    public void appVersionUsesUnknownWhenBothPartsAreMissing() {
        assertEquals(SetupVersionText.UNKNOWN, SetupVersionText.appVersion(null, -1L));
    }

    @Test
    public void appVersionWithBuildSpellsOutTheVersionCode() {
        assertEquals("1.2.3 \u00b7 build 42",
                SetupVersionText.appVersionWithBuild("1.2.3", 42L));
        assertEquals("1.2.3 \u00b7 build unknown",
                SetupVersionText.appVersionWithBuild("1.2.3", -1L));
        assertEquals("unknown \u00b7 build 42",
                SetupVersionText.appVersionWithBuild(" ", 42L));
        assertEquals(SetupVersionText.UNKNOWN,
                SetupVersionText.appVersionWithBuild(null, -1L));
    }

    @Test
    public void frameworkVersionUsesUnknownForBlankValues() {
        assertEquals(SetupVersionText.UNKNOWN, SetupVersionText.frameworkVersion(null));
        assertEquals(SetupVersionText.UNKNOWN, SetupVersionText.frameworkVersion("  "));
        assertEquals("0.2.1", SetupVersionText.frameworkVersion(" 0.2.1 "));
    }

    @Test
    public void supportBlockFormatsEveryLine() {
        String block = SetupVersionText.supportBlock(
                "Setup test", "1.2.3", 42L, "0.2.1", "synthetic-minimal", 35);
        assertEquals(
                "App: Setup test 1.2.3 (42)\n"
                        + "Framework: 0.2.1\n"
                        + "Recipe: synthetic-minimal\n"
                        + "Android API: 35",
                block);
    }

    @Test
    public void supportBlockUsesUnknownForEmptyValues() {
        String block = SetupVersionText.supportBlock(
                " ", null, -1L, "", " ", 0);
        assertEquals(
                "App: unknown\n"
                        + "Framework: unknown\n"
                        + "Recipe: unknown\n"
                        + "Android API: unknown",
                block);
    }
}
