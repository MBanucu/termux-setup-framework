/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import io.github.mbanucu.R;
import java.util.ArrayList;
import java.util.List;

/**
 * The single registry of contextual help topics.
 *
 * <p>Every info button and the Help page read from this enum. A topic has a
 * stable id, a title, a body, a content description, a stable Help row id and
 * exactly one group. Inline controls are deliberately few: one per readiness
 * card, status card and action group, plus the About version, so the same entry
 * is the short dialog copy and the full Help row. The text lives in
 * {@code strings.xml}; a body that
 * needs the recipe's display name uses {@code %1$s}. Nothing here names an
 * agent or a product.
 *
 * <p>The registry is plain Java so the JVM tests can check the ids, resources
 * and groups without an Android runtime. The Help page must never keep a second
 * topic list: it iterates {@link #values()} and {@link #forGroup(Group)}.
 */
public enum SetupHelp {

    WHAT_THIS_APP_DOES("what_this_app_does", Group.BEFORE_YOU_START,
            R.string.setup_help_what_title,
            R.string.setup_help_what_body,
            R.string.setup_help_what_description,
            R.id.setup_help_row_what_this_app_does),
    HOW_READINESS_IS_CHECKED("how_readiness_is_checked", Group.BEFORE_YOU_START,
            R.string.setup_help_readiness_title,
            R.string.setup_help_readiness_body,
            R.string.setup_help_readiness_description,
            R.id.setup_help_row_how_readiness_is_checked),
    TERMUX("termux", Group.BEFORE_YOU_START,
            R.string.setup_help_termux_title,
            R.string.setup_help_termux_body,
            R.string.setup_help_termux_description,
            R.id.setup_help_row_termux),
    RUN_COMMAND_PERMISSION("run_command_permission", Group.BEFORE_YOU_START,
            R.string.setup_help_permission_title,
            R.string.setup_help_permission_body,
            R.string.setup_help_permission_description,
            R.id.setup_help_row_run_command_permission),
    ALLOW_EXTERNAL_APPS("allow_external_apps", Group.BEFORE_YOU_START,
            R.string.setup_help_external_title,
            R.string.setup_help_external_body,
            R.string.setup_help_external_description,
            R.id.setup_help_row_allow_external_apps),
    STATUS("status", Group.IF_SOMETHING_FAILS,
            R.string.setup_help_status_title,
            R.string.setup_help_status_body,
            R.string.setup_help_status_description,
            R.id.setup_help_row_status),
    PRIMARY_ACTION("primary_action", Group.SETUP_ACTIONS,
            R.string.setup_help_primary_title,
            R.string.setup_help_primary_body,
            R.string.setup_help_primary_description,
            R.id.setup_help_row_primary_action),
    REINSTALL("reinstall", Group.SETUP_ACTIONS,
            R.string.setup_help_reinstall_title,
            R.string.setup_help_reinstall_body,
            R.string.setup_help_reinstall_description,
            R.id.setup_help_row_reinstall),
    CHECK_SETUP("check_setup", Group.SETUP_ACTIONS,
            R.string.setup_help_check_title,
            R.string.setup_help_check_body,
            R.string.setup_help_check_description,
            R.id.setup_help_row_check_setup),
    UNINSTALL("uninstall", Group.SETUP_ACTIONS,
            R.string.setup_help_uninstall_title,
            R.string.setup_help_uninstall_body,
            R.string.setup_help_uninstall_description,
            R.id.setup_help_row_uninstall),
    REFRESH("refresh", Group.SETUP_ACTIONS,
            R.string.setup_help_refresh_title,
            R.string.setup_help_refresh_body,
            R.string.setup_help_refresh_description,
            R.id.setup_help_row_refresh),
    INSTALL_TERMUX("install_termux", Group.SETUP_ACTIONS,
            R.string.setup_help_install_termux_title,
            R.string.setup_help_install_termux_body,
            R.string.setup_help_install_termux_description,
            R.id.setup_help_row_install_termux),
    GRANT_TERMUX_PERMISSION("grant_termux_permission", Group.SETUP_ACTIONS,
            R.string.setup_help_grant_title,
            R.string.setup_help_grant_body,
            R.string.setup_help_grant_description,
            R.id.setup_help_row_grant_termux_permission),
    OPEN_APP_SETTINGS("open_app_settings", Group.SETUP_ACTIONS,
            R.string.setup_help_settings_title,
            R.string.setup_help_settings_body,
            R.string.setup_help_settings_description,
            R.id.setup_help_row_open_app_settings),
    DIAGNOSTICS("diagnostics", Group.IF_SOMETHING_FAILS,
            R.string.setup_help_diagnostics_title,
            R.string.setup_help_diagnostics_body,
            R.string.setup_help_diagnostics_description,
            R.id.setup_help_row_diagnostics),
    BUG_REPORT("bug_report", Group.ABOUT_THIS_APP,
            R.string.setup_help_report_title,
            R.string.setup_help_report_body,
            R.string.setup_help_report_description,
            R.id.setup_help_row_bug_report);

    private final String id;
    private final Group group;
    private final int titleRes;
    private final int bodyRes;
    private final int contentDescriptionRes;
    private final int rowId;

    SetupHelp(String id, Group group, int titleRes, int bodyRes, int contentDescriptionRes,
            int rowId) {
        this.id = id;
        this.group = group;
        this.titleRes = titleRes;
        this.bodyRes = bodyRes;
        this.contentDescriptionRes = contentDescriptionRes;
        this.rowId = rowId;
    }

    /**
     * The stable id used by tests and by a host that looks a topic up.
     *
     * @return the id, never {@code null} or blank
     */
    public String id() {
        return id;
    }

    /**
     * The Help page group this topic belongs to.
     *
     * @return the group, never {@code null}
     */
    public Group group() {
        return group;
    }

    /** @return the title string resource */
    public int titleRes() {
        return titleRes;
    }

    /** @return the body string resource, optionally formatted with the display name */
    public int bodyRes() {
        return bodyRes;
    }

    /** @return the info button content-description string resource */
    public int contentDescriptionRes() {
        return contentDescriptionRes;
    }

    /**
     * The stable id of this topic's row on the Help page.
     *
     * @return the row id resource, never {@code 0}
     */
    public int rowId() {
        return rowId;
    }

    /**
     * Returns the topics of one group in registry order.
     *
     * @param group the group to list
     * @return every topic in the group, never {@code null}
     */
    public static List<SetupHelp> forGroup(Group group) {
        List<SetupHelp> topics = new ArrayList<>();
        for (SetupHelp topic : values()) {
            if (topic.group == group) {
                topics.add(topic);
            }
        }
        return topics;
    }

    /**
     * The four sections of the Help page, in display order.
     *
     * <p>Every group has at least one topic; the JVM test fails the build when
     * a new group is added without one.
     */
    public enum Group {

        BEFORE_YOU_START(R.string.setup_help_group_before),
        SETUP_ACTIONS(R.string.setup_help_group_setup),
        IF_SOMETHING_FAILS(R.string.setup_help_group_failures),
        ABOUT_THIS_APP(R.string.setup_help_group_about);

        private final int titleRes;

        Group(int titleRes) {
            this.titleRes = titleRes;
        }

        /** @return the group heading string resource */
        public int titleRes() {
            return titleRes;
        }
    }
}
