/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class ResultTextTest {

    @Test
    public void streamedBufferWinsOverANonEmptyBundle() {
        CommandResult result = result("bundle output\n", true);

        assertEquals("live output\r\n",
                ResultText.forDisplay(result, "live output\n"));
    }

    @Test
    public void bundleIsTheFallbackWhenNothingWasStreamed() {
        CommandResult result = result("bundle output\n", false);

        assertEquals("bundle output\r\n",
                ResultText.forDisplay(result, "stale live output\n"));
    }

    @Test
    public void emptyStreamedBufferFallsBackToTheBundle() {
        CommandResult result = result("bundle output\n", true);

        assertEquals("bundle output\r\n",
                ResultText.forDisplay(result, new StringBuilder()));
    }

    @Test
    public void normalizesBareLineFeedsFromTheStreamedBuffer() {
        CommandResult result = result("bundle\n", true);

        assertEquals("first\r\nsecond\r\nthird",
                ResultText.forDisplay(result, "first\nsecond\nthird"));
    }

    @Test
    public void keepsCarriageReturnProgressFromTheStreamedBuffer() {
        CommandResult result = result("progress 50%\nprogress Done\n", true);

        assertEquals("progress 50%\rprogress Done\r\n",
                ResultText.forDisplay(result, "progress 50%\rprogress Done\n"));
    }

    @Test
    public void copyUsesTheLogicalBundleEvenWhenTheStreamWins() {
        CommandResult result = result("logical bundle\n", true);

        assertEquals("logical bundle\n",
                ResultText.forCopy(result, "\u001B[32mraw stream\u001B[0m\r\n"));
    }

    @Test
    public void copyFallsBackToTheStreamWhenTheBundleIsEmpty() {
        CommandResult result = result("", true);

        assertEquals("live output\r\n",
                ResultText.forCopy(result, "live output\n"));
    }

    @Test
    public void missingResultProducesNoText() {
        assertEquals("", ResultText.forDisplay(null, "live output\n"));
        assertEquals("", ResultText.forCopy(null, "live output\n"));
    }

    private static CommandResult result(String output, boolean streamed) {
        return new CommandResult(0, output, "", null, streamed, 1L);
    }
}
