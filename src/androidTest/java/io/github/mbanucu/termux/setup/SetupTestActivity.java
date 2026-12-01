/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * The host activity the instrumentation suite launches.
 *
 * <p>It is the smallest possible consumer: pick the synthetic recipe from the
 * launch intent and use the framework's default Termux transport and Android
 * probes. Everything else is the shared screen layer under test.
 */
public final class SetupTestActivity extends SetupActivity {

    static final String EXTRA_RECIPE = "setup_test_recipe";

    @Override
    protected SetupAgent agent() {
        String recipe = getIntent() == null
                ? SetupTestAgent.MINIMAL
                : getIntent().getStringExtra(EXTRA_RECIPE);
        return SetupTestAgent.of(recipe);
    }
}
