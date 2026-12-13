/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarkdownJavadocTest {

    @Test
    void traditionalJavadocRemainsTheDefault() {
        final var output = new StandaloneJautodocEngine(new JautodocConfiguration())
                .processSource("class Example { int getValue() { return 1; } }\n");

        Assertions.assertTrue(output.contains("/**\n * The Class Example.\n */"), output);
        Assertions.assertTrue(output.contains("/**\n     * Gets the value.\n     *\n     * @return the value\n     */"),
                output);
        Assertions.assertFalse(output.contains("///"), output);
    }

    @Test
    void generatesMarkdownForTypesFieldsConstructorsAndMethods() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    String value;
                    Example(int value) {}
                    int getValue() throws IllegalStateException { return 1; }
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    /// The value.
                    String value;
                    /// Instantiates a new example.
                    ///
                    /// @param value the value
                    ///
                    Example(int value) {}
                    /// Gets the value.
                    ///
                    /// @return the value
                    /// @throws IllegalStateException the illegal state exception
                    ///
                    int getValue() throws IllegalStateException { return 1; }
                }
                """;

        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    @Test
    void generatesMarkdownForImplicitConstructors() {
        final var config = markdownConfiguration();
        config.setGenerateImplicitConstructors(true);

        final var output = new StandaloneJautodocEngine(config).processSource("class Example {}\n");

        Assertions.assertTrue(output.contains("/// Instantiates a new example.\n    ///\n    Example()"), output);
        Assertions.assertEquals(1, output.split("Example\\(\\)", -1).length - 1, output);
    }

    @Test
    void completesMarkdownTagsWithoutRewritingFencedMarkdown() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// # Existing balance
                    ///
                    /// **Keep** `this` formatting.
                    ///
                    /// ```java
                    /// @return this is code, not a Javadoc tag
                    /// ```
                    /// @return the supplied balance
                    int update(int amount) throws IllegalStateException { return amount; }
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    ///
                    /// # Existing balance
                    ///
                    /// **Keep** `this` formatting.
                    ///
                    /// ```java
                    /// @return this is code, not a Javadoc tag
                    /// ```
                    /// @return the supplied balance
                    /// @param amount the amount
                    /// @throws IllegalStateException the illegal state exception
                    int update(int amount) throws IllegalStateException { return amount; }
                }
                """;

        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    @Test
    void completesDescriptionBeforeExistingMarkdownTags() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    /// @param value supplied value
                    int getValue(int value) { return value; }
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    /// Get value.
                    ///
                    /// @param value supplied value
                    /// @return the int
                    int getValue(int value) { return value; }
                }
                """;

        Assertions.assertEquals(expected, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void doesNotConvertExistingCommentsUnlessSwitchDocStyleIsEnabled() {
        final var config = markdownConfiguration();
        final var source = """
                /** Existing **documentation**. */
                class Example {}
                """;

        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void explicitlyConvertsTraditionalCommentsToMarkdownAndPreservesContent() {
        final var config = markdownConfiguration();
        config.setSwitchDocStyle(true);
        final var source = """
                class Example {
                    /** Existing **documentation**. */
                    int count;
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    /// Existing **documentation**.
                    int count;
                }
                """;

        Assertions.assertEquals(expected, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void explicitlyConvertsMarkdownCommentsToTraditionalAndCompletesTags() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(17);
        config.setSwitchDocStyle(true);
        final var source = """
                class Example {
                    ///
                    /// Existing **documentation**.
                    /// @param value supplied value
                    ///
                    int read(int value) { return value; }
                }
                """;
        final var expected = """
                /**
                 * The Class Example.
                 */
                class Example {
                    /**
                     * Existing **documentation**.
                     *
                     * @param value supplied value
                     * @return the int
                     */
                    int read(int value) { return value; }
                }
                """;

        Assertions.assertEquals(expected, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void rejectsMarkdownWhenTheConfiguredProjectLanguageLevelIsTooOld() {
        final var config = new JautodocConfiguration();
        config.setUseMarkdown(true);

        final var error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new StandaloneJautodocEngine(config).processSource("class Example {}\n"));

        Assertions.assertTrue(error.getMessage().contains("Java 23 or newer"), error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("detected Java 21"), error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = { 8, 11, 17, 21 })
    void traditionalGenerationRemainsAvailableForOlderProjectLanguageLevels(final int languageLevel) {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(languageLevel);
        final var output = new StandaloneJautodocEngine(config).processSource("class Example {}\n");

        Assertions.assertTrue(output.contains("/**\n * The Class Example.\n */"), output);
        Assertions.assertFalse(output.contains("///"), output);
    }

    @Test
    void ordinaryLineCommentsAreNotRecognizedAsMarkdownDocumentation() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    // This is an ordinary comment.
                    int value;
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    // This is an ordinary comment.
                    /// The value.
                    int value;
                }
                """;

        Assertions.assertEquals(expected, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void appendsMissingTagsOutsideAnUnclosedMarkdownFence() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// ```java
                    /// sample();
                    int value() { return 1; }
                }
                """;
        final var expected = """
                /// The Class Example.
                ///
                class Example {
                    ///
                    /// @return the int
                    ///
                    /// ```java
                    /// sample();
                    int value() { return 1; }
                }
                """;

        Assertions.assertEquals(expected, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void keepsMarkdownCommentsInKeepModeEvenWhenConversionIsRequested() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setMode(JautodocMode.KEEP);
        config.setSwitchDocStyle(true);
        final var source = """
                ///
                /// Existing Markdown.
                ///
                class Example {}
                """;

        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
    }

    @Test
    void preservesCrLfAndExistingMarkdownIndentationWhileCompletingTags() {
        final var config = markdownConfiguration();
        final var source = "class Example {\r\n" + "\t/// @param value supplied value\r\n"
                + "\tint getValue(int value) { return value; }\r\n" + "}\r\n";
        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains("\t/// Get value.\r\n"), output);
        Assertions.assertTrue(output.contains("\t/// @param value supplied value\r\n"), output);
        Assertions.assertTrue(output.contains("\t/// @return the int\r\n"), output);
        Assertions.assertFalse(output.replace("\r\n", "").contains("\n"), output);
    }

    private static JautodocConfiguration markdownConfiguration() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        return config;
    }
}
