/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** Regression cases for source safety, formatting and Javadoc completion. */
class ReleaseRegressionTest {

    /** Creates an isolated fixture for each regression. */
    ReleaseRegressionTest() {
    }

    /** Completes bare tags while preserving HttpUnit's existing exception description. */
    @Test
    void completesOnlyMissingBlockTagDescriptions() {
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        final var engine = new StandaloneJautodocEngine(config);
        for (final var markdown : List.of(true, false)) {
            final var source = """
                    class Request {
                        /**
                         * Get the Uniform Resource Locator.
                         * @param <T>
                         * @param request
                         * @return
                         * @throws MalformedURLException
                         *             the malformed URL exception
                         * @throws URISyntaxException
                         * @exception IOException
                         */
                        <T> URL getRequestURL(T request) throws MalformedURLException, URISyntaxException, IOException {
                            return null;
                        }
                    }
                    """;
            final var input = markdown
                    ? source.replace("    /**\n", "").replace("     */\n", "").replace("     *", "    ///")
                    : source;
            final var result = engine.processSource(input);
            for (final var tag : List.of("@param <T> the t", "@param request the request", "@return the url",
                    "@throws URISyntaxException the uri syntax exception", "@exception IOException the io exception")) {
                Assertions.assertTrue(result.contains(tag), result);
            }
            Assertions.assertTrue(result.contains("@throws MalformedURLException\n"), result);
            Assertions.assertEquals(result, engine.processSource(result));
        }
    }

    /**
     * Preserves manual links and modes.
     */
    @Test
    void preservesManualLinksAndModes() {
        final var source = "class C {\n    /** Read.\n     * @param x {@link String}\n     * @return {@inheritDoc}\n     * @throws E\n     */\n    int read(int x) throws E { return x; }\n}\n";
        final var config = new JautodocConfiguration();
        config.setCommentTypes(false);
        final var engine = new StandaloneJautodocEngine(config);
        config.setMode(JautodocMode.KEEP);
        Assertions.assertEquals(source, engine.processSource(source));
        config.setMode(JautodocMode.COMPLETE);
        Assertions.assertEquals(source.replace("@throws E", "@throws E the e"), engine.processSource(source));
    }

    /**
     * Protects generated and suppressed subtrees.
     */
    @Test
    void protectsGeneratedAndSuppressedSubtrees() {
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                @javax.annotation.processing.Generated("tool")
                class GeneratedCode { int field; }
                @SuppressWarnings({"unused", "jautodoc"})
                class Fixture {
                    class Nested { void hidden() {} }
                }
                """;
        Assertions.assertEquals(source, engine.processSource(source));
        config.setExcludedAnnotations(List.of("Ignore", "example.Hidden"));
        final var mixed = "class Visible {\n    @Ignore int field;\n    @example.Hidden void run() {}\n    void other() {}\n}";
        final var result = engine.processSource(mixed);
        Assertions.assertFalse(result.contains("The field."), result);
        Assertions.assertFalse(result.contains("Run."), result);
        Assertions.assertTrue(result.contains("Other."), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /**
     * Preserves constructor access for framework classes.
     */
    @Test
    void preservesConstructorAccessForFrameworkClasses() {
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var ordinary = "public final class Utility {\n    static int value;\n}";
        Assertions.assertTrue(engine.processSource(ordinary).contains("public Utility()"));
        config.setMakeUtilityConstructorsPrivate(true);
        final var result = engine.processSource("""
                class MockUp<T> {}
                public final class FakeRunNotifier extends MockUp<String> {
                    static void fire() {}
                }
                final class Marker implements java.io.Serializable { static int value; }
                @Deprecated final class Framework { static int value; }
                final class Suite { @BeforeAll static void setup() {} }
                final class ExampleTest { @Test void works() {} }
                """);
        Assertions.assertTrue(result.contains("public FakeRunNotifier()"), result);
        Assertions.assertFalse(result.contains("private "), result);
        Assertions.assertTrue(result.contains("Works."), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /**
     * Normalizes leading tabs without changing literal content.
     */
    @Test
    void normalizesLeadingTabsWithoutChangingLiteralContent() {
        final var config = new JautodocConfiguration();
        config.setNormalizeIndentation(true);
        config.setCommentTypes(false);
        config.setCommentFields(false);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = "class A {\r\n \tString value = \"\"\"\r\n\ttext\r\n\t\"\"\";\r\n\tString other = \"\t\";\r\n}";
        final var spaces = source.replace(" \tString", "    String").replace("\tString", "    String");
        Assertions.assertEquals(spaces, engine.processSource(source));
        config.setIndentation("tabs");
        Assertions.assertEquals(source.replace(" \tString", "\tString"), engine.processSource(spaces));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> engine.processSource("class C { String x = \"unclosed; }"));
    }

    /**
     * Protects package metadata and distinguishes unrelated suppressions.
     */
    @Test
    void protectsPackageMetadataAndDistinguishesUnrelatedSuppressions() {
        final var config = new JautodocConfiguration();
        final var processor = new com.hazendaz.maven.jautodoc.core.internal.JavaSourceProcessor(config);
        final var path = java.nio.file.Path.of("package-info.java");
        final var source = "@Generated(\"tool\") package sample;";
        Assertions.assertEquals(source, processor.process(source, path));
        final var result = processor.process("@SuppressWarnings(\"unchecked\") class Visible {}");
        Assertions.assertTrue(result.contains("The Class Visible."), result);
        config.setVisibilityPackage(false);
        final var hidden = "enum Status {}\n@interface Option {}";
        Assertions.assertEquals(hidden, processor.process(hidden));
    }

    /**
     * Preserves noncanonical record constructors.
     */
    @Test
    void preservesNoncanonicalRecordConstructors() {
        final var engine = new StandaloneJautodocEngine(new JautodocConfiguration());
        for (final var parameter : List.of("int count", "String... value", "java.util.List<Missing[]> value",
                "java.util.List<? extends Missing> value")) {
            final var source = "record Item(String value) {\n    Item(" + parameter + ") { this(\"\"); }\n}";
            final var result = engine.processSource(source);
            Assertions.assertTrue(result.contains("Instantiates a new item."), result);
            Assertions.assertEquals(result, engine.processSource(result));
        }
        for (final var type : List.of("java.util.List<String[]>", "java.util.List<Missing[]>",
                "java.util.List<? extends Missing>")) {
            final var source = "record Item(" + type + " value) {\n    Item(" + type
                    + " value) { this.value = value; }\n}";
            final var result = engine.processSource(source);
            Assertions.assertFalse(result.contains("Instantiates a new item."), result);
        }
    }

    /**
     * Preserves distinct license notices and code between notices.
     */
    @Test
    void preservesDistinctLicenseNoticesAndCodeBetweenNotices() {
        final var config = new JautodocConfiguration();
        config.setHeaderOnly(true);
        final var engine = new StandaloneJautodocEngine(config);
        for (final var source : List.of("/* License A */\n/* License B */\nclass A {}",
                "/* License A */\npackage p;\n/* License A */\nclass A {}",
                "/** Class A. */\n/** Class A. */\nclass A {}",
                "package p;\n/* License A */\n/* License A */\nclass A {}")) {
            Assertions.assertEquals(source, engine.processSource(source));
        }
    }

    /**
     * Handles doc style policies and tag whitespace.
     */
    @Test
    void handlesDocStylePoliciesAndTagWhitespace() {
        final var config = new JautodocConfiguration();
        config.setCommentTypes(false);
        config.setJavaLanguageLevel(23);
        config.setSwitchDocStyle(true);
        config.setGetterSetterFromField(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var traditional = "class A {\n    /** Field. */\n    int x;\n    int y;\n    /** Count.\t*/\n    int count() { return 1; }\n}";
        final var result = engine.processSource(traditional);
        Assertions.assertTrue(result.contains("@return the int"), result);
        config.setUseMarkdown(true);
        final var markdown = "class A {\n    /// Read.\r    /// @return current\r    /// @param x value\r    int read(int x) { return x; }\n}";
        final var ordered = engine.processSource(markdown);
        Assertions.assertTrue(ordered.indexOf("@param x") < ordered.indexOf("@return current"), ordered);
        Assertions.assertTrue(ordered.contains("/// Read."));
    }

    /**
     * Validates logging for expected file failures.
     */
    @Test
    void validatesLoggingForExpectedFileFailures() {
        final var file = java.nio.file.Path.of("Example.java");
        Assertions.assertDoesNotThrow(() -> {
            StandaloneJautodocEngine.logFailure(file, new java.io.FileNotFoundException("gone"));
            StandaloneJautodocEngine.logFailure(file, new java.nio.file.AccessDeniedException("denied"));
            StandaloneJautodocEngine.logFailure(file, new SecurityException("restricted"));
        });
    }

    /**
     * Retains leading code when completing inline tags.
     */
    @Test
    void retainsLeadingCodeWhenCompletingInlineTags() {
        final var engine = new StandaloneJautodocEngine(new JautodocConfiguration());
        final var result = engine
                .processSource("class Parser { /** @param input */ int parse(int input) { return input; } }");
        Assertions.assertTrue(result.contains("class Parser { /**"), result);
        Assertions.assertTrue(result.contains("@param input the input"), result);
        Assertions.assertTrue(result.contains("@return the int"), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /** JUnit can instantiate test classes without introducing new constructors. */
    @Test
    void leavesJUnitConstructorsImplicitAndDocumentsTests() {
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        config.setMakeUtilityConstructorsPrivate(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                import org.junit.jupiter.api.Test;
                import org.junit.jupiter.api.Nested;
                import org.junit.jupiter.params.*;
                class Cases {
                    @Test void works() {}
                    @Nested class More { @ParameterizedTest void check(int value) {} }
                }
                class Old { @org.junit.Test public void legacy() {} }
                class Parameters { @ParameterizedTest void run(String data) {} }
                class Helper { @Deprecated void helper() {} }
                """;
        final var result = engine.processSource(source);
        for (final var name : List.of("Cases", "More", "Old", "Parameters")) {
            Assertions.assertFalse(result.contains(name + "()"), result);
        }
        Assertions.assertTrue(result.contains("Helper()"), result);
        Assertions.assertTrue(result.contains("Works."), result);
        Assertions.assertTrue(result.contains("Legacy."), result);
        Assertions.assertTrue(result.contains("@param value the value"), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }
}
