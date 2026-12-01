/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * One uninstall action offered for an agent.
 *
 * <p>Options are ordered by the recipe. A normal uninstall removes the package
 * and its repository wiring; a destructive option such as a purge also removes
 * user data and must set {@link #destructive()} so the flow can require a
 * second confirmation. A destructive option is only exposed when the recipe
 * declares {@link Capability#PURGE}.
 */
public final class UninstallOption {

    private final String id;
    private final String label;
    private final String description;
    private final String command;
    private final boolean destructive;

    /**
     * Creates an uninstall option.
     *
     * @param id the stable, recipe-unique id, for example {@code uninstall}
     * @param label the button or list label
     * @param description one sentence explaining what is removed
     * @param command the exact command sent to Termux
     * @param destructive whether user data is removed
     */
    public UninstallOption(String id, String label, String description, String command,
            boolean destructive) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.command = command;
        this.destructive = destructive;
    }

    /**
     * Convenience factory for a non-destructive option.
     *
     * @param id the stable, recipe-unique id
     * @param label the button or list label
     * @param description one sentence explaining what is removed
     * @param command the exact command sent to Termux
     * @return a new option
     */
    public static UninstallOption of(String id, String label, String description,
            String command) {
        return new UninstallOption(id, label, description, command, false);
    }

    /**
     * Convenience factory for a destructive option.
     *
     * @param id the stable, recipe-unique id
     * @param label the button or list label
     * @param description one sentence explaining what is removed
     * @param command the exact command sent to Termux
     * @return a new option marked destructive
     */
    public static UninstallOption destructive(String id, String label, String description,
            String command) {
        return new UninstallOption(id, label, description, command, true);
    }

    /**
     * The stable, recipe-unique id.
     *
     * @return the id, possibly {@code null} before validation
     */
    public String id() {
        return id;
    }

    /**
     * The user-facing label.
     *
     * @return the label, possibly {@code null} before validation
     */
    public String label() {
        return label;
    }

    /**
     * The one-sentence explanation of what is removed.
     *
     * @return the description, possibly {@code null}
     */
    public String description() {
        return description;
    }

    /**
     * The exact command sent to Termux.
     *
     * @return the command, possibly {@code null} before validation
     */
    public String command() {
        return command;
    }

    /**
     * Whether this option removes user data.
     *
     * @return {@code true} for a purge-style option
     */
    public boolean destructive() {
        return destructive;
    }

    @Override
    public String toString() {
        return "UninstallOption{id='" + id + "', label='" + label + "', destructive="
                + destructive + "}";
    }
}
