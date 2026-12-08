/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One readiness check a {@link SetupActivity} host app owns.
 *
 * <p>The framework's own readiness card answers three questions about Termux
 * from Android's package and permission state. A host often has one more
 * question that only it can answer, such as whether adb is reachable over
 * loopback and can repair Termux's private settings. This value carries that
 * question's label, current state and last detail, plus the actions that run
 * the check and its repairs.
 *
 * <p>The host rebuilds the value after every step and calls
 * {@link SetupActivity#refreshHostChecks()}; the check keeps no state here, so a
 * card can never render a result older than the one the host last recorded.
 *
 * <p>The label and detail are shown as text, the detail under the row when it is
 * not blank, and the actions become buttons in the check's own tile on the
 * readiness details page. Ids are compared exactly; within one host list the
 * first check with an id wins.
 */
public final class SetupHostCheck {

    /** How a host check's result reads in the readiness row. */
    public enum State {
        /** The check passed. */
        OK,
        /** The check ran and found a problem, or could not run at all. */
        ATTENTION,
        /** The check has not run yet. */
        UNKNOWN
    }

    private final String id;
    private final String label;
    private final State state;
    private final String detail;
    private final List<SetupHostAction> actions;
    private final boolean showTile;

    /**
     * Creates a host check with its actions.
     *
     * @param id the stable, host-unique id
     * @param label the visible row label
     * @param state the last result; never {@code null}
     * @param detail one short line under the row; {@code null} or blank means
     *     no detail
     * @param actions the actions for the check's tile, in order; {@code null}
     *     means none
     * @throws IllegalArgumentException when the id or label is blank, or the
     *     state is {@code null}
     */
    public SetupHostCheck(String id, String label, State state, String detail,
            List<SetupHostAction> actions) {
        this(id, label, state, detail, actions, true);
    }

    private SetupHostCheck(String id, String label, State state, String detail,
            List<SetupHostAction> actions, boolean showTile) {
        if (isBlank(id)) {
            throw new IllegalArgumentException("id is required");
        }
        if (isBlank(label)) {
            throw new IllegalArgumentException("label is required");
        }
        if (state == null) {
            throw new IllegalArgumentException("state is required");
        }
        this.id = id;
        this.label = label;
        this.state = state;
        this.detail = isBlank(detail) ? null : detail;
        List<SetupHostAction> kept = new ArrayList<>();
        if (actions != null) {
            for (SetupHostAction action : actions) {
                if (action != null) {
                    kept.add(action);
                }
            }
        }
        this.actions = kept.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(kept);
        this.showTile = showTile;
    }

    /**
     * Creates a host check without actions.
     *
     * @param id the stable, host-unique id
     * @param label the visible row label
     * @param state the last result
     * @param detail one short line under the row; may be {@code null} or blank
     * @return a new host check
     * @throws IllegalArgumentException when the id or label is blank, or the
     *     state is {@code null}
     */
    public static SetupHostCheck of(String id, String label, State state, String detail) {
        return new SetupHostCheck(id, label, state, detail, null);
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
     * The visible row label.
     *
     * @return the label, never {@code null} or blank
     */
    public String label() {
        return label;
    }

    /**
     * The last result.
     *
     * @return the state, never {@code null}
     */
    public State state() {
        return state;
    }

    /**
     * The one-line detail under the row.
     *
     * @return the detail, or {@code null} when the host supplied none
     */
    public String detail() {
        return detail;
    }

    /**
     * The actions for the check's tile.
     *
     * @return an unmodifiable list, possibly empty, never {@code null}
     */
    public List<SetupHostAction> actions() {
        return actions;
    }

    /**
     * Whether the pages draw their own card for this check.
     *
     * <p>A check with a card is not repeated as a row in the Termux readiness
     * cards, on the Overview and Setup pages alike. The card is a gateway to
     * the check's own page, where its full detail and its actions live. A
     * check with nothing to run can stay a readiness row and skip the card.
     *
     * @return {@code true} unless {@link #withoutTile()} made a copy
     */
    public boolean showsTile() {
        return showTile;
    }

    /**
     * Returns a copy the pages draw no card for.
     *
     * <p>The copy keeps the label, state, detail and actions, so a host can
     * keep one value and still choose where it appears.
     *
     * @return a copy that is drawn only as a row in the readiness cards
     */
    public SetupHostCheck withoutTile() {
        return new SetupHostCheck(id, label, state, detail, actions, false);
    }

    @Override
    public String toString() {
        return "SetupHostCheck{id='" + id + "', label='" + label
                + "', state=" + state + ", actions=" + actions.size()
                + ", tile=" + showTile + "}";
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
