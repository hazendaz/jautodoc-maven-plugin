/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Guards the project logging abstraction against accidental alternatives.
 */
class LoggingArchitectureTest {

    /**
     * Instantiates a new logging architecture test.
     */
    LoggingArchitectureTest() {
    }

    /**
     * Project Java sources must not use an alternative logging API.
     *
     * @throws IOException
     *             if a source file cannot be read
     */
    @Test
    void sourceTreesDoNotUseAlternativeLoggingApis() throws IOException {
        final var forbiddenApis = List.of("System." + "Logger", "System." + "getLogger",
                String.join(".", "java", "util", "logging"), String.join(".", "org", "apache", "log4j"),
                String.join(".", "org", "apache", "logging", "log4j"),
                String.join(".", "org", "apache", "commons", "logging"));
        final var violations = new ArrayList<String>();

        for (final var sourceRoot : List.of(Path.of("src/main/java"), Path.of("src/test/java"))) {
            try (var sourceFiles = Files.walk(sourceRoot)) {
                for (final var sourceFile : sourceFiles.filter(path -> path.toString().endsWith(".java")).toList()) {
                    final var source = Files.readString(sourceFile);
                    if (sourceFile.startsWith(Path.of("src/main/java")) && source.contains("get" + "Log(")) {
                        violations.add(sourceFile + " uses Maven's Mojo logger");
                    }
                    for (final var api : forbiddenApis) {
                        if (source.contains(api)) {
                            violations.add(sourceFile + " references " + api);
                        }
                    }
                }
            }
        }

        Assertions.assertTrue(violations.isEmpty(), () -> "Unsupported logging APIs found: " + violations);
    }
}
