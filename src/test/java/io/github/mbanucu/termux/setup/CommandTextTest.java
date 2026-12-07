/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The pure-Java display values the consent and uninstall previews derive.
 */
public final class CommandTextTest {

    private static final String SHA =
            "5b82474496c82274dead2f53ef093a819bafd389f71ceac6e384d239fadc7886";
    private static final String COMMAND = "curl -fsSL https://example.invalid/install.sh "
            + "-o ~/install.sh && { echo " + SHA + " ~/install.sh | sha256sum -c - "
            + "|| { echo Installer checksum mismatch - refusing to run it.; exit 1; }; } "
            + "&& bash ~/install.sh";

    @Test
    public void formatsAScriptOneStatementPerLineAndKeepsQuotedSemicolons() {
        assertEquals("a=1;\nb=2;\nprintf 'x; y';\n",
                CommandText.script("a=1; b=2; printf 'x; y'; "));
        assertEquals("", CommandText.script(null));
        assertEquals("", CommandText.script(""));
        assertEquals("echo \"a;b\";\n", CommandText.script("echo \"a;b\""));
    }

    @Test
    public void wrapsLongStatementsWithBackslashContinuations() {
        String formatted = CommandText.script(
                "if command -v it-is-a-really-long-command-name-here >/dev/null 2>&1; "
                        + "then true; fi;");
        assertTrue(formatted.contains(" \\\n"));
        assertTrue(formatted.startsWith(
                "if command -v it-is-a-really-long-command-name-here"));
        for (String line : formatted.split("\\n")) {
            assertTrue("line too long: " + line, line.length() <= 60);
        }
    }

    @Test
    public void keepsMultiLineScriptsAndJoinsContinuations() {
        assertEquals("if a;\nthen\n  b;\nfi\n",
                CommandText.script("if a; then\n  b\nfi\n"));
        assertEquals("echo a b;\n", CommandText.script("echo a \\\n b\n"));
    }

    @Test
    public void indentsBlocksAndKeepsTheFormattedTextRunnable() {
        assertEquals("if a;\nthen\n  b;\nelse\n  c;\nfi\n",
                CommandText.script("if a; then b; else c; fi;"));
        assertEquals("if a;\nthen\n  if b;\n  then\n    c;\n  fi\nfi\n",
                CommandText.script("if a; then if b; then c; fi; fi;"));
        assertEquals("if a;\nthen\n  b;\nelif c;\nthen\n  d;\nfi\n",
                CommandText.script("if a; then b; elif c; then d; fi;"));
    }

    @Test
    public void findsTheStandaloneSha256InTheExactCommand() {
        assertEquals(SHA, CommandText.sha256(COMMAND));
        assertNull(CommandText.sha256("printf 'no checksum here\\n'"));
        assertNull(CommandText.sha256(null));
    }

    @Test
    public void ignoresHexRunsThatAreNotAStandaloneSha256() {
        assertNull(CommandText.sha256("echo " + SHA.substring(1) + " ~/install.sh"));
        assertNull(CommandText.sha256("echo " + SHA + "0 ~/install.sh"));
    }

    @Test
    public void keepsTheSourceUrlAndItsSentence() {
        CommandText.Source source = CommandText.source(
                "https://github.com/MBanucu/opencode-termux-setup — installer and "
                        + "signed APT repository");
        assertTrue(source.hasUrl());
        assertEquals("MBanucu/opencode-termux-setup", source.label());
        assertEquals("https://github.com/MBanucu/opencode-termux-setup", source.url());
        assertEquals("installer and signed APT repository", source.detail());
    }

    @Test
    public void labelsRepositoryPagesNotReleaseOrInstallerFiles() {
        assertEquals("MBanucu/opencode-termux-setup",
                CommandText.source("https://github.com/MBanucu/opencode-termux-setup/"
                        + "releases").label());
        assertEquals("MBanucu/freebuff-native-termux",
                CommandText.source("https://github.com/MBanucu/freebuff-native-termux/"
                        + "install.sh").label());
        assertEquals("CodebuffAI/codebuff-community",
                CommandText.source("https://github.com/CodebuffAI/codebuff-community.git")
                        .label());
    }

    @Test
    public void labelsGitHubPagesProjectSitesByRepository() {
        assertEquals("freebuff-native-termux",
                CommandText.source("https://mbanucu.github.io/freebuff-native-termux/"
                        + "install.sh").label());
    }

    @Test
    public void keepsTheShortPrefixAndSuffixAroundTheUrl() {
        CommandText.Source source = CommandText.source(
                "Installer: https://mbanucu.github.io/freebuff-native-termux/install.sh");
        assertEquals("freebuff-native-termux", source.label());
        assertEquals("Installer", source.detail());

        CommandText.Source release = CommandText.source(
                "Freebuff release: https://github.com/CodebuffAI/codebuff-community/"
                        + "releases (about 136 MB)");
        assertEquals("CodebuffAI/codebuff-community", release.label());
        assertEquals("Freebuff release — (about 136 MB)", release.detail());
    }

    @Test
    public void fallsBackToTheLastPathSegmentOrHost() {
        assertEquals("termux-glibc",
                CommandText.source("https://packages-cf.termux.dev/apt/termux-glibc")
                        .label());
        assertEquals("example.invalid",
                CommandText.source("https://example.invalid").label());
    }

    @Test
    public void keepsTextWithoutAUrlAsPlainText() {
        CommandText.Source source = CommandText.source(
                "The prebuilt spawn shim is included in the package.");
        assertFalse(source.hasUrl());
        assertNull(source.label());
        assertNull(source.url());
        assertNull(source.detail());
        assertEquals("The prebuilt spawn shim is included in the package.",
                source.text());
    }

    @Test
    public void trimsTrailingPunctuationFromTheUrl() {
        CommandText.Source source = CommandText.source(
                "https://example.invalid/synthetic-docs).");
        assertEquals("https://example.invalid/synthetic-docs", source.url());
    }
}
