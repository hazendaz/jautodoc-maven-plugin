/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.util.Arrays;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The Class JavadocCompletionTest.
 */
class JavadocCompletionTest {

    /**
     * Instantiates a new javadoc completion test.
     */
    JavadocCompletionTest() {
    }

    /**
     * Inserts missing descriptions inside same line and multiline javadocs.
     */
    @Test
    void insertsMissingDescriptionsInsideSameLineAndMultilineJavadocs() {
        final var source = """
                class Example {
                    /**
                     * @param value caller value
                     * @return computed result
                     */
                    int multiline(int value) { return value; }
                    /** @param value caller value
                     * @return computed result
                     */
                    int sameLine(int value) { return value; }
                    /** @param value caller value
                     * @return computed result
                     * @throws IllegalStateException existing failure
                     */
                    int sameLineMultiple(int value) throws IllegalStateException { return value; }
                    /**
                     * Existing summary.
                     * @param value existing value
                     */
                    void documented(int value) {}
                }
                """;
        final var expected = """
                /**
                 * The Class Example.
                 */
                class Example {
                    /**
                     * Multiline.
                     *
                     * @param value caller value
                     * @return computed result
                     */
                    int multiline(int value) { return value; }
                    /**
                     * Same line.
                     *
                     * @param value caller value
                     * @return computed result
                     */
                    int sameLine(int value) { return value; }
                    /**
                     * Same line multiple.
                     *
                     * @param value caller value
                     * @return computed result
                     * @throws IllegalStateException existing failure
                     */
                    int sameLineMultiple(int value) throws IllegalStateException { return value; }
                    /**
                     * Existing summary.
                     * @param value existing value
                     */
                    void documented(int value) {}
                }
                """;
        final var output = new StandaloneJautodocEngine(new JautodocConfiguration()).processSource(source);
        Assertions.assertEquals(expected, output);
        JavadocCompletionTest.assertValidJava(output);
        Assertions.assertEquals(output,
                new StandaloneJautodocEngine(new JautodocConfiguration()).processSource(output));
    }

    /**
     * Completes descriptions without changing existing tags.
     */
    @Test
    void completesDescriptionsWithoutChangingExistingTags() {
        final var source = """
                /**
                 * @since 1.0
                 */
                class Counter {
                    /**
                     * @param count the initial count
                     */
                    Counter(int count) {}
                    /**
                     * @return the number of files, including failures
                     */
                    int getCount() { return count; }
                    /**
                     * @param amount the amount to add
                     * @return the updated count
                     */
                    int add(int amount) { return count; }
                    /**
                     * @throws Exception when counting fails
                     */
                    void check() throws Exception {}
                }
                """;
        final var expected = """
                /**
                 * The Class Counter.
                 *
                 * @since 1.0
                 */
                class Counter {
                    /**
                     * Instantiates a new counter.
                     *
                     * @param count the initial count
                     */
                    Counter(int count) {}
                    /**
                     * Gets the count.
                     *
                     * @return the number of files, including failures
                     */
                    int getCount() { return count; }
                    /**
                     * Add.
                     *
                     * @param amount the amount to add
                     * @return the updated count
                     */
                    int add(int amount) { return count; }
                    /**
                     * Check.
                     *
                     * @throws Exception when counting fails
                     */
                    void check() throws Exception {}
                }
                """;
        for (final var separator : new String[] { "\n", "\r\n", "\r" }) {
            assertIdempotent(new JautodocConfiguration(), source.replace("\n", separator),
                    expected.replace("\n", separator));
        }
    }

    /**
     * Preserves descriptions and completes empty comments and independent tags.
     */
    @Test
    void preservesDescriptionsAndCompletesEmptyCommentsAndIndependentTags() {
        final var source = """
                /** {@link String} is a type.
                 * <p>Another paragraph with {@code text}.</p>
                 * @since 1.0
                 */
                class Example {
                    /** */
                    int count;
                    /**
                     * @return supplied result
                     * @see String
                     */
                    int run(String name) { return 0; }
                    /**
                     * <p>Meaningful HTML.</p>
                     * @return supplied result
                     */
                    int done() { return 0; }
                }
                """;
        final var expected = """
                /** {@link String} is a type.
                 * <p>Another paragraph with {@code text}.</p>
                 * @since 1.0
                 */
                class Example {
                    /** The count. */
                    int count;
                    /**
                     * Run.
                     *
                     * @param name the name
                     * @return supplied result
                     * @see String
                     */
                    int run(String name) { return 0; }
                    /**
                     * <p>Meaningful HTML.</p>
                     * @return supplied result
                     */
                    int done() { return 0; }
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Documents generic types and methods without duplicating type or value parameters.
     */
    @Test
    void documentsGenericTypesAndMethodsWithoutDuplicatingTypeOrValueParameters() {
        final var source = """
                /**
                 * Container.
                 * @param <T> existing element type
                 */
                class Box<T extends Comparable<T>, U extends Number> {
                    /**
                     * Convert.
                     * @param <V> existing value type
                     * @param input existing input
                     */
                    <V extends Comparable<V>, W> W convert(V input, W fallback) { return fallback; }
                }
                interface Mapper<K, V extends Comparable<V>> {}
                """;
        final var expected = """
                /**
                 * Container.
                 * @param <T> existing element type
                 * @param <U> the u
                 */
                class Box<T extends Comparable<T>, U extends Number> {
                    /**
                     * Convert.
                     * @param <V> existing value type
                     * @param <W> the w
                     * @param input existing input
                     * @param fallback the fallback
                     * @return the w
                     */
                    <V extends Comparable<V>, W> W convert(V input, W fallback) { return fallback; }
                }
                /**
                 * The Interface Mapper.
                 *
                 * @param <K> the k
                 * @param <V> the v
                 */
                interface Mapper<K, V extends Comparable<V>> {}
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Documents enum constants with arguments and anonymous bodies.
     */
    @Test
    void documentsEnumConstantsWithArgumentsAndAnonymousBodies() {
        final var source = """
                /** State. */
                enum State {
                    // waiting for work
                    WAITING(1),
                    /** User documentation. */
                    READY(2),
                    RUNNING(
                            3) {
                    };
                    State(int code) {}
                }
                """;
        final var expected = """
                /** State. */
                enum State {
                    // waiting for work
                    /** The waiting. */
                    WAITING(1),
                    /** User documentation. */
                    READY(2),
                    /** The running. */
                    RUNNING(
                            3) {
                    };
                    State(int code) {}
                }
                """;
        final var config = new JautodocConfiguration();
        config.setCommentMethods(false);
        assertIdempotent(config, source, expected);
    }

    /**
     * Documents annotation elements with and without defaults.
     */
    @Test
    void documentsAnnotationElementsWithAndWithoutDefaults() {
        final var source = """
                /** Settings. */
                @interface Settings {
                    String value();
                    boolean autoClean() default true;
                    /** Custom text.
                     * @return existing value
                     */
                    int limit() default 3;
                }
                """;
        final var expected = """
                /** Settings. */
                @interface Settings {
                    /**
                     * Value.
                     *
                     * @return the string
                     */
                    String value();
                    /**
                     * Auto clean.
                     *
                     * @return true, if successful
                     */
                    boolean autoClean() default true;
                    /** Custom text.
                     * @return existing value
                     */
                    int limit() default 3;
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Honors modes and generation filters.
     */
    @Test
    void honorsModesAndGenerationFilters() {
        final var source = """
                /** @since 1 */
                class Example<T> {
                    /** @return original */
                    T getValue() { return null; }
                }
                /** State. */
                enum State { READY }
                /** Options. */
                @interface Options { String value(); }
                """;
        final var keep = new JautodocConfiguration();
        keep.setMode(JautodocMode.KEEP);
        keep.setCommentFields(false);
        keep.setCommentMethods(false);
        assertIdempotent(keep, source, source);

        final var noDescriptions = new JautodocConfiguration();
        noDescriptions.setCreateDummyComment(false);
        noDescriptions.setCommentFields(false);
        noDescriptions.setCommentMethods(false);
        final var expected = source.replace("/** @since 1 */", """
                /**
                 * @param <T> the t
                 * @since 1
                 */""");
        assertIdempotent(noDescriptions, source, expected);

        final var noPublic = new JautodocConfiguration();
        noPublic.setVisibilityPublic(false);
        noPublic.setCommentTypes(false);
        noPublic.setCommentMethods(false);
        assertIdempotent(noPublic, source, source);
    }

    /**
     * Completes inline tags and respects existing indentation.
     */
    @Test
    void completesInlineTagsAndRespectsExistingIndentation() {
        final var source = """
                /** Type. */
                class Example {
                  /** @return original */
                  int calculate(int value) { return value; }
                  /**\s\s
                   * @since 1
                   */
                  int field;
                }
                """;
        final var expected = """
                /** Type. */
                class Example {
                  /**
                   * Calculate.
                   *
                   * @param value the value
                   * @return original
                   */
                  int calculate(int value) { return value; }
                  /**\s\s
                   * The field.
                   *
                   * @since 1
                   */
                  int field;
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Generic constructors and ordinary parameters have distinct tags.
     */
    @Test
    void genericConstructorsAndOrdinaryParametersHaveDistinctTags() {
        final var source = """
                /** Type. */
                class Example {
                    /**
                     * Constructor.
                     * @param T existing value
                     */
                    <T> Example(T T) {}
                }
                """;
        final var expected = """
                /** Type. */
                class Example {
                    /**
                     * Constructor.
                     * @param <T> the t
                     * @param T existing value
                     */
                    <T> Example(T T) {}
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Inserts generic parameters before an existing return and retains inline closing.
     */
    @Test
    void insertsGenericParametersBeforeAnExistingReturnAndRetainsInlineClosing() {
        final var source = """
                /** Type. */
                class Example {
                    /**
                     * Processes the supplied value.
                     *
                     * @return manually described value
                     */
                    <T> T process(T value) { return value; }
                    /** Existing.
                     * @deprecated manual reason
                     * @since 1 */
                    void existing() {}
                }
                """;
        final var expected = """
                /** Type. */
                class Example {
                    /**
                     * Processes the supplied value.
                     *
                     * @param <T> the t
                     * @param value the value
                     * @return manually described value
                     */
                    <T> T process(T value) { return value; }
                    /** Existing.
                     * @since 1
                     * @deprecated manual reason */
                    void existing() {}
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Orders disordered traditional tags and preserves all existing text.
     */
    @Test
    void ordersDisorderedTraditionalTagsAndPreservesAllExistingText() {
        final var source = """
                /**
                 * Example type description.
                 * @customType custom type text
                 * @deprecated Use the replacement.
                 * @since 1.0
                 * @param <R> existing result type
                 * @param <T> existing source type
                 */
                public class Example<T, R> {
                    /**
                     * Converts a value.
                     * @customTag preserve this custom tag
                     * @deprecated Use convertSafely instead.
                     * @since 2.0
                     * @see String
                     * @exception IllegalStateException existing failure
                     *   and its continuation.
                     * @throws IllegalArgumentException existing argument failure
                     * @return manually documented result
                     * @param output manually documented output
                     * @param input manually documented input
                     * @param <R> manually documented result type
                     * @param <T> manually documented source type
                     */
                    public <T, R> R convert(T input, R output)
                            throws IllegalArgumentException, IllegalStateException { return output; }
                }
                """;
        final var expected = """
                /**
                 * Example type description.
                 * @param <T> existing source type
                 * @param <R> existing result type
                 * @since 1.0
                 * @deprecated Use the replacement.
                 * @customType custom type text
                 */
                public class Example<T, R> {
                    /**
                     * Converts a value.
                     * @param <T> manually documented source type
                     * @param <R> manually documented result type
                     * @param input manually documented input
                     * @param output manually documented output
                     * @return manually documented result
                     * @throws IllegalArgumentException existing argument failure
                     * @exception IllegalStateException existing failure
                     *   and its continuation.
                     * @see String
                     * @since 2.0
                     * @deprecated Use convertSafely instead.
                     * @customTag preserve this custom tag
                     */
                    public <T, R> R convert(T input, R output)
                            throws IllegalArgumentException, IllegalStateException { return output; }
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Inserts private member comments immediately above their declarations.
     */
    @Test
    void insertsPrivateMemberCommentsImmediatelyAboveTheirDeclarations() {
        final var source = """
                public class Example {
                    /** Existing public field documentation. */
                    public int visibleField;
                    private int hiddenField;
                    /** Existing public method documentation. */
                    public void visible() {}
                    private void hidden() {}
                    public Example() {}
                    private Example(int value) {}
                }
                """;
        for (final var markdown : new boolean[] { false, true }) {
            final var config = new JautodocConfiguration();
            config.setVisibilityPrivate(true);
            config.setUseMarkdown(markdown);
            if (markdown) {
                config.setJavaLanguageLevel(23);
            }
            final var engine = new StandaloneJautodocEngine(config);
            final var output = engine.processSource(source);
            Assertions.assertTrue(output.contains("public int visibleField;"), output);
            Assertions.assertTrue(output.contains("/** Existing public field documentation. */"), output);
            Assertions.assertTrue(output.contains(markdown ? "    /// The hidden field.\n    private int hiddenField;"
                    : "    /** The hidden field. */\n    private int hiddenField;"), output);
            Assertions.assertTrue(output.contains(markdown ? "    /// Hidden.\n    ///\n    private void hidden() {}"
                    : "    /**\n     * Hidden.\n     */\n    private void hidden() {}"), output);
            Assertions.assertTrue(output.contains(markdown
                    ? "    /// Instantiates a new example.\n    ///\n    /// @param value the value\n"
                            + "    ///\n    private Example(int value) {}"
                    : "    /**\n     * Instantiates a new example.\n     *\n     * @param value the value\n"
                            + "     */\n    private Example(int value) {}"),
                    output);
            Assertions.assertTrue(
                    output.contains(
                            "    /** Existing public method documentation. */\n" + "    public void visible() {}"),
                    output);
            Assertions.assertEquals(output, engine.processSource(output));
        }
    }

    /**
     * Documents generated private implicit constructors without attaching their javadoc to the type.
     */
    @Test
    void documentsGeneratedPrivateImplicitConstructorsWithoutAttachingTheirJavadocToTheType() {
        final var source = """
                /** Outer type description. */
                public class Outer {
                    /** Nested type description. */
                    private static class Empty {
                    }
                }
                """;
        final var expected = """
                /** Outer type description. */
                public class Outer {
                    /** Nested type description. */
                    private static class Empty {

                        /**
                         * Instantiates a new empty.
                         */
                        private Empty() {
                        }
                    }
                }
                """;
        final var config = new JautodocConfiguration();
        config.setVisibilityPrivate(true);
        config.setVisibilityPublic(false);
        config.setGenerateImplicitConstructors(true);
        final var engine = new StandaloneJautodocEngine(config);

        Assertions.assertEquals(expected, engine.processSource(source));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Orders existing and generated tags by declaration without changing their text.
     */
    @Test
    void ordersExistingAndGeneratedTagsByDeclarationWithoutChangingTheirText() {
        final var source = """
                /**
                 * A container with a manual description.
                 * @param <Z> existing second type
                 * @custom keep this tag
                 * @since 1.0
                 */
                class Container<A, Z> {
                    /**
                     * Converts a value.
                     * @throws IllegalStateException existing second failure
                     *   with a continuation.
                     * @return manually described result
                     * @param input manually described input
                     * @param <R> existing result type
                     * @exception IllegalArgumentException existing first failure
                     * @see String
                     * @customTag keep custom text
                     */
                    <T, R> R convert(T input, Class<R> type)
                            throws IllegalArgumentException, IllegalStateException { return null; }
                    /**
                     * Creates a container.
                     * @param value caller's value
                     * @throws IllegalStateException existing failure
                     */
                    <X, Y> Container(X value, Y other) throws IllegalStateException {}
                    /**
                     * Missing return.
                     * @throws IllegalStateException existing failure
                     */
                    int missingReturn() throws IllegalStateException { return 1; }
                    /**
                     * Missing exceptions.
                     * @return existing result
                     * @throws IllegalStateException second failure
                     */
                    int missingThrows() throws IllegalArgumentException, IllegalStateException { return 1; }
                }
                """;
        final var expected = """
                /**
                 * A container with a manual description.
                 * @param <A> the a
                 * @param <Z> existing second type
                 * @since 1.0
                 * @custom keep this tag
                 */
                class Container<A, Z> {
                    /**
                     * Converts a value.
                     * @param <T> the t
                     * @param <R> existing result type
                     * @param input manually described input
                     * @param type the type
                     * @return manually described result
                     * @exception IllegalArgumentException existing first failure
                     * @throws IllegalStateException existing second failure
                     *   with a continuation.
                     * @see String
                     * @customTag keep custom text
                     */
                    <T, R> R convert(T input, Class<R> type)
                            throws IllegalArgumentException, IllegalStateException { return null; }
                    /**
                     * Creates a container.
                     * @param <X> the x
                     * @param <Y> the y
                     * @param value caller's value
                     * @param other the other
                     * @throws IllegalStateException existing failure
                     */
                    <X, Y> Container(X value, Y other) throws IllegalStateException {}
                    /**
                     * Missing return.
                     * @return the int
                     * @throws IllegalStateException existing failure
                     */
                    int missingReturn() throws IllegalStateException { return 1; }
                    /**
                     * Missing exceptions.
                     * @return existing result
                     * @throws IllegalArgumentException the illegal argument exception
                     * @throws IllegalStateException second failure
                     */
                    int missingThrows() throws IllegalArgumentException, IllegalStateException { return 1; }
                }
                """;
        for (final var separator : new String[] { "\n", "\r\n", "\r" }) {
            assertIdempotent(new JautodocConfiguration(), source.replace("\n", separator),
                    expected.replace("\n", separator));
        }
    }

    /**
     * Orders tags on all applicable declaration kinds.
     */
    @Test
    void ordersTagsOnAllApplicableDeclarationKinds() {
        final var source = """
                /** Interface.
                 * @since 1
                 */
                interface Mapper<T> {}
                /** Enum.
                 * @deprecated old
                 * @see String
                 */
                enum State { /** Ready. */ READY }
                /** Annotation. */
                @interface Options {
                    /** Value.
                     * @since 1
                     */
                    String value();
                }
                /** Class. */
                class Example {
                    /** Field.
                     * @since 1
                     * @see String
                     */
                    int field;
                }
                """;
        final var expected = """
                /** Interface.
                 * @param <T> the t
                 * @since 1
                 */
                interface Mapper<T> {}
                /** Enum.
                 * @see String
                 * @deprecated old
                 */
                enum State { /** Ready. */ READY }
                /** Annotation. */
                @interface Options {
                    /** Value.
                     * @return the string
                     * @since 1
                     */
                    String value();
                }
                /** Class. */
                class Example {
                    /** Field.
                     * @see String
                     * @since 1
                     */
                    int field;
                }
                """;
        assertIdempotent(new JautodocConfiguration(), source, expected);
    }

    /**
     * Enum and annotation members respect method filters and replacement mode.
     */
    @Test
    void enumAndAnnotationMembersRespectMethodFiltersAndReplacementMode() {
        final var source = """
                /** Type. */
                enum State { /** Old. */ READY }
                /** Type. */
                @interface Options {
                    /** Old. */
                    String value();
                    String getName() default "";
                }
                """;
        final var replace = new JautodocConfiguration();
        replace.setMode(JautodocMode.REPLACE);
        replace.setCommentTypes(false);
        replace.setGetterSetterOnly(true);
        final var expected = """
                /** Type. */
                enum State { /** The ready. */ READY }
                /** Type. */
                @interface Options {
                    /** Old. */
                    String value();
                    /**
                     * Gets the name.
                     *
                     * @return the name
                     */
                    String getName() default "";
                }
                """;
        assertIdempotent(replace, source, expected);
        replace.setVisibilityPublic(false);
        assertIdempotent(replace, source, source);
    }

    /**
     * Assert idempotent.
     *
     * @param config
     *            the config
     * @param input
     *            the input
     * @param expected
     *            the expected
     */
    private static void assertIdempotent(final JautodocConfiguration config, final String input,
            final String expected) {
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(expected, engine.processSource(input));
        Assertions.assertEquals(expected, engine.processSource(expected));
    }

    /**
     * Assert valid java.
     *
     * @param source
     *            the source
     */
    private static void assertValidJava(final String source) {
        final var parser = ASTParser.newParser(AST.JLS21);
        parser.setSource(source.toCharArray());
        parser.setKind(ASTParser.K_COMPILATION_UNIT);
        final var options = JavaCore.getOptions();
        options.put(JavaCore.COMPILER_SOURCE, "21");
        options.put(JavaCore.COMPILER_COMPLIANCE, "21");
        options.put(JavaCore.COMPILER_CODEGEN_TARGET_PLATFORM, "21");
        parser.setCompilerOptions(options);
        final var unit = (CompilationUnit) parser.createAST(null);
        final var errors = Arrays.stream(unit.getProblems()).filter(IProblem::isError).map(IProblem::getMessage)
                .toList();
        Assertions.assertTrue(errors.isEmpty(), errors.toString());
    }
}
