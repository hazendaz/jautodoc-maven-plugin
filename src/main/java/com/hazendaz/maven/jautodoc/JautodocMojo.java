/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;
import com.hazendaz.maven.jautodoc.core.JautodocMode;
import com.hazendaz.maven.jautodoc.core.StandaloneJautodocEngine;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.DirectoryScanner;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/**
 * The Class JautodocMojo.
 */
@Mojo(name = "jautodoc", defaultPhase = LifecyclePhase.PROCESS_SOURCES, requiresProject = false, requiresDependencyResolution = ResolutionScope.COMPILE)
public class JautodocMojo extends AbstractMojo {

    /** The project whose compile classpath is used for source analysis. */
    @Parameter(defaultValue = "${project}", readonly = true)
    private MavenProject project;

    /** The Maven session, used for compiler configuration supplied as a user property. */
    @Parameter(defaultValue = "${session}", readonly = true)
    private MavenSession session;

    /** Skip run of plugin. */
    @Parameter(defaultValue = "false", alias = "skip", property = "skip")
    private boolean skip;

    /** The base directory. */
    @Parameter(defaultValue = "${project.basedir}", readonly = true)
    private File basedir;

    /** Log the files that are being processed. */
    @Parameter(defaultValue = "false", property = "verbose")
    private boolean verbose;

    /**
     * The mode to use: 'complete' - Complete existing Javadoc, 'keep' - Keep existing Javadoc, 'replace' - Replace
     * existing Javadoc.
     */
    @Parameter(defaultValue = "complete", property = "mode")
    private String mode;

    /** Generate new documentation comments using Java Markdown Javadoc syntax. */
    @Parameter(defaultValue = "false", property = "useMarkdown")
    private boolean useMarkdown;

    /** Convert existing documentation comments to the configured format. */
    @Parameter(defaultValue = "false", property = "switchDocStyle")
    private boolean switchDocStyle;

    /** Comment public members. */
    @Parameter(defaultValue = "true", property = "commentPublic")
    private boolean commentPublic;

    /** Comment package members. */
    @Parameter(defaultValue = "true", property = "commentPackage")
    private boolean commentPackage;

    /** Comment protected members. */
    @Parameter(defaultValue = "true", property = "commentProtected")
    private boolean commentProtected;

    /** Comment private members. */
    @Parameter(defaultValue = "true", property = "commentPrivate")
    private boolean commentPrivate;

    /** Comment types. */
    @Parameter(defaultValue = "true", property = "commentTypes")
    private boolean commentTypes;

    /** Comment fields. */
    @Parameter(defaultValue = "true", property = "commentFields")
    private boolean commentFields;

    /** Comment methods. */
    @Parameter(defaultValue = "true", property = "commentMethods")
    private boolean commentMethods;

    /**
     * Generate documented default constructors for classes that otherwise have an implicit constructor. Type and method
     * commenting, visibility filters, and dummy descriptions must be enabled for the class. Classes with an unresolved
     * superclass or an invalid implicit superclass constructor call are skipped with a warning.
     */
    @Parameter(defaultValue = "false", property = "generateImplicitConstructors")
    private boolean generateImplicitConstructors;

    /** Comment get/set only. */
    @Parameter(defaultValue = "false", property = "commentGetterSetterOnly")
    private boolean commentGetterSetterOnly;

    /** Comment exclude getter/setter. */
    @Parameter(defaultValue = "false", property = "excludeGetterSetter")
    private boolean excludeGetterSetter;

    /** Exclude methods annotated with @Override. */
    @Parameter(defaultValue = "true", property = "excludeOverrides")
    private boolean excludeOverrides;

    /** Add 'todo' auto generated javadoc. */
    @Parameter(defaultValue = "false", property = "addTodoForAutodoc")
    private boolean addTodoForAutodoc;

    /** Create comment from element name. */
    @Parameter(defaultValue = "true", property = "createDummyComment")
    private boolean createDummyComment;

    /** Single line field comment. */
    @Parameter(defaultValue = "true", property = "singleLineComment")
    private boolean singleLineComment;

    /** Use Eclipse comment formatter. */
    @Parameter(defaultValue = "false", property = "useEclipseFormatter")
    private boolean useEclipseFormatter;

    /**
     * Indentation for generated source: {@code spaces} or {@code tabs}. For example,
     * {@code <indentation>spaces</indentation>} or {@code <indentation>tabs</indentation>}.
     */
    @Parameter(defaultValue = "spaces", property = "indentation")
    private String indentation = "spaces";

    /**
     * Number of spaces per indentation level when indentation is {@code spaces}; must be positive. For example,
     * {@code <indentationSize>2</indentationSize>}.
     */
    @Parameter(defaultValue = "4", property = "indentationSize")
    private int indentationSize = 4;

    /** [G,S]etter from field comment. */
    @Parameter(defaultValue = "false", property = "getterSetterFromField")
    private boolean getterSetterFromField;

    /** First sentence only. */
    @Parameter(defaultValue = "false", property = "getterSetterFromFieldFirst")
    private boolean getterSetterFromFieldFirst;

    /** Replace existing getter/setter. */
    @Parameter(defaultValue = "true", property = "getterSetterFromFieldReplace")
    private boolean getterSetterFromFieldReplace;

    /** Add file header. */
    @Parameter(defaultValue = "false", property = "addHeader")
    private boolean addHeader;

    /** Replace existing header. */
    @Parameter(defaultValue = "false", property = "replaceHeader")
    private boolean replaceHeader;

    /** Multi comment header. */
    @Parameter(defaultValue = "false", property = "multiCommentHeader")
    private boolean multiCommentHeader;

    /** Add header only (No Javadoc created). */
    @Parameter(defaultValue = "false", property = "headerOnly")
    private boolean headerOnly;

    /**
     * Instantiates a new jautodoc mojo.
     */
    public JautodocMojo() {
    }

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        // Check if plugin run should be skipped
        if (this.skip) {
            this.getLog().info("Jautodoc is skipped");
            return;
        }

        final JautodocConfiguration configuration;
        try {
            configuration = this.loadConfiguration();
        } catch (final IllegalArgumentException e) {
            throw new MojoFailureException("Invalid Jautodoc configuration: " + e.getMessage(), e);
        }

        final var startClock = System.currentTimeMillis();

        final List<File> files = new ArrayList<>();
        if (this.basedir != null && this.basedir.exists() && this.basedir.isDirectory()) {
            files.addAll(this.addCollectionFiles(this.basedir));
        }

        final var log = this.getLog();
        try {
            final List<String> classpath = new ArrayList<>();
            if (this.generateImplicitConstructors && this.project != null) {
                classpath.addAll(this.project.getCompileClasspathElements());
                final var outputDirectory = this.project.getBuild().getOutputDirectory();
                if (outputDirectory != null && Files.notExists(Path.of(outputDirectory))) {
                    classpath.remove(outputDirectory);
                }
            }
            final var engine = new StandaloneJautodocEngine(configuration,
                    (file, error) -> log.warn("Unable to process " + file, error), classpath, log::warn);
            final var rc = engine.process(files.stream().map(File::toPath).collect(Collectors.toList()));
            final var elapsed = (System.currentTimeMillis() - startClock) / 1000;
            log.info("Formatting: " + rc.getProcessedCount() + (rc.getProcessedCount() == 1 ? " file" : " files")
                    + " processed, " + rc.getModifiedCount() + " modified, " + rc.getFailCount() + " failed, "
                    + rc.getReadOnlyCount() + " read-only skipped (" + elapsed + "s)");
        } catch (final DependencyResolutionRequiredException e) {
            throw new MojoExecutionException("Unable to resolve the project compile classpath for source analysis", e);
        } catch (final RuntimeException e) {
            throw new MojoExecutionException("Unable to process sources", e);
        }

    }

    /**
     * Load configuration.
     *
     * @return the configuration
     */
    private JautodocConfiguration loadConfiguration() {
        final var configuration = new JautodocConfiguration();
        final var javaLanguageLevel = this.projectCompilerLevel();
        configuration.setJavaLanguageLevel(javaLanguageLevel);
        configuration.setUseMarkdown(this.useMarkdown);
        configuration.setSwitchDocStyle(this.switchDocStyle);
        if (this.useMarkdown && javaLanguageLevel < 23) {
            throw new IllegalArgumentException("useMarkdown requires the project compiler source/release level "
                    + "to be Java 23 or newer; detected Java " + javaLanguageLevel);
        }
        configuration.setAddHeader(this.addHeader);
        configuration.setAddTodoForAutodoc(this.addTodoForAutodoc);
        configuration.setCommentFields(this.commentFields);
        configuration.setCommentMethods(this.commentMethods);
        configuration.setCommentTypes(this.commentTypes);
        configuration.setCreateDummyComment(this.createDummyComment);
        configuration.setExcludeGetterSetter(this.excludeGetterSetter);
        configuration.setExcludeOverrides(this.excludeOverrides);
        configuration.setGetterSetterFromField(this.getterSetterFromField);
        configuration.setGetterSetterFromFieldFirst(this.getterSetterFromFieldFirst);
        configuration.setGetterSetterFromFieldReplace(this.getterSetterFromFieldReplace);
        configuration.setGetterSetterOnly(this.commentGetterSetterOnly);
        configuration.setGenerateImplicitConstructors(this.generateImplicitConstructors);
        configuration.setMultiCommentHeader(this.multiCommentHeader);
        configuration.setReplaceHeader(this.replaceHeader);
        configuration.setSingleLineComment(this.singleLineComment);
        configuration.setUseEclipseFormatter(this.useEclipseFormatter);
        configuration.setVisibilityPackage(this.commentPackage);
        configuration.setVisibilityPrivate(this.commentPrivate);
        configuration.setVisibilityProtected(this.commentProtected);
        configuration.setVisibilityPublic(this.commentPublic);
        configuration.setHeaderOnly(this.headerOnly);
        configuration.setIndentation(this.indentation);
        configuration.setIndentationSize(this.indentationSize);
        configuration.setMode(JautodocMode.fromString(this.mode));
        return configuration;
    }

    /**
     * Determines the project's configured Java language level without consulting the JVM running Maven.
     *
     * @return the configured Java language level
     */
    private int projectCompilerLevel() {
        final Properties properties = this.project == null || this.project.getProperties() == null ? new Properties()
                : new Properties(this.project.getProperties());
        if (this.session != null) {
            properties.putAll(this.session.getUserProperties());
        }
        final var compileLevel = this.compilerLanguageLevel("compile", "maven.compiler.release",
                "maven.compiler.source", "maven.compiler.target", 8, properties);
        final var testLevel = this.compilerLanguageLevel("testCompile", "maven.compiler.testRelease",
                "maven.compiler.testSource", "maven.compiler.testTarget", compileLevel, properties);
        return Math.min(compileLevel, testLevel);
    }

    /**
     * Determines the Java language level for a compiler execution.
     *
     * @param goal
     *            the compiler goal
     * @param releaseProperty
     *            the release property name
     * @param sourceProperty
     *            the source property name
     * @param targetProperty
     *            the target property name
     * @param defaultLevel
     *            the level used when the compiler configuration is absent
     * @param properties
     *            the project and Maven user properties
     *
     * @return the configured Java language level
     */
    private int compilerLanguageLevel(final String goal, final String releaseProperty, final String sourceProperty,
            final String targetProperty, final int defaultLevel, final Properties properties) {
        final var release = this.compilerSetting(goal, "release", releaseProperty, properties);
        if (release != null) {
            return JautodocMojo.parseJavaVersion(release, releaseProperty);
        }

        final var source = this.compilerSetting(goal, "source", sourceProperty, properties);
        final var target = this.compilerSetting(goal, "target", targetProperty, properties);
        final var sourceLevel = source == null ? defaultLevel : JautodocMojo.parseJavaVersion(source, sourceProperty);
        final var targetLevel = target == null ? sourceLevel : JautodocMojo.parseJavaVersion(target, targetProperty);
        return Math.min(sourceLevel, targetLevel);
    }

    /**
     * Reads a compiler setting from the project properties or Maven Compiler Plugin configuration.
     *
     * @param option
     *            the compiler option
     * @param properties
     *            the project properties
     *
     * @return the configured value, or null when it is absent
     */
    private String compilerSetting(final String goal, final String option, final String propertyName,
            final Properties properties) {
        final var pluginValue = JautodocMojo.compilerPluginSetting(this.project, option, goal);
        final var value = pluginValue != null ? pluginValue : properties.getProperty(propertyName);
        return JautodocMojo.resolveProjectProperty(value, properties);
    }

    /**
     * Finds an option in the effective compiler plugin declaration, including plugin management and compile executions.
     *
     * @param project
     *            the Maven project
     * @param option
     *            the option name
     *
     * @return the configured option, or null when it is absent
     */
    private static String compilerPluginSetting(final MavenProject project, final String option, final String goal) {
        if (project == null || project.getBuild() == null) {
            return null;
        }
        final var build = project.getBuild();
        final var configured = JautodocMojo.pluginSetting(build.getPlugins(), option, goal);
        if (configured != null) {
            return configured;
        }
        return build.getPluginManagement() == null ? null
                : JautodocMojo.pluginSetting(build.getPluginManagement().getPlugins(), option, goal);
    }

    /**
     * Reads an option from a compiler plugin, preferring compile-execution configuration.
     *
     * @param plugins
     *            the plugin declarations
     * @param option
     *            the option name
     *
     * @return the configured option, or null when it is absent
     */
    private static String pluginSetting(final List<Plugin> plugins, final String option, final String goal) {
        for (final Plugin plugin : plugins) {
            if (!"org.apache.maven.plugins".equals(plugin.getGroupId())
                    || !"maven-compiler-plugin".equals(plugin.getArtifactId())) {
                continue;
            }
            for (final var execution : plugin.getExecutions()) {
                if (execution.getGoals().contains(goal)) {
                    final var value = JautodocMojo.configurationValue(execution.getConfiguration(), option);
                    if (value != null) {
                        return value;
                    }
                }
            }
            final var value = JautodocMojo.configurationValue(plugin.getConfiguration(), option);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /**
     * Gets an XML configuration element.
     *
     * @param configuration
     *            the plugin configuration
     * @param option
     *            the option name
     *
     * @return the option value, or null when it is absent
     */
    private static String configurationValue(final Object configuration, final String option) {
        if (!(configuration instanceof final Xpp3Dom dom)) {
            return null;
        }
        final var child = dom.getChild(option);
        if (child != null && child.getValue() != null && !child.getValue().isBlank()) {
            return child.getValue().trim();
        }
        final var compilerArgs = dom.getChild("compilerArgs");
        if (compilerArgs == null) {
            return null;
        }
        final var args = compilerArgs.getChildren("arg");
        for (var i = 0; i < args.length; i++) {
            final var arg = args[i].getValue();
            if (arg == null) {
                continue;
            }
            for (final var flag : new String[] { "--" + option, "-" + option }) {
                if (arg.startsWith(flag + "=")) {
                    return arg.substring(flag.length() + 1);
                }
                if (flag.equals(arg) && i + 1 < args.length) {
                    return args[i + 1].getValue();
                }
            }
        }
        return null;
    }

    /**
     * Resolves a Maven project property expression without falling back to the Maven runtime's Java version.
     *
     * @param value
     *            the configured value
     * @param properties
     *            the project properties
     *
     * @return the resolved value, or null when it is absent
     */
    private static String resolveProjectProperty(String value, final Properties properties) {
        for (var depth = 0; value != null && depth < 10; depth++) {
            final var matcher = Pattern.compile("^\\$\\{([^}]+)}$").matcher(value.trim());
            if (!matcher.matches()) {
                return value.trim();
            }
            value = properties.getProperty(matcher.group(1));
        }
        return value == null ? null : value.trim();
    }

    /**
     * Parses a Maven Java version value such as {@code 1.8}, {@code 17}, or {@code 23-ea}.
     *
     * @param value
     *            the version value
     * @param setting
     *            the setting name used in validation errors
     *
     * @return the major Java version
     */
    private static int parseJavaVersion(final String value, final String setting) {
        final Matcher matcher = Pattern.compile("^(?:1\\.)?(\\d+)").matcher(value.trim());
        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Unable to determine Java language level from " + setting + ": " + value);
        }
        return Integer.parseInt(matcher.group(1));
    }

    /**
     * Add source files to the files list.
     *
     * @param newBasedir
     *            the new basedir
     *
     * @return the list
     */
    List<File> addCollectionFiles(final File newBasedir) {
        final List<String> includes = new ArrayList<>();
        includes.add("**/*.java");

        final var ds = new DirectoryScanner();
        ds.setBasedir(newBasedir);
        ds.setIncludes(includes.toArray(new String[0]));
        ds.addDefaultExcludes();
        ds.setCaseSensitive(false);
        ds.setFollowSymlinks(false);
        ds.scan();

        final List<File> foundFiles = new ArrayList<>();
        for (final String filename : ds.getIncludedFiles()) {
            foundFiles.add(newBasedir.toPath().resolve(filename).toFile());
        }
        return foundFiles;
    }

}
