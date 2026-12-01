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
 * that multi-line output without carriage returns renders left-aligned.
 */
final class SetupTestAgent implements SetupAgent {

    static final String MINIMAL = "minimal";
    static final String FULL = "full";
    static final String LF_ONLY = "lf-only";

    static final String INSTALL_OUTPUT = "synthetic install complete";
    static final String OPEN_OUTPUT = "synthetic open";
    static final String UNINSTALL_OUTPUT = "synthetic uninstall";
    static final String PURGE_OUTPUT = "synthetic purge --purge";
    static final String LF_ONLY_FIRST_LINE = "SETUP_INSTALLED=false";
    static final String LF_ONLY_SECOND_LINE = "SETUP_PACKAGE=installed";

    private static final String INSTALL_COMMAND = "printf '" + INSTALL_OUTPUT + "\\n'";
    private static final String CHECK_COMMAND =
            "printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    private static final String LF_ONLY_CHECK_COMMAND =
            "printf '" + LF_ONLY_FIRST_LINE + "\\n"
                    + LF_ONLY_SECOND_LINE + "\\n'";
    private static final String OPEN_COMMAND = "printf '" + OPEN_OUTPUT + "\\n'";
    private static final String UNINSTALL_COMMAND =
            "printf '" + UNINSTALL_OUTPUT + "\\n'";
    private static final String PURGE_COMMAND = "printf '" + PURGE_OUTPUT + "\\n'";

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
        return new SetupTestAgent(MINIMAL);
    }

    private boolean full() {
        return FULL.equals(recipe);
    }

    private boolean lfOnly() {
        return LF_ONLY.equals(recipe);
    }

    @Override
    public String id() {
        if (full()) {
            return "synthetic-full";
        }
        return lfOnly() ? "synthetic-lf-only" : "synthetic-minimal";
    }

    @Override
    public String displayName() {
        if (full()) {
            return "Synthetic Full";
        }
        return lfOnly() ? "Synthetic LF Only" : "Synthetic Minimal";
    }

    @Override
    public Consent consent() {
        return Consent.of(
                "Install " + displayName(),
                "about 12 MB",
                Collections.singletonList("https://example.invalid/" + id()),
                installCommand());
    }

    @Override
    public String installCommand() {
        return INSTALL_COMMAND;
    }

    @Override
    public String checkCommand() {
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
                        "Remove the package and all user data.",
                        PURGE_COMMAND));
    }

    @Override
    public Set<Capability> capabilities() {
        if (!full()) {
            return Collections.emptySet();
        }
        return EnumSet.of(Capability.OPEN_AGENT, Capability.PURGE,
                Capability.DIAGNOSTICS);
    }
}
