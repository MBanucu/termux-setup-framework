/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import io.github.mbanucu.termux.TermuxContract;
import io.github.mbanucu.termux.TermuxResult;

/**
 * Turns the low-level {@link TermuxResult} into the flow's {@link CommandResult}.
 *
 * <p>{@code TermuxResult} separates two failures: Termux itself can refuse or
 * fail a command ({@code errCode != ERR_OK}) and the command can exit non-zero.
 * The flow needs both in one value, so this adapter keeps the exit code, both
 * streams and Termux's message, and only calls the result successful when
 * neither layer failed.
 *
 * <p>The class is package-private and Android-free; the JVM tests exercise the
 * mapping without a device.
 */
final class TermuxResultAdapter {

    private TermuxResultAdapter() {
    }

    /**
     * Maps one Termux result.
     *
     * @param result the parsed Termux result
     * @param streamed whether the transport already delivered output
     * @param finishedAtEpochMillis when the transport finished
     * @return the flow result, never {@code null}
     */
    static CommandResult adapt(TermuxResult result, boolean streamed,
            long finishedAtEpochMillis) {
        if (result == null) {
            return CommandResult.failed("Termux returned no result.", finishedAtEpochMillis);
        }
        String error = null;
        if (result.errCode != TermuxContract.ERR_OK) {
            error = result.errmsg.isEmpty()
                    ? "Termux failed with error " + result.errCode + "."
                    : result.errmsg;
        } else if (result.exitCode == null) {
            error = result.errmsg.isEmpty()
                    ? "Termux did not report an exit code."
                    : result.errmsg;
        }
        int exitCode = result.exitCode == null ? -1 : result.exitCode;
        return new CommandResult(exitCode, result.stdout, result.stderr, error, streamed,
                finishedAtEpochMillis);
    }
}
