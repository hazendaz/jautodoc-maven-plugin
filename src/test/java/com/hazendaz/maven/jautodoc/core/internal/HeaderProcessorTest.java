/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Tests the boundaries between a file header and the original source.
 */
class HeaderProcessorTest {

    /**
     * Instantiates a new header processor test.
     */
    HeaderProcessorTest() {
    }

    /**
     * Replacement.
     *
     * @return the jautodoc configuration
     */
    private static JautodocConfiguration replacement() {
        final var config = new JautodocConfiguration();
        config.setAddHeader(true);
        config.setReplaceHeader(true);
        config.setMultiCommentHeader(true);
        config.setHeaderText("First\r\n\nLast");
        return config;
    }

    /**
     * Replaces exactly one header and line break.
     */
    @Test
    void replacesExactlyOneHeaderAndLineBreak() {
        final var config = replacement();
        for (final var newline : new String[] { "\n", "\r", "\r\n" }) {
            final var header = String.join(newline, "/**", " * First", " *", " * Last", " */", "");
            final var body = newline + "/** Documentation. */" + newline + "class Example {}";
            final var source = "  /* Old */" + newline + body;
            final var result = HeaderProcessor.process(source, config);
            Assertions.assertEquals(header + body, result);
            Assertions.assertEquals(result, HeaderProcessor.process(result, config));
        }
    }

    /**
     * Preserves content when header is missing or incomplete.
     */
    @Test
    void preservesContentWhenHeaderIsMissingOrIncomplete() {
        final var config = replacement();
        final var header = "/**\n * First\n *\n * Last\n */\n";
        for (final var source : new String[] { "", "  ", "/", "// Notice", "/* unfinished" }) {
            Assertions.assertEquals(header + source, HeaderProcessor.process(source, config));
        }
        Assertions.assertEquals(header, HeaderProcessor.process("/* Old */", config));
        Assertions.assertEquals(header + "class A {}", HeaderProcessor.process("/* Old */class A {}", config));
        Assertions.assertEquals(header, HeaderProcessor.process("/* Old */", config, "package-info.java"));
        Assertions.assertEquals(header + "package a;",
                HeaderProcessor.process("/* Old */package a;", config, "package-info.java"));
    }

    /**
     * Leaves source alone without an enabled nonblank header.
     */
    @Test
    void leavesSourceAloneWithoutAnEnabledNonblankHeader() {
        final var config = new JautodocConfiguration();
        final var source = "class A {}";
        Assertions.assertEquals(source, HeaderProcessor.process(source, config));
        config.setAddHeader(true);
        config.setHeaderText("  ");
        Assertions.assertEquals(source, HeaderProcessor.process(source, config));
        Assertions.assertEquals("/**\r * First\r *\r * Last\r */\rclass A {}",
                HeaderProcessor.process("/* old */\rclass A {}", replacement()));
    }
}
