/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Keeps the public library source agent-agnostic.
 *
 * <p>The contract exists so the consuming apps own their agent names and
 * commands. A name or command leaking into the framework would make the shared
 * layer specific to one app, so this test fails the build if it happens. The
 * two consuming app names are the forbidden terms; docs and tests are outside
 * the scanned tree.
 */
public final class LibrarySourcePolicyTest {

    private static final List<String> FORBIDDEN_TERMS =
            List.of("open" + "code", "free" + "buff");

    @Test
    public void mainSourcesContainNoAgentNames() throws IOException {
        Path main = projectRoot().resolve("src/main");
        assertTrue("missing " + main, Files.isDirectory(main));
        try (Stream<Path> files = Files.walk(main)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".java") && !name.endsWith(".xml")
                        && !name.endsWith(".pro")) {
                    continue;
                }
                String content = read(file).toLowerCase(Locale.ROOT);
                for (String forbidden : FORBIDDEN_TERMS) {
                    assertFalse("agent-specific term in " + file,
                            content.contains(forbidden));
                }
            }
        }
    }

    @Test
    public void libraryManifestRequestsNoInternetPermission() throws IOException {
        Path manifest = projectRoot().resolve("src/main/AndroidManifest.xml");
        assertTrue("missing " + manifest, Files.isRegularFile(manifest));
        String content = read(manifest);
        assertFalse("the framework must not request INTERNET",
                content.contains("android.permission.INTERNET"));
    }

    private static Path projectRoot() {
        return Path.of(System.getProperty("user.dir"));
    }

    /**
     * The unit-test compile classpath is an Android API 35 android.jar, whose
     * {@code Files} predates {@code readString}. Read the bytes explicitly so
     * the test compiles against that classpath as well as a desktop JDK.
     */
    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
