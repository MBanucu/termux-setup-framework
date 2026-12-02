/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Intent;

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
 */
public final class SetupTestActivity extends SetupActivity {

    static final String EXTRA_RECIPE = "setup_test_recipe";
    static final String EXTRA_PROBES = "setup_test_probes";
    static final String PROBES_MISSING_PERMISSION = "missing-permission";
    static final String PROBES_NO_TERMUX = "no-termux";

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
