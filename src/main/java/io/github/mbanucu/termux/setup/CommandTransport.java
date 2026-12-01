/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * Sends one command and reports its output and result.
 *
 * <p>The flow depends on this interface instead of Termux, so the state machine
 * and its tests run on a plain JVM. The AAR's {@code TermuxCommandTransport}
 * implements it with the pinned {@code termux-run-command} and
 * {@code termux-result} artifacts; a test supplies a fake.
 *
 * <p>Callbacks may arrive on a background thread. The UI posts them to the main
 * thread before touching a view.
 */
public interface CommandTransport {

    /**
     * Sends a command.
     *
     * @param command the command to run
     * @param callback where output and the final result go
     * @return a handle for input and early close
     * @throws RuntimeException when the command cannot be sent at all; the flow
     *     turns that into a failed {@link CommandResult}
     */
    Handle send(Command command, Callback callback);

    /**
     * Releases transport resources, for example a registered receiver.
     */
    default void close() {
    }

    /** One running command. */
    interface Handle {

        /**
         * Writes text to the command's standard input.
         *
         * <p>Only an interactive command accepts input; other transports may
         * ignore it.
         *
         * @param text the text to write
         */
        default void write(String text) {
        }

        /**
         * Tells the command's terminal that the grid changed.
         *
         * @param columns the new width in cells
         * @param rows the new height in cells
         */
        default void resize(int columns, int rows) {
        }

        /**
         * Stops listening and releases this command's socket or receiver.
         *
         * <p>Closing a handle does not kill the command in Termux. The UI says so
         * rather than pretending it was cancelled.
         */
        default void close() {
        }
    }

    /** Where a command's output and result go. */
    interface Callback {

        /**
         * Called once when the command has been accepted.
         *
         * @param command the command that started
         */
        default void onStarted(Command command) {
        }

        /**
         * Called with output while the command runs.
         *
         * @param command the command that produced it
         * @param chunk the text, never {@code null}
         */
        default void onOutput(Command command, String chunk) {
        }

        /**
         * Called exactly once when the command finishes or cannot start.
         *
         * @param command the command
         * @param result the final result, never {@code null}
         */
        void onFinished(Command command, CommandResult result);
    }
}
