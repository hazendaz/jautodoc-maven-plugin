/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import com.hazendaz.maven.jautodoc.core.internal.JavaSourceProcessor;

import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.tools.ToolProvider;

import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.FieldDeclaration;
import org.eclipse.jdt.core.dom.Initializer;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.Modifier;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.eclipse.jdt.core.dom.VariableDeclarationFragment;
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
     * Generates private constructors only for static utility classes.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void generatesPrivateConstructorsOnlyForStaticUtilityClasses() throws Exception {
        final var source = """
                public class Example {
                    public static final class MavenWrapperDownloader {
                        static final int VALUE = 1;
                        static { System.out.print(""); }
                        static void download() {}
                    }
                    public static final class MainOnly {
                        public static void main(String[] args) {}
                    }
                    public static final class FieldsOnly {
                        static int value;
                    }
                    public static final class InstanceMethod {
                        static int value;
                        void run() {}
                    }
                    public static final class InstanceField {
                        int value;
                        static void run() {}
                    }
                    public static class NotFinal {
                        static void run() {}
                    }
                    public static final class InstanceInitializer {
                        static void run() {}
                        {}
                    }
                    public static final class Existing {
                        /** Existing constructor. */
                        public Existing(int value) {}
                        static void run() {}
                    }
                    public static final class Empty {}
                    public static final class InitializerOnly { static {} }
                }
                """;
        final var engine = new StandaloneJautodocEngine(enabled());
        final var result = engine.processSource(source);

        Assertions.assertTrue(result.contains(" * Instantiates a new maven wrapper downloader."), result);
        Assertions.assertTrue(result.contains("private MavenWrapperDownloader()"), result);
        Assertions.assertTrue(result.contains("// Do not allow 'public' instantiation."), result);
        Assertions.assertTrue(result.contains("private MainOnly()"), result);
        Assertions.assertTrue(result.contains("Instantiates a new main only."), result);
        Assertions.assertTrue(result.contains("private FieldsOnly()"), result);
        Assertions.assertEquals(3, result.split("// Do not allow 'public' instantiation\\.", -1).length - 1, result);
        for (final var name : List.of("InstanceMethod", "InstanceField", "NotFinal", "InstanceInitializer", "Empty",
                "InitializerOnly")) {
            Assertions.assertTrue(result.contains("public " + name + "()"), name + "\n" + result);
        }
        Assertions.assertTrue(result.contains("Existing constructor."), result);
        Assertions.assertTrue(result.contains("public Existing(int value) {}"), result);
        Assertions.assertFalse(result.contains("Existing()"), result);
        Assertions.assertEquals(result, engine.processSource(result));

        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, result);
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
    }

    /**
     * Leaves static only throwable subclasses instantiable.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void leavesStaticOnlyThrowableSubclassesInstantiable() throws Exception {
        final var source = """
                package fixtures;
                public class Cases {
                    public static final class Checked extends Exception {
                        private static final long serialVersionUID = 1L;
                    }
                    public static final class Unchecked extends RuntimeException {
                        private static final long serialVersionUID = 1L;
                    }
                    public static final class Failure extends Error {
                        private static final long serialVersionUID = 1L;
                    }
                    public static final class Direct extends Throwable {
                        private static final long serialVersionUID = 1L;
                    }
                    public static class Base extends RuntimeException {
                        public Base() {}
                    }
                    public static final class Indirect extends Base {
                        private static final long serialVersionUID = 1L;
                    }
                    public static class ExceptionLike {}
                    public static final class Utility extends ExceptionLike {
                        public static final int VALUE = 1;
                    }
                }
                """;
        final var engine = new StandaloneJautodocEngine(enabled());
        final var result = engine.processSource(source);
        final var declarations = declarationsByType(result);
        for (final var name : List.of("Checked", "Unchecked", "Failure", "Direct", "Indirect")) {
            Assertions.assertFalse(declarations.get(name).contains("constructor:" + name), name + "\n" + result);
        }
        Assertions.assertTrue(result.contains("public Utility()"), result);
        Assertions.assertEquals(result, engine.processSource(result));

        final var cases = this.tempDir.resolve("Cases.java");
        final var client = this.tempDir.resolve("Client.java");
        Files.writeString(cases, result);
        Files.writeString(client, """
                package client;
                import fixtures.Cases;
                public class Client {
                    public static int exercise() {
                        new Cases.Utility();
                        int caught = 0;
                        try { throw new Cases.Checked(); } catch (Cases.Checked e) { caught++; }
                        try { throw new Cases.Unchecked(); } catch (Cases.Unchecked e) { caught++; }
                        try { throw new Cases.Failure(); } catch (Cases.Failure e) { caught++; }
                        try { throw new Cases.Direct(); } catch (Cases.Direct e) { caught++; }
                        try { throw new Cases.Indirect(); } catch (Cases.Indirect e) { caught++; }
                        return caught;
                    }
                }
                """);
        final var diagnostics = new ByteArrayOutputStream();
        Assertions
                .assertEquals(
                        0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                                this.tempDir.toString(), cases.toString(), client.toString()),
                        diagnostics.toString(StandardCharsets.UTF_8));
        try (var loader = new URLClassLoader(new URL[] { this.tempDir.toUri().toURL() })) {
            Assertions.assertEquals(5, loader.loadClass("client.Client").getMethod("exercise").invoke(null));
            for (final var name : List.of("Checked", "Unchecked", "Failure", "Direct", "Indirect")) {
                final var type = loader.loadClass("fixtures.Cases$" + name);
                Assertions.assertTrue(Throwable.class.isAssignableFrom(type), name);
                Assertions.assertTrue(java.lang.reflect.Modifier.isPublic(type.getConstructor().getModifiers()), name);
            }
        }
    }

    /**
     * Recognizes throwable ancestors in source roots and classpath.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void recognizesThrowableAncestorsInSourceRootsAndClasspath() throws Exception {
        final var root = Files.createDirectories(this.tempDir.resolve("sources/base"));
        final var base = root.resolve("BaseFailure.java");
        Files.writeString(base, """
                package base;
                public class BaseFailure extends RuntimeException {}
                """);
        final var source = """
                package derived;
                public final class Child extends base.BaseFailure {
                    private static final long serialVersionUID = 1L;
                }
                """;
        final var child = this.tempDir.resolve("sources/derived/Child.java");
        Files.createDirectories(child.getParent());
        Files.writeString(child, source);
        final var binaryChild = this.tempDir.resolve("binary/derived/Child.java");
        Files.createDirectories(binaryChild.getParent());
        Files.writeString(binaryChild, source);
        final var classes = Files.createDirectories(this.tempDir.resolve("classes"));
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                classes.toString(), base.toString()), diagnostics.toString(StandardCharsets.UTF_8));

        final List<String> warnings = new ArrayList<>();
        final var sourceProcessor = new JavaSourceProcessor(enabled(), List.of(),
                List.of(this.tempDir.resolve("sources").toString()), List.of(), warnings::add);
        final var binaryProcessor = new JavaSourceProcessor(enabled(), List.of(classes.toString()), warnings::add);
        for (final var result : List.of(sourceProcessor.process(source, child),
                binaryProcessor.process(source, binaryChild))) {
            Assertions.assertFalse(declarationsByType(result).get("Child").contains("constructor:Child"), result);
        }
        Assertions.assertTrue(warnings.isEmpty(), warnings.toString());
    }

    /**
     * Generates markdown for utility constructor when private visibility is disabled.
     */
    @Test
    void generatesMarkdownForUtilityConstructorWhenPrivateVisibilityIsDisabled() {
        final var config = enabled();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        config.setVisibilityPrivate(false);
        config.setAddTodoForAutodoc(true);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                public final class Example {
                    public static void run() {}
                    private static class Hidden {
                        private Hidden() {}
                    }
                }
                """;
        final var result = engine.processSource(source);
        Assertions.assertTrue(result.contains("/// TODO Instantiates a new example."), result);
        Assertions.assertTrue(result.contains("private Example()"), result);
        Assertions.assertTrue(result.contains("// Do not allow 'public' instantiation."), result);
        Assertions.assertTrue(result.contains("private Hidden() {}"), result);
        Assertions.assertFalse(result.contains("Instantiates a new hidden."), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /**
     * Orders markdown tags and documents generated utility constructor with private visibility disabled.
     */
    @Test
    void ordersMarkdownTagsAndDocumentsGeneratedUtilityConstructorWithPrivateVisibilityDisabled() {
        final var config = enabled();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        config.setVisibilityPrivate(false);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = """
                /// Utility.
                public final class Example {
                    /// Process.
                    /// @return existing result
                    public static <T> T process(T value) { return value; }
                }
                """;
        final var result = engine.processSource(source);
        Assertions.assertTrue(result.contains("""
                    /// Process.
                    /// @param <T> the t
                    /// @param value the value
                    /// @return existing result
                    public static <T> T process(T value) { return value; }
                """), result);
        Assertions.assertTrue(result.contains("/// Instantiates a new example.\n"), result);
        Assertions.assertTrue(result.contains("private Example()"), result);
        Assertions.assertEquals(result, engine.processSource(result));
    }

    /**
     * Utility detection preserves superclass checks and source formatting.
     */
    @Test
    void utilityDetectionPreservesSuperclassChecksAndSourceFormatting() {
        for (final var separator : List.of("\n", "\r\n", "\r")) {
            final var config = enabled();
            config.setIndentation("tabs");
            config.setIndentationSize(1);
            final List<String> warnings = new ArrayList<>();
            final var engine = new StandaloneJautodocEngine(config, (file, error) -> Assertions.fail(error), List.of(),
                    warnings::add);
            final var source = "public final class Example {" + separator + "\tstatic void run() {}" + separator + "}"
                    + separator + "final class Unknown extends MissingBase {" + separator + "\tstatic void run() {}"
                    + separator + "}" + separator;
            final var result = engine.processSource(source);
            Assertions.assertTrue(result.contains("\tprivate Example() {" + separator
                    + "\t\t// Do not allow 'public' instantiation." + separator + "\t}"), result);
            Assertions.assertFalse(result.contains("Unknown()"), result);
            Assertions.assertEquals(1, warnings.size(), warnings.toString());
            Assertions.assertTrue(warnings.get(0).contains("cannot be resolved"), warnings.toString());
            Assertions.assertFalse(result.replace(separator, "").contains("\n"), result);
            Assertions.assertFalse(result.replace(separator, "").contains("\r"), result);
        }
    }

    /**
     * Leaves lombok constructors to lombok.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void leavesLombokConstructorsToLombok() throws Exception {
        final var source = """
                import lombok.NoArgsConstructor;
                import lombok.RequiredArgsConstructor;
                import lombok.AllArgsConstructor;
                import lombok.NonNull;
                import lombok.AccessLevel;
                import static lombok.AccessLevel.NONE;

                @NoArgsConstructor(force = true)
                class Forced {
                    final int value;
                }
                @RequiredArgsConstructor(access = AccessLevel.PROTECTED)
                class RequiredFinal {
                    final int value;
                }
                @RequiredArgsConstructor
                class RequiredNonNull {
                    @NonNull String value;
                }
                @RequiredArgsConstructor
                class RequiredEmpty {
                    int optional;
                }
                @AllArgsConstructor(access = AccessLevel.PRIVATE, staticName = "of")
                class AllFields {
                    int first;
                    String second;
                }
                @lombok.NoArgsConstructor
                class QualifiedNoArgs {
                }
                @lombok.RequiredArgsConstructor
                class QualifiedRequired {
                    final int value;
                }
                @lombok.AllArgsConstructor
                class QualifiedAll {
                    int value;
                }
                @NoArgsConstructor
                class ExistingParameterized {
                    ExistingParameterized(int value) {}
                }
                @AllArgsConstructor
                class ExistingNoArgs {
                    int value;
                    ExistingNoArgs() {}
                }
                @NoArgsConstructor(access = AccessLevel.NONE)
                class Disabled {}
                @NoArgsConstructor(access = NONE)
                class DisabledStaticImport {}
                @NoArgsConstructor(access = lombok.AccessLevel.NONE)
                @AllArgsConstructor
                class DisabledAndEnabled {
                }
                class Ordinary {}
                """;
        final var engine = new StandaloneJautodocEngine(enabled());
        final var result = engine.processSource(source);
        final var declarations = declarationsByType(result);
        for (final var name : List.of("Forced", "RequiredFinal", "RequiredNonNull", "RequiredEmpty", "AllFields",
                "QualifiedNoArgs", "QualifiedRequired", "QualifiedAll", "DisabledAndEnabled")) {
            Assertions.assertFalse(declarations.get(name).contains("constructor:" + name), name);
        }
        Assertions.assertEquals(1, declarations.get("ExistingParameterized").stream()
                .filter("constructor:ExistingParameterized"::equals).count());
        Assertions.assertEquals(1,
                declarations.get("ExistingNoArgs").stream().filter("constructor:ExistingNoArgs"::equals).count());
        Assertions.assertTrue(declarations.get("Disabled").contains("constructor:Disabled"));
        Assertions.assertTrue(declarations.get("DisabledStaticImport").contains("constructor:DisabledStaticImport"));
        Assertions.assertTrue(declarations.get("Ordinary").contains("constructor:Ordinary"));
        Assertions.assertTrue(result.contains("Instantiates a new existing parameterized."));
        Assertions.assertEquals(result, engine.processSource(result));
        Assertions.assertEquals(result, engine.processSource(engine.processSource(result)));

        final var file = this.tempDir.resolve("Examples.java");
        Files.writeString(file, result);
        final var lombokJar = Path
                .of(lombok.NoArgsConstructor.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0,
                ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d", this.tempDir.toString(),
                        "-classpath", lombokJar, "-processorpath", lombokJar, "-processor",
                        "lombok.launch.AnnotationProcessorHider$AnnotationProcessor", file.toString()),
                diagnostics.toString(StandardCharsets.UTF_8));
        try (var loader = new URLClassLoader(new URL[] { this.tempDir.toUri().toURL() })) {
            Assertions.assertNotNull(loader.loadClass("Forced").getDeclaredConstructor());
            Assertions.assertTrue(java.lang.reflect.Modifier
                    .isProtected(loader.loadClass("RequiredFinal").getDeclaredConstructor(int.class).getModifiers()));
            Assertions.assertNotNull(loader.loadClass("RequiredNonNull").getDeclaredConstructor(String.class));
            Assertions.assertNotNull(loader.loadClass("RequiredEmpty").getDeclaredConstructor());
            Assertions.assertTrue(java.lang.reflect.Modifier.isPrivate(
                    loader.loadClass("AllFields").getDeclaredConstructor(int.class, String.class).getModifiers()));
        }
    }

    /**
     * Leaves builder and value construction to lombok.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void leavesLombokBuilderAndValueConstructionToLombok() throws Exception {
        final var source = """
                import lombok.Builder;
                import lombok.Value;

                @Builder
                class ImportedBuilder {
                    int value;
                }
                @Value
                class ImportedValue {
                    final int value;
                }
                @lombok.Builder
                class QualifiedBuilder {
                    int value;
                }
                @lombok.Value
                class QualifiedValue {
                    final int value;
                }
                final class OrdinaryUtility {
                    static void run() {}
                }
                """;
        final var engine = new StandaloneJautodocEngine(enabled());
        final var result = engine.processSource(source);
        final var declarations = declarationsByType(result);
        for (final var name : List.of("ImportedBuilder", "ImportedValue", "QualifiedBuilder", "QualifiedValue")) {
            Assertions.assertFalse(declarations.get(name).contains("constructor:" + name), name);
        }
        Assertions.assertTrue(declarations.get("OrdinaryUtility").contains("constructor:OrdinaryUtility"));
        Assertions.assertTrue(result.contains("private OrdinaryUtility()"), result);

        final var file = this.tempDir.resolve("Constructions.java");
        Files.writeString(file, result);
        final var lombokJar = Path
                .of(lombok.NoArgsConstructor.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0,
                ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d", this.tempDir.toString(),
                        "-classpath", lombokJar, "-processorpath", lombokJar, "-processor",
                        "lombok.launch.AnnotationProcessorHider$AnnotationProcessor", file.toString()),
                diagnostics.toString(StandardCharsets.UTF_8));
        try (var loader = new URLClassLoader(new URL[] { this.tempDir.toUri().toURL() })) {
            for (final var name : List.of("ImportedBuilder", "QualifiedBuilder")) {
                final var type = loader.loadClass(name);
                Assertions.assertEquals(1, type.getDeclaredConstructors().length, name);
                Assertions.assertNotNull(type.getDeclaredConstructor(int.class), name);
                Assertions.assertNotNull(type.getDeclaredMethod("builder"), name);
            }
            for (final var name : List.of("ImportedValue", "QualifiedValue")) {
                final var type = loader.loadClass(name);
                final var constructor = type.getDeclaredConstructor(int.class);
                Assertions.assertTrue(java.lang.reflect.Modifier.isPublic(constructor.getModifiers()), name);
                Assertions.assertNotNull(type.getDeclaredMethod("getValue"), name);
            }
            Assertions.assertTrue(java.lang.reflect.Modifier
                    .isPrivate(loader.loadClass("OrdinaryUtility").getDeclaredConstructor().getModifiers()));
        }
    }

    /**
     * Leaves utility class constructors to lombok.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void leavesUtilityClassConstructorsToLombok() throws Exception {
        final var source = """
                import lombok.experimental.UtilityClass;
                @UtilityClass
                class ImportedUtility {
                    static final int VALUE = 42;
                    static int value() { return VALUE; }
                }
                @lombok.experimental.UtilityClass
                class QualifiedUtility {
                    int count = 1;
                    static int value() { return count; }
                }
                """;
        final var config = enabled();
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        final var withoutConstructors = new JautodocConfiguration();
        Assertions.assertEquals(new StandaloneJautodocEngine(withoutConstructors).processSource(source), result);
        final var declarations = declarationsByType(result);
        for (final var name : List.of("ImportedUtility", "QualifiedUtility")) {
            Assertions.assertFalse(declarations.get(name).contains("constructor:" + name), name);
        }
        Assertions.assertEquals(result, engine.processSource(result));
        Assertions.assertEquals(result, engine.processSource(engine.processSource(result)));

        final var file = this.tempDir.resolve("Utilities.java");
        Files.writeString(file, result);
        final var lombokJar = Path
                .of(lombok.NoArgsConstructor.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0,
                ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d", this.tempDir.toString(),
                        "-classpath", lombokJar, "-processorpath", lombokJar, "-processor",
                        "lombok.launch.AnnotationProcessorHider$AnnotationProcessor", file.toString()),
                diagnostics.toString(StandardCharsets.UTF_8));
        try (var loader = new URLClassLoader(new URL[] { this.tempDir.toUri().toURL() })) {
            for (final var name : List.of("ImportedUtility", "QualifiedUtility")) {
                final var constructors = loader.loadClass(name).getDeclaredConstructors();
                Assertions.assertEquals(1, constructors.length, name);
                Assertions.assertTrue(java.lang.reflect.Modifier.isPrivate(constructors[0].getModifiers()), name);
            }
        }
    }

    /**
     * Recognizes wildcard imports without matching unrelated annotations.
     */
    @Test
    void recognizesWildcardImportsWithoutMatchingUnrelatedAnnotations() {
        final var engine = new StandaloneJautodocEngine(enabled());
        final var wildcard = engine.processSource("""
                import lombok.*;
                @NoArgsConstructor class LombokType {}
                """);
        Assertions.assertFalse(declarationsByType(wildcard).get("LombokType").contains("constructor:LombokType"));
        final var utilityWildcard = engine.processSource("""
                import lombok.experimental.*;
                @UtilityClass class LombokUtility {}
                """);
        Assertions.assertFalse(
                declarationsByType(utilityWildcard).get("LombokUtility").contains("constructor:LombokUtility"));
        final var unrelated = engine.processSource("""
                import other.NoArgsConstructor;
                import lombok.*;
                @NoArgsConstructor class OtherType {}
                @other.AllArgsConstructor class QualifiedOther {}
                @other.UtilityClass class OtherUtility {}
                @interface RequiredArgsConstructor {}
                @RequiredArgsConstructor class LocalAnnotation {}
                """);
        final var declarations = declarationsByType(unrelated);
        for (final var name : List.of("OtherType", "QualifiedOther", "OtherUtility", "LocalAnnotation")) {
            Assertions.assertTrue(declarations.get(name).contains("constructor:" + name), name);
        }
    }

    /**
     * Places constructors using body declarations.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void placesConstructorsUsingBodyDeclarations() throws Exception {
        final var source = """
                public class Example {
                    private static final String DEFAULT = "default";
                    private int first, second;
                    private String name = DEFAULT; // keep this comment
                    static { System.setProperty("example.placement", "initialized"); }
                    { name += "!"; }
                    class NestedBefore {
                        int value;
                        void nestedMethod() {}
                    }
                    /** Existing execute documentation. */
                    void execute() {}
                    class NestedAfter {}
                }
                class OnlyFields {
                    int first;
                    int second;
                }
                class NoFields {
                    static {}
                    class Inner {}
                    /** Existing run documentation. */
                    void run() {}
                }
                class Empty {}
                class OnlyInitializers {
                    static {}
                    {}
                    class InnerInitializer {}
                }
                class Existing {
                    int value;
                    Existing(int value) { this.value = value; }
                    void run() {}
                }
                class UnusualOrder {
                    void first() {}
                    int value;
                    void last() {}
                }
                """;
        final var config = enabled();
        config.setCommentFields(false);
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        final var declarations = declarationsByType(result);

        Assertions.assertEquals(
                List.of("field:DEFAULT", "field:first,second", "field:name", "constructor:Example",
                        "static initializer", "initializer", "type:NestedBefore", "method:execute", "type:NestedAfter"),
                declarations.get("Example"));
        Assertions.assertEquals(List.of("field:value", "constructor:NestedBefore", "method:nestedMethod"),
                declarations.get("NestedBefore"));
        Assertions.assertEquals(List.of("field:first", "field:second", "constructor:OnlyFields"),
                declarations.get("OnlyFields"));
        Assertions.assertEquals(List.of("static initializer", "type:Inner", "constructor:NoFields", "method:run"),
                declarations.get("NoFields"));
        Assertions.assertEquals(List.of("constructor:Empty"), declarations.get("Empty"));
        Assertions.assertEquals(
                List.of("static initializer", "initializer", "type:InnerInitializer", "constructor:OnlyInitializers"),
                declarations.get("OnlyInitializers"));
        Assertions.assertEquals(List.of("field:value", "constructor:Existing", "method:run"),
                declarations.get("Existing"));
        Assertions.assertEquals(List.of("method:first", "field:value", "constructor:UnusualOrder", "method:last"),
                declarations.get("UnusualOrder"));
        Assertions.assertTrue(result.contains("private String name = DEFAULT; // keep this comment"), result);
        Assertions.assertTrue(result.contains("static { System.setProperty(\"example.placement\", \"initialized\"); }"),
                result);
        Assertions.assertTrue(result.contains("{ name += \"!\"; }"), result);
        Assertions.assertTrue(result.contains("/** Existing execute documentation. */\n    void execute() {}"), result);
        Assertions.assertTrue(result.contains("/** Existing run documentation. */\n    void run() {}"), result);
        Assertions.assertEquals(result, engine.processSource(result));

        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, result);
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
    }

    /**
     * Preserves line endings and configured indentation at field boundary.
     */
    @Test
    void preservesLineEndingsAndConfiguredIndentationAtFieldBoundary() {
        for (final var separator : List.of("\n", "\r\n", "\r")) {
            for (final var indentation : List.of("spaces", "tabs")) {
                final var config = enabled();
                config.setCommentFields(false);
                config.setIndentation(indentation);
                config.setIndentationSize(2);
                final var engine = new StandaloneJautodocEngine(config);
                final var source = "class Example {" + separator + "\tint value;" + separator + "\tvoid run() {}"
                        + separator + "}" + separator;
                final var result = engine.processSource(source);
                final var indent = "tabs".equals(indentation) ? "\t" : "  ";
                Assertions.assertTrue(result.contains(indent + "Example()"), result);
                Assertions.assertTrue(result.indexOf("int value;") < result.indexOf("Example()"), result);
                Assertions.assertTrue(result.indexOf("Example()") < result.indexOf("void run()"), result);
                Assertions.assertTrue(result.contains("\tint value;" + separator), result);
                Assertions.assertTrue(result.contains("\tvoid run() {}" + separator), result);
                Assertions.assertFalse(result.replace(separator, "").contains("\n"), result);
                Assertions.assertFalse(result.replace(separator, "").contains("\r"), result);
                Assertions.assertEquals(result, engine.processSource(result));
            }
        }
    }

    /**
     * Declarations by type.
     *
     * @param source
     *            the source
     *
     * @return the map
     */
    private static Map<String, List<String>> declarationsByType(final String source) {
        final var parser = ASTParser.newParser(AST.JLS21);
        parser.setSource(source.toCharArray());
        parser.setKind(ASTParser.K_COMPILATION_UNIT);
        final Map<String, List<String>> types = new HashMap<>();
        parser.createAST(null).accept(new ASTVisitor() {
            @Override
            public boolean visit(final TypeDeclaration node) {
                final List<String> declarations = new ArrayList<>();
                for (final Object declaration : node.bodyDeclarations()) {
                    if (declaration instanceof FieldDeclaration field) {
                        final List<String> names = new ArrayList<>();
                        for (final Object fragment : field.fragments()) {
                            names.add(((VariableDeclarationFragment) fragment).getName().getIdentifier());
                        }
                        declarations.add("field:" + String.join(",", names));
                    } else if (declaration instanceof MethodDeclaration method) {
                        declarations.add((method.isConstructor() ? "constructor:" : "method:")
                                + method.getName().getIdentifier());
                    } else if (declaration instanceof Initializer initializer) {
                        declarations.add(
                                Modifier.isStatic(initializer.getModifiers()) ? "static initializer" : "initializer");
                    } else if (declaration instanceof TypeDeclaration type) {
                        declarations.add("type:" + type.getName().getIdentifier());
                    }
                }
                types.put(node.getName().getIdentifier(), declarations);
                return true;
            }
        });
        return types;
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
        final List<String> warnings = new ArrayList<>();
        final var engine = new StandaloneJautodocEngine(enabled(), (file, error) -> Assertions.fail(error), List.of(),
                warnings::add);
        final var result = engine.processSource(source);
        Assertions.assertFalse(result.contains("Bad()"));
        Assertions.assertFalse(result.contains("AlsoBad()"));
        Assertions.assertFalse(result.contains("Unknown()"));
        Assertions.assertEquals(3, warnings.size(), warnings.toString());
        Assertions
                .assertTrue(
                        warnings.stream().anyMatch(warning -> warning.contains("Unknown")
                                && warning.contains("MissingBase") && warning.contains("cannot be resolved")),
                        warnings.toString());
        Assertions.assertTrue(
                warnings.stream()
                        .anyMatch(warning -> warning.contains("AlsoBad")
                                && warning.contains("invalid implicit superclass constructor call")),
                warnings.toString());
        Assertions.assertTrue(
                warnings.stream()
                        .anyMatch(warning -> warning.contains("Bad in")
                                && warning.contains("invalid implicit superclass constructor call")),
                warnings.toString());
    }

    /**
     * Default standalone handlers deliver each constructor warning exactly once.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void defaultStandaloneHandlersLogConstructorWarningsOnce() throws Exception {
        final var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        for (final var mode : List.of("engine", "engineWithFailureHandler", "processor", "customHandler")) {
            final var process = new ProcessBuilder(java, "-Dorg.slf4j.simpleLogger.logFile=System.err",
                    "-Dorg.slf4j.simpleLogger.defaultLogLevel=info", "-cp",
                    System.getProperty("surefire.test.class.path"), WarningLoggingProbe.class.getName(), mode).start();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                Assertions.fail("Warning logging probe timed out for " + mode);
            }
            final var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            final var errors = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
            Assertions.assertEquals(0, process.exitValue(), errors);
            final var warnings = "customHandler".equals(mode) ? output : errors;
            final var otherOutput = "customHandler".equals(mode) ? errors : output;
            Assertions.assertEquals(1,
                    warnings.lines().filter(line -> line.contains("superclass MissingBase cannot be resolved")).count(),
                    warnings);
            Assertions.assertEquals(1, warnings.lines()
                    .filter(line -> line.contains("invalid implicit superclass constructor call")).count(), warnings);
            Assertions.assertEquals(2,
                    warnings.lines().filter(line -> line.contains("Skipping constructor for")).count(), warnings);
            Assertions.assertFalse(otherOutput.contains("Skipping constructor for"), otherOutput);
            if (!"customHandler".equals(mode)) {
                final var loggerName = "processor".equals(mode) ? "core.internal.JavaSourceProcessor"
                        : "core.StandaloneJautodocEngine";
                Assertions.assertTrue(warnings.contains("WARN com.hazendaz.maven.jautodoc." + loggerName), warnings);
            }
        }
    }

    /**
     * Default file failure logging retains the exception and uses the SLF4J provider.
     *
     * @throws Exception
     *             if the probe cannot be run
     */
    @Test
    void defaultStandaloneFailureHandlerLogsException() throws Exception {
        final var missing = this.tempDir.resolve("missing.java");
        final var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        final var process = new ProcessBuilder(java, "-Dorg.slf4j.simpleLogger.logFile=System.err",
                "-Dorg.slf4j.simpleLogger.defaultLogLevel=debug", "-cp", System.getProperty("surefire.test.class.path"),
                WarningLoggingProbe.class.getName(), "failure", missing.toString()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            Assertions.fail("Failure logging probe timed out");
        }
        final var errors = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        Assertions.assertEquals(0, process.exitValue(), errors);
        Assertions.assertTrue(errors.contains(
                "WARN com.hazendaz.maven.jautodoc.core.StandaloneJautodocEngine - " + "Unable to process " + missing),
                errors);
        Assertions.assertTrue(errors.contains("java.nio.file.NoSuchFileException: " + missing), errors);
        Assertions.assertTrue(errors.contains("StandaloneJautodocEngine.process("), errors);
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
        cfg.setMakeUtilityConstructorsPrivate(true);
        cfg.setGenerateImplicitConstructors(true);
        return cfg;
    }
}
