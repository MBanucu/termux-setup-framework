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
 * It also owns the Termux readiness check ({@link
 * io.github.mbanucu.termux.setup.TermuxPreflight}), the state machine every
 * screen follows ({@link io.github.mbanucu.termux.setup.SetupFlow}) and the
 * CI-style summary of that state ({@link
 * io.github.mbanucu.termux.setup.SetupPipeline}).
 *
 * <p>The state machine depends on {@link
 * io.github.mbanucu.termux.setup.CommandTransport}, not on Termux. The AAR
 * supplies the Android probes ({@link
 * io.github.mbanucu.termux.setup.AndroidTermuxProbes}) and, in the screen
 * layer, a transport backed by the pinned {@code termux-run-command} and
 * {@code termux-result} artifacts. The JVM tests replace both with fakes, so
 * the flow and its rules are exercised without a device.
 *
 * <p>The package contains no agent names or agent-specific commands; those
 * belong to the consuming app. See the repository README for the status line
 * format, a recipe example and the flow's transition rules.
 */
package io.github.mbanucu.termux.setup;
