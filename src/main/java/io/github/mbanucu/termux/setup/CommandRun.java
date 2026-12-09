/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Objects;

/**
 * One command's attempt, as the flow remembers it.
 *
 * <p>A run starts before the transport is asked to send anything and carries
 * its result once the command finishes. The setup status page uses the
 * timestamps to show how long a step took, the way a CI run shows a job's
 * duration. A command the user stopped listening to keeps its start time and is
 * marked abandoned instead of pretending it finished or is still running.
 *
 * <p>Instances are immutable.
 */
public final class CommandRun {

    private final Command command;
    private final CommandResult result;
    private final long startedAtEpochMillis;
    private final long finishedAtEpochMillis;
    private final boolean abandoned;

    private CommandRun(Command command, CommandResult result, long startedAtEpochMillis,
            long finishedAtEpochMillis, boolean abandoned) {
        this.command = Objects.requireNonNull(command, "command");
        this.result = result;
        this.startedAtEpochMillis = startedAtEpochMillis;
        this.finishedAtEpochMillis = finishedAtEpochMillis;
        this.abandoned = abandoned;
    }

    /**
     * A run that has just been sent.
     *
     * @param command the command
     * @param startedAtEpochMillis when it was sent
     * @return the running attempt
     */
    public static CommandRun started(Command command, long startedAtEpochMillis) {
        return new CommandRun(command, null, startedAtEpochMillis, 0L, false);
    }

    /**
     * A run that finished with a result.
     *
     * @param command the command
     * @param startedAtEpochMillis when it was sent
     * @param result the finished result
     * @return the finished attempt
     */
    public static CommandRun finished(Command command, long startedAtEpochMillis,
            CommandResult result) {
        Objects.requireNonNull(result, "result");
        return new CommandRun(command, result, startedAtEpochMillis,
                result.finishedAtEpochMillis(), false);
    }

    /**
     * The same run, marked as no longer watched.
     *
     * <p>The command may still be running in Termux; the setup status page says
     * so instead of showing a spinner that can never settle.
     *
     * @return the abandoned attempt
     */
    public CommandRun abandoned() {
        return new CommandRun(command, result, startedAtEpochMillis,
                finishedAtEpochMillis, true);
    }

    /** @return the command */
    public Command command() {
        return command;
    }

    /** @return the result, or {@code null} while the command is still running */
    public CommandResult result() {
        return result;
    }

    /** @return when the command was sent, in epoch milliseconds */
    public long startedAtEpochMillis() {
        return startedAtEpochMillis;
    }

    /** @return when the command finished, or {@code 0} while it runs */
    public long finishedAtEpochMillis() {
        return finishedAtEpochMillis;
    }

    /** @return whether the flow stopped listening before the command finished */
    public boolean isAbandoned() {
        return abandoned;
    }

    /** @return whether the command is still being watched */
    public boolean running() {
        return result == null && !abandoned;
    }

    /**
     * How long the run took.
     *
     * @return the duration in milliseconds, or {@code -1} while running or when
     *     the transport did not report a finish time
     */
    public long durationMillis() {
        if (result == null || startedAtEpochMillis <= 0L || finishedAtEpochMillis <= 0L) {
            return -1L;
        }
        return Math.max(0L, finishedAtEpochMillis - startedAtEpochMillis);
    }

    @Override
    public String toString() {
        return "CommandRun{purpose=" + command.purpose() + ", running=" + running()
                + ", abandoned=" + abandoned + "}";
    }
}
