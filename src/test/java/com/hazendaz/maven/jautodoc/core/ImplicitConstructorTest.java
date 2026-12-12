/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.tools.ToolProvider;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Class ImplicitConstructorTest.
 */
class ImplicitConstructorTest {

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Instantiates a new implicit constructor test.
     */
    ImplicitConstructorTest() {
    }

    /**
     * Generates compilable constructors with matching visibility.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void generatesCompilableConstructorsWithMatchingVisibility() throws Exception {
        final var source = """
                /** Existing type documentation. */
                public class Example {
                    protected class ProtectedInner {
                    }
                    private class PrivateInner {
                    }
                    class Inner {
                    }
                    static class Nested {
                    }
                    abstract class AbstractInner {
                    }
                    interface Contract {
                        class ImplicitlyPublic {
                        }
                    }
                    @interface Annotation {
                    }
                    enum Choice {
                        ONE
                    }
                    record Record(int value) {
                    }
                    class ExistingPublic {
                        public ExistingPublic() {}
                    }
                    class ExistingParameterized {
                        ExistingParameterized(int value) {}
                    }
                    class ExistingMultiple {
                        ExistingMultiple() {}
                        ExistingMultiple(int value) {}
                    }
                }
                class PackageClass {
                }
                abstract class AbstractClass {
                }
                class Base {
                    protected Base() {}
                }
                class Derived extends Base {
                }
                """;
        final var cfg = enabled();
        final var engine = new StandaloneJautodocEngine(cfg);
        final var result = engine.processSource(source);

        Assertions.assertTrue(result.contains("/** Existing type documentation. */"));
        Assertions.assertTrue(result.contains("public Example()"));
        Assertions.assertTrue(result.contains("protected ProtectedInner()"));
        Assertions.assertTrue(result.contains("private PrivateInner()"));
        Assertions.assertTrue(result.contains("Inner()"));
        Assertions.assertTrue(result.contains("Nested()"));
        Assertions.assertTrue(result.contains("AbstractInner()"));
        Assertions.assertTrue(result.contains("public ImplicitlyPublic()"));
        Assertions.assertTrue(result.contains("PackageClass()"));
        Assertions.assertTrue(result.contains("AbstractClass()"));
        Assertions.assertTrue(result.contains("Derived()"));
        Assertions.assertFalse(result.contains("Contract()"));
        Assertions.assertFalse(result.contains("Annotation()"));
        Assertions.assertFalse(result.contains("Choice()"));
        Assertions.assertFalse(result.contains("Record()"));
        Assertions.assertFalse(result.contains("ExistingParameterized()"));
        Assertions.assertEquals(2, result.split("ExistingMultiple\\(", -1).length - 1);
        Assertions.assertEquals(result, engine.processSource(result));

        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, result);
        final var diagnostics = new ByteArrayOutputStream();
        final var compiler = ToolProvider.getSystemJavaCompiler();
        Assertions.assertEquals(0,
                compiler.run(null, null, diagnostics, "-d", this.tempDir.toString(), file.toString()),
                diagnostics.toString(StandardCharsets.UTF_8));
    }

    /**
     * Does not generate for invalid implicit super calls.
     */
    @Test
    void doesNotGenerateForInvalidImplicitSuperCalls() {
        final var source = """
                class NeedsArgument {
                    NeedsArgument(int value) {}
                }
                class Bad extends NeedsArgument {
                }
                class Hidden {
                    private Hidden() {}
                }
                class AlsoBad extends Hidden {
                }
                class Unknown extends MissingBase {
                }
                """;
        final var result = new StandaloneJautodocEngine(enabled()).processSource(source);
        Assertions.assertFalse(result.contains("Bad()"));
        Assertions.assertFalse(result.contains("AlsoBad()"));
        Assertions.assertFalse(result.contains("Unknown()"));
    }

    /**
     * Respects options and visibility.
     */
    @Test
    void respectsOptionsAndVisibility() {
        final var source = """
                public class Example {
                    private class Hidden {
                    }
                }
                """;
        final var cfg = new JautodocConfiguration();
        Assertions.assertFalse(new StandaloneJautodocEngine(cfg).processSource(source).contains("Example()"));
        cfg.setGenerateImplicitConstructors(true);
        cfg.setCommentTypes(false);
        Assertions.assertFalse(new StandaloneJautodocEngine(cfg).processSource(source).contains("Example()"));
        cfg.setCommentTypes(true);
        cfg.setCommentMethods(false);
        Assertions.assertFalse(new StandaloneJautodocEngine(cfg).processSource(source).contains("Example()"));
        cfg.setCommentMethods(true);
        cfg.setCreateDummyComment(false);
        Assertions.assertFalse(new StandaloneJautodocEngine(cfg).processSource(source).contains("Example()"));
        cfg.setCreateDummyComment(true);
        cfg.setHeaderOnly(true);
        Assertions.assertEquals(source, new StandaloneJautodocEngine(cfg).processSource(source));
        cfg.setHeaderOnly(false);
        cfg.setVisibilityPrivate(false);
        cfg.setAddTodoForAutodoc(true);
        final var result = new StandaloneJautodocEngine(cfg).processSource(source);
        Assertions.assertTrue(result.contains("TODO Instantiates a new example."));
        Assertions.assertFalse(result.contains("Hidden()"));
    }

    /**
     * Processes classes inside methods and field initializers.
     */
    @Test
    void processesClassesInsideMethodsAndFieldInitializers() {
        final var source = """
                class Outer {
                    Object field = new Object() {
                        class FieldClass {
                        }
                    };
                    void method() {
                        class LocalClass {
                        }
                    }
                }
                """;
        final var result = new StandaloneJautodocEngine(enabled()).processSource(source);
        Assertions.assertTrue(result.contains("Outer()"));
        Assertions.assertTrue(result.contains("FieldClass()"));
        Assertions.assertTrue(result.contains("LocalClass()"));
    }

    /**
     * Resolves superclass in sibling source file.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void resolvesSuperclassInSiblingSourceFile() throws Exception {
        final var directory = this.tempDir.resolve("example");
        Files.createDirectories(directory);
        final var base = directory.resolve("Base.java");
        final var derived = directory.resolve("Derived.java");
        final var hidden = directory.resolve("Hidden.java");
        final var invalid = directory.resolve("Invalid.java");
        Files.writeString(base, "package example;\nclass Base { protected Base() {} }\n");
        Files.writeString(derived, "package example;\nclass Derived extends Base {\n}\n");
        Files.writeString(hidden, "package example;\nclass Hidden { private Hidden() {} }\n");
        Files.writeString(invalid, "package example;\nclass Invalid extends Hidden {\n}\n");
        final var engine = new StandaloneJautodocEngine(enabled());
        final var result = engine.process(List.of(derived, invalid));
        Assertions.assertEquals(2, result.getSuccessCount());
        Assertions.assertTrue(Files.readString(derived).contains("Derived()"));
        Assertions.assertFalse(Files.readString(invalid).contains("Invalid()"));
        final var diagnostics = new ByteArrayOutputStream();
        Assertions
                .assertEquals(
                        0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                                this.tempDir.toString(), base.toString(), derived.toString()),
                        diagnostics.toString(StandardCharsets.UTF_8));
    }

    /**
     * Javadoc recognizes generated constructor documentation.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void javadocRecognizesGeneratedConstructorDocumentation() throws Exception {
        final var source = """
                /** An example. */
                public class Example {
                }
                """;
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, source);
        final var tool = ToolProvider.getSystemDocumentationTool();
        final var before = new ByteArrayOutputStream();
        tool.run(null, null, before, "-quiet", "-Xdoclint:missing", "-d", this.tempDir.resolve("before").toString(),
                file.toString());
        Assertions.assertTrue(before.toString(StandardCharsets.UTF_8).contains("default constructor"),
                before.toString(StandardCharsets.UTF_8));
        Files.writeString(file, new StandaloneJautodocEngine(enabled()).processSource(source));
        final var after = new ByteArrayOutputStream();
        Assertions.assertEquals(0,
                tool.run(null, null, after, "-quiet", "-Xdoclint:missing", "-Werror", "-d",
                        this.tempDir.resolve("after").toString(), file.toString()),
                after.toString(StandardCharsets.UTF_8));
        Assertions.assertFalse(after.toString(StandardCharsets.UTF_8).contains("default constructor"));
    }

    /**
     * Enabled.
     *
     * @return the jautodoc configuration
     */
    private static JautodocConfiguration enabled() {
        final var cfg = new JautodocConfiguration();
        cfg.setGenerateImplicitConstructors(true);
        return cfg;
    }
}
