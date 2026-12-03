/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class SetupStatusParserTest {

    @Test
    public void parsesTheDocumentedKeys() {
        String output = "installing...\n"
                + "SETUP_INSTALLED=true\n"
                + "SETUP_VERSION=0.9.1\n"
                + "SETUP_PACKAGE=installed\n"
                + "SETUP_RUNTIME=ready\n";
        SetupStatus status = SetupStatusParser.parse(output, 7L);
        assertTrue(status.installed());
        assertEquals("0.9.1", status.version());
        assertEquals("installed", status.packageState());
        assertEquals("ready", status.runtimeState());
        assertNull(status.lastError());
        assertEquals(output, status.rawOutput());
        assertEquals(7L, status.checkedAtEpochMillis());
    }

    @Test
    public void missingInstalledKeyMeansNotInstalled() {
        SetupStatus status =
                SetupStatusParser.parse("SETUP_VERSION=0.9.1\n", 1L);
        assertFalse(status.installed());
    }

    @Test
    public void falseAndUnknownValuesMeanNotInstalled() {
        assertFalse(SetupStatusParser.parse("SETUP_INSTALLED=false\n", 1L).installed());
        assertFalse(SetupStatusParser.parse("SETUP_INSTALLED=maybe\n", 1L).installed());
        assertFalse(SetupStatusParser.parse("", 1L).installed());
        assertFalse(SetupStatusParser.parse(null, 1L).installed());
    }

    @Test
    public void acceptsTheShellFriendlyTruthyValues() {
        assertTrue(SetupStatusParser.parse("SETUP_INSTALLED=yes\n", 1L).installed());
        assertTrue(SetupStatusParser.parse("SETUP_INSTALLED=1\n", 1L).installed());
        assertTrue(SetupStatusParser.parse("SETUP_INSTALLED=TRUE\n", 1L).installed());
    }

    @Test
    public void emptyValuesBecomeNull() {
        SetupStatus status = SetupStatusParser.parse(
                "SETUP_INSTALLED=true\n"
                        + "SETUP_VERSION=\n"
                        + "SETUP_PACKAGE=\n"
                        + "SETUP_RUNTIME=\n"
                        + "SETUP_ERROR=\n",
                1L);
        assertNull(status.version());
        assertNull(status.packageState());
        assertNull(status.runtimeState());
        assertNull(status.lastError());
    }

    @Test
    public void parsesAnErrorLine() {
        SetupStatus status = SetupStatusParser.parse(
                "SETUP_INSTALLED=false\nSETUP_ERROR=network unreachable\n", 1L);
        assertFalse(status.installed());
        assertEquals("network unreachable", status.lastError());
    }

    @Test
    public void ignoresAnsiEscapesAndCarriageReturns() {
        SetupStatus status = SetupStatusParser.parse(
                "\u001B[32mSETUP_INSTALLED=true\u001B[0m\r\n"
                        + "SETUP_VERSION=2.0.0\r\n",
                1L);
        assertTrue(status.installed());
        assertEquals("2.0.0", status.version());
    }

    @Test
    public void unknownLinesStayInTheRawOutput() {
        String output = "checking...\nSETUP_INSTALLED=true\nnotice=ignored\n";
        SetupStatus status = SetupStatusParser.parse(output, 1L);
        assertEquals(output, status.rawOutput());
    }

    @Test
    public void statusOnlyAcceptsRecognizedKeysAndAnsiOrBlankLines() {
        assertTrue(SetupStatusParser.isStatusOnly(
                "SETUP_INSTALLED=true\n"
                        + "SETUP_VERSION=1.2.3\n"
                        + "SETUP_PACKAGE=installed\n"
                        + "SETUP_RUNTIME=ready\n"));
        assertTrue(SetupStatusParser.isStatusOnly(
                "\u001B[32mSETUP_INSTALLED=true\u001B[0m\r\n\r\n"));
        assertTrue(SetupStatusParser.isStatusOnly("SETUP_INSTALLED=false\n"));
    }

    @Test
    public void statusOnlyRejectsAnythingTheStatusCardCannotShow() {
        assertFalse(SetupStatusParser.isStatusOnly(null));
        assertFalse(SetupStatusParser.isStatusOnly(""));
        assertFalse(SetupStatusParser.isStatusOnly("\n \r\n"));
        assertFalse(SetupStatusParser.isStatusOnly(
                "checking...\nSETUP_INSTALLED=true\n"));
        assertFalse(SetupStatusParser.isStatusOnly(
                "SETUP_INSTALLED=true\nnotice=ignored\n"));
        assertFalse(SetupStatusParser.isStatusOnly("SETUP_INSTALLED\n"));
    }
}
