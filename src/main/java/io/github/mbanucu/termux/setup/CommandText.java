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

    /** Longest line, indent included, before wrapping with a backslash. */
    private static final int LINE_WIDTH = 60;

    /** Extra indent for the continuation of a wrapped line. */
    private static final int CONTINUATION = 4;

    /**
     * Formats a one-line recipe command as a human-readable shell script.
     *
     * <p>Each unquoted {@code ;} ends a line, {@code then}, {@code else} and
     * {@code do} open an indented block and {@code fi} and {@code done} close
     * one. Statements wider than {@link #LINE_WIDTH} wrap between words with a
     * trailing backslash, so no line runs off the pane. A trailing {@code ;}
     * stays on the line it ends, so the formatted text is still a valid script;
     * quotes are never split. This is a display value only: the clipboard and
     * the executed command keep the exact original text.
     *
     * @param command the exact recipe command, may be {@code null}
     * @return the command split into one statement per line, never {@code null}
     */
    static String script(String command) {
        if (command == null || command.isEmpty()) {
            return "";
        }
        StringBuilder formatted = new StringBuilder(command.length() + 128);
        StringBuilder line = new StringBuilder();
        int depth = 0;
        int indent = 0;
        for (String token : tokens(command)) {
            if (token.equals(";")) {
                flush(formatted, line, indent);
                indent = depth * 2;
                continue;
            }
            switch (token) {
                case "then":
                    flush(formatted, line, indent);
                    emit(formatted, token, depth);
                    depth++;
                    indent = depth * 2;
                    break;
                case "else":
                    flush(formatted, line, indent);
                    depth = Math.max(0, depth - 1);
                    emit(formatted, token, depth);
                    depth++;
                    indent = depth * 2;
                    break;
                case "elif":
                    flush(formatted, line, indent);
                    depth = Math.max(0, depth - 1);
                    indent = depth * 2;
                    line.append(token);
                    break;
                case "fi":
                case "done":
                    flush(formatted, line, indent);
                    depth = Math.max(0, depth - 1);
                    emit(formatted, token, depth);
                    indent = depth * 2;
                    break;
                case "do":
                    flush(formatted, line, indent);
                    emit(formatted, token, depth);
                    depth++;
                    indent = depth * 2;
                    break;
                default:
                    int width = line.length() == 0
                            ? indent + token.length()
                            : indent + line.length() + 1 + token.length();
                    if (line.length() > 0 && width > LINE_WIDTH) {
                        formatted.append(spaces(indent)).append(line).append(" \\\n");
                        line.setLength(0);
                        indent += CONTINUATION;
                    }
                    if (line.length() > 0) {
                        line.append(' ');
                    }
                    line.append(token);
            }
        }
        flush(formatted, line, indent);
        return formatted.toString();
    }

    /**
     * Splits a command into words and statement separators.
     *
     * <p>Quoted runs, including their spaces and semicolons, stay inside one
     * word; a semicolon outside quotes becomes its own token.
     */
    private static List<String> tokens(String command) {
        List<String> tokens = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < command.length(); i++) {
            char value = command.charAt(i);
            if (quote != 0) {
                word.append(value);
                if (value == quote) {
                    quote = 0;
                }
            } else if (value == '\'' || value == '"') {
                quote = value;
                word.append(value);
            } else if (value == '\\' && i + 1 < command.length()
                    && command.charAt(i + 1) == '\n') {
                // Join an explicit continuation into the same statement.
                i++;
            } else if (value == ';' || value == '\n') {
                if (word.length() > 0) {
                    tokens.add(word.toString());
                    word.setLength(0);
                }
                tokens.add(";");
            } else if (Character.isWhitespace(value)) {
                if (word.length() > 0) {
                    tokens.add(word.toString());
                    word.setLength(0);
                }
            } else {
                word.append(value);
            }
        }
        if (word.length() > 0) {
            tokens.add(word.toString());
        }
        return tokens;
    }

    private static void flush(StringBuilder formatted, StringBuilder line, int indent) {
        if (line.length() == 0) {
            return;
        }
        formatted.append(spaces(indent)).append(line).append(";\n");
        line.setLength(0);
    }

    private static void emit(StringBuilder formatted, String token, int depth) {
        formatted.append(spaces(depth * 2)).append(token).append('\n');
    }

    private static String spaces(int count) {
        return " ".repeat(Math.max(0, count));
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
