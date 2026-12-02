/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * Composes the read-only output pane in the diagnostics dialog.
 *
 * <p>The parsed check status keeps the check's raw output, while the last
 * command result has its own transcript. When the last command was the check,
 * the activity passes only that result so the same transcript is not shown
 * twice; this class also drops the second copy when the two texts are equal
 * after line-ending and trailing-break normalization. Distinct texts are
 * introduced by their labels so a reader can tell the check apart from a later
 * command.
 *
 * <p>Both inputs are normalized by {@link TerminalText} for the terminal grid.
 * The terminal's selection copy reads grid cells, so the copied text contains
 * neither the inserted carriage returns nor the raw stream's control bytes.
 */
final class DiagnosticsText {

    private DiagnosticsText() {
    }

    /**
     * Builds the text for the diagnostics terminal.
     *
     * @param checkOutput the check's raw output, possibly {@code null} or empty
     * @param commandOutput the last command's display output, possibly
     *     {@code null} or empty
     * @param checkLabel the label for a distinct check transcript
     * @param commandLabel the label for a distinct last-command transcript
     * @return the terminal text, never {@code null}
     */
    static String forTerminal(CharSequence checkOutput, CharSequence commandOutput,
            String checkLabel, String commandLabel) {
        String check = TerminalText.forTerminal(emptyIfNull(checkOutput));
        String command = TerminalText.forTerminal(emptyIfNull(commandOutput));
        if (isBlank(check)) {
            return command;
        }
        if (isBlank(command)) {
            return check;
        }
        if (sameText(check, command)) {
            return command;
        }
        StringBuilder text = new StringBuilder();
        appendSection(text, checkLabel, check);
        appendSection(text, commandLabel, command);
        return text.toString();
    }

    private static void appendSection(StringBuilder text, String label, String body) {
        if (text.length() > 0) {
            if (!endsWithLineBreak(text)) {
                text.append("\r\n");
            }
            text.append("\r\n");
        }
        text.append(label).append("\r\n").append(body);
    }

    private static boolean sameText(String first, String second) {
        return comparable(first).equals(comparable(second));
    }

    private static String comparable(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        int end = normalized.length();
        while (end > 0 && normalized.charAt(end - 1) == '\n') {
            end--;
        }
        return normalized.substring(0, end);
    }

    private static boolean endsWithLineBreak(CharSequence text) {
        int length = text.length();
        return length > 0
                && (text.charAt(length - 1) == '\n' || text.charAt(length - 1) == '\r');
    }

    private static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    private static String emptyIfNull(CharSequence text) {
        return text == null ? "" : text.toString();
    }
}
