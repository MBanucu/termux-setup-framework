/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.mbanucu.termux.TermuxContract;
import io.github.mbanucu.termux.TermuxResult;
import org.junit.Test;

public final class TermuxResultAdapterTest {

    @Test
    public void successCarriesBothStreamsAndExitCode() {
        TermuxResult result = TermuxResult.parse("/data/data/com.termux/files/usr/bin/bash",
                "out\n", "err\n", 0, TermuxContract.ERR_OK, "", 1L);

        CommandResult adapted = TermuxResultAdapter.adapt(result, true, 42L);

        assertTrue(adapted.success());
        assertEquals(0, adapted.exitCode());
        assertEquals("out\n", adapted.stdout());
        assertEquals("err\n", adapted.stderr());
        assertNull(adapted.error());
        assertTrue(adapted.streamed());
        assertEquals(42L, adapted.finishedAtEpochMillis());
    }

    @Test
    public void nonZeroExitIsAFailedResult() {
        TermuxResult result = TermuxResult.parse("bash", "out", "", 7,
                TermuxContract.ERR_OK, "", 1L);

        CommandResult adapted = TermuxResultAdapter.adapt(result, false, 2L);

        assertFalse(adapted.success());
        assertEquals(7, adapted.exitCode());
        assertNull(adapted.error());
        assertFalse(adapted.streamed());
    }

    @Test
    public void termuxErrorKeepsItsMessage() {
        TermuxResult result = TermuxResult.parse("bash", "", "", null, 0,
                "RUN_COMMAND permission denied", 1L);

        CommandResult adapted = TermuxResultAdapter.adapt(result, false, 2L);

        assertFalse(adapted.success());
        assertEquals(-1, adapted.exitCode());
        assertEquals("RUN_COMMAND permission denied", adapted.error());
    }

    @Test
    public void missingExitCodeWithoutTermuxErrorIsExplained() {
        TermuxResult result = TermuxResult.parse("bash", "", "", null,
                TermuxContract.ERR_OK, "", 1L);

        CommandResult adapted = TermuxResultAdapter.adapt(result, false, 2L);

        assertFalse(adapted.success());
        assertEquals(-1, adapted.exitCode());
        assertTrue(adapted.error().contains("exit code"));
    }

    @Test
    public void nullResultBecomesAFailure() {
        CommandResult adapted = TermuxResultAdapter.adapt(null, false, 3L);

        assertFalse(adapted.success());
        assertTrue(adapted.error().contains("no result"));
        assertEquals(3L, adapted.finishedAtEpochMillis());
    }
}
