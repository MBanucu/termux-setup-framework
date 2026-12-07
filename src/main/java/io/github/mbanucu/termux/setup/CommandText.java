/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the checksum and the source link out of the text a recipe supplies.
 *
 * <p>The consent and uninstall screens keep the exact command on the clipboard
 * and in the preview; this class only derives display values from it. The only
 * rewrite is {@link #script(String)}, a display-only line break after each
 * unquoted statement separator. The source parser accepts the existing source
 * strings, where a URL may be followed by a sentence describing the source.
 */
final class CommandText {

    /** A standalone SHA-256 digest, not part of a longer hex run. */
    private static final Pattern SHA256 =
            Pattern.compile("(?<![0-9A-Fa-f])[0-9A-Fa-f]{64}(?![0-9A-Fa-f])");

    /** An absolute HTTP(S) URL without whitespace or markup. */
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"']+");

    private CommandText() {
    }

    /**
     * Finds the SHA-256 digest embedded in a command.
     *
     * <p>Installers print the expected digest next to the downloaded file and
     * pass it to {@code sha256sum -c}. The first standalone 64-character hex
     * run is that digest; the command itself is left untouched.
     *
     * @param command the exact recipe command, may be {@code null}
     * @return the digest with its original casing, or {@code null} when the
     *     command has no SHA-256
     */
    static String sha256(String command) {
        if (command == null) {
            return null;
        }
        Matcher matcher = SHA256.matcher(command);
        return matcher.find() ? matcher.group() : null;
    }

    /**
     * Formats a one-line recipe command one statement per line for display.
     *
     * <p>Semicolons inside single or double quotes stay put, so a quoted error
     * message is not cut in half. This is a display value: the clipboard and
     * the executed command keep the original single line.
     *
     * @param command the exact recipe command, may be {@code null}
     * @return the command with a line break after each unquoted {@code ;}
     */
    static String script(String command) {
        if (command == null || command.isEmpty()) {
            return "";
        }
        StringBuilder formatted = new StringBuilder(command.length() + 32);
        char quote = 0;
        for (int i = 0; i < command.length(); i++) {
            char value = command.charAt(i);
            formatted.append(value);
            if (quote != 0) {
                if (value == quote) {
                    quote = 0;
                }
                continue;
            }
            if (value == '\'' || value == '"') {
                quote = value;
            } else if (value == ';') {
                formatted.append('\n');
                if (i + 1 < command.length() && command.charAt(i + 1) == ' ') {
                    i++;
                }
            }
        }
        return formatted.toString();
    }

    /**
     * Splits one consent source into a short link label, its URL and the
     * optional context around it.
     *
     * @param value the source string a recipe supplied, may be {@code null}
     * @return the display value, never {@code null}
     */
    static Source source(String value) {
        String text = value == null ? "" : value.trim();
        Matcher matcher = URL.matcher(text);
        if (!matcher.find()) {
            return new Source(text, null, null, null);
        }
        String url = trimUrl(matcher.group());
        String before = text.substring(0, matcher.start());
        String prefix = before.indexOf(':') >= 0 ? cleanDetail(before) : null;
        String suffix = cleanDetail(text.substring(matcher.end()));
        return new Source(text, label(url), url, detail(prefix, suffix));
    }

    private static String detail(String prefix, String suffix) {
        if (prefix == null) {
            return suffix;
        }
        return suffix == null ? prefix : prefix + " — " + suffix;
    }

    private static String trimUrl(String url) {
        String trimmed = url;
        while (!trimmed.isEmpty()) {
            char last = trimmed.charAt(trimmed.length() - 1);
            if (last == '.' || last == ',' || last == ';' || last == ')') {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            } else {
                break;
            }
        }
        return trimmed;
    }

    private static String cleanDetail(String value) {
        String detail = value.trim();
        int start = 0;
        while (start < detail.length() && isSeparator(detail.charAt(start))) {
            start++;
        }
        int end = detail.length();
        while (end > start && isSeparator(detail.charAt(end - 1))) {
            end--;
        }
        return start == end ? null : detail.substring(start, end).trim();
    }

    private static boolean isSeparator(char value) {
        return value == ':' || value == ';' || value == ',' || value == '-'
                || value == '–' || value == '—' || Character.isWhitespace(value);
    }

    /**
     * The short repository name for a source URL.
     *
     * <p>GitHub URLs keep the owner and repository, so a release or installer
     * path under the repository still reads as that repository. GitHub Pages
     * project sites use their first path segment, which is the repository
     * name. Other URLs use their last non-empty path segment; a URL with no
     * path uses its host.
     */
    private static String label(String url) {
        try {
            URI uri = new URI(url);
            List<String> segments = segments(uri.getPath());
            String host = uri.getHost();
            if (host != null && host.equalsIgnoreCase("github.com")
                    && segments.size() >= 2) {
                return withoutGit(segments.get(0)) + "/"
                        + withoutGit(segments.get(1));
            }
            if (host != null
                    && host.toLowerCase(Locale.ROOT).endsWith(".github.io")
                    && !segments.isEmpty()) {
                return withoutGit(segments.get(0));
            }
            if (!segments.isEmpty()) {
                return withoutGit(segments.get(segments.size() - 1));
            }
            return host == null || host.isEmpty() ? url : host;
        } catch (URISyntaxException invalid) {
            return url;
        }
    }

    private static List<String> segments(String path) {
        List<String> segments = new ArrayList<>();
        if (path == null) {
            return segments;
        }
        for (String segment : path.split("/")) {
            if (!segment.isEmpty()) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String withoutGit(String value) {
        return value.endsWith(".git")
                ? value.substring(0, value.length() - ".git".length()) : value;
    }

    /** One source rendered as a link or, when it has no URL, as plain text. */
    static final class Source {

        private final String text;
        private final String label;
        private final String url;
        private final String detail;

        private Source(String text, String label, String url, String detail) {
            this.text = text;
            this.label = label;
            this.url = url;
            this.detail = detail;
        }

        /** @return the trimmed source text */
        String text() {
            return text;
        }

        /** @return the short repository label, or {@code null} without a URL */
        String label() {
            return label;
        }

        /** @return the URL to open, or {@code null} when this is plain text */
        String url() {
            return url;
        }

        /** @return the context before or after the URL, or {@code null} */
        String detail() {
            return detail;
        }

        /** @return whether this source can open in a browser */
        boolean hasUrl() {
            return url != null && !url.isEmpty();
        }
    }
}
