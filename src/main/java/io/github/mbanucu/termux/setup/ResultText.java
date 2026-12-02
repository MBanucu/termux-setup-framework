/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * Chooses the text the result screen renders and copies.
 *
 * <p>The live PTY buffer is the byte stream the user already saw on the run
 * page, so it wins when the transport streamed it and the buffer is non-empty.
 * That keeps carriage-return progress redraws in place instead of turning each
 * redraw into a separate row. Without live output the finalized Termux bundle
 * is the source, which also covers a recreated activity or a host without the
 * INTERNET permission.
 *
 * <p>Display text carries the same bare-LF normalization as the run page.
 * Copied text stays on the logical bundle so the clipboard receives neither the
 * raw stream nor terminal control bytes; the stream is only a fallback when the
 * bundle is empty.
 */
final class ResultText {

    private ResultText() {
    }

    /**
     * The text to feed the result {@code TerminalView}.
     *
     * @param result the command result, possibly {@code null}
     * @param streamed the live buffer collected while the command ran,
     *     possibly {@code null}
     * @return the normalized display text, never {@code null}
     */
    static String forDisplay(CommandResult result, CharSequence streamed) {
        if (result == null) {
            return "";
        }
        if (result.streamed() && streamed != null && streamed.length() > 0) {
            return TerminalText.forTerminal(streamed.toString());
        }
        return TerminalText.forTerminal(result.output());
    }

    /**
     * The text to put on the clipboard.
     *
     * <p>The result bundle is the flow's logical transcript rather than the
     * raw socket stream. The normalized display text is used only when the
     * bundle is empty, so Copy still produces something useful for a streamed
     * command whose result carried no text.
     *
     * @param result the command result, possibly {@code null}
     * @param streamed the live buffer collected while the command ran,
     *     possibly {@code null}
     * @return the text to copy, never {@code null}
     */
    static String forCopy(CommandResult result, CharSequence streamed) {
        if (result == null) {
            return "";
        }
        String bundle = result.output();
        if (!bundle.isEmpty()) {
            return bundle;
        }
        return forDisplay(result, streamed);
    }
}
