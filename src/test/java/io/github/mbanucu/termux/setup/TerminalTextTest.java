/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class TerminalTextTest {

    @Test
    public void addsCarriageReturnsBeforeBareLineFeeds() {
        assertEquals("a\r\nb", TerminalText.forTerminal("a\nb"));
    }

    @Test
    public void preservesExistingCrlf() {
        assertEquals("a\r\nb", TerminalText.forTerminal("a\r\nb"));
    }

    @Test
    public void preservesLoneCarriageReturn() {
        assertEquals("a\rb", TerminalText.forTerminal("a\rb"));
    }

    @Test
    public void convertsALoneLineFeed() {
        assertEquals("\r\n", TerminalText.forTerminal("\n"));
    }

    @Test
    public void keepsAnEmptyString() {
        assertEquals("", TerminalText.forTerminal(""));
    }

    @Test
    public void convertsEveryConsecutiveLineFeed() {
        assertEquals("\r\n\r\n\r\n", TerminalText.forTerminal("\n\n\n"));
    }

    @Test
    public void leavesOtherControlCharactersAlone() {
        assertEquals("\u001B[32mok\u001B[0m\r\n\tnext",
                TerminalText.forTerminal("\u001B[32mok\u001B[0m\n\tnext"));
    }
}
