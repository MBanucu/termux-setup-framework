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
import java.util.List;
import java.util.Set;
import org.junit.Test;

public final class SupervisorTest {

    private static final long NOW = 4242L;

    @Test
    public void checkRunsTheRecipeCommandAndParsesTheStatus() {
        FakeTransport transport = new FakeTransport();
        transport.result = new CommandResult(0, SyntheticSetupAgent.CHECK_OUTPUT, "",
                null, false, 1L);
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> NOW);

        assertNull(supervisor.lastStatus());

        SetupStatus status = supervisor.check();

        assertEquals(1, transport.sent.size());
        assertEquals(Command.Purpose.CHECK, transport.sent.get(0).purpose());
        assertEquals(SyntheticSetupAgent.CHECK_COMMAND, transport.sent.get(0).command());
        assertTrue(status.installed());
        assertEquals("1.2.3", status.version());
        assertEquals("installed", status.packageState());
        assertEquals("ready", status.runtimeState());
        assertNull(status.lastError());
        assertEquals(SyntheticSetupAgent.CHECK_OUTPUT, status.rawOutput());
        assertEquals(NOW, status.checkedAtEpochMillis());
        assertSame(status, supervisor.lastStatus());
        assertTrue(transport.handleClosed);
    }

    @Test
    public void aNonzeroCheckWithAStructuredErrorIsStillAStatus() {
        FakeTransport transport = new FakeTransport();
        transport.result = new CommandResult(1,
                "SETUP_INSTALLED=false\nSETUP_ERROR=glibc loader missing\n",
                "", null, false, 1L);
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> NOW);

        SetupStatus status = supervisor.check();

        assertFalse(status.installed());
        assertEquals("glibc loader missing", status.lastError());
        assertEquals("SETUP_INSTALLED=false\nSETUP_ERROR=glibc loader missing\n",
                status.rawOutput());
        assertEquals(NOW, status.checkedAtEpochMillis());
        assertSame(status, supervisor.lastStatus());
    }

    @Test
    public void aNonzeroCheckWithoutAnErrorLineUsesTheExitCode() {
        FakeTransport transport = new FakeTransport();
        transport.result = new CommandResult(1, "SETUP_INSTALLED=false\n",
                "wrapper not found\n", null, false, 1L);
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> NOW);

        SetupStatus status = supervisor.check();

        assertFalse(status.installed());
        assertEquals("exit code 1", status.lastError());
        assertEquals("SETUP_INSTALLED=false\nwrapper not found\n", status.rawOutput());
    }

    @Test
    public void aTransportFailureBecomesAFailedStatus() {
        FakeTransport transport = new FakeTransport();
        transport.failure = new IllegalStateException("transport refused");
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> NOW);

        SetupStatus status = supervisor.check();

        assertFalse(status.installed());
        assertEquals("could not run check: transport refused", status.lastError());
        assertEquals("", status.rawOutput());
        assertEquals(NOW, status.checkedAtEpochMillis());
        assertSame(status, supervisor.lastStatus());
    }

    @Test
    public void aFailedResultBecomesAFailedStatus() {
        FakeTransport transport = new FakeTransport();
        transport.result = new CommandResult(-1, "partial output\n", "",
                "Termux refused the command", false, 1L);
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> NOW);

        SetupStatus status = supervisor.check();

        assertFalse(status.installed());
        assertEquals("could not run check: Termux refused the command", status.lastError());
        assertEquals("partial output\n", status.rawOutput());
        assertSame(status, supervisor.lastStatus());
    }

    @Test
    public void checkedAtComesFromTheClockOnEveryCheck() {
        long[] clock = {100L};
        FakeTransport transport = new FakeTransport();
        transport.result = new CommandResult(0, SyntheticSetupAgent.CHECK_OUTPUT, "",
                null, false, 0L);
        Supervisor supervisor =
                new Supervisor(new SyntheticSetupAgent(), transport, () -> clock[0]);

        assertEquals(100L, supervisor.check().checkedAtEpochMillis());

        clock[0] = 250L;

        assertEquals(250L, supervisor.check().checkedAtEpochMillis());
        assertEquals(250L, supervisor.lastStatus().checkedAtEpochMillis());
        assertEquals(2, transport.sent.size());
    }

    @Test
    public void anInvalidRecipeIsRefusedBeforeSending() {
        FakeTransport transport = new FakeTransport();
        SetupAgent invalid = new InvalidAgent();

        assertThrows(SetupValidationException.class,
                () -> new Supervisor(invalid, transport, () -> NOW));
        assertTrue(transport.sent.isEmpty());
    }

    private static final class FakeTransport implements CommandTransport {

        final List<Command> sent = new ArrayList<>();
        CommandResult result = CommandResult.success(0L);
        RuntimeException failure;
        boolean handleClosed;

        @Override
        public Handle send(Command command, Callback callback) {
            sent.add(command);
            if (failure != null) {
                throw failure;
            }
            callback.onFinished(command, result);
            return new Handle() {
                @Override
                public void close() {
                    handleClosed = true;
                }
            };
        }
    }

    private static final class InvalidAgent implements SetupAgent {

        @Override
        public String id() {
            return "invalid-agent";
        }

        @Override
        public String displayName() {
            return "Invalid Agent";
        }

        @Override
        public Consent consent() {
            return Consent.of("Install Invalid Agent", "1 MB", List.of(),
                    "invalid-agent install");
        }

        @Override
        public String installCommand() {
            return "invalid-agent install";
        }

        @Override
        public String checkCommand() {
            return " ";
        }

        @Override
        public String openCommand() {
            return "";
        }

        @Override
        public List<UninstallOption> uninstallOptions() {
            return List.of();
        }

        @Override
        public Set<Capability> capabilities() {
            return Set.of();
        }
    }
}
