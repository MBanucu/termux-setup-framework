/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.junit.Test;

public final class SetupPipelineTest {

    private static final long NOW = 1000L;

    @Test
    public void beforeAnythingRunsEveryFactIsUnknownOrPending() {
        SetupPipeline pipeline = SetupPipeline.from(null, null, null);

        assertEquals(SetupPipeline.State.UNKNOWN, pipeline.overall());
        assertEquals(0L, pipeline.durationMillis());
        assertEquals(5, pipeline.steps().size());
        assertStep(pipeline, SetupPipeline.STEP_TERMUX,
                SetupPipeline.State.UNKNOWN, -1L);
        assertStep(pipeline, SetupPipeline.STEP_PERMISSION,
                SetupPipeline.State.UNKNOWN, -1L);
        assertStep(pipeline, SetupPipeline.STEP_ALLOW_EXTERNAL_APPS,
                SetupPipeline.State.UNKNOWN, -1L);
        assertStep(pipeline, SetupPipeline.STEP_INSTALL,
                SetupPipeline.State.PENDING, -1L);
        assertStep(pipeline, SetupPipeline.STEP_VERIFY,
                SetupPipeline.State.PENDING, -1L);
    }

    @Test
    public void readyTermuxAndAnInstalledStatusSucceedWithoutCommands() {
        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                installedStatus(), Collections.emptyMap());

        assertEquals(SetupPipeline.State.SUCCESS, pipeline.overall());
        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_TERMUX).state());
        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_PERMISSION).state());
        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_ALLOW_EXTERNAL_APPS).state());
        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_INSTALL).state());
        assertEquals("Already installed.",
                pipeline.step(SetupPipeline.STEP_INSTALL).detail());
        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_VERIFY).state());
        assertTrue(pipeline.step(SetupPipeline.STEP_VERIFY).detail()
                .contains("Version 1.2.3"));
        assertEquals(0L, pipeline.durationMillis());
    }

    @Test
    public void unknownAllowExternalAppsDoesNotHideAnInstalledAgent() {
        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.UNKNOWN),
                installedStatus(), Collections.emptyMap());

        assertEquals(SetupPipeline.State.UNKNOWN,
                pipeline.step(SetupPipeline.STEP_ALLOW_EXTERNAL_APPS).state());
        assertEquals(SetupPipeline.State.SUCCESS, pipeline.overall());
        assertNotNull(pipeline.step(SetupPipeline.STEP_ALLOW_EXTERNAL_APPS).detail());
    }

    @Test
    public void aMissingPrerequisiteFailsTheRun() {
        SetupPipeline pipeline = SetupPipeline.from(
                report(false, false, TermuxPreflight.AllowExternalApps.UNKNOWN),
                null, Collections.emptyMap());

        assertEquals(SetupPipeline.State.FAILURE,
                pipeline.step(SetupPipeline.STEP_TERMUX).state());
        assertEquals(SetupPipeline.State.FAILURE, pipeline.overall());
        assertFalse(pipeline.step(SetupPipeline.STEP_TERMUX).detail().isEmpty());
    }

    @Test
    public void aRunningInstallRunsAndHasNoDurationYet() {
        Map<Command.Purpose, CommandRun> runs = new EnumMap<>(Command.Purpose.class);
        Command install = Command.install("test-agent install", "Install", "Install it");
        runs.put(Command.Purpose.INSTALL, CommandRun.started(install, NOW));

        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                null, runs);

        assertEquals(SetupPipeline.State.RUNNING,
                pipeline.step(SetupPipeline.STEP_INSTALL).state());
        assertEquals(-1L, pipeline.step(SetupPipeline.STEP_INSTALL).durationMillis());
        assertEquals(SetupPipeline.State.RUNNING, pipeline.overall());
    }

    @Test
    public void aFinishedInstallRecordsItsDuration() {
        Map<Command.Purpose, CommandRun> runs = new EnumMap<>(Command.Purpose.class);
        Command install = Command.install("test-agent install", "Install", "Install it");
        runs.put(Command.Purpose.INSTALL, CommandRun.finished(install, NOW,
                new CommandResult(0, "", "", null, false, NOW + 4000L)));

        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                installedStatus(), runs);

        assertEquals(SetupPipeline.State.SUCCESS,
                pipeline.step(SetupPipeline.STEP_INSTALL).state());
        assertEquals(4000L, pipeline.step(SetupPipeline.STEP_INSTALL).durationMillis());
        assertEquals(4000L, pipeline.durationMillis());
        assertEquals(SetupPipeline.State.SUCCESS, pipeline.overall());
    }

    @Test
    public void aFailedCommandFailsTheRunAndKeepsItsExplanation() {
        Map<Command.Purpose, CommandRun> runs = new EnumMap<>(Command.Purpose.class);
        Command install = Command.install("test-agent install", "Install", "Install it");
        runs.put(Command.Purpose.INSTALL, CommandRun.finished(install, NOW,
                new CommandResult(2, "", "boom", null, false, NOW + 1500L)));

        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                null, runs);

        SetupPipeline.Step step = pipeline.step(SetupPipeline.STEP_INSTALL);
        assertEquals(SetupPipeline.State.FAILURE, step.state());
        assertTrue(step.detail().contains("boom"));
        assertEquals(1500L, step.durationMillis());
        assertEquals(SetupPipeline.State.FAILURE, pipeline.overall());
    }

    @Test
    public void aFinishedCheckUsesTheParsedStatus() {
        Map<Command.Purpose, CommandRun> runs = new EnumMap<>(Command.Purpose.class);
        Command check = Command.check("test-agent --check", "Check", "Check it");
        runs.put(Command.Purpose.CHECK, CommandRun.finished(check, NOW,
                new CommandResult(0, "SETUP_INSTALLED=true", "", null, false,
                        NOW + 2000L)));

        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                installedStatus(), runs);

        SetupPipeline.Step step = pipeline.step(SetupPipeline.STEP_VERIFY);
        assertEquals(SetupPipeline.State.SUCCESS, step.state());
        assertEquals(2000L, step.durationMillis());
        assertEquals(SetupPipeline.State.SUCCESS, pipeline.overall());
    }

    @Test
    public void aCheckThatFindsNoInstallationFailsVerification() {
        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                SetupStatus.failed("not installed", "", NOW), Collections.emptyMap());

        SetupPipeline.Step step = pipeline.step(SetupPipeline.STEP_VERIFY);
        assertEquals(SetupPipeline.State.FAILURE, step.state());
        assertTrue(step.detail().contains("not installed"));
        assertEquals(SetupPipeline.State.FAILURE, pipeline.overall());
    }

    @Test
    public void anAbandonedInstallIsInterruptedNotRunning() {
        Map<Command.Purpose, CommandRun> runs = new EnumMap<>(Command.Purpose.class);
        Command install = Command.install("test-agent install", "Install", "Install it");
        runs.put(Command.Purpose.INSTALL,
                CommandRun.started(install, NOW).abandoned());

        SetupPipeline pipeline = SetupPipeline.from(
                report(true, true, TermuxPreflight.AllowExternalApps.ALLOWED),
                null, runs);

        assertEquals(SetupPipeline.State.INTERRUPTED,
                pipeline.step(SetupPipeline.STEP_INSTALL).state());
        assertEquals(SetupPipeline.State.INTERRUPTED, pipeline.overall());
    }

    @Test
    public void anUnknownStepIdHasNoStep() {
        SetupPipeline pipeline = SetupPipeline.from(null, null, null);
        assertNull(pipeline.step("missing"));
        assertNull(pipeline.step(null));
    }

    private static void assertStep(SetupPipeline pipeline, String id,
            SetupPipeline.State state, long durationMillis) {
        SetupPipeline.Step step = pipeline.step(id);
        assertNotNull(step);
        assertEquals(state, step.state());
        assertEquals(durationMillis, step.durationMillis());
    }

    private static SetupStatus installedStatus() {
        return SetupStatus.installed("1.2.3", "installed", "ready", "", NOW);
    }

    private static TermuxPreflight.Report report(boolean termux, boolean permission,
            TermuxPreflight.AllowExternalApps external) {
        TermuxPreflight preflight = new TermuxPreflight(new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return termux;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                return permission;
            }

            @Override
            public TermuxPreflight.AllowExternalApps allowExternalApps() {
                return external;
            }
        });
        return preflight.check();
    }
}
