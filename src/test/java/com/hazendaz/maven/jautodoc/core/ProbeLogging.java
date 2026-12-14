/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import org.slf4j.LoggerFactory;
import org.slf4j.simple.SimpleLoggerFactory;

/**
 * The Class ProbeLogging.
 */
final class ProbeLogging {

    /**
     * Instantiates a new probe logging.
     */
    private ProbeLogging() {
    }

    /**
     * Verify.
     *
     * @param debug
     *            the debug
     */
    static void verify(final boolean debug) {
        final var factory = LoggerFactory.getILoggerFactory();
        if (!(factory instanceof SimpleLoggerFactory)) {
            throw new AssertionError("Expected SLF4J SimpleLoggerFactory, got " + factory.getClass().getName());
        }
        if (LoggerFactory.getLogger(StandaloneJautodocEngine.class).isDebugEnabled() != debug) {
            throw new AssertionError("Unexpected SLF4J debug level; expected " + debug);
        }
    }
}
