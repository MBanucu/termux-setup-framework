/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/**
 * Checks the host readiness value without an Android runtime.
 *
 * <p>The type must reject a check the card could not render and must keep the
 * host's actions in order while dropping the entries it cannot draw.
 */
public final class SetupHostCheckTest {

    @Test
    public void validCheckExposesItsValues() {
        SetupHostAction recheck = SetupHostAction.of("adb-recheck", "Recheck", () -> {
        });

        SetupHostCheck check = new SetupHostCheck("adb", "ADB",
                SetupHostCheck.State.ATTENTION, "adb is not reachable",
                Collections.singletonList(recheck));

        assertEquals("adb", check.id());
        assertEquals("ADB", check.label());
        assertEquals(SetupHostCheck.State.ATTENTION, check.state());
        assertEquals("adb is not reachable", check.detail());
        assertEquals(Collections.singletonList(recheck), check.actions());
        assertSame(recheck, check.actions().get(0));
    }

    @Test
    public void detailIsOptionalAndBlankBecomesNull() {
        SetupHostCheck withoutDetail = SetupHostCheck.of(
                "adb", "ADB", SetupHostCheck.State.UNKNOWN, null);
        SetupHostCheck blankDetail = SetupHostCheck.of(
                "adb", "ADB", SetupHostCheck.State.UNKNOWN, "  ");

        assertNull(withoutDetail.detail());
        assertNull(blankDetail.detail());
        assertTrue(withoutDetail.actions().isEmpty());
    }

    @Test
    public void nullActionsBecomeAnEmptyList() {
        SetupHostCheck check = new SetupHostCheck(
                "adb", "ADB", SetupHostCheck.State.OK, "Connected", null);

        assertTrue(check.actions().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> check.actions().add(null));
    }

    @Test
    public void nullActionEntriesAreDroppedAndOrderIsKept() {
        SetupHostAction first = SetupHostAction.of("first", "First", () -> {
        });
        SetupHostAction second = SetupHostAction.of("second", "Second", () -> {
        });
        List<SetupHostAction> actions = new ArrayList<>(Arrays.asList(null, first, null, second));

        SetupHostCheck check = new SetupHostCheck(
                "adb", "ADB", SetupHostCheck.State.OK, "Connected", actions);

        assertEquals(Arrays.asList(first, second), check.actions());
    }

    @Test
    public void withoutTileKeepsTheValuesAndDropsOnlyTheTile() {
        SetupHostCheck check = SetupHostCheck.of(
                "adb", "ADB", SetupHostCheck.State.OK, "Connected");

        assertTrue(check.showsTile());
        SetupHostCheck row = check.withoutTile();
        assertFalse(row.showsTile());
        assertEquals("adb", row.id());
        assertEquals("ADB", row.label());
        assertEquals(SetupHostCheck.State.OK, row.state());
        assertEquals("Connected", row.detail());
        assertTrue(row.actions().isEmpty());
    }

    @Test
    public void blankIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                null, "ADB", SetupHostCheck.State.OK, null));
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "", "ADB", SetupHostCheck.State.OK, null));
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "  ", "ADB", SetupHostCheck.State.OK, null));
    }

    @Test
    public void blankLabelIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "adb", null, SetupHostCheck.State.OK, null));
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "adb", "", SetupHostCheck.State.OK, null));
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "adb", "  ", SetupHostCheck.State.OK, null));
    }

    @Test
    public void nullStateIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> SetupHostCheck.of(
                "adb", "ADB", null, null));
    }
}
