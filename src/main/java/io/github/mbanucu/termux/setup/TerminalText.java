/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * Converts command output for display in a VT-style terminal grid.
 *
 * <p>{@code TerminalView} has no tty driver and does not apply ONLCR, so a bare
 * line feed only moves the cursor down and leaves it in the previous column.
 * Command output commonly uses LF-only lines; inserting the missing carriage
 * returns makes each line start at column zero without changing the bytes kept
 * for the clipboard.
 */
final class TerminalText {

    private TerminalText() {
    }

    /**
     * Inserts {@code \r} before every {@code \n} that is not already preceded
     * by {@code \r}. Existing CRLF pairs and lone carriage returns are kept as
     * they are.
     *
     * @param text the text to display
     * @return the same text with bare line feeds converted to CRLF
     */
    static String forTerminal(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        StringBuilder converted = null;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current == '\n' && (i == 0 || text.charAt(i - 1) != '\r')) {
                if (converted == null) {
                    converted = new StringBuilder(text.length() + 8);
                    converted.append(text, 0, i);
                }
                converted.append('\r');
            }
            if (converted != null) {
                converted.append(current);
            }
        }
        return converted == null ? text : converted.toString();
    }
}
