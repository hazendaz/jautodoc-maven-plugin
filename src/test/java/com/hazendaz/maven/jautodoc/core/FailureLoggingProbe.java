/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.nio.file.Path;
import java.util.List;

/**
 * Exercises default failure logging in a fresh JVM.
 */
public final class FailureLoggingProbe {

    /**
     * Instantiates a new failure logging probe.
     */
    private FailureLoggingProbe() {
    }

    /**
     * Processes a file with either an expected or unexpected failure.
     *
     * @param args
     *            the failure mode and source path
     */
    public static void main(final String[] args) {
        ProbeLogging.verify(Boolean.parseBoolean(args[2]));
        final var config = new JautodocConfiguration();
        final StandaloneJautodocEngine engine;
        if ("unexpected".equals(args[0])) {
            StandaloneJautodocEngine.logFailure(Path.of(args[1]),
                    new IllegalStateException("Unexpected diagnostic marker"));
            return;
        } else if ("missing".equals(args[0])) {
            engine = new StandaloneJautodocEngine(config);
        } else {
            throw new IllegalArgumentException("Unknown failure mode: " + args[0]);
        }
        final var result = engine.process(List.of(Path.of(args[1])));
        if (result.getProcessedCount() != 1 || result.getFailCount() != 1) {
            throw new AssertionError("Expected one counted failure");
        }
    }
}
