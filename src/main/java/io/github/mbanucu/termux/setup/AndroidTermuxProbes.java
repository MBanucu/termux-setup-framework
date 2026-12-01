/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Context;
import android.content.pm.PackageManager;
import io.github.mbanucu.termux.TermuxContract;
import java.util.Objects;

/**
 * The Android implementation of {@link TermuxPreflight.Probes}.
 *
 * <p>It answers the two questions an app can answer without reading another
 * app's private files:
 *
 * <ul>
 *   <li>whether {@code com.termux} is installed and visible through {@link
 *       PackageManager};</li>
 *   <li>whether this app holds {@link TermuxContract#PERMISSION_RUN_COMMAND}.</li>
 * </ul>
 *
 * <p>{@code allow-external-apps} is deliberately left at its default {@link
 * TermuxPreflight.AllowExternalApps#UNKNOWN}. The setting lives in Termux's
 * private home, so any answer here would be a guess. The preflight explains the
 * setting only after the first command fails, which is the first honest test.
 *
 * <p>The class only reads package and permission state. It starts no service,
 * schedules no work and requests no permission; granting RUN_COMMAND remains a
 * user or adb action.
 */
public final class AndroidTermuxProbes implements TermuxPreflight.Probes {

    private final Context context;

    /**
     * Creates probes for an app context.
     *
     * @param context any context; the application context is retained
     */
    public AndroidTermuxProbes(Context context) {
        Objects.requireNonNull(context, "context");
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
    }

    @Override
    public boolean isTermuxInstalled() {
        try {
            context.getPackageManager().getPackageInfo(TermuxContract.PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException notInstalled) {
            return false;
        }
    }

    @Override
    public boolean isRunCommandPermissionGranted() {
        return context.checkSelfPermission(TermuxContract.PERMISSION_RUN_COMMAND)
                == PackageManager.PERMISSION_GRANTED;
    }
}
