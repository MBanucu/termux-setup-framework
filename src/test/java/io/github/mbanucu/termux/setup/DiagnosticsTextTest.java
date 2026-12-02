/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class DiagnosticsTextTest {

    private static final String CHECK_LABEL = "Check output";
    private static final String COMMAND_LABEL = "Last command output";

    @Test
    public void identicalCheckAndCommandOutputAppearOnce() {
        assertEquals("SETUP_INSTALLED=true\r\n",
                text("SETUP_INSTALLED=true\n", "SETUP_INSTALLED=true\r\n"));
    }

    @Test
    public void distinctOutputsAreLabelledInOneTranscript() {
        assertEquals("Check output\r\n"
                        + "SETUP_INSTALLED=true\r\n"
                        + "\r\n"
                        + "Last command output\r\n"
                        + "synthetic open\r\n",
                text("SETUP_INSTALLED=true\n", "synthetic open\r\n"));
    }

    @Test
    public void onlyCheckOutputNeedsNoLabel() {
        assertEquals("SETUP_INSTALLED=true\r\n",
                text("SETUP_INSTALLED=true\n", ""));
    }

    @Test
    public void onlyCommandOutputNeedsNoLabel() {
        assertEquals("synthetic open\r\n",
                text("", "synthetic open\r\n"));
    }

    @Test
    public void keepsCarriageReturnProgressFromTheCommandTranscript() {
        assertEquals("progress 50%\rprogress Done\r\n",
                text("", "progress 50%\rprogress Done\n"));
    }

    @Test
    public void missingTranscriptsProduceNoText() {
        assertEquals("", text(null, null));
    }

    private static String text(CharSequence check, CharSequence command) {
        return DiagnosticsText.forTerminal(check, command, CHECK_LABEL, COMMAND_LABEL);
    }
}
