/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * An optional feature the shared flow may expose for an agent.
 *
 * <p>Features are capability-driven: the flow checks for a capability before it
 * shows the action. An app that does not declare a capability stays on the
 * smaller screen without any agent-specific branching in the framework.
 */
public enum Capability {

    /**
     * The agent can be started in the framework's terminal after setup.
     */
    OPEN_AGENT,

    /**
     * The recipe offers an uninstall option that removes user data.
     */
    PURGE,

    /**
     * The app can collect and show installer diagnostics.
     */
    DIAGNOSTICS,

    /**
     * The setup command can be shown for use through {@code adb shell}.
     */
    ADB_COMMAND
}
