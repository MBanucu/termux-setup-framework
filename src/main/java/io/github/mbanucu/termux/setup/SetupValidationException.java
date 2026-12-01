/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thrown when a {@link SetupAgent} recipe is incomplete or inconsistent.
 *
 * <p>The exception carries every violation, not only the first, so a recipe
 * author can fix them in one pass. {@link SetupAgentValidator#validate(SetupAgent)}
 * is the only intended producer.
 */
public final class SetupValidationException extends IllegalArgumentException {

    private final String agentId;
    private final List<String> violations;

    /**
     * Creates the exception.
     *
     * @param agentId the recipe id, or {@code null} when it is missing
     * @param violations the non-empty list of violations
     */
    public SetupValidationException(String agentId, List<String> violations) {
        super(buildMessage(agentId, violations));
        this.agentId = agentId;
        this.violations = Collections.unmodifiableList(new ArrayList<>(violations));
    }

    /**
     * The recipe id that failed validation.
     *
     * @return the id, or {@code null} when the recipe has no id
     */
    public String agentId() {
        return agentId;
    }

    /**
     * Every violation found.
     *
     * @return an unmodifiable list, never empty
     */
    public List<String> violations() {
        return violations;
    }

    private static String buildMessage(String agentId, List<String> violations) {
        String subject = agentId == null || agentId.trim().isEmpty()
                ? "setup agent"
                : "setup agent '" + agentId + "'";
        StringBuilder message = new StringBuilder(subject).append(" is invalid: ");
        for (int i = 0; i < violations.size(); i++) {
            if (i > 0) {
                message.append("; ");
            }
            message.append(violations.get(i));
        }
        return message.toString();
    }
}
