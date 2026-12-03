/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.function.Predicate;

/**
 * One app-specific shortcut a {@link SetupActivity} host adds to the HOME stage.
 *
 * <p>An action is a small immutable value: a stable id, a label, an optional
 * short description, a {@link Runnable} and an optional enabled predicate. The
 * framework only renders and orders host actions; it does not interpret the id
 * or run anything on its own. The description is used as the accessibility
 * content description, so a host should supply one when the label alone is not
 * clear.
 *
 * <p>The action runs on the UI thread when the user taps its Overview button or
 * its row in the hamburger menu. The host owns any activity start or other side
 * effect, and must not retain the activity beyond its lifetime.
 *
 * <p>An action is enabled by default. A host that needs the agent's parsed
 * status can gate it, for example to keep an open shortcut disabled until a
 * check has confirmed the agent is installed:
 *
 * <pre>{@code
 * SetupHostAction.of("open-agent", "Open Example Agent",
 *         "Starts Example Agent in Termux", this::openAgent)
 *     .enabledWhen(status -> status != null && status.installed());
 * }</pre>
 *
 * <p>Ids are compared exactly. Within one host list the first action with an id
 * wins, so a duplicate later in the list is ignored.
 */
public final class SetupHostAction {

    private final String id;
    private final String label;
    private final String description;
    private final Runnable action;
    private final Predicate<SetupStatus> enabledWhen;

    /**
     * Creates a host action that is enabled for every status.
     *
     * @param id the stable, host-unique id
     * @param label the visible button and menu label
     * @param description a short explanation for accessibility; {@code null} or
     *     blank means no description
     * @param action the code to run on the UI thread; never {@code null}
     * @throws IllegalArgumentException when the id or label is blank, or the
     *     action is {@code null}
     */
    public SetupHostAction(String id, String label, String description, Runnable action) {
        this(id, label, description, action, status -> true);
    }

    /**
     * Creates a host action with an enabled predicate.
     *
     * @param id the stable, host-unique id
     * @param label the visible button and menu label
     * @param description a short explanation for accessibility; {@code null} or
     *     blank means no description
     * @param action the code to run on the UI thread; never {@code null}
     * @param enabledWhen decides whether the action is enabled for the current
     *     status; receives {@code null} before the first check; never
     *     {@code null}
     * @throws IllegalArgumentException when the id or label is blank, the action
     *     is {@code null}, or the predicate is {@code null}
     */
    public SetupHostAction(String id, String label, String description, Runnable action,
            Predicate<SetupStatus> enabledWhen) {
        if (isBlank(id)) {
            throw new IllegalArgumentException("id is required");
        }
        if (isBlank(label)) {
            throw new IllegalArgumentException("label is required");
        }
        if (action == null) {
            throw new IllegalArgumentException("action is required");
        }
        if (enabledWhen == null) {
            throw new IllegalArgumentException("enabledWhen is required");
        }
        this.id = id;
        this.label = label;
        this.description = isBlank(description) ? null : description;
        this.action = action;
        this.enabledWhen = enabledWhen;
    }

    /**
     * Creates a host action without a description.
     *
     * @param id the stable, host-unique id
     * @param label the visible button and menu label
     * @param action the code to run on the UI thread
     * @return a new host action
     * @throws IllegalArgumentException when the id or label is blank, or the
     *     action is {@code null}
     */
    public static SetupHostAction of(String id, String label, Runnable action) {
        return new SetupHostAction(id, label, null, action);
    }

    /**
     * Creates a host action with an optional description.
     *
     * @param id the stable, host-unique id
     * @param label the visible button and menu label
     * @param description a short explanation for accessibility; may be
     *     {@code null} or blank
     * @param action the code to run on the UI thread
     * @return a new host action
     * @throws IllegalArgumentException when the id or label is blank, or the
     *     action is {@code null}
     */
    public static SetupHostAction of(String id, String label, String description,
            Runnable action) {
        return new SetupHostAction(id, label, description, action);
    }

    /**
     * The stable, host-unique id.
     *
     * @return the id, never {@code null} or blank
     */
    public String id() {
        return id;
    }

    /**
     * The visible label.
     *
     * @return the label, never {@code null} or blank
     */
    public String label() {
        return label;
    }

    /**
     * The short accessibility description.
     *
     * @return the description, or {@code null} when the host supplied none
     */
    public String description() {
        return description;
    }

    /**
     * The code to run when the user taps this action.
     *
     * @return the action, never {@code null}
     */
    public Runnable action() {
        return action;
    }

    /**
     * Whether this action should be enabled for a status.
     *
     * @param status the last parsed status, or {@code null} before a check
     * @return the predicate's result
     */
    public boolean isEnabled(SetupStatus status) {
        return enabledWhen.test(status);
    }

    /**
     * Returns a copy whose enabled state depends on the parsed status.
     *
     * <p>The predicate receives {@code null} before the first check. The action
     * is still rendered when the predicate is false; a disabled action keeps
     * its label and description so the host does not need to remove and re-add
     * it between renders.
     *
     * @param enabledWhen decides whether the action is enabled; never
     *     {@code null}
     * @return a copy with the predicate
     * @throws IllegalArgumentException when the predicate is {@code null}
     */
    public SetupHostAction enabledWhen(Predicate<SetupStatus> enabledWhen) {
        return new SetupHostAction(id, label, description, action, enabledWhen);
    }

    @Override
    public String toString() {
        return "SetupHostAction{id='" + id + "', label='" + label
                + "', description='" + description + "'}";
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
