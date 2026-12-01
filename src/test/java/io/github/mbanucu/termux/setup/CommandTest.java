/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class CommandTest {

    @Test
    public void factoriesKeepThePurposeAndInteractiveFlag() {
        Command install = Command.install("agent install", "Install", "Install the agent");
        Command check = Command.check("agent check", "Check", "Check the agent");
        Command open = Command.open("agent", "Agent", "Open the agent");
        Command uninstall = Command.uninstall("agent uninstall", "Remove", "Remove the agent");

        assertEquals(Command.Purpose.INSTALL, install.purpose());
        assertEquals(Command.Purpose.CHECK, check.purpose());
        assertEquals(Command.Purpose.OPEN, open.purpose());
        assertEquals(Command.Purpose.UNINSTALL, uninstall.purpose());
        assertFalse(install.interactive());
        assertFalse(check.interactive());
        assertTrue(open.interactive());
        assertFalse(uninstall.interactive());
    }

    @Test
    public void aBlankCommandIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> Command.install(" ", "Install", "Install the agent"));
    }
}
