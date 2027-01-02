/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.core.ToolFactory;
import org.eclipse.jdt.core.formatter.CodeFormatter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

/**
 * Fixture-based golden tests for {@link StandaloneJautodocEngine}. Each test loads an {@code input.java} resource,
 * processes it with a configured engine, and compares the result to a corresponding {@code expected-*.java} resource.
 */
public class StandaloneJautodocEngineTest {

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Instantiates a new standalone jautodoc engine test.
     */
    public StandaloneJautodocEngineTest() {
    }

    // =========================================================================
    // Configuration factory helpers
    // =========================================================================

    /**
     * Defaults.
     *
     * @return the jautodoc configuration
     */
    private static JautodocConfiguration defaults() {
        final var c = new JautodocConfiguration();
        c.setMode(JautodocMode.COMPLETE);
        c.setVisibilityPublic(true);
        c.setVisibilityPackage(true);
        c.setVisibilityProtected(false);
        c.setVisibilityPrivate(false);
        c.setCommentTypes(true);
        c.setCommentFields(true);
        c.setCommentMethods(true);
        c.setSingleLineComment(true);
        c.setCreateDummyComment(true);
        return c;
    }

    // =========================================================================
    // COMPLETE mode – simple class
    // =========================================================================

    /**
     * Complete mode on a plain class should add type, constructor, method and boolean-return comments matching the
     * expected golden file.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void completeMode_simpleClass_matchesGolden() throws IOException {
        final var input = StandaloneJautodocEngineTest.fixture("simple-class/input.java");
        final var expected = StandaloneJautodocEngineTest.fixture("simple-class/expected-complete.java");

        final var engine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults());
        final var actual = engine.processSource(input);

        Assertions.assertEquals(StandaloneJautodocEngineTest.normalise(expected),
                StandaloneJautodocEngineTest.normalise(actual),
                "COMPLETE mode output must match golden for simple-class");
    }

    // =========================================================================
    // KEEP mode – existing Javadoc is preserved
    // =========================================================================

    /**
     * Keep mode existing javadoc is untouched.
     */
    @Test
    void keepMode_existingJavadocIsUntouched() {
        final var source = "package p;\n/** My doc. */\npublic class Foo {}\n";

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setMode(JautodocMode.KEEP);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("/** My doc. */"), "KEEP mode must not alter existing Javadoc");
    }

    /**
     * Keep mode adds missing javadoc.
     */
    @Test
    void keepMode_addsMissingJavadoc() {
        final var source = "package p;\npublic class Bar {}\n";

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setMode(JautodocMode.KEEP);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("The Class Bar"), "KEEP mode must add Javadoc where absent");
    }

    // =========================================================================
    // REPLACE mode – existing Javadoc is overwritten
    // =========================================================================

    /**
     * Replace mode replaces existing javadoc.
     */
    @Test
    void replaceMode_replacesExistingJavadoc() {
        final var source = "package p;\n/** Old comment. */\npublic class Baz {}\n";

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setMode(JautodocMode.REPLACE);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertFalse(result.contains("Old comment"), "REPLACE mode must remove the old comment");
        Assertions.assertTrue(result.contains("The Class Baz"), "REPLACE mode must insert a new comment");
    }

    // =========================================================================
    // Visibility filters
    // =========================================================================

    /**
     * Visibility public and package matches golden.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void visibility_publicAndPackage_matchesGolden() throws IOException {
        final var input = StandaloneJautodocEngineTest.fixture("visibility/input.java");
        final var expected = StandaloneJautodocEngineTest.fixture("visibility/expected-public-package.java");

        final var engine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults());
        final var actual = engine.processSource(input);

        Assertions.assertEquals(StandaloneJautodocEngineTest.normalise(expected),
                StandaloneJautodocEngineTest.normalise(actual),
                "Default visibility (public+package) output must match golden");
    }

    /**
     * Visibility private field commented when enabled.
     */
    @Test
    void visibility_privateField_commentedWhenEnabled() {
        final var source = "package p;\npublic class C {\n    private int x;\n}\n";

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setVisibilityPrivate(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("/** The x. */"),
                "Private field should be commented when visibilityPrivate=true");
    }

    /**
     * Visibility private field not commented by default.
     */
    @Test
    void visibility_privateField_notCommentedByDefault() {
        final var source = "package p;\npublic class C {\n    private int x;\n}\n";

        final var result = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults()).processSource(source);

        Assertions.assertFalse(result.contains("/** X. */"),
                "Private field must not be commented when visibilityPrivate=false");
    }

    // =========================================================================
    // Header
    // =========================================================================

    /**
     * Header inserted when absent.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void header_insertedWhenAbsent() throws IOException {
        final var input = StandaloneJautodocEngineTest.fixture("header/input.java");
        final var expected = StandaloneJautodocEngineTest.fixture("header/expected.java");

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddHeader(true);
        cfg.setHeaderText("Copyright 2025 Example Corp.");

        final var actual = new StandaloneJautodocEngine(cfg).processSource(input);

        Assertions.assertEquals(StandaloneJautodocEngineTest.normalise(expected),
                StandaloneJautodocEngineTest.normalise(actual), "Header must be inserted when absent");
    }

    /**
     * Header not inserted when add header false.
     */
    @Test
    void header_notInsertedWhenAddHeaderFalse() {
        final var source = "package p;\npublic class X {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddHeader(false);
        cfg.setHeaderText("Some header");

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertFalse(result.startsWith("/*"), "Header must not be inserted when addHeader=false");
    }

    /**
     * Header kept when replace header false.
     */
    @Test
    void header_keptWhenReplaceHeaderFalse() {
        final var source = "/* Original header */\npackage p;\npublic class X {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddHeader(true);
        cfg.setReplaceHeader(false);
        cfg.setHeaderText("New header");

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("Original header"),
                "Original header must be preserved when replaceHeader=false");
        Assertions.assertFalse(result.contains("New header"),
                "New header must not be written when replaceHeader=false");
    }

    /**
     * Header replaced when replace header true.
     */
    @Test
    void header_replacedWhenReplaceHeaderTrue() {
        final var source = "/* Original header */\npackage p;\npublic class X {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddHeader(true);
        cfg.setReplaceHeader(true);
        cfg.setHeaderText("New header");

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertFalse(result.contains("Original header"),
                "Original header must be removed when replaceHeader=true");
        Assertions.assertTrue(result.contains("New header"), "New header must appear when replaceHeader=true");
    }

    /**
     * Duplicate Javadocs for a declaration are reduced to one.
     */
    @Test
    void duplicateJavadocs_areRemoved() {
        final var source = """
                package p;
                /** The Foo class. */
                /** The Foo class. */
                public class Foo {
                    /** Runs the task. */
                    /** Runs the task. */
                    public void run() {}
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setCommentTypes(false);
        cfg.setCommentFields(false);
        cfg.setCommentMethods(false);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertEquals(1, StandaloneJautodocEngineTest.occurrences(result, "/** The Foo class. */"));
        Assertions.assertEquals(1, StandaloneJautodocEngineTest.occurrences(result, "/** Runs the task. */"));
    }

    /**
     * Repeated leading license headers are reduced to one.
     */
    @Test
    void duplicateLicenseHeaders_areRemoved() {
        final var header = """
                /*
                 * Copyright 2026 Example.
                 * SPDX-License-Identifier: EPL-2.0
                 */
                """;
        final var source = header + "\n" + header + "\npackage p;\nclass Foo {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setCommentTypes(false);
        cfg.setCommentFields(false);
        cfg.setCommentMethods(false);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertEquals(1, StandaloneJautodocEngineTest.occurrences(result, "SPDX-License-Identifier"));
    }

    /**
     * Distinct Javadocs are preserved.
     */
    @Test
    void distinctJavadocs_arePreserved() {
        final var source = "package p;\n/** First description. */\n/** Additional details. */\npublic class Foo {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setCommentTypes(false);
        cfg.setCommentFields(false);
        cfg.setCommentMethods(false);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("/** First description. */"));
        Assertions.assertTrue(result.contains("/** Additional details. */"));
    }

    // =========================================================================
    // Header-only mode
    // =========================================================================

    /**
     * Header only no javadoc added.
     */
    @Test
    void headerOnly_noJavadocAdded() {
        final var source = "package p;\npublic class Y {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddHeader(true);
        cfg.setHeaderText("Header only");
        cfg.setHeaderOnly(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("Header only"), "Header must be inserted in header-only mode");
        Assertions.assertFalse(result.contains("The Class Y"), "No Javadoc should be generated in header-only mode");
    }

    /**
     * Header-only mode leaves duplicate Javadocs unchanged.
     */
    @Test
    void headerOnly_preservesDuplicateJavadocs() {
        final var source = "package p;\n/** The Foo class. */\n/** The Foo class. */\npublic class Foo {}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setHeaderOnly(true);

        Assertions.assertEquals(source, new StandaloneJautodocEngine(cfg).processSource(source));
    }

    // =========================================================================
    // Getter / setter
    // =========================================================================

    /**
     * Getter setter matches golden.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void getterSetter_matchesGolden() throws IOException {
        final var input = StandaloneJautodocEngineTest.fixture("getter-setter/input.java");
        final var expected = StandaloneJautodocEngineTest.fixture("getter-setter/expected.java");

        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setVisibilityPrivate(false); // the private field already has javadoc; don't touch

        final var actual = new StandaloneJautodocEngine(cfg).processSource(input);

        Assertions.assertEquals(StandaloneJautodocEngineTest.normalise(expected),
                StandaloneJautodocEngineTest.normalise(actual), "Getter/setter output must match golden");
    }

    /**
     * Getter setter only skips regular methods.
     */
    @Test
    void getterSetterOnly_skipsRegularMethods() {
        final var source = """
                        package p;
                public class C {
                    public String getFoo() { return null; }
                    public void doWork() {}
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setGetterSetterOnly(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("Gets the foo"), "Getter must be commented with getterSetterOnly=true");
        Assertions.assertFalse(result.contains("Do work"),
                "Regular method must not be commented with getterSetterOnly=true");
    }

    /**
     * Exclude getter setter skips getters and setters.
     */
    @Test
    void excludeGetterSetter_skipsGettersAndSetters() {
        final var source = """
                        package p;
                public class C {
                    public String getFoo() { return null; }
                    public void doWork() {}
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setExcludeGetterSetter(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertFalse(result.contains("Gets the foo"),
                "Getter must not be commented when excludeGetterSetter=true");
        Assertions.assertTrue(result.contains("Do work"),
                "Regular method must be commented when excludeGetterSetter=true");
    }

    // =========================================================================
    // createDummyComment=false
    // =========================================================================

    /**
     * Create dummy comment false skips description for members with no tags.
     */
    @Test
    void createDummyComment_false_skipsDescriptionForMembersWithNoTags() {
        // A method with no params, void return, no throws → would produce empty Javadoc → should be skipped
        final var source = "package p;\npublic class C {\n    public void doWork() {}\n}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setCreateDummyComment(false);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        // With createDummyComment=false and no tags, no Javadoc should be written for doWork()
        Assertions.assertFalse(result.contains("/**"),
                "No Javadoc should be written for tagless method when createDummyComment=false");
    }

    // =========================================================================
    // addTodoForAutodoc
    // =========================================================================

    /**
     * Add todo for autodoc prefixes todo.
     */
    @Test
    void addTodoForAutodoc_prefixesTodo() {
        final var source = "package p;\npublic class D {\n    public int getValue() { return 0; }\n}\n";
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setAddTodoForAutodoc(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("TODO"), "Comment must contain TODO when addTodoForAutodoc=true");
    }

    // =========================================================================
    // COMPLETE mode – adds missing tags
    // =========================================================================

    /**
     * Complete mode annotated package private class.
     */
    @Test
    void completeMode_annotatedPackagePrivateClass() {
        final var source = "@MojoTest\nclass HelpMojoTest {\n\n}\n";
        final var expected = "/**\n * The Class HelpMojoTest.\n */\n" + source;
        Assertions.assertEquals(expected,
                new StandaloneJautodocEngine(new JautodocConfiguration()).processSource(source));
    }

    /**
     * Complete mode formats completed javadoc.
     */
    @Test
    void completeMode_formatsCompletedJavadoc() {
        final var source = """
                class Example {
                    /**
                     * Help mojo lists available goals.
                     */
                    int help(String mojo) throws Exception { return 0; }
                }
                """;
        final var expected = """
                /**
                 * The Class Example.
                 */
                class Example {
                    /**
                     * Help mojo lists available goals.
                     *
                     * @param mojo the mojo
                     * @return the int
                     * @throws Exception the exception
                     */
                    int help(String mojo) throws Exception { return 0; }
                }
                """;
        Assertions.assertEquals(expected,
                new StandaloneJautodocEngine(new JautodocConfiguration()).processSource(source));
    }

    /**
     * Complete mode documents members and nested abstract classes.
     */
    @Test
    void completeMode_documentsMembersAndNestedAbstractClasses() {
        final var source = """
                @MojoTest
                abstract class HelpMojoTest {
                    int count;
                    HelpMojoTest(String name) throws Exception {}
                    abstract int run(String name) throws Exception;
                    class Nested {}
                }
                """;
        final var expected = """
                /**
                 * The Class HelpMojoTest.
                 */
                @MojoTest
                abstract class HelpMojoTest {
                    /**
                     * The count.
                     */
                    int count;
                    /**
                     * Instantiates a new help mojo test.
                     *
                     * @param name the name
                     * @throws Exception the exception
                     */
                    HelpMojoTest(String name) throws Exception {}
                    /**
                     * Run.
                     *
                     * @param name the name
                     * @return the int
                     * @throws Exception the exception
                     */
                    abstract int run(String name) throws Exception;
                    /**
                     * The Class Nested.
                     */
                    class Nested {}
                }
                """;
        final var config = new JautodocConfiguration();
        config.setSingleLineComment(false);
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Complete mode respects type and visibility filters.
     */
    @Test
    void completeMode_respectsTypeAndVisibilityFilters() {
        final var source = "@MojoTest\nclass HelpMojoTest {\n}\n";
        final var config = new JautodocConfiguration();
        config.setVisibilityPackage(false);
        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
        config.setVisibilityPackage(true);
        config.setCommentTypes(false);
        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
        config.setCommentTypes(true);
        config.setCreateDummyComment(false);
        Assertions.assertEquals(source, new StandaloneJautodocEngine(config).processSource(source));
    }

    /**
     * Complete mode preserves complete comments and adds only missing tags.
     */
    @Test
    void completeMode_preservesCompleteCommentsAndAddsOnlyMissingTags() {
        final var source = """
                /** Complete type. */
                class Example {
                    /** Complete field. */
                    int value;
                    /**
                     * Existing description.
                     *
                     * @param name existing name
                     * @throws Exception existing exception
                     */
                    int run(String name, int count) throws Exception { return 0; }
                    /** Complete method.
                     * @param value existing value
                     */
                    void done(int value) {}
                }
                """;
        final var expected = """
                /** Complete type. */
                class Example {
                    /** Complete field. */
                    int value;
                    /**
                     * Existing description.
                     *
                     * @param name existing name
                     * @param count the count
                     * @return the int
                     * @throws Exception existing exception
                     */
                    int run(String name, int count) throws Exception { return 0; }
                    /** Complete method.
                     * @param value existing value
                     */
                    void done(int value) {}
                }
                """;
        final var engine = new StandaloneJautodocEngine(new JautodocConfiguration());
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Complete mode completes single line and blank separated comments with original line endings.
     */
    @Test
    void completeMode_completesSingleLineAndBlankSeparatedCommentsWithOriginalLineEndings() {
        final var source = """
                /** Complete type. */
                class Example {
                    /** Existing constructor. */
                    Example(String name) {}
                    /**
                     * Existing method.

                     */
                    int run(String name) { return 0; }
                }
                """;
        final var expected = """
                /** Complete type. */
                class Example {
                    /** Existing constructor.
                     *
                     * @param name the name
                     */
                    Example(String name) {}
                    /**
                     * Existing method.
                     *
                     * @param name the name
                     * @return the int
                     */
                    int run(String name) { return 0; }
                }
                """;
        for (final var separator : new String[] { "\n", "\r\n", "\r" }) {
            final var engine = new StandaloneJautodocEngine(new JautodocConfiguration());
            final var input = source.replace("\n", separator);
            final var output = expected.replace("\n", separator);
            Assertions.assertEquals(output, engine.processSource(input));
            Assertions.assertEquals(output, engine.processSource(output));
        }
    }

    /**
     * Complete mode reuses existing blank javadoc line.
     */
    @Test
    void completeMode_reusesExistingBlankJavadocLine() {
        final var source = """
                /** Type. */
                class Example {
                    /**
                     * Description.
                     *
                     */
                    void run(int arg) {}
                }
                """;
        final var expected = """
                /** Type. */
                class Example {
                    /**
                     * Description.
                     *
                     * @param arg the arg
                     */
                    void run(int arg) {}
                }
                """;
        final var engine = new StandaloneJautodocEngine(new JautodocConfiguration());
        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(source.replace("     *\n     */", "    \t\n     */")));
    }

    /**
     * Complete mode adds missing param to existing javadoc.
     */
    @Test
    void completeMode_addsMissingParamToExistingJavadoc() {
        // Existing Javadoc has no @param
        final var source = """
                        package p;
                public class E {
                    /**
                     * Does work.
                     */
                    public void doWork(String task) {}
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setMode(JautodocMode.COMPLETE);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("@param task"),
                "COMPLETE mode must add missing @param to existing Javadoc");
    }

    // =========================================================================
    // excludeOverrides
    // =========================================================================

    /**
     * Exclude overrides skips overridden methods.
     */
    @Test
    void excludeOverrides_skipsOverriddenMethods() {
        final var source = """
                        package p;
                public class C {
                    @Override
                    public String toString() { return ""; }
                    public void doWork() {}
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setExcludeOverrides(true);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertFalse(result.contains("To string"),
                "@Override method must not be commented when excludeOverrides=true");
        Assertions.assertTrue(result.contains("Do work"), "Non-override method must still be commented");
    }

    /**
     * Exclude overrides false comments overridden methods.
     */
    @Test
    void excludeOverrides_false_commentsOverriddenMethods() {
        final var source = """
                        package p;
                public class C {
                    @Override
                    public String toString() { return ""; }
                }
                """;
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setExcludeOverrides(false);

        final var result = new StandaloneJautodocEngine(cfg).processSource(source);

        Assertions.assertTrue(result.contains("To string"),
                "@Override method must be commented when excludeOverrides=false");
    }

    // =========================================================================
    // Result counters
    // =========================================================================

    /**
     * Result counters success and missing.
     *
     * @throws Exception
     *             the exception
     * @throws IOException
     *             the io exception
     */
    @Test
    void resultCounters_successAndMissing() throws Exception {
        final var existing = this.tempDir.resolve("Exists.java");
        Files.writeString(existing, "package p;\npublic class Exists {}\n", StandardCharsets.UTF_8);
        final var missing = this.tempDir.resolve("Missing.java");
        final List<Path> failures = new ArrayList<>();
        final var result = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults(), (file, error) -> {
            failures.add(file);
            Assertions.assertInstanceOf(NoSuchFileException.class, error);
        }).process(List.of(existing, missing));

        Assertions.assertEquals(1, result.getSuccessCount(), "One file should succeed");
        Assertions.assertEquals(2, result.getProcessedCount());
        Assertions.assertEquals(1, result.getModifiedCount());
        Assertions.assertEquals(1, result.getFailCount(), "One file should fail (missing)");
        Assertions.assertEquals(0, result.getReadOnlyCount());
        Assertions.assertEquals(List.of(missing), failures);
        Assertions.assertTrue(Files.readString(existing).contains("The Class Exists"));

        final var log = this.failureLog("missing", false, missing);
        Assertions.assertTrue(log.contains(missing.toString()), log);
        Assertions.assertTrue(log.contains("Source file does not exist"), log);
        Assertions.assertFalse(log.contains("\tat "), log);
    }

    /**
     * Interspersed failures do not stop processing.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void interspersedFailuresDoNotStopProcessing() throws IOException {
        final var first = this.tempDir.resolve("First.java");
        final var second = this.tempDir.resolve("Second.java");
        final var third = this.tempDir.resolve("Third.java");
        final var missingFirst = this.tempDir.resolve("MissingFirst.java");
        final var missingSecond = this.tempDir.resolve("MissingSecond.java");
        Files.writeString(first, "public class First {}\n");
        Files.writeString(second, "public class Second {}\n");
        Files.writeString(third, "public class Third {}\n");
        final List<Path> failures = new ArrayList<>();
        final var result = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults(),
                (file, error) -> failures.add(file))
                        .process(List.of(first, missingFirst, second, missingSecond, third));

        Assertions.assertEquals(5, result.getProcessedCount());
        Assertions.assertEquals(3, result.getSuccessCount());
        Assertions.assertEquals(3, result.getModifiedCount());
        Assertions.assertEquals(2, result.getFailCount());
        Assertions.assertEquals(0, result.getReadOnlyCount());
        Assertions.assertEquals(List.of(missingFirst, missingSecond), failures);
        Assertions.assertTrue(Files.readString(first).contains("The Class First"));
        Assertions.assertTrue(Files.readString(second).contains("The Class Second"));
        Assertions.assertTrue(Files.readString(third).contains("The Class Third"));
    }

    /**
     * Disappearing and unreadable files are reported.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void disappearingAndUnreadableFilesAreReported() throws IOException {
        final var disappearing = this.tempDir.resolve("Disappearing.java");
        final var disappearingBeforeWriteCheck = this.tempDir.resolve("DisappearingBeforeWriteCheck.java");
        final var unreadable = this.tempDir.resolve("Unreadable.java");
        Files.writeString(disappearing, "public class Disappearing {}\n");
        Files.writeString(disappearingBeforeWriteCheck, "public class DisappearingBeforeWriteCheck {}\n");
        Files.writeString(unreadable, "public class Unreadable {}\n");
        final List<Path> failures = new ArrayList<>();
        final List<Exception> errors = new ArrayList<>();
        final var engine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults(), (file, error) -> {
            failures.add(file);
            errors.add(error);
        });
        try (var files = Mockito.mockStatic(Files.class, Mockito.CALLS_REAL_METHODS)) {
            files.when(() -> Files.readString(disappearing, StandardCharsets.UTF_8))
                    .thenThrow(new NoSuchFileException(disappearing.toString()));
            files.when(() -> Files.notExists(disappearingBeforeWriteCheck)).thenReturn(false, true);
            files.when(() -> Files.isWritable(disappearingBeforeWriteCheck)).thenReturn(false);
            files.when(() -> Files.isReadable(unreadable)).thenReturn(false);
            final var result = engine.process(List.of(disappearing, disappearingBeforeWriteCheck, unreadable));
            Assertions.assertEquals(3, result.getProcessedCount());
            Assertions.assertEquals(3, result.getFailCount());
            Assertions.assertEquals(0, result.getSuccessCount());
            Assertions.assertEquals(0, result.getModifiedCount());
            Assertions.assertEquals(0, result.getReadOnlyCount());
        }
        Assertions.assertEquals(List.of(disappearing, disappearingBeforeWriteCheck, unreadable), failures);
        Assertions.assertInstanceOf(NoSuchFileException.class, errors.get(0));
        Assertions.assertInstanceOf(NoSuchFileException.class, errors.get(1));
        Assertions.assertInstanceOf(java.nio.file.AccessDeniedException.class, errors.get(2));
    }

    /**
     * Expected failure includes throwable at debug level.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void expectedFailureIncludesThrowableAtDebugLevel() throws Exception {
        final var missing = this.tempDir.resolve("Missing.java");
        final var log = this.failureLog("missing", true, missing);
        Assertions.assertTrue(log.contains(missing.toString()), log);
        Assertions.assertTrue(log.contains("java.nio.file.NoSuchFileException"), log);
        Assertions.assertTrue(log.contains("\tat "), log);
    }

    /**
     * Unexpected failure retains throwable at normal level.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void unexpectedFailureRetainsThrowableAtNormalLevel() throws Exception {
        final var source = this.tempDir.resolve("Unexpected.java");
        Files.writeString(source, "class Unexpected extends MissingBase {}\n");
        final var log = this.failureLog("unexpected", false, source);
        Assertions.assertTrue(log.contains(source.toString()), log);
        Assertions.assertTrue(log.contains("Unexpected diagnostic marker"), log);
        Assertions.assertTrue(log.contains("java.lang.IllegalStateException"), log);
        Assertions.assertTrue(log.contains("\tat "), log);
    }

    /**
     * Failure log.
     *
     * @param mode
     *            the mode
     * @param debug
     *            the debug
     * @param file
     *            the file
     *
     * @return the string
     *
     * @throws Exception
     *             the exception
     */
    private String failureLog(final String mode, final boolean debug, final Path file) throws Exception {
        final var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        final var process = new ProcessBuilder(java, "-Dorg.slf4j.simpleLogger.logFile=System.err",
                "-Dorg.slf4j.simpleLogger.defaultLogLevel=" + (debug ? "debug" : "info"), "-cp",
                System.getProperty("surefire.test.class.path"), FailureLoggingProbe.class.getName(), mode,
                file.toString(), Boolean.toString(debug)).redirectErrorStream(true).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            Assertions.fail("Failure logging probe timed out");
        }
        final var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        Assertions.assertEquals(0, process.exitValue(), output);
        return output;
    }

    /**
     * Counts changed and unchanged files without rewriting unchanged.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void countsChangedAndUnchangedFilesWithoutRewritingUnchanged() throws IOException {
        final var engine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults());
        final var first = this.tempDir.resolve("First.java");
        final var second = this.tempDir.resolve("Second.java");
        Files.writeString(first, "public class First {}\n");
        Files.writeString(second, "public class Second {}\n");

        final var allChanged = engine.process(List.of(first, second));
        Assertions.assertEquals(2, allChanged.getProcessedCount());
        Assertions.assertEquals(2, allChanged.getModifiedCount());

        final var oldTime = java.nio.file.attribute.FileTime.fromMillis(1_000);
        Files.setLastModifiedTime(first, oldTime);
        Files.setLastModifiedTime(second, oldTime);
        final var noneChanged = engine.process(List.of(first, second));
        Assertions.assertEquals(2, noneChanged.getSuccessCount());
        Assertions.assertEquals(0, noneChanged.getModifiedCount());
        Assertions.assertEquals(oldTime, Files.getLastModifiedTime(first));
        Assertions.assertEquals(oldTime, Files.getLastModifiedTime(second));

        Files.writeString(second, "public class Second {}\n");
        final var someChanged = engine.process(List.of(first, second));
        Assertions.assertEquals(2, someChanged.getProcessedCount());
        Assertions.assertEquals(1, someChanged.getModifiedCount());
        Assertions.assertEquals(oldTime, Files.getLastModifiedTime(first));
    }

    /**
     * Counts failures and read only separately.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void countsFailuresAndReadOnlySeparately() throws IOException {
        final var unchanged = this.tempDir.resolve("Unchanged.java");
        final var changed = this.tempDir.resolve("Changed.java");
        final var writeFailure = this.tempDir.resolve("WriteFailure.java");
        final var badInput = this.tempDir.resolve("BadInput.java");
        final var readOnly = this.tempDir.resolve("ReadOnly.java");
        final var missing = this.tempDir.resolve("Missing.java");
        Files.writeString(changed, "public class Changed {}\n");
        Files.writeString(writeFailure, "public class WriteFailure {}\n");
        Files.write(badInput, new byte[] { (byte) 0xff });
        Files.writeString(readOnly, "public class ReadOnly {}\n");
        final var engine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults());
        Files.writeString(unchanged, engine.processSource("public class Unchanged {}\n"));

        final List<Path> failures = new ArrayList<>();
        final var reportingEngine = new StandaloneJautodocEngine(StandaloneJautodocEngineTest.defaults(),
                (file, error) -> failures.add(file));
        try (var files = Mockito.mockStatic(Files.class, Mockito.CALLS_REAL_METHODS)) {
            files.when(() -> Files.isWritable(readOnly)).thenReturn(false);
            files.when(() -> Files.move(Mockito.any(Path.class), Mockito.eq(writeFailure),
                    Mockito.eq(java.nio.file.StandardCopyOption.ATOMIC_MOVE),
                    Mockito.eq(java.nio.file.StandardCopyOption.REPLACE_EXISTING)))
                    .thenThrow(new IOException("write failed"));
            final var result = reportingEngine
                    .process(List.of(unchanged, changed, writeFailure, badInput, readOnly, missing));
            Assertions.assertEquals(6, result.getProcessedCount());
            Assertions.assertEquals(2, result.getSuccessCount());
            Assertions.assertEquals(1, result.getModifiedCount());
            Assertions.assertEquals(3, result.getFailCount());
            Assertions.assertEquals(1, result.getReadOnlyCount());
            Assertions.assertEquals(List.of(writeFailure, badInput, missing), failures);
            files.verify(() -> Files.writeString(Mockito.eq(unchanged), Mockito.anyString(),
                    Mockito.eq(StandardCharsets.UTF_8)), Mockito.never());
        }
        Assertions.assertEquals("public class WriteFailure {}\n", Files.readString(writeFailure));
    }

    /**
     * Counts occurrences of a literal in a string.
     *
     * @param text
     *            the source text
     * @param match
     *            the literal to count
     *
     * @return the number of occurrences
     */
    private static int occurrences(final String text, final String match) {
        var count = 0;
        var offset = 0;
        while ((offset = text.indexOf(match, offset)) >= 0) {
            count++;
            offset += match.length();
        }
        return count;
    }

    /**
     * Formatter failure is reported.
     *
     * @throws IOException
     *             the io exception
     */
    @Test
    void formatterFailureIsReported() throws IOException {
        final var file = this.tempDir.resolve("Invalid.java");
        Files.writeString(file, "class Invalid {}\n");
        final var cfg = StandaloneJautodocEngineTest.defaults();
        cfg.setUseEclipseFormatter(true);
        final List<Path> failures = new ArrayList<>();
        try (var tools = Mockito.mockStatic(ToolFactory.class, Mockito.CALLS_REAL_METHODS)) {
            tools.when(() -> ToolFactory.createCodeFormatter(Mockito.anyMap()))
                    .thenReturn(Mockito.mock(CodeFormatter.class));
            final var result = new StandaloneJautodocEngine(cfg, (path, error) -> failures.add(path))
                    .process(List.of(file));
            Assertions.assertEquals(1, result.getProcessedCount());
            Assertions.assertEquals(0, result.getModifiedCount());
            Assertions.assertEquals(1, result.getFailCount());
        }
        Assertions.assertEquals(List.of(file), failures);
        Assertions.assertEquals("class Invalid {}\n", Files.readString(file));
    }

    // =========================================================================
    // JautodocMode.fromString
    // =========================================================================

    /**
     * Mode from string null defaults to complete.
     */
    @Test
    void modeFromString_nullDefaultsToComplete() {
        Assertions.assertEquals(JautodocMode.COMPLETE, JautodocMode.fromString(null));
    }

    /**
     * Mode from string case insensitive.
     */
    @Test
    void modeFromString_caseInsensitive() {
        Assertions.assertEquals(JautodocMode.KEEP, JautodocMode.fromString("KEEP"));
        Assertions.assertEquals(JautodocMode.REPLACE, JautodocMode.fromString("Replace"));
        Assertions.assertEquals(JautodocMode.COMPLETE, JautodocMode.fromString("complete"));
    }

    /**
     * Mode from string unknown falls back to complete.
     */
    @Test
    void modeFromString_unknownFallsBackToComplete() {
        Assertions.assertEquals(JautodocMode.COMPLETE, JautodocMode.fromString("bogus"));
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /**
     * Loads a test fixture from {@code src/test/resources/fixtures/<path>}.
     *
     * @param relativePath
     *            the relative path
     *
     * @return the string
     *
     * @throws IOException
     *             the io exception
     */
    private static String fixture(final String relativePath) throws IOException {
        final var resourcePath = "/fixtures/" + relativePath;
        try (var is = StandaloneJautodocEngineTest.class.getResourceAsStream(resourcePath)) {
            Assertions.assertNotNull(is, "Fixture not found: " + resourcePath);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Normalises line endings and trims trailing whitespace from each line so that golden-file comparisons are not
     * affected by OS-specific newline differences or editor trailing-whitespace settings.
     *
     * @param s
     *            the s
     *
     * @return the string
     */
    private static String normalise(final String s) {
        return s.replace("\r\n", "\n").replace("\r", "\n")
                // Trim trailing spaces on each line
                .lines().map(String::stripTrailing).collect(java.util.stream.Collectors.joining("\n"))
                // Strip leading/trailing blank lines from the whole file
                .strip();
    }
}
