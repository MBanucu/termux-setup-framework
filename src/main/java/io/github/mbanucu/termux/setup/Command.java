/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Objects;

/**
 * One command the flow asks a {@link CommandTransport} to run.
 *
 * <p>The command text comes from the recipe. The purpose lets a transport
 * choose how to run it without knowing the agent: an install, check or uninstall
 * command is read-only output, while an open command may take keyboard input in
 * the framework's terminal. The framework itself never adds an agent command.
 */
public final class Command {

    /** What the command is for. */
    public enum Purpose {
        /** Install or repair the agent. */
        INSTALL,
        /** Read the agent's structured status. */
        CHECK,
        /** Start the agent. */
        OPEN,
        /** Remove the agent or its data. */
        UNINSTALL
    }

    private final Purpose purpose;
    private final String command;
    private final String label;
    private final String description;
    private final boolean interactive;

    private Command(Purpose purpose, String command, String label, String description,
            boolean interactive) {
        this.purpose = Objects.requireNonNull(purpose, "purpose");
        if (command == null || command.trim().isEmpty()) {
            throw new IllegalArgumentException("command must not be blank");
        }
        this.command = command;
        this.label = label == null ? "" : label;
        this.description = description == null ? "" : description;
        this.interactive = interactive;
    }

    /**
     * An install command.
     *
     * @param command the exact shell command
     * @param label the short label shown in Termux's notification
     * @param description the longer description shown with it
     * @return the command
     */
    public static Command install(String command, String label, String description) {
        return new Command(Purpose.INSTALL, command, label, description, false);
    }

    /**
     * A status check command.
     *
     * @param command the exact shell command
     * @param label the short label shown in Termux's notification
     * @param description the longer description shown with it
     * @return the command
     */
    public static Command check(String command, String label, String description) {
        return new Command(Purpose.CHECK, command, label, description, false);
    }

    /**
     * An open command.
     *
     * <p>An open command is interactive: the framework's run page may forward
     * typed input to it. Commands that exit immediately are still valid.
     *
     * @param command the exact shell command
     * @param label the short label shown in Termux's notification
     * @param description the longer description shown with it
     * @return the command
     */
    public static Command open(String command, String label, String description) {
        return new Command(Purpose.OPEN, command, label, description, true);
    }

    /**
     * An uninstall command.
     *
     * @param command the exact shell command
     * @param label the short label shown in Termux's notification
     * @param description the longer description shown with it
     * @return the command
     */
    public static Command uninstall(String command, String label, String description) {
        return new Command(Purpose.UNINSTALL, command, label, description, false);
    }

    /** @return what the command is for */
    public Purpose purpose() {
        return purpose;
    }

    /** @return the exact shell command */
    public String command() {
        return command;
    }

    /** @return the short label, never {@code null} */
    public String label() {
        return label;
    }

    /** @return the longer description, never {@code null} */
    public String description() {
        return description;
    }

    /** @return whether the run page may forward keyboard input to this command */
    public boolean interactive() {
        return interactive;
    }

    @Override
    public String toString() {
        return "Command{purpose=" + purpose + ", label='" + label + "', interactive="
                + interactive + "}";
    }
}
