/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The synthetic recipes the emulator suite drives.
 *
 * <p>The commands are real shell commands executed by Termux, but they only
 * print text: no package manager, no network and no file is touched. The
 * minimal recipe has only install and check; the full one adds open, a safe
 * uninstall, a destructive purge and diagnostics; the LF-only recipe checks
 * that multi-line output without carriage returns renders left-aligned; the
 * progress recipe checks that carriage-return redraws collapse into one row and
 * that the diagnostics terminal replays them the same way; the history recipe
 * fills the result terminal's scrollback for the nested-scroll check.
 */
final class SetupTestAgent implements SetupAgent {

    static final String MINIMAL = "minimal";
    static final String FULL = "full";
    static final String LF_ONLY = "lf-only";
    static final String PROGRESS = "progress";
    static final String GRID = "grid";
    static final String HISTORY = "history";
    static final String SLOW = "slow";
    static final String DELAYED = "delayed";
    static final String DETAILS = "details";

    static final String INSTALL_OUTPUT = "synthetic install complete";
    static final String OPEN_OUTPUT = "synthetic open";
    static final String UNINSTALL_OUTPUT = "synthetic uninstall";
    static final String PURGE_OUTPUT = "synthetic purge --purge";
    static final String DETAILS_LINE = "synthetic check details";
    static final String LF_ONLY_DETAIL = "synthetic lf-only detail";
    static final String LF_ONLY_FIRST_LINE = "SETUP_INSTALLED=false";
    static final String LF_ONLY_SECOND_LINE = "SETUP_PACKAGE=installed";
    static final String PROGRESS_PREFIX = "Building dependency tree...";
    static final String PROGRESS_FINAL = PROGRESS_PREFIX + " Done";
    static final String GRID_MARKER = "GRID_LINE=";
    static final String GRID_LINE = GRID_MARKER + repeat('x', 200);
    static final int HISTORY_LINES = 120;
    static final String HISTORY_LINE_PREFIX = "HISTORY_ROW=";
    static final String HISTORY_LAST_LINE = HISTORY_LINE_PREFIX + HISTORY_LINES;
    static final String INSTALL_SHA256 =
            "5b82474496c82274dead2f53ef093a819bafd389f71ceac6e384d239fadc7886";
    static final String UNINSTALL_SHA256 =
            "6f1d410b1477c94db76dc745e27df60754d6b5db772efe637287467a8a7aa906";
    static final String PURGE_SHA256 =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    static final List<String> SOURCES = Collections.unmodifiableList(Arrays.asList(
            "https://github.com/MBanucu/synthetic-agent — synthetic installer, "
                    + "signed repository and an installable package",
            "https://example.invalid/synthetic-docs — synthetic documentation "
                    + "for the preview layout"));

    private static final String FIXTURE_FILLER = repeat('x', 640);
    static final String INSTALL_COMMAND = "printf '" + INSTALL_OUTPUT
            + "\\n'; # sha256 " + INSTALL_SHA256 + " " + FIXTURE_FILLER;
    private static final String CHECK_COMMAND =
            "printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    private static final String LF_ONLY_CHECK_COMMAND =
            "printf '" + LF_ONLY_DETAIL + "\\n"
                    + LF_ONLY_FIRST_LINE + "\\n"
                    + LF_ONLY_SECOND_LINE + "\\n'";
    private static final String DETAILS_CHECK_COMMAND =
            "printf '" + DETAILS_LINE + "\\n"
                    + "SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    private static final String PROGRESS_CHECK_COMMAND =
            "printf '" + PROGRESS_PREFIX + " 50%%\\r"
                    + PROGRESS_PREFIX + " 50%%\\r"
                    + PROGRESS_FINAL + "\\n"
                    + "SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    private static final String GRID_CHECK_COMMAND =
            "printf '" + GRID_LINE + "\\n"
                    + "SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'; sleep 8";
    private static final String HISTORY_CHECK_COMMAND =
            "printf '" + HISTORY_LINE_PREFIX + "%d\\n' {1.." + HISTORY_LINES + "}; "
                    + "printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    private static final String OPEN_COMMAND = "printf '" + OPEN_OUTPUT + "\\n'";
    private static final String SLOW_CHECK_COMMAND =
            "printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'; sleep 45";
    // Delayed rather than slow: the status lands a few seconds into the run, so
    // a test can hold a tap across the rebuild that the landing triggers.
    private static final String DELAYED_CHECK_COMMAND =
            "sleep 5; printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    static final String UNINSTALL_COMMAND = "printf '" + UNINSTALL_OUTPUT
            + "\\n'; # sha256 " + UNINSTALL_SHA256 + " " + FIXTURE_FILLER;
    static final String PURGE_COMMAND = "printf '" + PURGE_OUTPUT
            + "\\n'; # sha256 " + PURGE_SHA256 + " " + FIXTURE_FILLER;

    private final String recipe;

    private SetupTestAgent(String recipe) {
        this.recipe = recipe;
    }

    static SetupTestAgent of(String recipe) {
        if (FULL.equals(recipe)) {
            return new SetupTestAgent(FULL);
        }
        if (LF_ONLY.equals(recipe)) {
            return new SetupTestAgent(LF_ONLY);
        }
        if (PROGRESS.equals(recipe)) {
            return new SetupTestAgent(PROGRESS);
        }
        if (GRID.equals(recipe)) {
            return new SetupTestAgent(GRID);
        }
        if (HISTORY.equals(recipe)) {
            return new SetupTestAgent(HISTORY);
        }
        if (SLOW.equals(recipe)) {
            return new SetupTestAgent(SLOW);
        }
        if (DELAYED.equals(recipe)) {
            return new SetupTestAgent(DELAYED);
        }
        if (DETAILS.equals(recipe)) {
            return new SetupTestAgent(DETAILS);
        }
        return new SetupTestAgent(MINIMAL);
    }

    private boolean full() {
        return FULL.equals(recipe);
    }

    private boolean lfOnly() {
        return LF_ONLY.equals(recipe);
    }

    private boolean progress() {
        return PROGRESS.equals(recipe);
    }

    private boolean grid() {
        return GRID.equals(recipe);
    }

    private boolean history() {
        return HISTORY.equals(recipe);
    }

    private boolean slow() {
        return SLOW.equals(recipe);
    }

    private boolean delayed() {
        return DELAYED.equals(recipe);
    }

    private boolean details() {
        return DETAILS.equals(recipe);
    }

    @Override
    public String id() {
        if (full()) {
            return "synthetic-full";
        }
        if (progress()) {
            return "synthetic-progress";
        }
        if (grid()) {
            return "synthetic-grid";
        }
        if (history()) {
            return "synthetic-history";
        }
        if (slow()) {
            return "synthetic-slow";
        }
        if (delayed()) {
            return "synthetic-delayed";
        }
        if (details()) {
            return "synthetic-details";
        }
        return lfOnly() ? "synthetic-lf-only" : "synthetic-minimal";
    }

    @Override
    public String displayName() {
        if (full()) {
            return "Synthetic Full";
        }
        if (progress()) {
            return "Synthetic Progress";
        }
        if (grid()) {
            return "Synthetic Grid";
        }
        if (history()) {
            return "Synthetic History";
        }
        if (slow()) {
            return "Synthetic Slow";
        }
        if (delayed()) {
            return "Synthetic Delayed";
        }
        if (details()) {
            return "Synthetic Details";
        }
        return lfOnly() ? "Synthetic LF Only" : "Synthetic Minimal";
    }

    @Override
    public Consent consent() {
        return Consent.of(
                "Install " + displayName(),
                "about 12 MB",
                SOURCES,
                installCommand());
    }

    @Override
    public String installCommand() {
        return INSTALL_COMMAND;
    }

    @Override
    public String checkCommand() {
        if (slow()) {
            return SLOW_CHECK_COMMAND;
        }
        if (delayed()) {
            return DELAYED_CHECK_COMMAND;
        }
        if (progress()) {
            return PROGRESS_CHECK_COMMAND;
        }
        if (grid()) {
            return GRID_CHECK_COMMAND;
        }
        if (history()) {
            return HISTORY_CHECK_COMMAND;
        }
        if (details()) {
            return DETAILS_CHECK_COMMAND;
        }
        return lfOnly() ? LF_ONLY_CHECK_COMMAND : CHECK_COMMAND;
    }

    @Override
    public String openCommand() {
        return full() ? OPEN_COMMAND : "";
    }

    @Override
    public List<UninstallOption> uninstallOptions() {
        if (!full()) {
            return Collections.emptyList();
        }
        return Arrays.asList(
                UninstallOption.of(
                        "uninstall",
                        "Uninstall " + displayName(),
                        "Remove the package and keep user data.",
                        UNINSTALL_COMMAND),
                UninstallOption.destructive(
                        "purge",
                        "Remove everything",
                        "Also delete ~/.config/synthetic and ~/.local/share/synthetic.",
                        PURGE_COMMAND));
    }

    @Override
    public Set<Capability> capabilities() {
        if (progress()) {
            return EnumSet.of(Capability.DIAGNOSTICS);
        }
        if (!full()) {
            return Collections.emptySet();
        }
        return EnumSet.of(Capability.OPEN_AGENT, Capability.PURGE,
                Capability.DIAGNOSTICS);
    }

    private static String repeat(char value, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, value);
        return new String(chars);
    }
}
