/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs an agent's check command on demand.
 *
 * <p>The supervisor owns no thread, service, timer, notification or permission.
 * It sends the recipe's read-only check command through the same {@link
 * CommandTransport} as {@link SetupFlow}, parses the output with {@link
 * SetupStatusParser} and keeps only the most recent {@link SetupStatus} in
 * memory. An app calls {@link #check()} when the screen starts and again when
 * the user explicitly refreshes it.
 *
 * <p>{@link #check()} waits for the transport's final result, so an app must run
 * it on a worker thread and post the returned status to the screen. The
 * supervisor starts no background thread of its own.
 */
public final class Supervisor {

    /** A source of wall-clock time, injectable for deterministic tests. */
    public interface TimeSource {

        /** @return the current time in epoch milliseconds */
        long nowEpochMillis();
    }

    private final SetupAgent agent;
    private final CommandTransport transport;
    private final TimeSource time;
    private volatile SetupStatus lastStatus;

    /**
     * Creates a supervisor with the system clock.
     *
     * @param agent the validated recipe
     * @param transport where the check command goes
     * @throws SetupValidationException when the recipe is invalid
     */
    public Supervisor(SetupAgent agent, CommandTransport transport) {
        this(agent, transport, System::currentTimeMillis);
    }

    /**
     * Creates a supervisor.
     *
     * @param agent the recipe; validated before anything is stored
     * @param transport where the check command goes
     * @param time the clock used for the status timestamp
     * @throws SetupValidationException when the recipe is invalid
     */
    public Supervisor(SetupAgent agent, CommandTransport transport, TimeSource time) {
        SetupAgentValidator.validate(agent);
        this.agent = agent;
        this.transport = Objects.requireNonNull(transport, "transport");
        this.time = Objects.requireNonNull(time, "time");
    }

    /**
     * Runs the recipe's check command and returns its parsed status.
     *
     * <p>A nonzero exit code is not a transport failure: the output is still
     * parsed, and a missing {@code SETUP_ERROR} falls back to the result
     * summary. Only a command that cannot be started, or a transport error,
     * becomes a failed status with a {@code could not run check: ...} message.
     *
     * <p>This method waits for the transport to report the final result. It must
     * not be called on the UI thread. The returned status is also stored as
     * {@link #lastStatus()}; nothing is persisted.
     *
     * @return the parsed status, never {@code null}
     */
    public SetupStatus check() {
        Command command = Command.check(agent.checkCommand(),
                "Check " + agent.displayName(),
                "Report the state of " + agent.displayName());
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<CommandResult> delivered = new AtomicReference<>();

        CommandTransport.Handle handle;
        try {
            handle = transport.send(command, new CommandTransport.Callback() {
                @Override
                public void onFinished(Command checked, CommandResult result) {
                    delivered.set(result);
                    done.countDown();
                }
            });
        } catch (RuntimeException failed) {
            return remember(SetupStatus.failed("could not run check: " + describe(failed),
                    "", now()));
        }

        try {
            done.await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return remember(SetupStatus.failed("could not run check: interrupted", "", now()));
        } finally {
            if (handle != null) {
                try {
                    handle.close();
                } catch (RuntimeException ignored) {
                    // Releasing the handle must not replace the check status.
                }
            }
        }

        CommandResult result = delivered.get();
        if (result == null) {
            return remember(SetupStatus.failed(
                    "could not run check: the transport returned no result", "", now()));
        }
        if (result.error() != null) {
            return remember(SetupStatus.failed("could not run check: " + result.error(),
                    result.output(), now()));
        }

        long checkedAt = now();
        SetupStatus status = SetupStatusParser.parse(result.output(), checkedAt);
        if (!status.installed() && status.lastError() == null && !result.success()) {
            status = new SetupStatus(false, status.version(), status.packageState(),
                    status.runtimeState(), result.summary(), status.rawOutput(), checkedAt);
        }
        return remember(status);
    }

    /**
     * The most recent status, held in memory only.
     *
     * @return the last status, or {@code null} before the first check
     */
    public SetupStatus lastStatus() {
        return lastStatus;
    }

    private SetupStatus remember(SetupStatus status) {
        lastStatus = status;
        return status;
    }

    private long now() {
        return time.nowEpochMillis();
    }

    private static String describe(RuntimeException failed) {
        String message = failed.getMessage();
        return message == null || message.trim().isEmpty()
                ? failed.getClass().getSimpleName()
                : message;
    }
}
