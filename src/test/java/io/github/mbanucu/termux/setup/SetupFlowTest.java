/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public final class SetupFlowTest {

    private static final long NOW = 4242L;

    @Test
    public void startRunsPreflightAndReachesHome() {
        FakeProbes probes = new FakeProbes();
        SetupFlow flow = flow(new TestAgent(), probes, new FakeTransport());

        assertTrue(flow.start());
        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertTrue(flow.snapshot().preflight().canRunCommands());
        assertFalse(flow.start());
    }

    @Test
    public void invalidRecipeIsRefusedBeforeTheFirstScreen() {
        TestAgent destructiveWithoutPurge = new TestAgent()
                .capabilities(Set.of())
                .uninstallOptions(List.of(UninstallOption.destructive(
                        "purge", "Purge", "Delete everything", "test-agent purge")));

        assertThrows(SetupValidationException.class,
                () -> flow(destructiveWithoutPurge, new FakeProbes(), new FakeTransport()));

        TestAgent blankInstall = new TestAgent().installCommand(" ");
        assertThrows(SetupValidationException.class,
                () -> flow(blankInstall, new FakeProbes(), new FakeTransport()));
    }

    @Test
    public void consentIsRequiredBeforeInstall() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();

        assertFalse(flow.confirmInstall());
        assertTrue(transport.sent.isEmpty());

        assertTrue(flow.requestInstall());
        assertEquals(SetupFlow.Stage.CONSENT, flow.snapshot().stage());
        assertEquals("test-agent install",
                flow.snapshot().consent().commandPreview());

        assertTrue(flow.confirmInstall());
        assertEquals(SetupFlow.Stage.RUNNING, flow.snapshot().stage());
        assertEquals(1, transport.sent.size());
        assertEquals(Command.Purpose.INSTALL, transport.sent.get(0).purpose());
        assertEquals("test-agent install", transport.sent.get(0).command());
    }

    @Test
    public void cancelConsentReturnsHomeWithoutSending() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();
        flow.requestInstall();

        assertTrue(flow.cancelConsent());
        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertTrue(transport.sent.isEmpty());
        assertFalse(flow.cancelConsent());
    }

    @Test
    public void capabilitiesGateOpenAndUninstall() {
        SetupFlow minimal = flow(new TestAgent(), new FakeProbes(), new FakeTransport());
        minimal.start();
        assertFalse(minimal.openAvailable());
        assertTrue(minimal.uninstallOptions().isEmpty());
        assertFalse(minimal.requestUninstall());
        assertFalse(minimal.open());
        assertFalse(minimal.snapshot().openAvailable());
        assertFalse(minimal.snapshot().uninstallAvailable());

        SetupFlow full = flow(new SyntheticSetupAgent(), new FakeProbes(),
                new FakeTransport());
        full.start();
        assertTrue(full.openAvailable());
        assertTrue(full.purgeAvailable());
        assertTrue(full.requestUninstall());
        assertEquals(2, full.snapshot().uninstallOptions().size());
        assertTrue(full.snapshot().openAvailable());
        assertTrue(full.snapshot().uninstallAvailable());
    }

    @Test
    public void destructiveUninstallRequiresPurge() {
        TestAgent noPurge = new TestAgent()
                .capabilities(Set.of())
                .uninstallOptions(List.of(UninstallOption.destructive(
                        "purge", "Purge", "Delete everything", "test-agent purge")));
        assertThrows(SetupValidationException.class,
                () -> flow(noPurge, new FakeProbes(), new FakeTransport()));

        SetupFlow full = flow(new SyntheticSetupAgent(), new FakeProbes(),
                new FakeTransport());
        full.start();
        full.requestUninstall();
        assertTrue(full.confirmUninstall("purge"));
        assertEquals("synthetic-agent uninstall --purge",
                full.snapshot().lastCommand().command());
    }

    @Test
    public void uninstallSelectsASafeDefault() {
        SetupFlow full = flow(new SyntheticSetupAgent(), new FakeProbes(),
                new FakeTransport());
        full.start();
        full.requestUninstall();

        assertNotNull(full.snapshot().selectedUninstallOption());
        assertEquals("uninstall", full.snapshot().selectedUninstallOption().id());
        assertTrue(full.selectUninstall("purge"));
        assertEquals("purge", full.snapshot().selectedUninstallOption().id());
        assertFalse(full.selectUninstall("missing"));
    }

    @Test
    public void aPurgeOnlyRecipeDoesNotPreselectTheDestructiveOption() {
        TestAgent purgeOnly = new TestAgent()
                .capabilities(Set.of(Capability.PURGE))
                .uninstallOptions(List.of(UninstallOption.destructive(
                        "purge", "Purge", "Delete everything", "test-agent purge")));
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(purgeOnly, new FakeProbes(), transport);
        flow.start();

        assertTrue(flow.requestUninstall());
        assertNull(flow.snapshot().selectedUninstallOption());
        assertFalse(flow.confirmUninstall());
        assertTrue(transport.sent.isEmpty());

        assertTrue(flow.selectUninstall("purge"));
        assertTrue(flow.confirmUninstall());
        assertEquals(1, transport.sent.size());
        assertEquals("test-agent purge", transport.sent.get(0).command());
    }

    @Test
    public void installCheckOpenAndUninstallDispatchTheirRecipeCommands() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new SyntheticSetupAgent(), new FakeProbes(), transport);
        flow.start();

        assertTrue(flow.check());
        assertEquals(Command.Purpose.CHECK, transport.sent.get(0).purpose());
        assertEquals(SyntheticSetupAgent.CHECK_COMMAND, transport.sent.get(0).command());
        transport.finish(new CommandResult(0, SyntheticSetupAgent.CHECK_OUTPUT, "",
                null, false, NOW));
        assertEquals(SetupFlow.Stage.RESULT, flow.snapshot().stage());
        assertTrue(flow.dismissResult());

        assertTrue(flow.requestInstall());
        assertTrue(flow.confirmInstall());
        assertEquals(Command.Purpose.INSTALL, transport.sent.get(1).purpose());
        assertEquals(SyntheticSetupAgent.INSTALL_COMMAND, transport.sent.get(1).command());
        transport.finish(CommandResult.success(NOW));
        assertTrue(flow.dismissResult());

        assertTrue(flow.open());
        assertEquals(Command.Purpose.OPEN, transport.sent.get(2).purpose());
        assertEquals(SyntheticSetupAgent.OPEN_COMMAND, transport.sent.get(2).command());
        assertTrue(transport.sent.get(2).interactive());
        transport.finish(CommandResult.success(NOW));
        assertTrue(flow.dismissResult());

        assertTrue(flow.requestUninstall());
        assertTrue(flow.confirmUninstall("uninstall"));
        assertEquals(Command.Purpose.UNINSTALL, transport.sent.get(3).purpose());
        assertEquals("synthetic-agent uninstall", transport.sent.get(3).command());
        transport.finish(CommandResult.success(NOW));
        assertEquals(SetupFlow.Stage.RESULT, flow.snapshot().stage());
    }

    @Test
    public void checkParsesTheStructuredStatus() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new SyntheticSetupAgent(), new FakeProbes(), transport);
        flow.start();
        flow.check();

        transport.finish(new CommandResult(0, SyntheticSetupAgent.CHECK_OUTPUT, "",
                null, true, 11L));

        SetupStatus status = flow.snapshot().status();
        assertNotNull(status);
        assertTrue(status.installed());
        assertEquals("1.2.3", status.version());
        assertEquals("installed", status.packageState());
        assertEquals("ready", status.runtimeState());
        assertNull(status.lastError());
        assertEquals(NOW, status.checkedAtEpochMillis());
        assertEquals(SetupFlow.Stage.RESULT, flow.snapshot().stage());
    }

    @Test
    public void aFailedCheckProducesANotInstalledStatusWithTheError() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new SyntheticSetupAgent(), new FakeProbes(), transport);
        flow.start();
        flow.check();

        transport.finish(new CommandResult(1, "SETUP_INSTALLED=false\n", "", null,
                false, 12L));

        SetupStatus status = flow.snapshot().status();
        assertNotNull(status);
        assertFalse(status.installed());
        assertEquals("exit code 1", status.lastError());
        assertEquals("exit code 1", flow.snapshot().message());
    }

    @Test
    public void listenerSeesEveryTransitionAndLiveOutput() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        RecordingListener listener = new RecordingListener();
        flow.addListener(listener);

        flow.start();
        flow.requestInstall();
        flow.confirmInstall();
        transport.output("working\n");
        transport.finish(CommandResult.success(NOW));
        flow.dismissResult();

        assertEquals(List.of(
                SetupFlow.Stage.HOME,
                SetupFlow.Stage.CONSENT,
                SetupFlow.Stage.RUNNING,
                SetupFlow.Stage.RESULT,
                SetupFlow.Stage.HOME), listener.stages());
        assertEquals(List.of("working\n"), listener.output);
    }

    @Test
    public void interactiveOpenReceivesInputButInstallDoesNot() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new SyntheticSetupAgent(), new FakeProbes(), transport);
        flow.start();

        assertTrue(flow.requestInstall());
        assertTrue(flow.confirmInstall());
        assertFalse(flow.writeInput("ignored"));
        transport.finish(CommandResult.success(NOW));
        flow.dismissResult();

        assertTrue(flow.open());
        assertTrue(flow.writeInput("hello"));
        assertEquals(List.of("hello"), transport.writes);
        assertTrue(flow.resize(80, 24));
        assertEquals(80, transport.columns);
        assertEquals(24, transport.rows);
        assertTrue(flow.abandonRun());
        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertTrue(flow.snapshot().message().contains("may still be running"));
    }

    @Test
    public void aBlockedPreflightRefusesCommandsWithoutSending() {
        FakeProbes probes = new FakeProbes();
        probes.installed = true;
        probes.permission = false;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);

        flow.start();
        assertFalse(flow.snapshot().canRunCommands());
        assertFalse(flow.requestInstall());
        assertFalse(flow.check());
        assertTrue(transport.sent.isEmpty());
        assertTrue(flow.snapshot().message().contains("RUN_COMMAND"));
    }

    @Test
    public void unknownAllowExternalAppsDoesNotBlockTheFirstCommand() {
        FakeProbes probes = new FakeProbes();
        probes.allowExternalApps = TermuxPreflight.AllowExternalApps.UNKNOWN;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);

        flow.start();
        assertTrue(flow.snapshot().canRunCommands());
        assertTrue(flow.requestInstall());
        assertTrue(flow.confirmInstall());
        assertEquals(1, transport.sent.size());
    }

    @Test
    public void refreshPreflightPicksUpANewGrant() {
        FakeProbes probes = new FakeProbes();
        probes.permission = false;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();
        assertFalse(flow.requestInstall());

        probes.permission = true;
        assertTrue(flow.refreshPreflight());
        assertTrue(flow.requestInstall());
        assertTrue(flow.confirmInstall());
        assertEquals(1, transport.sent.size());
    }

    @Test
    public void aTransportFailureBecomesAResultInsteadOfAnException() {
        FakeTransport transport = new FakeTransport();
        transport.throwOnSend = true;
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();
        flow.requestInstall();

        assertTrue(flow.confirmInstall());
        assertEquals(SetupFlow.Stage.RESULT, flow.snapshot().stage());
        assertFalse(flow.snapshot().lastResult().success());
        assertEquals("transport refused", flow.snapshot().lastResult().error());
        assertEquals("transport refused", flow.snapshot().message());
    }

    @Test
    public void backgroundCheckUpdatesStatusWithoutLeavingHome() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();

        assertTrue(flow.checkInBackground());
        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertTrue(flow.snapshot().checking());
        assertFalse(flow.checkInBackground());
        assertEquals(1, transport.sent.size());
        assertEquals(Command.Purpose.CHECK, transport.sent.get(0).purpose());

        transport.finish(new CommandResult(0,
                "SETUP_INSTALLED=true\nSETUP_VERSION=1.2.3\n", "", null, false, NOW));

        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertFalse(flow.snapshot().checking());
        assertTrue(flow.snapshot().status().installed());
        assertEquals("1.2.3", flow.snapshot().status().version());
        assertNull(flow.snapshot().message());
    }

    @Test
    public void aFinishedCommandConfirmsAllowExternalApps() {
        FakeProbes probes = new FakeProbes();
        probes.allowExternalApps = TermuxPreflight.AllowExternalApps.UNKNOWN;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();
        assertTrue(flow.snapshot().preflight().isAllowExternalAppsUnknown());

        assertTrue(flow.checkInBackground());
        transport.finish(new CommandResult(0, "SETUP_INSTALLED=true\n", "", null, false, NOW));

        assertFalse(flow.snapshot().preflight().isAllowExternalAppsUnknown());
        assertEquals(TermuxPreflight.State.OK,
                flow.snapshot().preflight()
                        .result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
    }

    @Test
    public void aRefusedCommandSettlesAllowExternalAppsAsDisabled() {
        FakeProbes probes = new FakeProbes();
        probes.allowExternalApps = TermuxPreflight.AllowExternalApps.UNKNOWN;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();
        assertTrue(flow.snapshot().preflight().canRunCommands());

        assertTrue(flow.checkInBackground());
        transport.finish(new CommandResult(-1, "", "",
                "Error Code: `2`\nRunCommandService requires `allow-external-apps` property"
                        + " to be set to `true` in `~/.termux/termux.properties` file.",
                false, NOW));

        assertEquals(SetupFlow.Stage.HOME, flow.snapshot().stage());
        assertEquals(TermuxPreflight.State.MISSING,
                flow.snapshot().preflight()
                        .result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertFalse(flow.snapshot().preflight().canRunCommands());
    }

    @Test
    public void theCheckStillRunsAfterARefusalSoARepairCanSettle() {
        FakeProbes probes = new FakeProbes();
        probes.allowExternalApps = TermuxPreflight.AllowExternalApps.UNKNOWN;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();
        assertTrue(flow.checkInBackground());
        transport.finish(new CommandResult(-1, "", "",
                "RunCommandService requires `allow-external-apps` property to be set to `true`",
                false, NOW));
        assertFalse(flow.snapshot().preflight().canRunCommands());

        assertTrue(flow.checkInBackground());
        assertEquals(2, transport.sent.size());
    }

    @Test
    public void aMissingPermissionStillBlocksTheCheck() {
        FakeProbes probes = new FakeProbes();
        probes.permission = false;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();

        assertFalse(flow.checkInBackground());
        assertTrue(transport.sent.isEmpty());
    }

    @Test
    public void aFailureWithoutTheSettingNameLeavesItUnknown() {
        FakeProbes probes = new FakeProbes();
        probes.allowExternalApps = TermuxPreflight.AllowExternalApps.UNKNOWN;
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), probes, transport);
        flow.start();

        assertTrue(flow.checkInBackground());
        transport.finish(new CommandResult(-1, "", "", "transport refused", false, NOW));

        assertTrue(flow.snapshot().preflight().isAllowExternalAppsUnknown());
    }

    @Test
    public void commandRunsRecordTheAttemptAndItsDuration() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();
        flow.requestInstall();
        flow.confirmInstall();

        CommandRun started = flow.snapshot().commandRun(Command.Purpose.INSTALL);
        assertNotNull(started);
        assertTrue(started.running());
        assertEquals(-1L, started.durationMillis());

        transport.finish(new CommandResult(0, "", "", null, false, NOW + 3000L));
        CommandRun finished = flow.snapshot().commandRun(Command.Purpose.INSTALL);
        assertFalse(finished.running());
        assertEquals(3000L, finished.durationMillis());
        assertTrue(finished.result().success());
    }

    @Test
    public void abandoningARunMarksItsAttemptInterrupted() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();
        flow.requestInstall();
        flow.confirmInstall();

        flow.abandonRun();

        CommandRun run = flow.snapshot().commandRun(Command.Purpose.INSTALL);
        assertNotNull(run);
        assertTrue(run.isAbandoned());
        assertFalse(run.running());
        assertNull(run.result());
    }

    @Test
    public void closeReleasesTheTransportAndIsIdempotent() {
        FakeTransport transport = new FakeTransport();
        SetupFlow flow = flow(new TestAgent(), new FakeProbes(), transport);
        flow.start();
        flow.close();
        flow.close();

        assertEquals(SetupFlow.Stage.CLOSED, flow.snapshot().stage());
        assertTrue(transport.closed);
    }

    private static SetupFlow flow(SetupAgent agent, FakeProbes probes,
            FakeTransport transport) {
        return new SetupFlow(agent, new TermuxPreflight(probes), transport, () -> NOW);
    }

    private static final class FakeProbes implements TermuxPreflight.Probes {

        boolean installed = true;
        boolean permission = true;
        TermuxPreflight.AllowExternalApps allowExternalApps =
                TermuxPreflight.AllowExternalApps.UNKNOWN;

        @Override
        public boolean isTermuxInstalled() {
            return installed;
        }

        @Override
        public boolean isRunCommandPermissionGranted() {
            return permission;
        }

        @Override
        public TermuxPreflight.AllowExternalApps allowExternalApps() {
            return allowExternalApps;
        }
    }

    private static final class FakeTransport implements CommandTransport {

        final List<Command> sent = new ArrayList<>();
        final List<String> writes = new ArrayList<>();
        int columns;
        int rows;
        boolean throwOnSend;
        boolean closed;
        private Callback callback;

        @Override
        public Handle send(Command command, Callback callback) {
            sent.add(command);
            this.callback = callback;
            if (throwOnSend) {
                throw new IllegalStateException("transport refused");
            }
            return new Handle() {
                @Override
                public void write(String text) {
                    writes.add(text);
                }

                @Override
                public void resize(int newColumns, int newRows) {
                    columns = newColumns;
                    rows = newRows;
                }

                @Override
                public void close() {
                }
            };
        }

        @Override
        public void close() {
            closed = true;
        }

        void output(String chunk) {
            callback.onOutput(sent.get(sent.size() - 1), chunk);
        }

        void finish(CommandResult result) {
            callback.onFinished(sent.get(sent.size() - 1), result);
        }
    }

    private static final class RecordingListener implements SetupFlow.Listener {

        final List<SetupFlow.Stage> stages = new ArrayList<>();
        final List<String> output = new ArrayList<>();

        @Override
        public void onStateChanged(SetupFlow.Snapshot snapshot) {
            stages.add(snapshot.stage());
        }

        @Override
        public void onCommandOutput(Command command, String chunk) {
            output.add(chunk);
        }

        List<SetupFlow.Stage> stages() {
            return stages;
        }
    }

    private static final class TestAgent implements SetupAgent {

        private String id = "test-agent";
        private String displayName = "Test Agent";
        private Consent consent =
                Consent.of("Install Test Agent", "1 MB", List.of(), "test-agent install");
        private String installCommand = "test-agent install";
        private String checkCommand = "test-agent --check";
        private String openCommand = "test-agent";
        private List<UninstallOption> uninstallOptions = List.of();
        private Set<Capability> capabilities = Set.of();

        TestAgent installCommand(String value) {
            installCommand = value;
            consent = Consent.of(consent.title(), consent.size(), consent.sources(), value);
            return this;
        }

        TestAgent capabilities(Set<Capability> value) {
            capabilities = value;
            return this;
        }

        TestAgent uninstallOptions(List<UninstallOption> value) {
            uninstallOptions = value;
            return this;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String displayName() {
            return displayName;
        }

        @Override
        public Consent consent() {
            return consent;
        }

        @Override
        public String installCommand() {
            return installCommand;
        }

        @Override
        public String checkCommand() {
            return checkCommand;
        }

        @Override
        public String openCommand() {
            return openCommand;
        }

        @Override
        public List<UninstallOption> uninstallOptions() {
            return uninstallOptions;
        }

        @Override
        public Set<Capability> capabilities() {
            return capabilities;
        }
    }
}
