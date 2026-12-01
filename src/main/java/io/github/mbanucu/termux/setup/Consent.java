/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The disclosure shown before an install command is sent to Termux.
 *
 * <p>A consent is not a boolean. It names what is being installed, how large the
 * download is, where the installer comes from and the exact command that will
 * run. The framework refuses a consent whose {@link #commandPreview()} is blank,
 * so the user always sees the command before granting access.
 *
 * <p>Instances are immutable. The source list is copied and exposed as an
 * unmodifiable list.
 */
public final class Consent {

    private final String title;
    private final String size;
    private final List<String> sources;
    private final String commandPreview;

    /**
     * Creates a consent.
     *
     * @param title the short consent title, for example {@code Install My Agent}
     * @param size a human-readable download size, for example {@code about 20 MB};
     *     may be empty when the installer does not know it
     * @param sources the URLs or repository names the installer reads; may be
     *     empty, but should not be for a network install
     * @param commandPreview the exact command the user is consenting to run
     */
    public Consent(String title, String size, List<String> sources, String commandPreview) {
        this.title = title;
        this.size = size;
        this.sources = sources == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(sources));
        this.commandPreview = commandPreview;
    }

    /**
     * Convenience factory.
     *
     * @param title the short consent title
     * @param size the human-readable download size
     * @param sources the URLs or repository names the installer reads
     * @param commandPreview the exact command the user is consenting to run
     * @return a new consent
     */
    public static Consent of(String title, String size, List<String> sources,
            String commandPreview) {
        return new Consent(title, size, sources, commandPreview);
    }

    /**
     * The short heading of the consent screen.
     *
     * @return the title, possibly {@code null} before validation
     */
    public String title() {
        return title;
    }

    /**
     * The human-readable download size.
     *
     * @return the size, possibly empty or {@code null} before validation
     */
    public String size() {
        return size;
    }

    /**
     * The sources the installer reads.
     *
     * @return an unmodifiable list, never {@code null}
     */
    public List<String> sources() {
        return sources;
    }

    /**
     * The exact command shown to the user before it is run.
     *
     * @return the command preview, possibly {@code null} before validation
     */
    public String commandPreview() {
        return commandPreview;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Consent)) {
            return false;
        }
        Consent that = (Consent) other;
        return Objects.equals(title, that.title)
                && Objects.equals(size, that.size)
                && sources.equals(that.sources)
                && Objects.equals(commandPreview, that.commandPreview);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title, size, sources, commandPreview);
    }

    @Override
    public String toString() {
        return "Consent{title='" + title + "', size='" + size + "', sources=" + sources
                + ", commandPreview='" + commandPreview + "'}";
    }
}
