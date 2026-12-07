/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class TermuxPreflightTest {

    @Test
    public void allChecksPass() {
        TermuxPreflight.Report report = preflight(true, true,
                TermuxPreflight.AllowExternalApps.ALLOWED);

        assertTrue(report.isTermuxInstalled());
        assertTrue(report.hasRunCommandPermission());
        assertFalse(report.isAllowExternalAppsMissing());
        assertFalse(report.isAllowExternalAppsUnknown());
        assertTrue(report.canRunCommands());
        assertTrue(report.problems().isEmpty());
        assertEquals("", report.blockingSummary());
        for (TermuxPreflight.Result result : report.results()) {
            assertEquals(TermuxPreflight.State.OK, result.state());
            assertEquals("", result.remediation());
        }
    }

    @Test
    public void aCommandThatRanConfirmsAllowExternalApps() {
        TermuxPreflight preflight = new TermuxPreflight(new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return true;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                return true;
            }

            @Override
            public TermuxPreflight.AllowExternalApps allowExternalApps() {
                return TermuxPreflight.AllowExternalApps.UNKNOWN;
            }
        });
        assertEquals(TermuxPreflight.State.UNKNOWN, preflight.check()
                .result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());

        preflight.confirmAllowExternalApps();
        TermuxPreflight.Report report = preflight.check();

        assertEquals(TermuxPreflight.State.OK,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertFalse(report.isAllowExternalAppsUnknown());
        assertTrue(report.problems().isEmpty());
    }

    @Test
    public void anExplicitlyDisabledSettingOutranksAConfirmation() {
        TermuxPreflight preflight = new TermuxPreflight(new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return true;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                return true;
            }

            @Override
            public TermuxPreflight.AllowExternalApps allowExternalApps() {
                return TermuxPreflight.AllowExternalApps.NOT_ALLOWED;
            }
        });
        preflight.confirmAllowExternalApps();

        assertEquals(TermuxPreflight.State.MISSING, preflight.check()
                .result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
    }

    @Test
    public void aRefusedCommandSettlesAllowExternalAppsAsDisabled() {
        TermuxPreflight preflight = new TermuxPreflight(new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return true;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                return true;
            }
        });
        assertTrue(preflight.check().canRunCommands());

        preflight.refuseAllowExternalApps();
        TermuxPreflight.Report report = preflight.check();

        assertEquals(TermuxPreflight.State.MISSING,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertFalse(report.isAllowExternalAppsUnknown());
        assertTrue(report.isAllowExternalAppsMissing());
        assertFalse(report.canRunCommands());
        assertTrue(report.hasTermuxAccess());
        assertTrue(report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS)
                .detail().contains("refused"));
    }

    @Test
    public void aCommandThatRanAfterARefusalConfirmsTheSetting() {
        TermuxPreflight preflight = new TermuxPreflight(new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return true;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                return true;
            }
        });
        preflight.refuseAllowExternalApps();

        preflight.confirmAllowExternalApps();

        TermuxPreflight.Report report = preflight.check();
        assertEquals(TermuxPreflight.State.OK,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertTrue(report.canRunCommands());
    }

    @Test
    public void missingTermuxIsAHardStop() {
        TermuxPreflight.Report report = preflight(false, false,
                TermuxPreflight.AllowExternalApps.UNKNOWN);

        assertEquals(TermuxPreflight.State.MISSING,
                report.result(TermuxPreflight.Check.TERMUX_INSTALLED).state());
        assertFalse(report.hasTermuxAccess());
        assertEquals(TermuxPreflight.State.UNKNOWN,
                report.result(TermuxPreflight.Check.RUN_COMMAND_PERMISSION).state());
        assertEquals(TermuxPreflight.State.UNKNOWN,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertFalse(report.canRunCommands());
        assertTrue(report.blockingSummary().contains("Termux"));
        assertTrue(report.result(TermuxPreflight.Check.TERMUX_INSTALLED)
                .remediation().contains("F-Droid"));
    }

    @Test
    public void missingPermissionIsAHardStop() {
        TermuxPreflight.Report report = preflight(true, false,
                TermuxPreflight.AllowExternalApps.UNKNOWN);

        assertEquals(TermuxPreflight.State.MISSING,
                report.result(TermuxPreflight.Check.RUN_COMMAND_PERMISSION).state());
        assertFalse(report.canRunCommands());
        String remediation = report.result(TermuxPreflight.Check.RUN_COMMAND_PERMISSION)
                .remediation();
        assertTrue(remediation.contains("Grant Termux permission"));
        assertTrue(remediation.contains("RUN_COMMAND"));
    }

    @Test
    public void unknownAllowExternalAppsDoesNotBlockTheFirstCommand() {
        TermuxPreflight.Report report = preflight(true, true,
                TermuxPreflight.AllowExternalApps.UNKNOWN);

        assertEquals(TermuxPreflight.State.UNKNOWN,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertTrue(report.isAllowExternalAppsUnknown());
        assertTrue(report.canRunCommands());
        assertTrue(report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS)
                .detail().contains("cannot be read"));
        assertTrue(report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS)
                .remediation().contains("allow-external-apps=true"));
    }

    @Test
    public void knownDisabledAllowExternalAppsIsAHardStop() {
        TermuxPreflight.Report report = preflight(true, true,
                TermuxPreflight.AllowExternalApps.NOT_ALLOWED);

        assertEquals(TermuxPreflight.State.MISSING,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertTrue(report.isAllowExternalAppsMissing());
        assertFalse(report.canRunCommands());
        assertFalse(report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS)
                .remediation().isEmpty());
    }

    @Test
    public void reportAlwaysHasExactlyOneResultPerCheck() {
        TermuxPreflight.Report report = preflight(true, true,
                TermuxPreflight.AllowExternalApps.UNKNOWN);

        assertEquals(3, report.results().size());
        for (TermuxPreflight.Check check : TermuxPreflight.Check.values()) {
            assertNotNull(report.result(check));
        }
    }

    @Test
    public void aThrowingProbeBecomesUnknownInsteadOfCrashing() {
        TermuxPreflight.Probes broken = new TermuxPreflight.Probes() {
            @Override
            public boolean isTermuxInstalled() {
                return true;
            }

            @Override
            public boolean isRunCommandPermissionGranted() {
                throw new IllegalStateException("package manager unavailable");
            }

            @Override
            public TermuxPreflight.AllowExternalApps allowExternalApps() {
                throw new IllegalStateException("private file unreadable");
            }
        };

        TermuxPreflight.Report report = new TermuxPreflight(broken).check();

        assertEquals(TermuxPreflight.State.UNKNOWN,
                report.result(TermuxPreflight.Check.RUN_COMMAND_PERMISSION).state());
        assertEquals(TermuxPreflight.State.UNKNOWN,
                report.result(TermuxPreflight.Check.ALLOW_EXTERNAL_APPS).state());
        assertFalse(report.canRunCommands());
        assertTrue(report.result(TermuxPreflight.Check.RUN_COMMAND_PERMISSION)
                .detail().contains("package manager unavailable"));
    }

    private static TermuxPreflight.Report preflight(boolean installed, boolean permission,
            TermuxPreflight.AllowExternalApps allowExternalApps) {
        return new TermuxPreflight(new FakeProbes(installed, permission, allowExternalApps))
                .check();
    }

    private static final class FakeProbes implements TermuxPreflight.Probes {

        private final boolean installed;
        private final boolean permission;
        private final TermuxPreflight.AllowExternalApps allowExternalApps;

        FakeProbes(boolean installed, boolean permission,
                TermuxPreflight.AllowExternalApps allowExternalApps) {
            this.installed = installed;
            this.permission = permission;
            this.allowExternalApps = allowExternalApps;
        }

        @Override
        public boolean isTermuxInstalled() {
            return installed;
        }

        @Override
        public boolean isRunCommandPermissionGranted() {
            return permission;
        }

        @Override
        public TermuxPreflight.AllowExternalApps allowExternalApps() {
            return allowExternalApps;
        }
    }
}
