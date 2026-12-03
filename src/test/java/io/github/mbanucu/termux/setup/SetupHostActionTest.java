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

import org.junit.Test;

/**
 * Checks the host-action value without an Android runtime.
 *
 * <p>The type must reject an action the screen could not render safely and must
 * keep the optional description distinct from the visible label.
 */
public final class SetupHostActionTest {

    @Test
    public void validActionExposesItsValues() {
        Runnable runnable = () -> {
        };

        SetupHostAction action = SetupHostAction.of(
                "open-agent", "Open agent", "Opens the agent", runnable);

        assertEquals("open-agent", action.id());
        assertEquals("Open agent", action.label());
        assertEquals("Opens the agent", action.description());
        assertSame(runnable, action.action());
    }

    @Test
    public void descriptionIsOptional() {
        SetupHostAction action = SetupHostAction.of("open-agent", "Open agent", () -> {
        });

        assertNull(action.description());
    }

    @Test
    public void blankDescriptionBecomesNull() {
        SetupHostAction action = new SetupHostAction(
                "open-agent", "Open agent", "  ", () -> {
                });

        assertNull(action.description());
    }

    @Test
    public void blankIdIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of(null, "Open agent", () -> {
                }));
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("", "Open agent", () -> {
                }));
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("  ", "Open agent", () -> {
                }));
    }

    @Test
    public void blankLabelIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("open-agent", null, () -> {
                }));
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("open-agent", "", () -> {
                }));
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("open-agent", "  ", () -> {
                }));
    }

    @Test
    public void nullActionIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("open-agent", "Open agent", null));
        assertThrows(IllegalArgumentException.class,
                () -> new SetupHostAction("open-agent", "Open agent", "Open it", null));
    }

    @Test
    public void actionIsEnabledByDefaultForEveryStatus() {
        SetupHostAction action = SetupHostAction.of("open-agent", "Open agent", () -> {
        });

        assertTrue(action.isEnabled(null));
        assertTrue(action.isEnabled(SetupStatus.failed("missing", "", 1L)));
        assertTrue(action.isEnabled(SetupStatus.installed("1", "ok", "ok", "", 1L)));
    }

    @Test
    public void enabledWhenGatesTheActionOnTheParsedStatus() {
        Runnable runnable = () -> {
        };
        SetupHostAction gated = SetupHostAction.of(
                "open-agent", "Open agent", "Opens the agent", runnable)
                .enabledWhen(status -> status != null && status.installed());

        assertFalse(gated.isEnabled(null));
        assertFalse(gated.isEnabled(SetupStatus.failed("missing", "", 1L)));
        assertTrue(gated.isEnabled(SetupStatus.installed("1", "ok", "ok", "", 1L)));
        assertEquals("open-agent", gated.id());
        assertEquals("Open agent", gated.label());
        assertEquals("Opens the agent", gated.description());
        assertSame(runnable, gated.action());
    }

    @Test
    public void nullEnabledPredicateIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SetupHostAction.of("open-agent", "Open agent", () -> {
                }).enabledWhen(null));
        assertThrows(IllegalArgumentException.class,
                () -> new SetupHostAction(
                        "open-agent", "Open agent", "Open it", () -> {
                        }, null));
    }
}
