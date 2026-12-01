/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.List;
import java.util.Set;

/**
 * One agent's setup recipe.
 *
 * <p>The framework owns the flow, the screens and the Termux transport. A
 * consuming app supplies the agent-specific facts through this interface: the
 * commands it would send, the consent it shows before sending them, the
 * uninstall choices it offers and the capabilities the rest of the flow may
 * expose. The framework itself never hardcodes an agent name or command.
 *
 * <p>Implementations are immutable values in practice. {@link
 * SetupAgentValidator} checks the recipe before it is used; a recipe that fails
 * validation must not reach a consent screen.
 */
public interface SetupAgent {

    /**
     * Stable machine-readable identifier, for example {@code my-agent}.
     *
     * <p>It is used in diagnostics and to keep recipes distinct. It is not a
     * package name and is never shown to the user.
     *
     * @return the non-blank recipe id
     */
    String id();

    /**
     * Human-readable product name shown in headings and consent.
     *
     * @return the non-blank display name
     */
    String displayName();

    /**
     * The disclosure shown before any command runs.
     *
     * @return the consent, never {@code null}
     */
    Consent consent();

    /**
     * The exact command sent to Termux to install or repair the agent.
     *
     * <p>The command runs in the user's Termux environment. It must be
     * self-contained and safe to re-run where the underlying installer allows
     * that.
     *
     * @return the non-blank install command
     */
    String installCommand();

    /**
     * The command that reports a structured {@link SetupStatus}.
     *
     * <p>The output is parsed by {@link SetupStatusParser}; see the README for
     * the line format. A check command must not change the installation.
     *
     * @return the non-blank check command
     */
    String checkCommand();

    /**
     * The command that starts the agent in the framework's terminal.
     *
     * <p>Required when {@link #capabilities()} contains {@link
     * Capability#OPEN_AGENT}; an empty or {@code null} value is allowed when the
     * capability is absent, because an app without the open action has nothing
     * to run. The framework uses this command directly, so it never needs an
     * agent-specific branch to open the product.
     *
     * @return the command, non-blank when {@link Capability#OPEN_AGENT} is
     *     declared
     */
    String openCommand();

    /**
     * The uninstall choices this agent supports, in display order.
     *
     * <p>An agent without uninstall support returns an empty list. A destructive
     * choice such as a purge must be marked as such in its {@link
     * UninstallOption} and requires the {@link Capability#PURGE} capability.
     *
     * @return the options, never {@code null}
     */
    List<UninstallOption> uninstallOptions();

    /**
     * The features the flow may expose for this agent.
     *
     * <p>Capabilities are additive. A missing capability hides the corresponding
     * action instead of failing when it is requested.
     *
     * @return the capabilities, never {@code null}
     */
    Set<Capability> capabilities();
}
