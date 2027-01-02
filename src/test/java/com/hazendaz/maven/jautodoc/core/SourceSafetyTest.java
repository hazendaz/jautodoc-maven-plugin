/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Regression tests for opt-in cleanup and safe writes. */
class SourceSafetyTest {
    /** Create the test fixture. */
    SourceSafetyTest() {
    }

    /**
     * Files with and without trailing newlines keep their BOM, line endings and stable second pass.
     *
     * @param root
     *            temporary files
     *
     * @throws Exception
     *             on fixture failure
     */
    @Test
    void preservesByteOrderMarkAndLineEndings(@TempDir final Path root) throws Exception {
        final var file = root.resolve("Example.java");
        final var config = new JautodocConfiguration();
        config.setUseEclipseFormatter(true);
        final var engine = new StandaloneJautodocEngine(config);
        for (final var sep : List.of("\n", "\r", "\r\n")) {
            for (final var ending : List.of("", sep, sep + sep)) {
                Files.writeString(file, "\uFEFFclass Example {" + sep + "}" + ending);
                Assertions.assertEquals(1, engine.process(List.of(file)).getModifiedCount());
                final var actual = Files.readString(file);
                Assertions.assertTrue(actual.startsWith("\uFEFF/**" + sep), actual);
                Assertions.assertTrue(actual.endsWith("}" + ending), actual);
                Assertions.assertEquals(0, engine.process(List.of(file)).getModifiedCount());
            }
        }
    }

    /**
     * Stale input and encoding failures leave no partial write.
     *
     * @param root
     *            temporary files
     *
     * @throws Exception
     *             on fixture failure
     */
    @Test
    void protectsConcurrentAndFailedWrites(@TempDir final Path root) throws Exception {
        final var file = root.resolve("A.java");
        Files.writeString(file, "class A {}");
        Assertions.assertThrows(java.io.IOException.class,
                () -> SourceFile.replace(file, "old", "new", StandardCharsets.UTF_8));
        Assertions.assertThrows(java.io.IOException.class,
                () -> SourceFile.replace(file, "class A {}", "\u00e9", StandardCharsets.US_ASCII));
        Assertions.assertEquals("class A {}", Files.readString(file));
        try (var entries = Files.list(root)) {
            Assertions.assertEquals(List.of(file), entries.toList());
        }
    }

    /**
     * Bad Java input or an invalid header must never replace a source file.
     *
     * @param root
     *            temporary files
     *
     * @throws Exception
     *             on fixture failure
     */
    @Test
    void refusesInvalidInputAndOutput(@TempDir final Path root) throws Exception {
        final var file = root.resolve("A.java");
        final var config = new JautodocConfiguration();
        config.setAddHeader(true);
        config.setHeaderText("unsafe */ }");
        for (final var source : List.of("class Broken { void broken( {", "class A {}")) {
            Files.writeString(file, source);
            Assertions.assertEquals(1, new StandaloneJautodocEngine(config).process(List.of(file)).getFailCount());
            Assertions.assertEquals(source, Files.readString(file));
        }
    }

    /** Only marker-only override comments are redundant. */
    @Test
    void removesOnlyRedundantInheritance() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setCommentTypes(false);
        config.setMode(JautodocMode.KEEP);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                class A {
                    /** {@inheritDoc} */
                    @Override public String toString() { return ""; }
                    /// {@inheritDoc}
                    @java.lang.Override public int hashCode() { return 1; }
                    /** {@inheritDoc} Extra details. */
                    @Override public boolean equals(Object o) { return true; }
                    /** {@inheritDoc Parent} */
                    @Override void inherited() {}
                    /** {@inheritDoc} */
                    void unmarked() {}
                }
                """;
        Assertions.assertEquals(source, engine.processSource(source));
        config.setRemoveInheritDoc(true);
        final var expected = source
                .replace("    /** {@inheritDoc} */\n    @Override public String", "    @Override public String")
                .replace("    /// {@inheritDoc}\n", "");
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /** Remove selected block tags and continuation lines without disturbing code samples. */
    @Test
    void removesSelectedMetadata() {
        final var config = new JautodocConfiguration();
        config.setMode(JautodocMode.KEEP);
        config.setJavaLanguageLevel(23);
        config.setRemoveAuthor(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                /**
                 * Details.
                 * @author Person
                 *     Another Person
                 * @version 1
                 * @since 2
                 */
                class A {
                    /// ~~~
                    /// @author literal
                    /// ~~~
                    /// @version 2
                    /// @author Writer
                    int x;
                    /** @version 3 */
                    int y;
                    /** @author Keep */
                    @SuppressWarnings("jautodoc") void skipped() {}
                }
                """;
        final var authors = engine.processSource(source);
        Assertions.assertFalse(authors.contains("Person"), authors);
        Assertions.assertTrue(authors.contains("@version 1"), authors);
        config.setRemoveVersion(true);
        final var result = engine.processSource(source);
        Assertions.assertFalse(result.contains("@version"), result);
        Assertions.assertFalse(result.contains("Writer"), result);
        Assertions.assertTrue(result.contains("@author literal"), result);
        Assertions.assertTrue(result.contains("@author Keep"), result);
        Assertions.assertTrue(result.contains("@since 2"), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /** Preserve useful descriptions while dropping stale parameters and void returns. */
    @Test
    void cleansObsoleteTagsAndCompletesQualifiedExceptions() {
        final var config = new JautodocConfiguration();
        config.setRemoveObsoleteTags(true);
        config.setPreserveAcronyms(true);
        config.setJavaLanguageLevel(23);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                class A {
                    /** Read.
                     * @param <T> existing type
                     * @param arg input
                     * @param old removed
                     * @return obsolete
                     * @exception IOException
                     */
                    <T> void read(T arg) throws java.io.IOException {}
                    /// Write.
                    /// @param old unused
                    /// @throws java.net.URISyntaxException
                    /// @return result
                    int write() throws URISyntaxException { return 1; }
                }
                """;
        final var result = engine.processSource(source);
        Assertions.assertFalse(result.contains("@param old"), result);
        Assertions.assertFalse(result.contains("obsolete"), result);
        Assertions.assertTrue(result.contains("@param <T> existing type"), result);
        Assertions.assertTrue(result.contains("@param arg input"), result);
        Assertions.assertTrue(result.contains("@exception IOException the IO exception"), result);
        Assertions.assertTrue(result.contains("@throws java.net.URISyntaxException the URI syntax exception"), result);
        Assertions.assertFalse(result.contains("@throws URISyntaxException"), result);
        Assertions.assertFalse(result.contains("@throws java.io.IOException"), result);
        Assertions.assertTrue(result.contains("@return result"), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /** Keep parameter names that are valid Java identifiers and remove only stale entries. */
    @Test
    void preservesIdentifierParameters() {
        final var config = new JautodocConfiguration();
        config.setRemoveObsoleteTags(true);
        config.setMode(JautodocMode.KEEP);
        config.setCommentTypes(false);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                class C {
                /** Description.
                 * @param $a first
                 * @param \u03b2 second
                 * @param <T> type
                 * @param old stale
                 * @return value
                 */
                <T> int value(T $a, int \u03b2) { return 0; }
                }""";
        Assertions.assertEquals(source.replace(" * @param old stale\n", ""), engine.processSource(source));
    }

    /** A field sharing the class line must not reapply the class edit. */
    @Test
    void removesMetadataOnce() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setCommentFields(false);
        config.setCommentTypes(false);
        config.setRemoveAuthor(true);
        final var engine = new StandaloneJautodocEngine(config);
        for (final var body : List.of("class C { int i; }", "package example;")) {
            Assertions.assertEquals(body, engine.processSource("/** @author Team */\r\n" + body));
        }
        final var inline = "class C { int i; }";
        Assertions.assertEquals(inline, engine.processSource("/// @author Team\r\n" + inline));
    }

    /**
     * JDT recognizes a module declaration by its compilation unit name.
     *
     * @param root
     *            temporary source directory
     *
     * @throws Exception
     *             if the fixture cannot be written or read
     */
    @Test
    void removesModuleMetadata(@TempDir final Path root) throws Exception {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setCreateDummyComment(false);
        config.setRemoveAuthor(true);
        final var file = root.resolve("module-info.java");
        Files.writeString(file, "/** @author Team */\r\nmodule example {}");
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(1, engine.process(List.of(file)).getModifiedCount());
        Assertions.assertEquals("module example {}", Files.readString(file));
        Assertions.assertEquals(0, engine.process(List.of(file)).getModifiedCount());
    }
}
