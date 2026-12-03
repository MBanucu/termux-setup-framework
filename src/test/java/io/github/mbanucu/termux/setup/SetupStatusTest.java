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

public final class SetupStatusTest {

    @Test
    public void installedFactoryKeepsEveryField() {
        SetupStatus status =
                SetupStatus.installed("1.2.3", "installed", "ready", "raw", 1234L);
        assertTrue(status.installed());
        assertEquals("1.2.3", status.version());
        assertEquals("installed", status.packageState());
        assertEquals("ready", status.runtimeState());
        assertNull(status.lastError());
        assertEquals("raw", status.rawOutput());
        assertEquals(1234L, status.checkedAtEpochMillis());
    }

    @Test
    public void failedFactoryIsNotInstalled() {
        SetupStatus status = SetupStatus.failed("not found", "output", 99L);
        assertFalse(status.installed());
        assertNull(status.version());
        assertNull(status.packageState());
        assertNull(status.runtimeState());
        assertEquals("not found", status.lastError());
        assertEquals("output", status.rawOutput());
        assertEquals(99L, status.checkedAtEpochMillis());
    }

    @Test
    public void nullRawOutputBecomesEmpty() {
        SetupStatus status = new SetupStatus(false, null, null, null, null, null, 0L);
        assertEquals("", status.rawOutput());
    }

    @Test
    public void valueEqualityIncludesTheCheckTime() {
        SetupStatus first = SetupStatus.installed("1", "ok", "ok", "raw", 10L);
        SetupStatus same = SetupStatus.installed("1", "ok", "ok", "raw", 10L);
        SetupStatus later = SetupStatus.installed("1", "ok", "ok", "raw", 11L);
        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertFalse(first.equals(later));
    }

    @Test
    public void parserBuildsTheSyntheticRecipeStatus() {
        SetupStatus status =
                SetupStatusParser.parse(SyntheticSetupAgent.CHECK_OUTPUT, 42L);
        assertTrue(status.installed());
        assertEquals("1.2.3", status.version());
        assertEquals("installed", status.packageState());
        assertEquals("ready", status.runtimeState());
        assertNull(status.lastError());
        assertEquals(42L, status.checkedAtEpochMillis());
    }

    @Test
    public void statusIsFreshAtTheStaleBoundary() {
        SetupStatus status = SetupStatus.installed("1", "ok", "ok", "raw", 1_000L);

        assertFalse(status.isStale(1_000L + SetupStatus.STALE_AFTER_MILLIS));
        assertTrue(status.isStale(1_001L + SetupStatus.STALE_AFTER_MILLIS));
    }

    @Test
    public void earlierClockIsNotStale() {
        SetupStatus status = SetupStatus.installed("1", "ok", "ok", "raw", 5_000L);

        assertFalse(status.isStale(4_999L));
    }
}
