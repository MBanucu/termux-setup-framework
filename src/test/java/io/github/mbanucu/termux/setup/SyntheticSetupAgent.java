/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.List;
import java.util.Set;

/**
 * A recipe used only by the framework's JVM tests.
 *
 * <p>It is synthetic on purpose: no real installer, no network, no names from a
 * consuming app. The commands are placeholders that are never executed.
 */
public final class SyntheticSetupAgent implements SetupAgent {

    public static final String AGENT_ID = "synthetic-agent";
    public static final String DISPLAY_NAME = "Synthetic Agent";
    public static final String INSTALL_COMMAND = "synthetic-agent install --yes";
    public static final String OPEN_COMMAND = "synthetic-agent";
    public static final String CHECK_COMMAND =
            "printf 'SETUP_INSTALLED=true\\n"
                    + "SETUP_VERSION=1.2.3\\n"
                    + "SETUP_PACKAGE=installed\\n"
                    + "SETUP_RUNTIME=ready\\n'";
    public static final String CHECK_OUTPUT =
            "SETUP_INSTALLED=true\n"
                    + "SETUP_VERSION=1.2.3\n"
                    + "SETUP_PACKAGE=installed\n"
                    + "SETUP_RUNTIME=ready\n";

    @Override
    public String id() {
        return AGENT_ID;
    }

    @Override
    public String displayName() {
        return DISPLAY_NAME;
    }

    @Override
    public Consent consent() {
        return Consent.of(
                "Install Synthetic Agent",
                "about 12 MB",
                List.of("https://example.invalid/synthetic-agent"),
                INSTALL_COMMAND);
    }

    @Override
    public String installCommand() {
        return INSTALL_COMMAND;
    }

    @Override
    public String checkCommand() {
        return CHECK_COMMAND;
    }

    @Override
    public String openCommand() {
        return OPEN_COMMAND;
    }

    @Override
    public List<UninstallOption> uninstallOptions() {
        return List.of(
                UninstallOption.of(
                        "uninstall",
                        "Uninstall Synthetic Agent",
                        "Remove the package but keep user data.",
                        "synthetic-agent uninstall"),
                UninstallOption.destructive(
                        "purge",
                        "Uninstall and delete data",
                        "Remove the package and all synthetic user data.",
                        "synthetic-agent uninstall --purge"));
    }

    @Override
    public Set<Capability> capabilities() {
        return Set.of(Capability.OPEN_AGENT, Capability.PURGE, Capability.DIAGNOSTICS);
    }
}
