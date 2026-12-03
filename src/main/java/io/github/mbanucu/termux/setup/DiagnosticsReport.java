/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The plain-text support report behind the diagnostics dialog.
 *
 * <p>The dialog renders the same sections that {@link #text()} serializes, so
 * the screen and the clipboard cannot drift apart. A section has a human title,
 * an optional summary for an empty state, and labelled fields. The command
 * transcript is appended as its own section; it stays raw because it is the
 * evidence a support report needs.
 */
final class DiagnosticsReport {

    /** One labelled value inside a section. */
    static final class Field {
        private final String label;
        private final String value;

        Field(String label, String value) {
            this.label = label == null ? "" : label;
            this.value = value == null ? "" : value;
        }

        String label() {
            return label;
        }

        String value() {
            return value;
        }
    }

    /** One titled group of fields, or a short summary when there are none. */
    static final class Section {
        private final String title;
        private final String summary;
        private final List<Field> fields;

        Section(String title, String summary, List<Field> fields) {
            this.title = title == null ? "" : title;
            this.summary = summary == null ? "" : summary;
            this.fields = Collections.unmodifiableList(new ArrayList<>(fields));
        }

        String title() {
            return title;
        }

        /** @return the summary and labelled fields, one entry per line */
        String body() {
            StringBuilder body = new StringBuilder();
            if (!summary.trim().isEmpty()) {
                body.append(summary);
            }
            for (Field field : fields) {
                if (field.value().trim().isEmpty()) {
                    continue;
                }
                if (body.length() > 0) {
                    body.append('\n');
                }
                body.append(field.label()).append(": ").append(field.value());
            }
            return body.toString();
        }
    }

    private final String title;
    private final List<Section> sections;
    private final String outputTitle;
    private final String output;

    DiagnosticsReport(String title, List<Section> sections, String outputTitle,
            String output) {
        this.title = title == null ? "" : title;
        this.sections = Collections.unmodifiableList(new ArrayList<>(sections));
        this.outputTitle = outputTitle == null ? "" : outputTitle;
        this.output = output == null ? "" : output;
    }

    /** @return the report title, never {@code null} */
    String title() {
        return title;
    }

    /** @return the metadata sections, in display order */
    List<Section> sections() {
        return sections;
    }

    /** @return the heading for the command transcript, never {@code null} */
    String outputTitle() {
        return outputTitle;
    }

    /** @return the command transcript, possibly empty, never {@code null} */
    String output() {
        return output;
    }

    /**
     * Serializes the complete report a user copies or shares.
     *
     * @return the metadata and command transcript as plain text
     */
    String text() {
        StringBuilder text = new StringBuilder();
        if (!title.trim().isEmpty()) {
            text.append(title.trim());
        }
        for (Section section : sections) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            text.append(section.title());
            String body = section.body();
            if (!body.isEmpty()) {
                text.append('\n').append(body);
            }
        }
        if (!output.trim().isEmpty()) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            text.append(outputTitle).append('\n').append(output);
        }
        return text.toString();
    }
}
