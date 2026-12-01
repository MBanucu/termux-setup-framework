/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The shell wrapper is the only command text the framework builds.
 *
 * <p>It must keep the recipe command in one quoted argument, use a PTY when
 * {@code script(1)} exists and fall back to a plain shell otherwise, and only
 * touch the loopback socket when the host granted INTERNET and a port was
 * opened. These tests run on the JVM; the emulator suite proves the same
 * wrapper against a real Termux.
 */
public final class TermuxCommandTransportTest {

    @Test
    public void withoutAPortTheCommandRunsThroughScriptOrBash() {
        String wrapper = TermuxCommandTransport.wrap("printf 'hello\\n'", 0, false);

        assertTrue(wrapper.contains("script -q -f -e -c"));
        assertTrue(wrapper.contains("bash -lc"));
        assertFalse(wrapper.contains("/dev/tcp"));
    }

    @Test
    public void liveOutputWritesToTheLoopbackSocketAndKeepsReadingIt() {
        String wrapper = TermuxCommandTransport.wrap("cat", 4242, true);

        assertTrue(wrapper.contains("/dev/tcp/127.0.0.1/4242"));
        assertTrue(wrapper.contains("<&3"));
        assertTrue(wrapper.contains("exit ${PIPESTATUS[0]}"));
    }

    @Test
    public void aNonInteractiveCommandDoesNotReadTheSocket() {
        String wrapper = TermuxCommandTransport.wrap("printf 'x'", 4242, false);

        assertTrue(wrapper.contains("< /dev/null"));
        assertFalse(wrapper.contains("<&3"));
    }

    @Test
    public void quotesInTheCommandAreEscaped() {
        String wrapper = TermuxCommandTransport.wrap("printf '%s' \"don't\"", 0, false);

        assertTrue(wrapper.contains("don'\\''t"));
        assertFalse(wrapper.contains("don't"));
    }
}
