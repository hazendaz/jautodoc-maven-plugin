/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Class RecordJavadocTest.
 */
class RecordJavadocTest {

    /**
     * Instantiates a new record javadoc test.
     */
    RecordJavadocTest() {
    }

    /**
     * Documents private nested public and empty records.
     */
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

    /**
     * Completes and orders generic annotated multiline components.
     */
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

    /**
     * Preserves already documented components.
     */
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

    /**
     * Respects type visibility modes and markdown.
     */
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

    /**
     * Does not generate redundant canonical constructor or accessor comments.
     */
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

    /**
     * Distinguishes annotated canonical and non canonical constructors.
     */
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

    /**
     * Replace mode replaces record documentation.
     */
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

    /**
     * Ignores type use annotations in canonical constructor signature.
     */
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

    /**
     * Canonical constructor matches qualified java lang type.
     */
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

    /**
     * Recognizes imported and qualified canonical types.
     */
    @Test
    void recognizesImportedAndQualifiedCanonicalTypes() {
        for (final var source : new String[] {
                "import java.time.LocalDate; record Entry(LocalDate value) { Entry(java.time.LocalDate value) {} }",
                "import java.time.LocalDate; record Entry(java.time.LocalDate value) { Entry(LocalDate value) {} }",
                "import java.util.List; record Entry(List<String> value) "
                        + "{ Entry(java.util.List<java.lang.String> value) {} }",
                "import java.time.*; record Entry(LocalDate value) { Entry(java.time.LocalDate value) {} }",
                "import java.util.Map; record Entry(Map.Entry<String, Integer>[] value) "
                        + "{ Entry(java.util.Map.Entry<java.lang.String, java.lang.Integer> value[]) {} }",
                "import java.util.Map.Entry; record R(Entry<String, Integer> value) "
                        + "{ R(java.util.Map.Entry<String, Integer> value) {} }",
                "record Entry(int[] value) { Entry(int value[]) {} }", "record Entry(String value) { Entry {} }",
                "import missing.pkg.Value; record Entry(Value value) { Entry(missing.pkg.Value value) {} }",
                "import missing.pkg.Outer; record Entry(Outer.Inner value) "
                        + "{ Entry(missing.pkg.Outer.Inner value) {} }",
                "package missing.pkg; record Entry(Value value) { Entry(missing.pkg.Value value) {} }",
                "import missing.pkg.Box; import missing.pkg.Value; record Entry(Box<Value> value) "
                        + "{ Entry(missing.pkg.Box<missing.pkg.Value> value) {} }",
                "package example; import missing.pkg.Box; record Entry(Box<String> value) "
                        + "{ Entry(missing.pkg.Box<java.lang.String> value) {} }" }) {
            assertCanonicalConstructor(source);
        }
    }

    /**
     * Distinguishes types with same simple name and ambiguous imports.
     */
    @Test
    void distinguishesTypesWithSameSimpleNameAndAmbiguousImports() {
        for (final var source : new String[] {
                "import java.util.Date; record Entry(Date value) { Entry(java.sql.Date value) {} }",
                "import java.sql.Date; record Entry(java.util.Date value) { Entry(Date value) {} }",
                "record Entry(java.sql.Date value) { Entry(java.util.Date value) {} }",
                "import missing.one.Value; record Entry(Value value) { Entry(missing.two.Value value) {} }",
                "import missing.one.*; import missing.two.*; record Entry(Value value) "
                        + "{ Entry(missing.one.Value value) {} }",
                "import missing.one.*; record Entry(Value value) { Entry(missing.one.Value value) {} }",
                "import missing.one.Box; record Entry(Box<missing.one.Value> value) "
                        + "{ Entry(missing.one.Box<missing.two.Value> value) {} }",
                "import missing.Box; record Entry<T>(Box<T> value) { <T> Entry(Box<T> value) {} }",
                "import missing.pkg.*; record Entry(String value) { Entry(missing.pkg.String value) {} }",
                "import missing.pkg.*; record Entry(missing.pkg.String value) { Entry(String value) {} }",
                "record Entry(int[] value) { Entry(long[] value) {} }" }) {
            final var config = new JautodocConfiguration();
            config.setCommentTypes(false);
            final var engine = new StandaloneJautodocEngine(config);
            final var output = engine.processSource(source);
            Assertions.assertTrue(output.contains("Instantiates a new entry."), output);
            Assertions.assertEquals(output, engine.processSource(output));
        }
    }

    /**
     * Resolves sibling sources and package shadowing.
     *
     * @param directory
     *            the directory
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void resolvesSiblingSourcesAndPackageShadowing(@TempDir final Path directory) throws Exception {
        final var packageDir = Files.createDirectories(directory.resolve("example"));
        final var otherDir = Files.createDirectories(directory.resolve("other"));
        Files.writeString(packageDir.resolve("Value.java"), "package example; public class Value {}");
        Files.writeString(otherDir.resolve("Value.java"), "package other; public class Value {}");
        final var file = packageDir.resolve("Entry.java");
        final var source = """
                package example;
                import other.*;
                record Entry(Value value) {
                    Entry(other.Value value) { this(null); }
                }
                """;
        Files.writeString(file, source);
        final var config = new JautodocConfiguration();
        config.setCommentTypes(false);
        final var engine = new StandaloneJautodocEngine(config);
        final var first = engine.process(List.of(file));
        Assertions.assertEquals(0, first.getFailCount());
        Assertions.assertTrue(Files.readString(file).contains("Instantiates a new entry."));
        Assertions.assertEquals(0, engine.process(List.of(file)).getModifiedCount());
    }

    /**
     * Assert canonical constructor.
     *
     * @param source
     *            the source
     */
    private static void assertCanonicalConstructor(final String source) {
        final var config = new JautodocConfiguration();
        config.setCommentTypes(false);
        assertIdempotent(config, source, source);
    }

    /**
     * Assert idempotent.
     *
     * @param config
     *            the config
     * @param source
     *            the source
     * @param expected
     *            the expected
     */
    private static void assertIdempotent(final JautodocConfiguration config, final String source,
            final String expected) {
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        Assertions.assertEquals(expected, result);
        Assertions.assertEquals(result, engine.processSource(result));
    }
}
