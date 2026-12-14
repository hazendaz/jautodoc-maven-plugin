/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class RecordJavadocTest {

    @Test
    void documentsPrivateNestedPublicAndEmptyRecords() {
        final var source = """
                /** Outer. */
                class Outer {
                    private record Entry(String name, String argument, String text) {}
                    protected record Nested(int count) {}
                }
                public record PublicEntry(String name) {}
                record Empty() {}
                """;
        final var expected = """
                /** Outer. */
                class Outer {
                    /**
                     * The Record Entry.
                     *
                     * @param name the name
                     * @param argument the argument
                     * @param text the text
                     */
                    private record Entry(String name, String argument, String text) {}
                    /**
                     * The Record Nested.
                     *
                     * @param count the count
                     */
                    protected record Nested(int count) {}
                }
                /**
                 * The Record PublicEntry.
                 *
                 * @param name the name
                 */
                public record PublicEntry(String name) {}
                /**
                 * The Record Empty.
                 */
                record Empty() {}
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    @Test
    void completesAndOrdersGenericAnnotatedMultilineComponents() {
        final var source = """
                import java.util.List;
                /**
                 * A user-written summary.
                 * @param values supplied values
                 * @since 1.0
                 */
                record Example<T>(
                        @Deprecated String name,
                        List<T> values,
                        int itemCount) {}
                """;
        final var expected = """
                import java.util.List;
                /**
                 * A user-written summary.
                 * @param <T> the t
                 * @param name the name
                 * @param values supplied values
                 * @param itemCount the item count
                 * @since 1.0
                 */
                record Example<T>(
                        @Deprecated String name,
                        List<T> values,
                        int itemCount) {}
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    @Test
    void preservesAlreadyDocumentedComponents() {
        final var source = """
                /**
                 * A described entry.
                 *
                 * @param name the supplied name
                 * @param value the supplied value
                 */
                record Entry(String name, int value) {}
                """;
        assertIdempotent(new JautodocConfiguration(), source, source);
    }

    @Test
    void respectsTypeVisibilityModesAndMarkdown() {
        final var source = """
                /** Existing record description. */
                private record Entry(String name) {}
                """;
        final var config = new JautodocConfiguration();
        config.setVisibilityPrivate(false);
        assertIdempotent(config, source, source);
        config.setVisibilityPrivate(true);
        config.setCommentTypes(false);
        assertIdempotent(config, source, source);
        config.setCommentTypes(true);
        config.setMode(JautodocMode.KEEP);
        assertIdempotent(config, source, source);
        config.setMode(JautodocMode.COMPLETE);
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        final var markdown = """
                /// Existing record description.
                ///
                /// @param name supplied name
                record Entry(String name, int value) {}
                """;
        final var expected = """
                /// Existing record description.
                ///
                /// @param name supplied name
                /// @param value the value
                record Entry(String name, int value) {}
                """;
        assertIdempotent(config, markdown, expected);
    }

    @Test
    void doesNotGenerateRedundantCanonicalConstructorOrAccessorComments() {
        final var source = """
                record Entry(String name, int count) {
                    Entry {
                        if (count < 0) throw new IllegalArgumentException();
                    }
                    public String name() { return name; }
                    Entry(String name) { this(name, 0); }
                }
                record Explicit(String value) {
                    Explicit(String value) { this.value = value; }
                }
                """;
        final var expected = """
                /**
                 * The Record Entry.
                 *
                 * @param name the name
                 * @param count the count
                 */
                record Entry(String name, int count) {
                    Entry {
                        if (count < 0) throw new IllegalArgumentException();
                    }
                    public String name() { return name; }
                    /**
                     * Instantiates a new entry.
                     *
                     * @param name the name
                     */
                    Entry(String name) { this(name, 0); }
                }
                /**
                 * The Record Explicit.
                 *
                 * @param value the value
                 */
                record Explicit(String value) {
                    Explicit(String value) { this.value = value; }
                }
                """;
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        assertIdempotent(config, source, expected);
    }

    @Test
    void distinguishesAnnotatedCanonicalAndNonCanonicalConstructors() {
        final var source = """
                record Entry(@Mark String[] names) {
                    Entry(String names[]) { this.names = names; }
                    Entry(int names) { this(new String[0]); }
                    /** User accessor documentation. */
                    public String[] names() { return names; }
                }
                """;
        final var expected = """
                /**
                 * The Record Entry.
                 *
                 * @param names the names
                 */
                record Entry(@Mark String[] names) {
                    Entry(String names[]) { this.names = names; }
                    /**
                     * Instantiates a new entry.
                     *
                     * @param names the names
                     */
                    Entry(int names) { this(new String[0]); }
                    /** User accessor documentation. */
                    public String[] names() { return names; }
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    @Test
    void replaceModeReplacesRecordDocumentation() {
        final var config = new JautodocConfiguration();
        config.setMode(JautodocMode.REPLACE);
        final var source = """
                /** User description. */
                record Entry(String name) {}
                """;
        final var expected = """
                /**
                 * The Record Entry.
                 *
                 * @param name the name
                 */
                record Entry(String name) {}
                """;
        assertIdempotent(config, source, expected);
    }

    @Test
    void ignoresTypeUseAnnotationsInCanonicalConstructorSignature() {
        final var source = """
                record Entry(java.util.List<@Mark String> names) {
                    Entry(java.util.List<String> names) { this.names = names; }
                }
                """;
        final var expected = """
                /**
                 * The Record Entry.
                 *
                 * @param names the names
                 */
                record Entry(java.util.List<@Mark String> names) {
                    Entry(java.util.List<String> names) { this.names = names; }
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    @Test
    void canonicalConstructorMatchesQualifiedJavaLangType() {
        final var source = """
                record Example(String value) {
                    Example(java.lang.String value) { this.value = value; }
                }
                """;
        final var expected = """
                /**
                 * The Record Example.
                 *
                 * @param value the value
                 */
                record Example(String value) {
                    Example(java.lang.String value) { this.value = value; }
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    private static void assertIdempotent(final JautodocConfiguration config, final String source,
            final String expected) {
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        Assertions.assertEquals(expected, result);
        Assertions.assertEquals(result, engine.processSource(result));
    }
}
