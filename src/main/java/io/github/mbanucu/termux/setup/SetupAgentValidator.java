/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validates a {@link SetupAgent} recipe before the flow uses it.
 *
 * <p>The checks are intentionally about the safety-critical parts of the
 * contract:
 *
 * <ul>
 *   <li>the recipe and every uninstall option have a non-blank id;</li>
 *   <li>the install and check commands are non-blank;</li>
 *   <li>the open command is non-blank when {@link Capability#OPEN_AGENT} is
 *       declared;</li>
 *   <li>the consent has a non-blank command preview that matches the install
 *       command exactly;</li>
 *   <li>uninstall option ids are unique and every option has a command;</li>
 *   <li>a destructive uninstall option is paired with {@link Capability#PURGE};</li>
 *   <li>no list or set contains {@code null} entries.</li>
 * </ul>
 *
 * <p>{@link #validate(SetupAgent)} throws {@link SetupValidationException} with
 * every violation. The JVM tests exercise the same rules, so an invalid
 * synthetic recipe fails the build instead of reaching a device.
 */
public final class SetupAgentValidator {

    private SetupAgentValidator() {
    }

    /**
     * Collects every violation in a recipe.
     *
     * @param agent the recipe to check, possibly {@code null}
     * @return an unmodifiable list; empty when the recipe is valid
     */
    public static List<String> violations(SetupAgent agent) {
        List<String> violations = new ArrayList<>();
        if (agent == null) {
            violations.add("agent is required");
            return immutable(violations);
        }

        String id = agent.id();
        String subject = isBlank(id) ? "agent" : "agent '" + id + "'";
        if (isBlank(id)) {
            violations.add("agent id is required");
        }
        if (isBlank(agent.displayName())) {
            violations.add(subject + " displayName is required");
        }

        Consent consent = agent.consent();
        if (consent == null) {
            violations.add(subject + " consent is required");
        } else {
            if (isBlank(consent.title())) {
                violations.add(subject + " consent title is required");
            }
            if (isBlank(consent.commandPreview())) {
                violations.add(subject + " consent command preview is required");
            }
        }

        if (isBlank(agent.installCommand())) {
            violations.add(subject + " installCommand is required");
        }
        if (consent != null && !isBlank(consent.commandPreview())
                && !isBlank(agent.installCommand())
                && !consent.commandPreview().equals(agent.installCommand())) {
            violations.add(subject
                    + " consent command preview must match installCommand");
        }
        if (isBlank(agent.checkCommand())) {
            violations.add(subject + " checkCommand is required");
        }

        boolean openAgent = false;
        boolean purge = false;
        Set<Capability> capabilities = agent.capabilities();
        if (capabilities == null) {
            violations.add(subject + " capabilities is required (use an empty set)");
        } else {
            boolean nullCapability = false;
            for (Capability capability : capabilities) {
                if (capability == null) {
                    nullCapability = true;
                } else if (capability == Capability.OPEN_AGENT) {
                    openAgent = true;
                } else if (capability == Capability.PURGE) {
                    purge = true;
                }
            }
            if (nullCapability) {
                violations.add(subject + " capabilities must not contain null");
            }
        }

        if (openAgent && isBlank(agent.openCommand())) {
            violations.add(subject + " openCommand is required when "
                    + "Capability.OPEN_AGENT is declared");
        }

        List<UninstallOption> options = agent.uninstallOptions();
        if (options == null) {
            violations.add(subject + " uninstallOptions is required (use an empty list)");
        } else {
            Set<String> optionIds = new HashSet<>();
            for (int i = 0; i < options.size(); i++) {
                UninstallOption option = options.get(i);
                if (option == null) {
                    violations.add(subject + " uninstallOptions[" + i + "] is null");
                    continue;
                }
                if (isBlank(option.id())) {
                    violations.add(subject + " uninstallOptions[" + i + "] id is required");
                } else if (!optionIds.add(option.id())) {
                    violations.add(subject + " uninstall option id '" + option.id()
                            + "' is duplicated");
                }
                if (isBlank(option.label())) {
                    violations.add(subject + " uninstall option '" + option.id()
                            + "' label is required");
                }
                if (isBlank(option.command())) {
                    violations.add(subject + " uninstall option '" + option.id()
                            + "' command is required");
                }
                if (option.destructive() && !purge) {
                    violations.add(subject + " uninstall option '" + option.id()
                            + "' requires Capability.PURGE");
                }
            }
        }

        return immutable(violations);
    }

    /**
     * Validates a recipe and throws on the first set of violations.
     *
     * @param agent the recipe to check
     * @throws SetupValidationException when any violation is found
     */
    public static void validate(SetupAgent agent) {
        List<String> violations = violations(agent);
        if (!violations.isEmpty()) {
            throw new SetupValidationException(agent == null ? null : agent.id(), violations);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * A defensive copy that works on every supported Android API level. {@code
     * List.copyOf} is a Java 10 API and is not available on API 24.
     */
    private static List<String> immutable(List<String> values) {
        return Collections.unmodifiableList(new ArrayList<>(values));
    }
}
