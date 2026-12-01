/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public final class SetupAgentValidatorTest {

    @Test
    public void validSyntheticRecipePasses() {
        assertTrue(SetupAgentValidator.violations(new SyntheticSetupAgent()).isEmpty());
        SetupAgentValidator.validate(new SyntheticSetupAgent());
    }

    @Test
    public void nullAgentIsReported() {
        List<String> violations = SetupAgentValidator.violations(null);
        assertEquals(List.of("agent is required"), violations);
    }

    @Test
    public void missingAgentIdIsReported() {
        TestAgent agent = new TestAgent().id(" ");
        assertHasViolation(agent, "agent id is required");
    }

    @Test
    public void missingDisplayNameIsReported() {
        TestAgent agent = new TestAgent().displayName("");
        assertHasViolation(agent, "displayName is required");
    }

    @Test
    public void blankInstallCommandIsReported() {
        TestAgent agent = new TestAgent().installCommand("\t");
        assertHasViolation(agent, "installCommand is required");
    }

    @Test
    public void blankCheckCommandIsReported() {
        TestAgent agent = new TestAgent().checkCommand("");
        assertHasViolation(agent, "checkCommand is required");
    }

    @Test
    public void nullConsentIsReported() {
        TestAgent agent = new TestAgent().consent(null);
        assertHasViolation(agent, "consent is required");
    }

    @Test
    public void consentWithoutCommandPreviewIsReported() {
        TestAgent agent = new TestAgent()
                .consent(Consent.of("Install", "1 MB", List.of(), " "));
        assertHasViolation(agent, "consent command preview is required");
    }

    @Test
    public void consentPreviewMustMatchTheInstallCommand() {
        TestAgent agent = new TestAgent()
                .consent(Consent.of("Install", "1 MB", List.of(), "test-agent install --other"));
        assertHasViolation(agent, "consent command preview must match installCommand");
    }

    @Test
    public void duplicateUninstallIdsAreReported() {
        TestAgent agent = new TestAgent().uninstallOptions(List.of(
                UninstallOption.of("remove", "Remove", "Remove it", "remove"),
                UninstallOption.of("remove", "Remove again", "Remove it again", "remove --all")));
        assertHasViolation(agent, "uninstall option id 'remove' is duplicated");
    }

    @Test
    public void uninstallOptionWithoutCommandIsReported() {
        TestAgent agent = new TestAgent().uninstallOptions(List.of(
                UninstallOption.of("remove", "Remove", "Remove it", "")));
        assertHasViolation(agent, "uninstall option 'remove' command is required");
    }

    @Test
    public void nullCapabilitiesAreReported() {
        TestAgent agent = new TestAgent().capabilities(null);
        assertHasViolation(agent, "capabilities is required");
    }

    @Test
    public void openCommandIsRequiredWhenOpenAgentIsDeclared() {
        TestAgent agent = new TestAgent()
                .capabilities(Set.of(Capability.OPEN_AGENT))
                .openCommand(" ");
        assertHasViolation(agent,
                "openCommand is required when Capability.OPEN_AGENT is declared");
    }

    @Test
    public void openCommandMayBeNullOrEmptyWithoutOpenAgent() {
        TestAgent nullCommand = new TestAgent()
                .capabilities(Set.of())
                .openCommand(null);
        assertTrue(SetupAgentValidator.violations(nullCommand).isEmpty());

        TestAgent emptyCommand = new TestAgent()
                .capabilities(Set.of())
                .openCommand("");
        assertTrue(SetupAgentValidator.violations(emptyCommand).isEmpty());
    }

    @Test
    public void destructiveUninstallWithoutPurgeIsReported() {
        TestAgent agent = new TestAgent()
                .capabilities(Set.of())
                .uninstallOptions(List.of(UninstallOption.destructive(
                        "purge", "Purge", "Remove everything", "test-agent purge")));
        assertHasViolation(agent, "uninstall option 'purge' requires Capability.PURGE");
    }

    @Test
    public void destructiveUninstallWithPurgeIsAllowed() {
        TestAgent agent = new TestAgent()
                .capabilities(Set.of(Capability.PURGE))
                .uninstallOptions(List.of(UninstallOption.destructive(
                        "purge", "Purge", "Remove everything", "test-agent purge")));
        assertTrue(SetupAgentValidator.violations(agent).isEmpty());
    }

    @Test
    public void validateCollectsEveryViolation() {
        TestAgent agent = new TestAgent()
                .id("")
                .installCommand("")
                .checkCommand("")
                .consent(Consent.of("", "", List.of(), ""));
        SetupValidationException thrown =
                assertThrows(SetupValidationException.class,
                        () -> SetupAgentValidator.validate(agent));
        assertEquals(5, thrown.violations().size());
        assertTrue(thrown.getMessage().contains("installCommand is required"));
        assertTrue(thrown.getMessage().contains("checkCommand is required"));
        assertTrue(thrown.getMessage().contains("consent command preview is required"));
    }

    private static void assertHasViolation(SetupAgent agent, String expected) {
        List<String> violations = SetupAgentValidator.violations(agent);
        assertTrue("expected a violation containing: " + expected + " in " + violations,
                violations.stream().anyMatch(v -> v.contains(expected)));
    }

    /** A mutable test double, used only to construct the invalid cases. */
    private static final class TestAgent implements SetupAgent {

        private String id = "test-agent";
        private String displayName = "Test Agent";
        private Consent consent =
                Consent.of("Install Test Agent", "1 MB", List.of(), "test-agent install");
        private String installCommand = "test-agent install";
        private String checkCommand = "test-agent --check";
        private String openCommand = "test-agent";
        private List<UninstallOption> uninstallOptions = List.of();
        private Set<Capability> capabilities = Set.of();

        TestAgent id(String value) {
            id = value;
            return this;
        }

        TestAgent displayName(String value) {
            displayName = value;
            return this;
        }

        TestAgent consent(Consent value) {
            consent = value;
            return this;
        }

        TestAgent installCommand(String value) {
            installCommand = value;
            return this;
        }

        TestAgent checkCommand(String value) {
            checkCommand = value;
            return this;
        }

        TestAgent openCommand(String value) {
            openCommand = value;
            return this;
        }

        TestAgent uninstallOptions(List<UninstallOption> value) {
            uninstallOptions = value;
            return this;
        }

        TestAgent capabilities(Set<Capability> value) {
            capabilities = value;
            return this;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String displayName() {
            return displayName;
        }

        @Override
        public Consent consent() {
            return consent;
        }

        @Override
        public String installCommand() {
            return installCommand;
        }

        @Override
        public String checkCommand() {
            return checkCommand;
        }

        @Override
        public String openCommand() {
            return openCommand;
        }

        @Override
        public List<UninstallOption> uninstallOptions() {
            return uninstallOptions;
        }

        @Override
        public Set<Capability> capabilities() {
            return capabilities;
        }
    }
}
