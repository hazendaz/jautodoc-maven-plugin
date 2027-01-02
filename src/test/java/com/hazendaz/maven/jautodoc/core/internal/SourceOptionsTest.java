/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;
import com.hazendaz.maven.jautodoc.core.JautodocMode;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The Class SourceOptionsTest.
 */
class SourceOptionsTest {

    /** The config. */
    private final JautodocConfiguration config = new JautodocConfiguration();

    /**
     * Instantiates a new source options test.
     */
    SourceOptionsTest() {
    }

    /**
     * Process.
     *
     * @param source
     *            the source
     *
     * @return the string
     */
    private String process(final String source) {
        return new JavaSourceProcessor(config).process(source);
    }

    /**
     * Validates language and resets optional settings.
     */
    @Test
    void validatesLanguageAndResetsOptionalSettings() {
        config.setMode(null);
        Assertions.assertEquals(JautodocMode.COMPLETE, config.getMode());
        Assertions.assertEquals(config.getMode(), JautodocMode.fromString(null));
        Assertions.assertEquals(config.getMode(), JautodocMode.fromString(" "));
        config.setHeaderText(null);
        Assertions.assertEquals("", config.getHeaderText());
        Assertions.assertThrows(IllegalArgumentException.class, () -> config.setJavaLanguageLevel(0));
        config.setJavaLanguageLevel(8);
        Assertions.assertTrue(process("class Legacy {}").contains("The Class Legacy."));
        Assertions.assertEquals("\r", SourceFormatting.lineSeparator("x\r"));
    }

    /**
     * Preserves missing declarations and inline prefixes.
     */
    @Test
    void preservesMissingDeclarationsAndInlinePrefixes() {
        final var processor = new JavaSourceProcessor(config);
        for (final var file : List.of("package-info.java", "module-info.java")) {
            Assertions.assertEquals("// pending", processor.process("// pending", Path.of(file)));
        }
        final var file = Path.of("package-info.java");
        final var result = processor.process("/* License */ package example;", file);
        Assertions.assertTrue(result.startsWith("/* License */ \n/**"), result);
        Assertions.assertTrue(result.endsWith("package example;"));
        config.setSwitchDocStyle(true);
        final var markdown = "/// Existing.\npackage example;";
        Assertions.assertEquals(markdown, processor.process(markdown, file));
    }

    /**
     * Generates tags without descriptions in both styles.
     */
    @Test
    void generatesTagsWithoutDescriptionsInBothStyles() {
        config.setJavaLanguageLevel(23);
        config.setCreateDummyComment(false);
        for (final var markdown : List.of(true, false)) {
            config.setUseMarkdown(markdown);
            final var result = process("class A {\n    int read(int value) { return value; }\n}");
            final var marker = markdown ? "///" : " *";
            Assertions.assertTrue(result.contains(marker + " @param value"), result);
            Assertions.assertTrue(result.contains(marker + " @return the int"), result);
            Assertions.assertFalse(result.contains("Read."));
        }
    }

    /**
     * Replaces field comments in requested style.
     */
    @Test
    void replacesFieldCommentsInRequestedStyle() {
        config.setJavaLanguageLevel(23);
        config.setSwitchDocStyle(true);
        config.setMode(JautodocMode.REPLACE);
        final var source = "class A {\n    /** Old. */\n    int x;\n    /// Old.\n    int y;\n}";
        for (final var markdown : List.of(true, false)) {
            config.setUseMarkdown(markdown);
            for (final var single : List.of(true, false)) {
                config.setSingleLineComment(single);
                final var result = process(source);
                Assertions.assertFalse(result.contains("Old."), result);
                for (final var field : List.of("x", "y")) {
                    final var description = "The " + field + ".";
                    Assertions
                            .assertTrue(
                                    result.contains(markdown ? "/// " + description
                                            : single ? "/** " + description + " */" : " * " + description + "\n"),
                                    result);
                }
            }
        }
    }

    /**
     * Filters overrides and boxed boolean accessors.
     */
    @Test
    void filtersOverridesAndBoxedBooleanAccessors() {
        config.setGetterSetterFromField(true);
        config.setGetterSetterOnly(true);
        final var source = """
                @interface Flags {
                    Boolean getBoxed();
                    boolean isReady();
                }
                class A {
                    /** @since 1 */
                    Boolean ready;
                    A() {}
                    @Deprecated Boolean getReady() { return ready; }
                    void setReady(Boolean ready) { this.ready = ready; }
                    @java.lang.Override public String toString() { return ""; }
                }
                """;
        final var result = process(source);
        Assertions.assertTrue(result.contains("Gets the field"), result);
        Assertions.assertTrue(result.contains("@return true, if successful"), result);
        Assertions.assertTrue(result.contains("Instantiates a new"), result);
        config.setGetterSetterOnly(false);
        config.setExcludeGetterSetter(true);
        final var filtered = process(source);
        Assertions.assertFalse(filtered.contains("Sets the field"));
        Assertions.assertFalse(filtered.contains("To string."));
    }

    /**
     * Distinguishes record accessors from overloads.
     */
    @Test
    void distinguishesRecordAccessorsFromOverloads() {
        final var source = """
                record Items(java.util.List<? extends Number> values, String[] names, java.util.List<?> extra) {
                    Items(java.util.List<? extends Number> values, String[] names, java.util.List<?> extra) {
                        this.values = values; this.names = names; this.extra = extra;
                    }
                    public String[] names() { return names; }
                    int count() { return names.length; }
                    String names(int i) { return names[i]; }
                }
                """;
        final var result = process(source);
        Assertions.assertTrue(result.contains("Count."), result);
        Assertions.assertTrue(result.contains("@param i "), result);
        Assertions.assertFalse(result.contains("Instantiates"), result);
        config.setCommentMethods(false);
        Assertions.assertFalse(process(source).contains("Count."));
    }

    /**
     * Resolves unqualified constructor annotations by package and import.
     */
    @Test
    void resolvesUnqualifiedConstructorAnnotationsByPackageAndImport() {
        config.setGenerateImplicitConstructors(true);
        final var declaration = "@NoArgsConstructor class Sample { int value; }";
        for (final var prefix : List.of("", "package other;\n", "import static java.util.Collections.*;\n")) {
            final var result = process(prefix + declaration);
            Assertions.assertTrue(result.contains("Sample()"), result);
        }
        for (final var prefix : List.of("package lombok;\n", "import lombok.*;\n")) {
            final var result = process(prefix + declaration);
            Assertions.assertFalse(result.contains("Sample()"), result);
        }
    }

    /**
     * Keeps unattached license and declaration documentation separate.
     */
    @Test
    void keepsUnattachedLicenseAndDeclarationDocumentationSeparate() {
        final var source = "/* License */\n/** Package docs. */\npackage example;";
        final var file = Path.of("package-info.java");
        final var processor = new JavaSourceProcessor(config);
        final var result = processor.process(source, file);
        Assertions.assertEquals(source, result);

        config.setAddHeader(true);
        config.setReplaceHeader(true);
        config.setHeaderText("Updated");
        final var replaced = HeaderProcessor.process(source, config, "package-info.java");
        Assertions.assertFalse(replaced.contains("License"), replaced);
        Assertions.assertTrue(replaced.endsWith("/** Package docs. */\npackage example;"));
    }

    /**
     * Preserves inline code and completes partial block tags.
     */
    @Test
    void preservesInlineCodeAndCompletesPartialBlockTags() {
        config.setCommentTypes(false);
        final var source = """
                class Example { /** */ void reset() {}
                    /** {@link String} */
                    String text() { return ""; }
                    /**
                     * @param
                     * @throws
                     */
                    void check(int value) throws java.io.IOException {}
                }
                """;
        final var result = process(source);
        Assertions.assertTrue(result.startsWith("class Example { /**"), result);
        Assertions.assertTrue(result.contains("Reset."), result);
        Assertions.assertTrue(result.contains("{@link String}"), result);
        Assertions.assertTrue(result.contains("@param value"), result);
        Assertions.assertTrue(result.contains("@throws java.io.IOException"), result);
    }

    /**
     * Skips disabled types and regenerates field comments.
     */
    @Test
    void skipsDisabledTypesAndRegeneratesFieldComments() {
        config.setCommentTypes(false);
        config.setGetterSetterFromField(true);
        config.setGetterSetterFromFieldReplace(false);
        config.setMode(JautodocMode.REPLACE);
        final var source = "enum E { ONE }\n@interface Marker {}\nclass A {\n    /** Old. */\n    int x;\n    int y;\n}";
        final var result = process(source);
        Assertions.assertTrue(result.startsWith("enum E"), result);
        Assertions.assertFalse(result.contains("The Class A."));
        Assertions.assertTrue(result.contains("The x."), result);
        Assertions.assertTrue(result.contains("The y."), result);
    }
}
