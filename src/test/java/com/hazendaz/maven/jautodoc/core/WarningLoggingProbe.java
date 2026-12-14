/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import com.hazendaz.maven.jautodoc.core.internal.JavaSourceProcessor;

import java.nio.file.Path;
import java.util.List;

/**
 * Runs standalone warning handlers in a fresh JVM so their console output can be observed.
 */
public final class WarningLoggingProbe {

    /**
     * Instantiates a new warning logging probe.
     */
    private WarningLoggingProbe() {
    }

    /**
     * Exercises the default and supplied warning handlers.
     *
     * @param args
     *            the handler to exercise
     */
    public static void main(final String[] args) {
        ProbeLogging.verify("failure".equals(args[0]));
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        final var source = """
                class Missing extends MissingBase {}
                class Hidden { private Hidden() {} }
                class Invalid extends Hidden {}
                """;
        switch (args[0]) {
            case "engine" -> new StandaloneJautodocEngine(config).processSource(source);
            case "engineWithFailureHandler" -> new StandaloneJautodocEngine(config, (file, error) -> {
                throw new IllegalStateException(error);
            }).processSource(source);
            case "processor" -> new JavaSourceProcessor(config).process(source);
            case "failure" -> new StandaloneJautodocEngine(config).process(List.of(Path.of(args[1])));
            case "customHandler" -> new StandaloneJautodocEngine(config, (file, error) -> {
                throw new IllegalStateException(error);
            }, List.of(), System.out::println).processSource(source);
            default -> throw new IllegalArgumentException("Unknown handler: " + args[0]);
        }
    }
}
