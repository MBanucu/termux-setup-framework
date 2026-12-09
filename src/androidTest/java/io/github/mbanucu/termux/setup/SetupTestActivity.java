/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The host activity the instrumentation suite launches.
 *
 * <p>It is the smallest possible consumer: pick the synthetic recipe from the
 * launch intent and use the framework's default Termux transport and Android
 * probes. Everything else is the shared screen layer under test.
 *
 * <p>An {@link #EXTRA_PROBES} value of {@link #PROBES_MISSING_PERMISSION} swaps
 * in fake probes that report Termux as installed and RUN_COMMAND as missing, so
 * the suite can render the remediation state without revoking the test APK's
 * real grant.
 *
 * <p>An {@link #EXTRA_HOST_ACTIONS} value adds deterministic fake shortcuts so
 * the suite can check the host-action hook without a second host activity.
 */
public final class SetupTestActivity extends SetupActivity {

    static final String EXTRA_RECIPE = "setup_test_recipe";
    static final String EXTRA_PROBES = "setup_test_probes";
    static final String EXTRA_HOST_ACTIONS = "setup_test_host_actions";
    static final String EXTRA_AUTO_CHECK = "setup_test_auto_check";
    static final String AUTO_CHECK_OFF = "off";
    static final String PROBES_MISSING_PERMISSION = "missing-permission";
    static final String PROBES_NO_TERMUX = "no-termux";
    static final String HOST_ACTIONS_SINGLE = "single";
    static final String HOST_ACTIONS_DUPLICATE = "duplicate";
    static final String HOST_ACTIONS_NULL_ENTRIES = "null-entries";
    static final String HOST_ACTIONS_NULL_LIST = "null-list";
    static final String HOST_ACTIONS_GATED = "gated";

    static final String HOST_ACTION_ID = "host-primary";
    static final String HOST_ACTION_LABEL = "Open host app";
    static final String HOST_ACTION_DESCRIPTION = "Opens the host app";
    static final String HOST_ACTION_SECONDARY_ID = "host-secondary";
    static final String HOST_ACTION_SECONDARY_LABEL = "Open host tools";
    static final String HOST_ACTION_SECONDARY_DESCRIPTION = "Opens the host tools";
    static final String HOST_ACTION_DUPLICATE_ID = "host-duplicate";
    static final String HOST_ACTION_FIRST_LABEL = "First host action";
    static final String HOST_ACTION_SECOND_LABEL = "Second host action";
    static final String HOST_ACTION_FIRST_RUN = "first";
    static final String HOST_ACTION_SECOND_RUN = "second";
    static final String HOST_ACTION_NULL_ENTRY_ID = "host-null-entry";
    static final String HOST_ACTION_NULL_ENTRY_LABEL = "Open null-entry action";
    static final String HOST_ACTION_GATED_ID = "host-gated";
    static final String HOST_ACTION_GATED_LABEL = "Open gated host app";
    static final String HOST_ACTION_GATED_DESCRIPTION =
            "Opens the host app when the agent is installed";

    private static boolean forceNight;
    private static float fontScaleOverride;

    private final Map<String, Integer> hostActionRunCounts = new HashMap<>();
    private boolean hostActionOffMainThread;
    private int sentCommandCount;
    private int closedHandleCount;

    /**
     * Sets the font scale for activities launched next.
     *
     * <p>The instrumentation suite uses this to exercise the same screens at
     * 1.3x without changing the emulator's system settings. Zero restores the
     * inherited scale.
     *
     * @param scale the font scale, or zero for the system value
     */
    static void setFontScaleOverride(float scale) {
        fontScaleOverride = scale;
    }

    @Override
    protected CommandTransport createTransport() {
        final CommandTransport delegate = super.createTransport();
        return new CommandTransport() {
            @Override
            public Handle send(Command command, Callback callback) {
                sentCommandCount++;
                final Handle handle = delegate.send(command, callback);
                if (handle == null) {
                    return null;
                }
                return new Handle() {
                    @Override
                    public void write(String text) {
                        handle.write(text);
                    }

                    @Override
                    public void resize(int columns, int rows) {
                        handle.resize(columns, rows);
                    }

                    @Override
                    public void close() {
                        closedHandleCount++;
                        handle.close();
                    }
                };
            }

            @Override
            public void close() {
                delegate.close();
            }
        };
    }

    /**
     * Makes the next activity instance resolve a night configuration.
     *
     * <p>The override has to happen in {@link #attachBaseContext(Context)},
     * before the activity has created its resources. The capture tests switch
     * this on for the night screenshots and back off afterwards, so the real
     * screenshots exercise the same {@code uiMode} branch as a system theme
     * change.
     */
    static void forceNight(boolean force) {
        forceNight = force;
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        if (forceNight || fontScaleOverride > 0f) {
            Configuration override = new Configuration(
                    newBase.getResources().getConfiguration());
            if (forceNight) {
                override.uiMode = (override.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                        | Configuration.UI_MODE_NIGHT_YES;
            }
            if (fontScaleOverride > 0f) {
                override.fontScale = fontScaleOverride;
            }
            applyOverrideConfiguration(override);
        }
        super.attachBaseContext(newBase);
    }

    @Override
    protected boolean autoCheckEnabled() {
        Intent intent = getIntent();
        return intent == null
                || !AUTO_CHECK_OFF.equals(intent.getStringExtra(EXTRA_AUTO_CHECK));
    }

    @Override
    protected SetupAgent agent() {
        String recipe = getIntent() == null
                ? SetupTestAgent.MINIMAL
                : getIntent().getStringExtra(EXTRA_RECIPE);
        return SetupTestAgent.of(recipe);
    }

    @Override
    protected TermuxPreflight.Probes probes() {
        Intent intent = getIntent();
        if (intent != null) {
            String probes = intent.getStringExtra(EXTRA_PROBES);
            if (PROBES_MISSING_PERMISSION.equals(probes)) {
                return new MissingPermissionProbes();
            }
            if (PROBES_NO_TERMUX.equals(probes)) {
                return new NoTermuxProbes();
            }
        }
        return super.probes();
    }

    @Override
    protected List<SetupHostAction> hostActions() {
        Intent intent = getIntent();
        String mode = intent == null ? null : intent.getStringExtra(EXTRA_HOST_ACTIONS);
        if (HOST_ACTIONS_NULL_LIST.equals(mode)) {
            return null;
        }
        if (HOST_ACTIONS_SINGLE.equals(mode)) {
            return Arrays.asList(
                    SetupHostAction.of(HOST_ACTION_ID, HOST_ACTION_LABEL,
                            HOST_ACTION_DESCRIPTION,
                            () -> recordHostAction(HOST_ACTION_ID)),
                    SetupHostAction.of(HOST_ACTION_SECONDARY_ID,
                            HOST_ACTION_SECONDARY_LABEL,
                            HOST_ACTION_SECONDARY_DESCRIPTION,
                            () -> recordHostAction(HOST_ACTION_SECONDARY_ID)));
        }
        if (HOST_ACTIONS_DUPLICATE.equals(mode)) {
            return Arrays.asList(
                    SetupHostAction.of(HOST_ACTION_DUPLICATE_ID, HOST_ACTION_FIRST_LABEL,
                            "First duplicate wins",
                            () -> recordHostAction(HOST_ACTION_FIRST_RUN)),
                    SetupHostAction.of(HOST_ACTION_DUPLICATE_ID, HOST_ACTION_SECOND_LABEL,
                            "Second duplicate loses",
                            () -> recordHostAction(HOST_ACTION_SECOND_RUN)));
        }
        if (HOST_ACTIONS_NULL_ENTRIES.equals(mode)) {
            List<SetupHostAction> actions = new ArrayList<>();
            actions.add(null);
            actions.add(SetupHostAction.of(HOST_ACTION_NULL_ENTRY_ID,
                    HOST_ACTION_NULL_ENTRY_LABEL,
                    () -> recordHostAction(HOST_ACTION_NULL_ENTRY_ID)));
            actions.add(null);
            return actions;
        }
        if (HOST_ACTIONS_GATED.equals(mode)) {
            return Collections.singletonList(
                    SetupHostAction.of(HOST_ACTION_GATED_ID, HOST_ACTION_GATED_LABEL,
                            HOST_ACTION_GATED_DESCRIPTION,
                            () -> recordHostAction(HOST_ACTION_GATED_ID))
                            .enabledWhen(status -> status != null && status.installed()));
        }
        return Collections.emptyList();
    }

    int hostActionRuns(String key) {
        Integer count = hostActionRunCounts.get(key);
        return count == null ? 0 : count;
    }

    boolean hostActionRanOffMainThread() {
        return hostActionOffMainThread;
    }

    int sentCommandCount() {
        return sentCommandCount;
    }

    int closedHandleCount() {
        return closedHandleCount;
    }

    private void recordHostAction(String key) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            hostActionOffMainThread = true;
        }
        hostActionRunCounts.put(key, hostActionRuns(key) + 1);
    }

    private static final class MissingPermissionProbes implements TermuxPreflight.Probes {

        @Override
        public boolean isTermuxInstalled() {
            return true;
        }

        @Override
        public boolean isRunCommandPermissionGranted() {
            return false;
        }
    }

    private static final class NoTermuxProbes implements TermuxPreflight.Probes {

        @Override
        public boolean isTermuxInstalled() {
            return false;
        }

        @Override
        public boolean isRunCommandPermissionGranted() {
            return false;
        }
    }
}
