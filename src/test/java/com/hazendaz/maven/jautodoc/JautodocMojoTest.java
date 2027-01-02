/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import javax.tools.ToolProvider;

import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Build;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptorBuilder;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.slf4j.Logger;
import org.slf4j.helpers.MessageFormatter;

/**
 * Tests for {@link JautodocMojo} using the Maven plugin testing harness.
 */
@MojoTest
class JautodocMojoTest {

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Instantiates a new jautodoc mojo test.
     */
    JautodocMojoTest() {
    }

    /**
     * Resolves classpath scopes, transitive artifacts, and Maven source roots for constructors.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             if setup or execution fails
     */
    @Test
    @InjectMojo(goal = "jautodoc", pom = "src/test/resources/mojo/jautodoc/pom.xml")
    void configuredMojoProcessesSources(final JautodocMojo mojo) throws Exception {
        final Path basedir = this.copyProject("jautodoc");
        JautodocMojoTest.setField(mojo, "basedir", basedir.toFile());

        final Path javaFile = basedir.resolve("src/main/java/test/Sample.java");
        final var protectedSource = Files.readString(javaFile);
        mojo.execute();
        Assertions.assertEquals(protectedSource, Files.readString(javaFile));
        // Exercise ordinary generation on an unmarked copy only.
        Files.writeString(javaFile, protectedSource.replace("@SuppressWarnings(\"jautodoc\")", ""));

        mojo.execute();

        final String actual = Files.readString(javaFile, StandardCharsets.UTF_8);

        Assertions.assertTrue(actual.contains("The Class Sample"), "Class comment should be added");
        Assertions.assertFalse(actual.contains("The value."), "Field comments should remain disabled by pom");
        Assertions.assertFalse(actual.contains("Do work"), "Method comments should remain disabled by pom");
    }

    /**
     * Default mojo documents annotated package private test class.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void reportsOneSummaryForChangedAndUnchangedFiles(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "public class Example {}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);

        mojo.execute();
        mojo.execute();

        final var messages = JautodocMojoTest.infoMessages(log);
        Assertions.assertEquals(2, messages.size());
        Assertions.assertTrue(messages.get(0)
                .matches("Formatting: 1 file processed, 1 modified, 0 failed, 0 read-only skipped \\(\\d+s\\)"));
        Assertions.assertTrue(messages.get(1)
                .matches("Formatting: 1 file processed, 0 modified, 0 failed, 0 read-only skipped \\(\\d+s\\)"));
    }

    /**
     * Reports disappearing source in summary.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void reportsDisappearingSourceInSummary(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Disappearing.java");
        Files.writeString(file, "public class Disappearing {}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);
        try (var files = Mockito.mockStatic(Files.class, Mockito.CALLS_REAL_METHODS)) {
            files.when(() -> Files.readString(file, StandardCharsets.UTF_8))
                    .thenThrow(new NoSuchFileException(file.toString()));
            mojo.execute();
        }
        final var messages = JautodocMojoTest.infoMessages(log);
        Assertions.assertEquals(1, messages.size());
        Assertions.assertTrue(messages.get(0)
                .matches("Formatting: 1 file processed, 0 modified, 1 failed, 0 read-only skipped \\(\\d+s\\)"));
        Mockito.verify(log, Mockito.never()).warn(Mockito.anyString(), Mockito.any(Throwable.class));
    }

    /**
     * Completes tags in order and does not rewrite on second execution.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void completesTagsInOrderAndDoesNotRewriteOnSecondExecution(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        final var source = """
                /** Example. */
                public class Example {
                    /**
                     * Existing description.
                     * @return existing result
                     */
                    public <T> T process(T value) { return value; }
                }
                """;
        final var expected = """
                /** Example. */
                public class Example {
                    /**
                     * Existing description.
                     * @param <T> the t
                     * @param value the value
                     * @return existing result
                     */
                    public <T> T process(T value) { return value; }
                }
                """;
        Files.writeString(file, source);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        Assertions.assertEquals(expected, Files.readString(file));
        mojo.execute();
        Assertions.assertEquals(expected, Files.readString(file));
    }

    /**
     * Generates private utility constructor.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    @MojoParameter(name = "makeUtilityConstructorsPrivate", value = "true")
    void generatesPrivateUtilityConstructor(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "public final class Example {\n    public static void run() {}\n}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        final var result = Files.readString(file);
        Assertions.assertTrue(result.contains("Instantiates a new example."), result);
        Assertions.assertTrue(result.contains("private Example()"), result);
        Assertions.assertTrue(result.contains("// Do not allow 'public' instantiation."), result);
    }

    /**
     * Scanner excludes default ignored files.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void scannerExcludesDefaultIgnoredFiles(final JautodocMojo mojo) throws Exception {
        final var ignored = Files.createDirectories(this.tempDir.resolve(".git")).resolve("Ignored.java");
        Files.writeString(ignored, "public class Ignored {}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);
        mojo.execute();
        final var messages = JautodocMojoTest.infoMessages(log);
        Assertions.assertEquals(1, messages.size());
        Assertions.assertTrue(messages.get(0)
                .matches("Formatting: 0 files processed, 0 modified, 0 failed, 0 read-only skipped \\(\\d+s\\)"));
        Assertions.assertEquals("public class Ignored {}\n", Files.readString(ignored));
    }

    /**
     * Default mojo documents annotated package private test class.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void defaultMojoDocumentsAnnotatedPackagePrivateTestClass(final JautodocMojo mojo) throws Exception {
        final var directory = this.tempDir.resolve("src/test/java");
        Files.createDirectories(directory);
        final var file = directory.resolve("HelpMojoTest.java");
        final var source = "@MojoTest\nclass HelpMojoTest {\n\n}\n";
        Files.writeString(file, source);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        Assertions.assertEquals("/**\n * The Class HelpMojoTest.\n */\n" + source, Files.readString(file));
    }

    /**
     * Skip parameter leaves sources unchanged.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "skip", value = "true")
    void skipLeavesSourcesUntouched(final JautodocMojo mojo) throws Exception {
        final Path basedir = this.copyProject("skip");
        JautodocMojoTest.setField(mojo, "basedir", basedir.toFile());

        final Path javaFile = basedir.resolve("src/main/java/test/SkipSample.java");
        final String before = Files.readString(javaFile, StandardCharsets.UTF_8);

        mojo.execute();

        final String after = Files.readString(javaFile, StandardCharsets.UTF_8);
        Assertions.assertEquals(before, after, "Skip should leave source files unchanged");
    }

    /**
     * Constructor option is passed to engine.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void constructorOptionIsPassedToEngine(final JautodocMojo mojo) throws Exception {
        final var basedir = this.tempDir.resolve("constructor");
        Files.createDirectories(basedir);
        final var file = basedir.resolve("Example.java");
        Files.writeString(file, "public class Example {\n}\n");
        JautodocMojoTest.setField(mojo, "basedir", basedir.toFile());
        mojo.execute();
        final var first = Files.readString(file);
        Assertions.assertTrue(first.contains("public Example()"));
        mojo.execute();
        Assertions.assertEquals(first, Files.readString(file));
    }

    /**
     * The Maven runtime version does not enable Markdown for a project configured for Java 17.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void rejectsMarkdownForJava17ProjectEvenOnANewerBuildJdk(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        final var source = "class Example {}\n";
        Files.writeString(file, source);
        final var project = Mockito.mock(MavenProject.class);
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "17");
        properties.setProperty("maven.compiler.source", "25");
        properties.setProperty("maven.compiler.target", "25");
        Mockito.when(project.getProperties()).thenReturn(properties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);

        Assertions.assertTrue(error.getMessage().contains("detected Java 17"), error.getMessage());
        Assertions.assertEquals(source, Files.readString(file));
    }

    /**
     * Requires test compiler level to support markdown too.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void requiresTestCompilerLevelToSupportMarkdownToo(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        final var source = "class Example {}\n";
        Files.writeString(file, source);
        final var project = Mockito.mock(MavenProject.class);
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");
        properties.setProperty("maven.compiler.testRelease", "17");
        Mockito.when(project.getProperties()).thenReturn(properties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);

        Assertions.assertTrue(error.getMessage().contains("detected Java 17"), error.getMessage());
        Assertions.assertEquals(source, Files.readString(file));
    }

    /**
     * Assumes java8 when no project compiler configuration is available.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void assumesJava8WhenNoProjectCompilerConfigurationIsAvailable(final JautodocMojo mojo) throws Exception {
        JautodocMojoTest.setField(mojo, "project", null);
        JautodocMojoTest.setField(mojo, "session", null);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        final var noProjectError = Assertions.assertThrows(MojoFailureException.class, mojo::execute);
        Assertions.assertTrue(noProjectError.getMessage().contains("detected Java 8"), noProjectError.getMessage());

        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getProperties()).thenReturn(null);
        Mockito.when(project.getBuild()).thenReturn(null);
        JautodocMojoTest.setField(mojo, "project", project);
        final var emptyProjectError = Assertions.assertThrows(MojoFailureException.class, mojo::execute);

        Assertions.assertTrue(emptyProjectError.getMessage().contains("detected Java 8"),
                emptyProjectError.getMessage());
    }

    /**
     * The Maven compiler release property enables Markdown generation at Java 23 and newer.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void honorsTheMavenCompilerReleaseProperty(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example {}\n");
        final var project = Mockito.mock(MavenProject.class);
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");
        Mockito.when(project.getProperties()).thenReturn(properties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        Assertions.assertTrue(Files.readString(file).startsWith("/// The Class Example."), Files.readString(file));
    }

    /**
     * Compiler user properties override the project's configured compiler level.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void honorsTheCompilerReleaseUserProperty(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example {}\n");
        final var projectProperties = new Properties();
        projectProperties.setProperty("maven.compiler.release", "17");
        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getProperties()).thenReturn(projectProperties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        final var userProperties = new Properties();
        userProperties.setProperty("maven.compiler.release", "23");
        final var session = Mockito.mock(MavenSession.class);
        Mockito.when(session.getUserProperties()).thenReturn(userProperties);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "session", session);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        Assertions.assertTrue(Files.readString(file).startsWith("/// The Class Example."), Files.readString(file));
    }

    /**
     * Honors maven compiler source and target properties.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void honorsMavenCompilerSourceAndTargetProperties(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example {}\n");
        final var properties = new Properties();
        properties.setProperty("maven.compiler.source", "23");
        properties.setProperty("maven.compiler.target", "23");
        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getProperties()).thenReturn(properties);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        Assertions.assertTrue(Files.readString(file).startsWith("/// The Class Example."), Files.readString(file));
    }

    /**
     * Rejects markdown when either compiler property is missing.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void rejectsMarkdownWhenEitherCompilerPropertyIsMissing(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        final var source = "class Example {}\n";
        Files.writeString(file, source);
        final var properties = new Properties();
        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getProperties()).thenReturn(properties);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "session", null);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        for (final var property : new String[] { "maven.compiler.source", "maven.compiler.target",
                "maven.compiler.testSource", "maven.compiler.testTarget" }) {
            for (final var value : new String[] { "17", "23" }) {
                properties.clear();
                if (property.startsWith("maven.compiler.test")) {
                    properties.setProperty("maven.compiler.release", "23");
                }
                properties.setProperty(property, value);

                final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);
                Assertions.assertTrue(error.getMessage().contains("detected Java 8"), error.getMessage());
                Assertions.assertEquals(source, Files.readString(file));
            }
        }
    }

    /**
     * Resolves maven compiler release property expressions.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void resolvesMavenCompilerReleasePropertyExpressions(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example {}\n");
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "${java.version}");
        properties.setProperty("java.version", "23");
        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getProperties()).thenReturn(properties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        mojo.execute();

        Assertions.assertTrue(Files.readString(file).startsWith("/// The Class Example."), Files.readString(file));
    }

    /**
     * Reports unresolvable compiler levels.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "useMarkdown", value = "true")
    void reportsUnresolvableCompilerLevels(final JautodocMojo mojo) throws Exception {
        final var project = Mockito.mock(MavenProject.class);
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "latest");
        Mockito.when(project.getProperties()).thenReturn(properties);
        Mockito.when(project.getBuild()).thenReturn(new Build());
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());

        final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);

        Assertions.assertTrue(error.getMessage().contains("Unable to determine Java language level"),
                error.getMessage());
    }

    /**
     * Compiler level uses release before source and target.
     */
    @Test
    void compilerLevelUsesReleaseBeforeSourceAndTarget() {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");
        properties.setProperty("maven.compiler.source", "17");
        properties.setProperty("maven.compiler.target", "17");

        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));
    }

    /**
     * Compiler level uses the lower source or target.
     *
     * @param source
     *            the source
     * @param target
     *            the target
     * @param expected
     *            the expected
     */
    @ParameterizedTest
    @CsvSource({ "23,23,23", "23,17,17", "17,23,17" })
    void compilerLevelUsesTheLowerSourceOrTarget(final String source, final String target, final int expected) {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.source", source);
        properties.setProperty("maven.compiler.target", target);

        Assertions.assertEquals(expected, JavaCompilerLevel.determine(properties));
    }

    /**
     * Compiler level defaults missing source or target to java8.
     *
     * @param property
     *            the property
     * @param value
     *            the value
     */
    @ParameterizedTest
    @CsvSource({ "maven.compiler.source,23", "maven.compiler.target,23", "maven.compiler.source,17",
            "maven.compiler.target,17", "maven.compiler.testSource,23", "maven.compiler.testTarget,23",
            "maven.compiler.testSource,17", "maven.compiler.testTarget,17" })
    void compilerLevelDefaultsMissingSourceOrTargetToJava8(final String property, final String value) {
        final var properties = new Properties();
        if (property.startsWith("maven.compiler.test")) {
            properties.setProperty("maven.compiler.release", "23");
        }
        properties.setProperty(property, value);

        Assertions.assertEquals(8, JavaCompilerLevel.determine(properties));
    }

    /**
     * Test compiler level inherits main when no test override is configured.
     */
    @Test
    void testCompilerLevelInheritsMainWhenNoTestOverrideIsConfigured() {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");

        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));

        properties.remove("maven.compiler.release");
        properties.setProperty("maven.compiler.source", "23");
        properties.setProperty("maven.compiler.target", "23");
        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));

        properties.setProperty("maven.compiler.target", "17");
        Assertions.assertEquals(17, JavaCompilerLevel.determine(properties));
    }

    /**
     * Test compiler level uses its release override and checks both compilation levels.
     */
    @Test
    void testCompilerLevelUsesItsReleaseOverrideAndChecksBothCompilationLevels() {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");
        properties.setProperty("maven.compiler.testRelease", "17");
        Assertions.assertEquals(17, JavaCompilerLevel.determine(properties));

        properties.setProperty("maven.compiler.release", "17");
        properties.setProperty("maven.compiler.testRelease", "23");
        Assertions.assertEquals(17, JavaCompilerLevel.determine(properties));

        properties.setProperty("maven.compiler.release", "23");
        properties.setProperty("maven.compiler.testRelease", "23");
        properties.setProperty("maven.compiler.testSource", "17");
        properties.setProperty("maven.compiler.testTarget", "17");
        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));

        properties.remove("maven.compiler.release");
        properties.setProperty("maven.compiler.source", "23");
        properties.setProperty("maven.compiler.target", "23");
        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));
    }

    /**
     * Test compiler level uses the lower test source or target.
     *
     * @param source
     *            the source
     * @param target
     *            the target
     * @param expected
     *            the expected
     */
    @ParameterizedTest
    @CsvSource({ "23,23,23", "23,17,17", "17,23,17" })
    void testCompilerLevelUsesTheLowerTestSourceOrTarget(final String source, final String target, final int expected) {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "23");
        properties.setProperty("maven.compiler.testSource", source);
        properties.setProperty("maven.compiler.testTarget", target);

        Assertions.assertEquals(expected, JavaCompilerLevel.determine(properties));
    }

    /**
     * Parses supported java version formats.
     *
     * @param value
     *            the value
     * @param expected
     *            the expected
     */
    @ParameterizedTest
    @CsvSource({ "1.8,8", "17,17", "23,23", "23-ea,23" })
    void parsesSupportedJavaVersionFormats(final String value, final int expected) {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", value);

        Assertions.assertEquals(expected, JavaCompilerLevel.determine(properties));
    }

    /**
     * Defaults to java8 and rejects malformed or unresolved compiler properties.
     */
    @Test
    void defaultsToJava8AndRejectsMalformedOrUnresolvedCompilerProperties() {
        Assertions.assertEquals(8, JavaCompilerLevel.determine(new Properties()));

        final var unresolved = new Properties();
        unresolved.setProperty("maven.compiler.release", "${missing.version}");
        final var unresolvedError = Assertions.assertThrows(IllegalArgumentException.class,
                () -> JavaCompilerLevel.determine(unresolved));
        Assertions.assertTrue(unresolvedError.getMessage().contains("${missing.version}"),
                unresolvedError.getMessage());

        final var malformed = new Properties();
        malformed.setProperty("maven.compiler.release", "23preview");
        Assertions.assertThrows(IllegalArgumentException.class, () -> JavaCompilerLevel.determine(malformed));
    }

    /**
     * Resolves project properties and command line overrides.
     */
    @Test
    void resolvesProjectPropertiesAndCommandLineOverrides() {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "${java.version}");
        properties.setProperty("java.version", "17");
        properties.setProperty("other.version", "23-ea");
        final var userProperties = new Properties();
        userProperties.setProperty("java.version", "${other.version}");
        properties.putAll(userProperties);

        Assertions.assertEquals(23, JavaCompilerLevel.determine(properties));
    }

    /**
     * Lombok constructors remain idempotent across executions.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void lombokConstructorsRemainIdempotentAcrossExecutions(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, """
                import lombok.RequiredArgsConstructor;
                @RequiredArgsConstructor
                class Example {
                    final int value;
                }
                @lombok.experimental.UtilityClass
                class Utility {
                    static int value() { return 1; }
                }
                class Plain {}
                """);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        final var first = Files.readString(file);
        Assertions.assertFalse(first.contains("Example()"), first);
        Assertions.assertFalse(first.contains("Utility()"), first);
        Assertions.assertTrue(first.contains("Plain()"), first);
        mojo.execute();
        Assertions.assertEquals(first, Files.readString(file));
    }

    /**
     * Disabled constructor generation does not request the compile classpath from the project.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void disabledConstructorGenerationDoesNotConstructClasspath(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example extends MissingBase {}\n");
        final var project = Mockito.mock(MavenProject.class);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        Mockito.verify(project, Mockito.never()).getCompileClasspathElements();
        Assertions.assertFalse(Files.readString(file).contains("Example()"));
    }

    /**
     * Constructor warnings are delivered once through SLF4J.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void constructorWarningsUseSlf4jOnce(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, """
                class Missing extends MissingBase {}
                class Hidden { private Hidden() {} }
                class Invalid extends Hidden {}
                """);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);
        mojo.execute();
        final var warnings = ArgumentCaptor.forClass(String.class);
        Mockito.verify(log, Mockito.times(2)).warn(warnings.capture());
        Assertions.assertEquals(1, warnings.getAllValues().stream()
                .filter(warning -> warning.contains("superclass MissingBase cannot be resolved")).count());
        Assertions.assertEquals(1, warnings.getAllValues().stream()
                .filter(warning -> warning.contains("invalid implicit superclass constructor call")).count());
    }

    /**
     * Resolves a provided Maven API dependency using the compile classpath.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc", pom = "src/test/resources/mojo/provided/pom.xml")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void providedDependencyIsAvailableForConstructorAnalysis(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("ExampleMojo.java");
        Files.writeString(file, """
                import org.apache.maven.plugin.AbstractMojo;
                public class ExampleMojo extends AbstractMojo {
                    public void execute() {}
                }
                """);
        final var jar = Path.of(AbstractMojo.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toFile();
        final var handler = new DefaultArtifactHandler("jar");
        handler.setAddedToClasspath(true);
        final org.apache.maven.model.Model model;
        try (var reader = Files.newBufferedReader(Path.of("src/test/resources/mojo/provided/pom.xml"))) {
            model = new MavenXpp3Reader().read(reader);
        }
        final var dependency = model.getDependencies().get(0);
        Assertions.assertEquals(Artifact.SCOPE_PROVIDED, dependency.getScope());
        final var artifact = new DefaultArtifact(dependency.getGroupId(), dependency.getArtifactId(),
                dependency.getVersion(), dependency.getScope(), "jar", null, handler);
        artifact.setFile(jar);
        final var project = new MavenProject(model);
        final var build = new Build();
        build.setOutputDirectory(this.tempDir.resolve("target/classes").toString());
        project.setBuild(build);
        project.setArtifacts(Set.of(artifact));
        Assertions.assertTrue(project.getCompileClasspathElements().contains(jar.toString()));
        Assertions.assertFalse(project.getRuntimeClasspathElements().contains(jar.toString()));
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);

        mojo.execute();

        final var result = Files.readString(file);
        Assertions.assertTrue(result.contains("public ExampleMojo()"), result);
        Mockito.verify(log, Mockito.never()).warn(Mockito.anyString());
        mojo.execute();
        Assertions.assertEquals(result, Files.readString(file));
    }

    /**
     * Module uses compile classpath and main sources for test files.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void moduleUsesCompileClasspathAndMainSourcesForTestFiles(final JautodocMojo mojo) throws Exception {
        final var mainRoot = Files.createDirectories(this.tempDir.resolve("src/main/java/example"));
        final var testRoot = Files.createDirectories(this.tempDir.resolve("src/test/java/example"));
        final var main = mainRoot.resolve("Base.java");
        final var test = testRoot.resolve("Derived.java");
        final var scoped = testRoot.resolve("TestChild.java");
        Files.writeString(scoped, "package example; public class TestChild extends external.TestBase {}");
        final var testJar = this.makeExternalJar("TestBase", "public TestBase() {}");
        Files.writeString(main, "package example; public class Base extends external.TransitiveBase {}\n");
        Files.writeString(test, "package example; public class Derived extends Base {}\n");

        final var transitiveJar = this.makeExternalJar("TransitiveBase", "public TransitiveBase() {}");
        final var providedJar = this.makeExternalJar("ProvidedBase", "protected ProvidedBase() {}");
        final var systemJar = this.makeExternalJar("SystemBase", "public SystemBase() {}");
        final var runtimeJar = this.makeExternalJar("RuntimeBase", "public RuntimeBase() {}");
        final var dependencySource = mainRoot.resolve("Dependencies.java");
        Files.writeString(dependencySource, """
                package example;
                class Transitive extends external.TransitiveBase {}
                class Provided extends external.ProvidedBase {}
                class SystemScoped extends external.SystemBase {}
                class RuntimeScoped extends external.RuntimeBase {}
                """);

        final var project = new MavenProject();
        final var build = new Build();
        build.setOutputDirectory(this.tempDir.resolve("target/classes").toString());
        project.setBuild(build);
        project.addCompileSourceRoot(mainRoot.getParent().toString());
        project.addTestCompileSourceRoot(testRoot.getParent().toString());
        final var transitive = JautodocMojoTest.artifact("transitive", Artifact.SCOPE_COMPILE, transitiveJar);
        transitive.setDependencyTrail(
                List.of("test:project:jar:1", "test:direct:jar:1:compile", "test:transitive:jar:1:compile"));
        project.setArtifacts(
                Set.of(transitive, JautodocMojoTest.artifact("provided", Artifact.SCOPE_PROVIDED, providedJar),
                        JautodocMojoTest.artifact("system", Artifact.SCOPE_SYSTEM, systemJar),
                        JautodocMojoTest.artifact("runtime", Artifact.SCOPE_RUNTIME, runtimeJar),
                        JautodocMojoTest.artifact("test", Artifact.SCOPE_TEST, testJar)));
        final var classpath = project.getCompileClasspathElements();
        Assertions.assertTrue(
                classpath.containsAll(List.of(transitiveJar.toString(), providedJar.toString(), systemJar.toString())));
        Assertions.assertFalse(classpath.contains(runtimeJar.toString()));
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);

        mojo.execute();

        final var result = Files.readString(dependencySource);
        Assertions.assertTrue(result.contains("Transitive()"), result);
        Assertions.assertTrue(result.contains("Provided()"), result);
        Assertions.assertTrue(result.contains("SystemScoped()"), result);
        Assertions.assertFalse(result.contains("RuntimeScoped()"), result);
        Assertions.assertTrue(Files.readString(test).contains("Derived()"), Files.readString(test));
        Mockito.verify(log).warn(Mockito.contains("superclass external.RuntimeBase cannot be resolved"));
        Assertions.assertTrue(Files.readString(scoped).contains("TestChild()"), Files.readString(scoped));
        assertArchiveReleased(testJar);
        for (final var jar : List.of(transitiveJar, providedJar, systemJar, runtimeJar)) {
            JautodocMojoTest.assertArchiveReleased(jar);
        }
    }

    /**
     * Avoids processing child module files with an unrelated parent classpath.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             if setup or execution fails
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void parentDoesNotProcessChildModulesWithParentClasspath(final JautodocMojo mojo) throws Exception {
        final var module = Files.createDirectories(this.tempDir.resolve("child"));
        final var source = module.resolve("Child.java");
        final var original = "class Child extends external.ChildBase {}\n";
        Files.writeString(source, original);
        final var jar = this.makeExternalJar("ChildBase", "public ChildBase() {}");
        final var parent = new MavenProject();
        parent.getModel().addModule("child");
        final var parentBuild = new Build();
        parentBuild.setOutputDirectory(this.tempDir.resolve("target/classes").toString());
        parent.setBuild(parentBuild);
        final var log = Mockito.mock(Logger.class);
        JautodocMojoTest.setField(mojo, "logger", log);
        JautodocMojoTest.setField(mojo, "project", parent);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        Assertions.assertEquals(original, Files.readString(source));
        Mockito.verify(log, Mockito.never()).warn(Mockito.anyString());

        final var child = new MavenProject();
        final var childBuild = new Build();
        childBuild.setOutputDirectory(module.resolve("target/classes").toString());
        child.setBuild(childBuild);
        child.setArtifacts(Set.of(JautodocMojoTest.artifact("child", Artifact.SCOPE_COMPILE, jar)));
        JautodocMojoTest.setField(mojo, "project", child);
        JautodocMojoTest.setField(mojo, "basedir", module.toFile());
        mojo.execute();
        Assertions.assertTrue(Files.readString(source).contains("Child()"), Files.readString(source));
        Mockito.verify(log, Mockito.never()).warn(Mockito.anyString());
        JautodocMojoTest.assertArchiveReleased(jar);
    }

    /**
     * Reactor processes special files with each modules configuration.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void reactorProcessesSpecialFilesWithEachModulesConfiguration(final JautodocMojo mojo) throws Exception {
        final var first = Files.createDirectories(this.tempDir.resolve("first"));
        final var second = Files.createDirectories(this.tempDir.resolve("second"));
        final var firstRoot = Files.createDirectories(first.resolve("custom/sources"));
        final var secondRoot = Files.createDirectories(second.resolve("different/java"));
        final var firstPackage = firstRoot.resolve("package-info.java");
        final var firstModule = firstRoot.resolve("module-info.java");
        final var secondPackage = secondRoot.resolve("package-info.java");
        final var secondModule = secondRoot.resolve("module-info.java");
        Files.writeString(firstPackage, "package first;\n");
        Files.writeString(firstModule, "module first.module {}\n");
        Files.writeString(secondPackage, "package second;\n");
        Files.writeString(secondModule, "module second.module {}\n");

        final var parent = new MavenProject();
        parent.getModel().addModule("first");
        parent.getModel().addModule("second");
        JautodocMojoTest.setField(mojo, "project", parent);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        Assertions.assertEquals("package first;\n", Files.readString(firstPackage));
        Assertions.assertEquals("module second.module {}\n", Files.readString(secondModule));

        for (final var module : List.of(first, second)) {
            final var project = new MavenProject();
            project.addCompileSourceRoot(module.equals(first) ? firstRoot.toString() : secondRoot.toString());
            JautodocMojoTest.setField(mojo, "project", project);
            JautodocMojoTest.setField(mojo, "basedir", module.toFile());
            mojo.execute();
        }
        Assertions.assertTrue(Files.readString(firstPackage).contains("The first package."));
        Assertions.assertTrue(Files.readString(firstModule).contains("The first.module module."));
        Assertions.assertTrue(Files.readString(secondPackage).contains("The second package."));
        Assertions.assertTrue(Files.readString(secondModule).contains("The second.module module."));
    }

    /**
     * Generated descriptor schedules goal for each reactor project.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void generatedDescriptorSchedulesGoalForEachReactorProject() throws Exception {
        try (var stream = JautodocMojo.class.getResourceAsStream("/META-INF/maven/plugin.xml")) {
            Assertions.assertNotNull(stream);
            final var descriptor = new PluginDescriptorBuilder()
                    .build(new InputStreamReader(stream, StandardCharsets.UTF_8)).getMojo("jautodoc");
            Assertions.assertNotNull(descriptor);
            Assertions.assertTrue(descriptor.isProjectRequired());
            Assertions.assertFalse(descriptor.isAggregator());
        }
    }

    /**
     * Releases classpath when constructor warning handler fails.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void releasesClasspathWhenConstructorWarningHandlerFails(final JautodocMojo mojo) throws Exception {
        final var sources = Files.createDirectories(this.tempDir.resolve("sources"));
        Files.writeString(sources.resolve("Child.java"), "class Child extends external.MissingBase {}\n");
        final var jar = this.makeExternalJar("OtherBase", "public OtherBase() {}");
        final var project = new MavenProject();
        final var build = new Build();
        build.setOutputDirectory(this.tempDir.resolve("target/classes").toString());
        project.setBuild(build);
        project.setArtifacts(Set.of(JautodocMojoTest.artifact("other", Artifact.SCOPE_COMPILE, jar)));
        final var log = Mockito.mock(Logger.class);
        Mockito.doThrow(new IllegalStateException("warning failed")).when(log)
                .warn(Mockito.contains("superclass external.MissingBase cannot be resolved"));
        JautodocMojoTest.setField(mojo, "logger", log);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", sources.toFile());

        mojo.execute();

        Mockito.verify(log).warn(Mockito.contains("superclass external.MissingBase cannot be resolved"));
        JautodocMojoTest.assertArchiveReleased(jar);
    }

    /**
     * Releases classpath after resolving record constructor.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void releasesClasspathAfterResolvingRecordConstructor(final JautodocMojo mojo) throws Exception {
        final var sources = Files.createDirectories(this.tempDir.resolve("sources"));
        final var source = sources.resolve("Example.java");
        Files.writeString(source, "record Example(external.Base value) { Example {} }\n");
        final var jar = this.makeExternalJar("Base", "public Base() {}");
        final var project = new MavenProject();
        final var build = new Build();
        build.setOutputDirectory(this.tempDir.resolve("target/classes").toString());
        project.setBuild(build);
        project.setArtifacts(Set.of(JautodocMojoTest.artifact("base", Artifact.SCOPE_COMPILE, jar)));
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", sources.toFile());

        mojo.execute();

        Assertions.assertTrue(Files.readString(source).contains("@param value"), Files.readString(source));
        JautodocMojoTest.assertArchiveReleased(jar);
    }

    /**
     * Assert archive released.
     *
     * @param jar
     *            the jar
     *
     * @throws IOException
     *             the io exception
     */
    private static void assertArchiveReleased(final Path jar) throws IOException {
        final var descriptors = Path.of("/proc/self/fd");
        if (Files.isDirectory(descriptors)) {
            try (var entries = Files.list(descriptors)) {
                for (final var entry : entries.toList()) {
                    try {
                        Assertions.assertNotEquals(jar.toAbsolutePath(), Files.readSymbolicLink(entry),
                                "Archive still has an open file descriptor");
                    } catch (final NoSuchFileException e) {
                        // Another thread may have closed a descriptor while it was being listed.
                    }
                }
            }
        }
        final var moved = jar.resolveSibling(jar.getFileName() + ".moved");
        Files.move(jar, moved);
        Files.move(moved, jar);
    }

    /**
     * Make external jar.
     *
     * @param name
     *            the name
     * @param constructor
     *            the constructor
     *
     * @return the path
     *
     * @throws IOException
     *             the io exception
     */
    private Path makeExternalJar(final String name, final String constructor) throws IOException {
        final var directory = Files.createDirectories(this.tempDir.resolve("jars/" + name));
        final var source = directory.resolve(name + ".java");
        Files.writeString(source, "package external; public class " + name + " { " + constructor + " }\n");
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                directory.toString(), source.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        final var jar = directory.resolve(name + ".jar");
        try (var output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry("external/" + name + ".class"));
            Files.copy(directory.resolve("external/" + name + ".class"), output);
            output.closeEntry();
        }
        return jar;
    }

    /**
     * Artifact.
     *
     * @param name
     *            the name
     * @param scope
     *            the scope
     * @param jar
     *            the jar
     *
     * @return the artifact
     */
    private static Artifact artifact(final String name, final String scope, final Path jar) {
        final var handler = new DefaultArtifactHandler("jar");
        handler.setAddedToClasspath(true);
        final var artifact = new DefaultArtifact("test", name, "1", scope, "jar", null, handler);
        artifact.setFile(jar.toFile());
        return artifact;
    }

    /**
     * The generated descriptor asks Maven to resolve test dependencies.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void descriptorRequestsTestDependencyResolution() throws Exception {
        final var descriptor = Files.readString(Path.of("target/classes/META-INF/maven/plugin.xml"));
        final var goal = descriptor.substring(descriptor.indexOf("<goal>jautodoc</goal>"));
        Assertions.assertTrue(goal.substring(0, goal.indexOf("</mojo>"))
                .contains("<requiresDependencyResolution>test</requiresDependencyResolution>"));
    }

    /**
     * Missing classpath artifacts fail explicitly.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void reportsCompileClasspathResolutionFailure(final JautodocMojo mojo) throws Exception {
        final var artifact = Mockito.mock(Artifact.class);
        final var project = Mockito.mock(MavenProject.class);
        final var resolutionFailure = new DependencyResolutionRequiredException(artifact);
        Mockito.when(project.getCompileClasspathElements()).thenThrow(resolutionFailure);
        JautodocMojoTest.setField(mojo, "project", project);
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var error = Assertions.assertThrows(MojoExecutionException.class, mojo::execute);
        Assertions.assertTrue(error.getMessage().contains("compile classpath"), error.getMessage());
    }

    /**
     * Indentation options are passed to engine.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "indentation", value = "tabs")
    @MojoParameter(name = "indentationSize", value = "2")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void indentationOptionsArePassedToEngine(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "public class Example {\n    int value;\n}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        final var result = Files.readString(file);
        Assertions.assertTrue(result.contains("\tpublic Example()"), result);
        Assertions.assertTrue(result.contains("\t/** The value. */"), result);
    }

    /**
     * Invalid indentation fails even with no sources.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "indentation", value = "invalid")
    void invalidIndentationFailsEvenWithNoSources(final JautodocMojo mojo) throws Exception {
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);
        Assertions.assertTrue(error.getMessage().contains("indentation"), error.getMessage());
    }

    /**
     * Spaces size is passed to engine.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "indentation", value = "spaces")
    @MojoParameter(name = "indentationSize", value = "2")
    void spacesSizeIsPassedToEngine(final JautodocMojo mojo) throws Exception {
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, "class Example {\n    int value;\n}\n");
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        mojo.execute();
        Assertions.assertTrue(Files.readString(file).contains("\n  /** The value. */\n    int value;"));
    }

    /**
     * Invalid indentation size fails.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "indentationSize", value = "0")
    void invalidIndentationSizeFails(final JautodocMojo mojo) throws Exception {
        JautodocMojoTest.setField(mojo, "basedir", this.tempDir.toFile());
        final var error = Assertions.assertThrows(MojoFailureException.class, mojo::execute);
        Assertions.assertTrue(error.getMessage().contains("indentationSize"), error.getMessage());
    }

    /**
     * Info messages.
     *
     * @param logger
     *            the logger
     *
     * @return the list
     */
    private static List<String> infoMessages(final Logger logger) {
        return Mockito.mockingDetails(logger).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals("info")).map(invocation -> {
                    final var arguments = invocation.getArguments();
                    return MessageFormatter
                            .arrayFormat((String) arguments[0], Arrays.copyOfRange(arguments, 1, arguments.length))
                            .getMessage();
                }).toList();
    }

    /**
     * Copy project into temp dir.
     *
     * @param project
     *            the project
     *
     * @return the path
     *
     * @throws IOException
     *             the io exception
     */
    private Path copyProject(final String project) throws IOException {
        final Path sourceRoot = Path.of("src/test/resources/mojo", project);
        final Path targetRoot = this.tempDir.resolve(project);

        try (Stream<Path> stream = Files.walk(sourceRoot)) {
            stream.forEach(path -> {
                final Path target = targetRoot.resolve(sourceRoot.relativize(path).toString());
                try {
                    if (Files.isDirectory(path)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (final IOException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (final IllegalStateException e) {
            if (e.getCause() instanceof IOException ioException) {
                throw ioException;
            }
            throw e;
        }

        return targetRoot;
    }

    /**
     * Sets the field.
     *
     * @param target
     *            the target
     * @param name
     *            the name
     * @param value
     *            the value
     *
     * @throws ReflectiveOperationException
     *             the reflective operation exception
     */
    private static void setField(final Object target, final String name, final Object value)
            throws ReflectiveOperationException {
        final Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    /**
     * Handles absent project and non directory inputs.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "generateImplicitConstructors", value = "true")
    void handlesAbsentProjectAndNonDirectoryInputs(final JautodocMojo mojo) throws Exception {
        setField(mojo, "project", null);
        setField(mojo, "basedir", null);
        mojo.execute();
        final var source = tempDir.resolve("Example.java");
        setField(mojo, "basedir", source.toFile());
        mojo.execute();
        Assertions.assertFalse(Files.exists(source));
        Files.writeString(source, "class Example {}");
        mojo.execute();
        Assertions.assertEquals("class Example {}", Files.readString(source));
        Assertions.assertEquals(List.of(source.toFile()), mojo.addCollectionFiles(tempDir.toFile()));
    }

    /**
     * Excludes only nested modules including explicit pom paths.
     *
     * @param mojo
     *            the mojo
     *
     * @throws Exception
     *             the exception
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void excludesOnlyNestedModulesIncludingExplicitPomPaths(final JautodocMojo mojo) throws Exception {
        final var child = Files.createDirectory(tempDir.resolve("child"));
        Files.createFile(child.resolve("custom.xml"));
        Files.createFile(child.resolve("Child.java"));
        final var parent = Files.createFile(tempDir.resolve("Parent.java"));
        final var project = Mockito.mock(MavenProject.class);
        Mockito.when(project.getModules()).thenReturn(List.of(".", "../sibling", "child/custom.xml"));
        setField(mojo, "project", project);
        Assertions.assertEquals(List.of(parent.toFile()), mojo.addCollectionFiles(tempDir.toFile()));
    }

    /**
     * Protects fixtures and build directories.
     *
     * @param mojo
     *            injected goal
     *
     * @throws Exception
     *             if the test setup or goal fails
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void protectsFixturesAndBuildDirectories(final JautodocMojo mojo) throws Exception {
        final var project = new MavenProject();
        project.getBuild().setDirectory("output");
        project.addTestCompileSourceRoot(tempDir.resolve("extraTests").toString());
        setField(mojo, "project", project);
        setField(mojo, "basedir", tempDir.toFile());
        setField(mojo, "excludes", List.of("vendor/**"));
        for (final var dir : List.of("target/generated-sources", "output/other", "src/it/project", "src/main/resources",
                "src/test/resources", "vendor", "extraTests", "src/test/java", "src/main/java",
                "generated-test-sources")) {
            Files.createFile(Files.createDirectories(tempDir.resolve(dir)).resolve("A.java"));
        }
        Assertions.assertEquals(3, mojo.addCollectionFiles(tempDir.toFile()).size());
        setField(mojo, "includeTestSources", false);
        Assertions.assertEquals(List.of(tempDir.resolve("src/main/java/A.java").toFile()),
                mojo.addCollectionFiles(tempDir.toFile()));
        setField(mojo, "includeGeneratedSources", true);
        setField(mojo, "includeIntegrationTestSources", true);
        Assertions.assertEquals(4, mojo.addCollectionFiles(tempDir.toFile()).size());
    }

    /**
     * Checks pending changes and applies header with project encoding.
     *
     * @param mojo
     *            injected goal
     *
     * @throws Exception
     *             if the test setup or goal fails
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "dryRun", value = "true")
    @MojoParameter(name = "headerText", value = "Example notice")
    @MojoParameter(name = "addHeader", value = "true")
    @MojoParameter(name = "encoding", value = "ISO-8859-1")
    @MojoParameter(name = "normalizeIndentation", value = "true")
    void checksPendingChangesAndAppliesHeaderWithProjectEncoding(final JautodocMojo mojo) throws Exception {
        final var file = tempDir.resolve("Cafe.java");
        final var source = "class Cafe {\n\tString text = \"caf\u00e9\";\n}\n";
        final var encoding = StandardCharsets.ISO_8859_1;
        Files.writeString(file, source, encoding);
        setField(mojo, "basedir", tempDir.toFile());
        setField(mojo, "excludedAnnotations", List.of("Skip"));
        mojo.execute();
        Assertions.assertEquals(source, Files.readString(file, encoding));
        setField(mojo, "dryRun", false);
        setField(mojo, "check", true);
        Assertions.assertThrows(org.apache.maven.plugin.MojoFailureException.class, mojo::execute);
        Assertions.assertEquals(source, Files.readString(file, encoding));
        setField(mojo, "check", false);
        mojo.execute();
        final var result = Files.readString(file, encoding);
        Assertions.assertTrue(result.contains("Example notice"), result);
        Assertions.assertTrue(result.contains("    String text = \"caf\u00e9\";"), result);
        setField(mojo, "check", true);
        mojo.execute();
        Assertions.assertEquals(result, Files.readString(file, encoding));
    }

    /**
     * Resolves composite compiler versions and rejects cycles.
     */
    @Test
    void resolvesCompositeCompilerVersionsAndRejectsCycles() {
        final var properties = new Properties();
        properties.setProperty("maven.compiler.release", "${major}${minor}");
        properties.setProperty("major", "2");
        properties.setProperty("minor", "5");
        Assertions.assertEquals(25, JavaCompilerLevel.determine(properties));
        properties.setProperty("major", "${major}");
        Assertions.assertThrows(IllegalArgumentException.class, () -> JavaCompilerLevel.determine(properties));
    }

    /**
     * Validates encoding even with no files.
     *
     * @param mojo
     *            injected goal
     *
     * @throws Exception
     *             if the test setup or goal fails
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void validatesEncodingEvenWithNoFiles(final JautodocMojo mojo) throws Exception {
        setField(mojo, "basedir", tempDir.toFile());
        setField(mojo, "session", Mockito.mock(MavenSession.class));
        setField(mojo, "encoding", " ");
        mojo.execute();
        setField(mojo, "encoding", "invalid charset");
        Assertions.assertThrows(MojoFailureException.class, mojo::execute);
    }

    /**
     * Restrict broad patterns to Java files and skip nested independent projects.
     *
     * @param mojo
     *            injected goal
     *
     * @throws Exception
     *             for fixture I/O
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    void includesOnlySelectedJavaFilesOutsideNestedProjects(final JautodocMojo mojo) throws Exception {
        final var src = Files.createDirectories(tempDir.resolve("selected"));
        final var nested = Files.createDirectories(src.resolve("independent/src"));
        Files.createFile(nested.getParent().resolve("pom.xml"));
        Files.createFile(nested.resolve("Nested.java"));
        Files.createFile(src.resolve("NotJava.xml"));
        Files.createFile(tempDir.resolve("Other.java"));
        final var included = Files.createFile(src.resolve("Included.java"));
        setField(mojo, "includes", List.of("selected/**"));
        Assertions.assertEquals(List.of(included.toFile()), mojo.addCollectionFiles(tempDir.toFile()));
    }

    /**
     * Strict failure policy processes valid files before failing the goal.
     *
     * @param mojo
     *            injected goal
     *
     * @throws Exception
     *             for fixture I/O
     */
    @Test
    @InjectMojo(goal = "jautodoc")
    @MojoParameter(name = "failOnError", value = "true")
    @MojoParameter(name = "removeAuthor", value = "true")
    @MojoParameter(name = "removeVersion", value = "true")
    @MojoParameter(name = "removeInheritDoc", value = "true")
    @MojoParameter(name = "preserveAcronyms", value = "true")
    @MojoParameter(name = "removeObsoleteTags", value = "true")
    void failsAfterReportingInvalidFiles(final JautodocMojo mojo) throws Exception {
        setField(mojo, "basedir", tempDir.toFile());
        final var valid = tempDir.resolve("Example.java");
        Files.writeString(valid,
                "/** @author Test */\nclass Example {\n    /** {@inheritDoc} */\n    @Override public String toString() { return \"\"; }\n    /** @version previous */\n    int HTTPCode;\n    /** @return old */\n    void update() {}\n}");
        mojo.execute();
        final var result = Files.readString(valid);
        Assertions.assertFalse(result.contains("@author"), result);
        Assertions.assertFalse(result.contains("@version"), result);
        Assertions.assertFalse(result.contains("@return"), result);
        Assertions.assertFalse(result.contains("inheritDoc"), result);
        Assertions.assertTrue(result.contains("The HTTP code."), result);
        final var broken = tempDir.resolve("Broken.java");
        Files.writeString(broken, "class Broken {");
        final var failure = Assertions.assertThrows(MojoFailureException.class, mojo::execute);
        Assertions.assertTrue(failure.getMessage().contains("1 Java source"));
        Assertions.assertEquals("class Broken {", Files.readString(broken));
    }
}
