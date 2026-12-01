/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Objects;

/**
 * The outcome of one command.
 *
 * <p>{@link #stdout()} and {@link #stderr()} are what the command wrote. {@link
 * #error()} is a transport or runner failure that happened outside those
 * streams, such as Termux refusing the command. A result is successful only when
 * there is no transport error and the exit code is zero.
 */
public final class CommandResult {

    private final int exitCode;
    private final String stdout;
    private final String stderr;
    private final String error;
    private final boolean streamed;
    private final long finishedAtEpochMillis;

    /**
     * Creates a result.
     *
     * @param exitCode the process exit code, or {@code -1} when it was not reported
     * @param stdout standard output, possibly {@code null}
     * @param stderr standard error, possibly {@code null}
     * @param error a transport or runner error, or {@code null}
     * @param streamed whether the output was already delivered through the
     *     callback while the command ran
     * @param finishedAtEpochMillis when the command finished
     */
    public CommandResult(int exitCode, String stdout, String stderr, String error,
            boolean streamed, long finishedAtEpochMillis) {
        this.exitCode = exitCode;
        this.stdout = stdout == null ? "" : stdout;
        this.stderr = stderr == null ? "" : stderr;
        this.error = error == null || error.trim().isEmpty() ? null : error;
        this.streamed = streamed;
        this.finishedAtEpochMillis = finishedAtEpochMillis;
    }

    /**
     * A successful result with no output.
     *
     * @param finishedAtEpochMillis when the command finished
     * @return the result
     */
    public static CommandResult success(long finishedAtEpochMillis) {
        return new CommandResult(0, "", "", null, false, finishedAtEpochMillis);
    }

    /**
     * A result for a command the transport could not start.
     *
     * @param error the explanation
     * @param finishedAtEpochMillis when the attempt finished
     * @return the result
     */
    public static CommandResult failed(String error, long finishedAtEpochMillis) {
        return new CommandResult(-1, "", "", Objects.requireNonNull(error, "error"), false,
                finishedAtEpochMillis);
    }

    /** @return the process exit code, or {@code -1} when it was not reported */
    public int exitCode() {
        return exitCode;
    }

    /** @return standard output, never {@code null} */
    public String stdout() {
        return stdout;
    }

    /** @return standard error, never {@code null} */
    public String stderr() {
        return stderr;
    }

    /** @return the transport or runner error, or {@code null} */
    public String error() {
        return error;
    }

    /** @return whether the output was already delivered while the command ran */
    public boolean streamed() {
        return streamed;
    }

    /** @return when the command finished, in epoch milliseconds */
    public long finishedAtEpochMillis() {
        return finishedAtEpochMillis;
    }

    /** @return {@code true} only for a zero exit code and no transport error */
    public boolean success() {
        return error == null && exitCode == 0;
    }

    /**
     * Standard output followed by standard error.
     *
     * <p>Each stream keeps its own trailing newline; the two are separated by a
     * newline when both are non-empty. This is what the run page logs and what
     * the check parser reads.
     *
     * @return the combined output, never {@code null}
     */
    public String output() {
        if (stdout.isEmpty()) {
            return stderr;
        }
        if (stderr.isEmpty()) {
            return stdout;
        }
        String separator = stdout.endsWith("\n") || stdout.endsWith("\r") ? "" : "\n";
        return stdout + separator + stderr;
    }

    /**
     * One line for the result screen.
     *
     * @return the transport error, the exit code, or the first non-empty output
     *     line, never {@code null}
     */
    public String summary() {
        if (error != null) {
            return error;
        }
        if (exitCode != 0) {
            return "exit code " + exitCode;
        }
        for (String line : output().replace("\r\n", "\n").replace('\r', '\n').split("\n")) {
            if (!line.trim().isEmpty()) {
                return line.trim();
            }
        }
        return "finished";
    }

    @Override
    public String toString() {
        return "CommandResult{exitCode=" + exitCode + ", streamed=" + streamed
                + ", error='" + error + "'}";
    }
}
