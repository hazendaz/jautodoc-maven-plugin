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

/**
 * The Class MarkdownJavadocTest.
 */
class MarkdownJavadocTest {

    /**
     * Instantiates a new markdown javadoc test.
     */
    MarkdownJavadocTest() {
    }

    /**
     * Traditional javadoc remains the default.
     */
    @Test
    void traditionalJavadocRemainsTheDefault() {
        final var output = new StandaloneJautodocEngine(new JautodocConfiguration())
                .processSource("class Example { int getValue() { return 1; } }\n");

        Assertions.assertTrue(output.contains("/**\n * The Class Example.\n */"), output);
        Assertions.assertTrue(output.contains("/**\n     * Gets the value.\n     *\n     * @return the value\n     */"),
                output);
        Assertions.assertFalse(output.contains("///"), output);
    }

    /**
     * Generates markdown for types fields constructors and methods.
     */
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

    /**
     * Generates markdown for implicit constructors.
     */
    @Test
    void generatesMarkdownForImplicitConstructors() {
        final var config = markdownConfiguration();
        config.setGenerateImplicitConstructors(true);

        final var output = new StandaloneJautodocEngine(config).processSource("class Example {}\n");

        Assertions.assertTrue(output.contains("/// Instantiates a new example.\n    ///\n    Example()"), output);
        Assertions.assertEquals(1, output.split("Example\\(\\)", -1).length - 1, output);
    }

    /**
     * Completes markdown tags without rewriting fenced markdown.
     */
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
                    /// @param amount the amount
                    /// @return the supplied balance
                    /// @throws IllegalStateException the illegal state exception
                    int update(int amount) throws IllegalStateException { return amount; }
                }
                """;

        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Orders markdown tags and preserves descriptions and fenced code.
     */
    @Test
    void ordersMarkdownTagsAndPreservesDescriptionsAndFencedCode() {
        final var config = markdownConfiguration();
        final var source = """
                /// Class.
                class Example {
                    /// **Manual** description and [link](https://example.test).
                    ///
                    /// ```java
                    /// @param <T> code, not a tag
                    /// ```
                    /// @throws IllegalStateException existing failure
                    ///   continuation of failure
                    /// @custom keep custom content
                    /// @return manual result
                    /// @param value manual value
                    <T, R> R convert(T value, R fallback) throws IllegalStateException { return fallback; }
                }
                """;
        final var expected = """
                /// Class.
                class Example {
                    /// **Manual** description and [link](https://example.test).
                    ///
                    /// ```java
                    /// @param <T> code, not a tag
                    /// ```
                    /// @param <T> the t
                    /// @param <R> the r
                    /// @param value manual value
                    /// @param fallback the fallback
                    /// @return manual result
                    /// @throws IllegalStateException existing failure
                    ///   continuation of failure
                    /// @custom keep custom content
                    <T, R> R convert(T value, R fallback) throws IllegalStateException { return fallback; }
                }
                """;
        final var engine = new StandaloneJautodocEngine(config);
        for (final var separator : new String[] { "\n", "\r\n", "\r" }) {
            final var input = source.replace("\n", separator);
            final var output = expected.replace("\n", separator);
            Assertions.assertEquals(output, engine.processSource(input));
            Assertions.assertEquals(output, engine.processSource(output));
        }
    }

    /**
     * Preserves indented markdown code while placing tags.
     */
    @Test
    void preservesIndentedMarkdownCodeWhilePlacingTags() {
        final var config = markdownConfiguration();
        final var source = """
                /// Class.
                class Example {
                    /// Description.
                    ///
                    ///     @param value example code
                    ///     @return example code
                    ///
                    /// @return manual result
                    int read(int value) { return value; }
                }
                """;
        final var expected = """
                /// Class.
                class Example {
                    /// Description.
                    ///
                    ///     @param value example code
                    ///     @return example code
                    ///
                    /// @param value the value
                    /// @return manual result
                    int read(int value) { return value; }
                }
                """;
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Invalid closing fence does not end markdown code block.
     */
    @Test
    void invalidClosingFenceDoesNotEndMarkdownCodeBlock() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// ```java
                    /// example();
                    /// ```java
                    /// @param value this is code, not a Javadoc tag
                    /// @return this is code, too
                    /// ```
                    /// @return the supplied value
                    int read(int value) { return value; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains("/// @param value this is code, not a Javadoc tag"), output);
        Assertions.assertTrue(output.contains("/// @param value the value"), output);
        Assertions.assertEquals(1, output.split("@return the supplied value", -1).length - 1, output);
        Assertions.assertEquals(1, output.split("@param value the value", -1).length - 1, output);
    }

    /**
     * Requires same delimiter and enough length for closing fences.
     */
    @Test
    void requiresSameDelimiterAndEnoughLengthForClosingFences() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// ````java
                    /// @param value this is code
                    /// ```
                    /// ~~~~
                    /// @return this is code
                    /// ````
                    /// @return the real return
                    int read(int value) { return value; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains("/// @param value this is code"), output);
        Assertions.assertTrue(output.contains("/// @param value the value"), output);
        Assertions.assertTrue(output.contains("/// @return this is code"), output);
        Assertions.assertTrue(output.contains("/// @return the real return"), output);
    }

    /**
     * Valid closing fences end markdown code blocks and allow whitespace.
     */
    @Test
    void validClosingFencesEndMarkdownCodeBlocksAndAllowWhitespace() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// ````
                    /// @param value this is code
                    /// ``` `
                    /// @return this is code
                    /// ````
                    /// ~~~~
                    /// @throws IllegalStateException this is code
                    /// ~~~~
                    /// @return the real return
                    int read(int value) throws IllegalStateException { return value; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains("/// @param value this is code"), output);
        Assertions.assertTrue(output.contains("/// @return this is code"), output);
        Assertions.assertTrue(output.contains("/// @throws IllegalStateException this is code"), output);
        Assertions.assertTrue(output.contains("/// @param value the value"), output);
        Assertions.assertTrue(output.contains("/// @return the real return"), output);
        Assertions.assertTrue(output.contains("/// @throws IllegalStateException the illegal state exception"), output);
    }

    /**
     * Detached markdown comment is not associated with declaration.
     */
    @Test
    void detachedMarkdownCommentIsNotAssociatedWithDeclaration() {
        final var config = markdownConfiguration();
        final var source = """
                /// Documentation for something else.

                class Example {
                    public void execute() {
                    }
                }
                """;

        final var engine = new StandaloneJautodocEngine(config);
        final var first = engine.processSource(source);
        final var second = engine.processSource(first);

        Assertions.assertTrue(first.contains("/// Documentation for something else."), first);
        Assertions.assertTrue(first.contains("/// Execute."), first);
        Assertions.assertFalse(first.contains("/// Documentation for something else.\n/// Execute."), first);
        Assertions.assertEquals(first, second);
    }

    /**
     * Preserves markdown structures and all block tags when completing.
     */
    @Test
    void preservesMarkdownStructuresAndAllBlockTagsWhenCompleting() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// First paragraph.
                    ///
                    /// Second paragraph.
                    /// - Parent item
                    ///   - Nested item
                    /// <p>Inline <em>HTML</em>.</p>
                    /// [Guide](https://example.test) ![Diagram](diagram.png)
                    /// ```java
                    /// @since this is fenced code
                    /// ```
                    /// @since 1.0
                    /// @deprecated Use the replacement.
                    /// @see OtherType
                    /// @author Existing author
                    /// @version 2
                    /// @customTag Keep this unknown tag.
                    int read(int value) throws IllegalStateException { return value; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        for (final var line : new String[] { "/// First paragraph.", "/// Second paragraph.", "/// - Parent item",
                "///   - Nested item", "/// <p>Inline <em>HTML</em>.</p>",
                "/// [Guide](https://example.test) ![Diagram](diagram.png)", "/// @since this is fenced code",
                "/// @since 1.0", "/// @deprecated Use the replacement.", "/// @see OtherType",
                "/// @author Existing author", "/// @version 2", "/// @customTag Keep this unknown tag.",
                "/// @param value the value", "/// @return the int",
                "/// @throws IllegalStateException the illegal state exception" }) {
            Assertions.assertTrue(output.contains(line), "Missing preserved/generated line: " + line + "\n" + output);
        }
        Assertions.assertEquals(1, output.split("@since 1\\.0", -1).length - 1, output);
        Assertions.assertEquals(1, output.split("@customTag Keep this unknown tag\\.", -1).length - 1, output);
    }

    /**
     * Adds description before tags and completes empty markdown comments.
     */
    @Test
    void addsDescriptionBeforeTagsAndCompletesEmptyMarkdownComments() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                    ///
                    /// @since 1.0
                    /// @customTag existing
                    int read(int value) { return value; }
                    ///
                    ///
                    int empty() { return 1; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.indexOf("/// Reads the value.") < output.indexOf("/// @since 1.0"), output);
        Assertions.assertTrue(output.contains("/// @customTag existing"), output);
        Assertions.assertTrue(output.contains("/// Empty."), output);
        Assertions.assertTrue(output.contains("/// @param value the value"), output);
        Assertions.assertTrue(output.contains("/// @return the int"), output);
    }

    /**
     * Completes description before existing markdown tags.
     */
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

    /**
     * Does not convert existing comments unless switch doc style is enabled.
     */
    @Test
    void doesNotConvertExistingCommentsUnlessSwitchDocStyleIsEnabled() {
        final var config = markdownConfiguration();
        final var source = """
                /** Existing **documentation**. */
                class Example {}
                """;

        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
    }

    /**
     * Explicitly converts traditional comments to markdown and preserves content.
     */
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

    /**
     * Explicitly converts markdown comments to traditional and completes tags.
     */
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

    /**
     * Preserves standard and unknown tags when converting markdown to javadoc.
     */
    @Test
    void preservesStandardAndUnknownTagsWhenConvertingMarkdownToJavadoc() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(17);
        config.setSwitchDocStyle(true);
        final var source = """
                class Example {
                    ///
                    /// First paragraph.
                    ///
                    /// Second paragraph with <em>HTML</em>, [a link](https://example.test), and ![an image](image.png).
                    /// @since 1.0
                    /// @deprecated Use a replacement.
                    /// @see OtherType
                    /// @author Existing author
                    /// @version 2
                    /// @customTag Preserve me.
                    int read() { return 1; }
                }
                """;

        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains(" * First paragraph."), output);
        Assertions.assertTrue(output.contains(
                " * Second paragraph with <em>HTML</em>, [a link](https://example.test), and ![an image](image.png)."),
                output);
        Assertions.assertTrue(output.contains(" * @since 1.0"), output);
        Assertions.assertTrue(output.contains(" * @deprecated Use a replacement."), output);
        Assertions.assertTrue(output.contains(" * @see OtherType"), output);
        Assertions.assertTrue(output.contains(" * @author Existing author"), output);
        Assertions.assertTrue(output.contains(" * @version 2"), output);
        Assertions.assertTrue(output.contains(" * @customTag Preserve me."), output);
        Assertions.assertFalse(output.contains("///"), output);
    }

    /**
     * Rejects markdown when the configured project language level is too old.
     */
    @Test
    void rejectsMarkdownWhenTheConfiguredProjectLanguageLevelIsTooOld() {
        final var config = new JautodocConfiguration();
        config.setUseMarkdown(true);

        final var error = Assertions.assertThrows(IllegalArgumentException.class,
                () -> new StandaloneJautodocEngine(config).processSource("class Example {}\n"));

        Assertions.assertTrue(error.getMessage().contains("Java 23 or newer"), error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("detected Java 21"), error.getMessage());
    }

    /**
     * Traditional generation remains available for older project language levels.
     *
     * @param languageLevel
     *            the language level
     */
    @ParameterizedTest
    @ValueSource(ints = { 8, 11, 17, 21 })
    void traditionalGenerationRemainsAvailableForOlderProjectLanguageLevels(final int languageLevel) {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(languageLevel);
        final var output = new StandaloneJautodocEngine(config).processSource("class Example {}\n");

        Assertions.assertTrue(output.contains("/**\n * The Class Example.\n */"), output);
        Assertions.assertFalse(output.contains("///"), output);
    }

    /**
     * Ordinary line comments are not recognized as markdown documentation.
     */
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

    /**
     * Appends missing tags outside an unclosed markdown fence.
     */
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

    /**
     * Keeps markdown comments in keep mode even when conversion is requested.
     */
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

    /**
     * Preserves cr lf and existing markdown indentation while completing tags.
     */
    @Test
    void preservesCrLfAndExistingMarkdownIndentationWhileCompletingTags() {
        final var config = markdownConfiguration();
        final var source = """
                class Example {
                \t/// @param value supplied value
                \tint getValue(int value) { return value; }
                }
                """.replace("\n", "\r\n");
        final var output = new StandaloneJautodocEngine(config).processSource(source);

        Assertions.assertTrue(output.contains("\t/// Get value.\r\n"), output);
        Assertions.assertTrue(output.contains("\t/// @param value supplied value\r\n"), output);
        Assertions.assertTrue(output.contains("\t/// @return the int\r\n"), output);
        Assertions.assertFalse(output.replace("\r\n", "").contains("\n"), output);
    }

    /**
     * Markdown configuration.
     *
     * @return the jautodoc configuration
     */
    private static JautodocConfiguration markdownConfiguration() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        return config;
    }
}
