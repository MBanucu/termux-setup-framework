/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public final class DiagnosticsReportTest {

    @Test
    public void textGroupsFieldsUnderHumanTitlesAndAppendsTheTranscript() {
        DiagnosticsReport report = new DiagnosticsReport(
                "Diagnostics",
                Arrays.asList(
                        new DiagnosticsReport.Section("App", "",
                                Arrays.asList(
                                        new DiagnosticsReport.Field("App", "Demo"),
                                        new DiagnosticsReport.Field("Package", "demo.app"))),
                        new DiagnosticsReport.Section("Status", "Not checked yet.",
                                Collections.emptyList())),
                "Output",
                "SETUP_INSTALLED=true\r\n");

        assertEquals("Diagnostics\n"
                        + "\n"
                        + "App\n"
                        + "App: Demo\n"
                        + "Package: demo.app\n"
                        + "\n"
                        + "Status\n"
                        + "Not checked yet.\n"
                        + "\n"
                        + "Output\n"
                        + "SETUP_INSTALLED=true\r\n",
                report.text());
    }

    @Test
    public void blankFieldValuesAreOmitted() {
        DiagnosticsReport report = new DiagnosticsReport(
                "Diagnostics",
                Collections.singletonList(new DiagnosticsReport.Section("Status", "",
                        Arrays.asList(
                                new DiagnosticsReport.Field("Version", "1.2.3"),
                                new DiagnosticsReport.Field("Error", "")))),
                "Output",
                "");

        assertEquals("Diagnostics\n\nStatus\nVersion: 1.2.3", report.text());
    }

    @Test
    public void emptyTranscriptDoesNotAddAnOutputSection() {
        DiagnosticsReport report = new DiagnosticsReport(
                "Diagnostics",
                Collections.singletonList(new DiagnosticsReport.Section("App", "",
                        Collections.singletonList(
                                new DiagnosticsReport.Field("App", "Demo")))),
                "Output",
                "  \r\n");

        assertEquals("Diagnostics\n\nApp\nApp: Demo", report.text());
    }
}
