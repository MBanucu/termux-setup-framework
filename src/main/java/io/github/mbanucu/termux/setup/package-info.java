/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

/**
 * The agent-agnostic setup contract shared by the Termux setup apps.
 *
 * <p>The package owns the recipe ({@link io.github.mbanucu.termux.setup.SetupAgent}),
 * its disclosure ({@link io.github.mbanucu.termux.setup.Consent}), the
 * uninstall choices ({@link io.github.mbanucu.termux.setup.UninstallOption}),
 * the capability flags ({@link io.github.mbanucu.termux.setup.Capability}) and
 * the common check result ({@link io.github.mbanucu.termux.setup.SetupStatus}).
 * It contains no agent names or agent-specific commands; those belong to the
 * consuming app.
 *
 * <p>See the repository README for the status line format and a recipe example.
 */
package io.github.mbanucu.termux.setup;
