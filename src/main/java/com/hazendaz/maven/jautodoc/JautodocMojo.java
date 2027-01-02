/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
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
import java.util.stream.Collectors;

import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.DirectoryScanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Class JautodocMojo.
 */
@Mojo(name = "jautodoc", defaultPhase = LifecyclePhase.PROCESS_SOURCES, requiresDependencyResolution = ResolutionScope.TEST)
public class JautodocMojo extends AbstractMojo {

    /** The logger. */
    private Logger logger = LoggerFactory.getLogger(JautodocMojo.class);

    /** The project whose compile classpath is used for source analysis. */
    @Parameter(defaultValue = "${project}", readonly = true)
    private MavenProject project;

    /** The Maven session, used for compiler properties supplied on the command line. */
    @Parameter(defaultValue = "${session}", readonly = true)
    private MavenSession session;

    /** Skip run of plugin. */
    @Parameter(defaultValue = "false", alias = "skip", property = "skip")
    private boolean skip;

    /** The base directory. */
    @Parameter(defaultValue = "${project.basedir}", readonly = true)
    private File basedir;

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

    /** Opt into narrowing access for static utility classes. */
    @Parameter(defaultValue = "false", property = "makeUtilityConstructorsPrivate")
    private boolean makeUtilityConstructorsPrivate;

    /** Normalize leading indentation without formatting the entire file. */
    @Parameter(defaultValue = "false", property = "normalizeIndentation")
    private boolean normalizeIndentation;

    /** Report changes without writing files. */
    @Parameter(defaultValue = "false", property = "dryRun")
    private boolean dryRun;

    /** Fail on pending edits or processing failures without writing files. */
    @Parameter(defaultValue = "false", property = "check")
    private boolean check;

    /** Include test sources. */
    @Parameter(defaultValue = "true", property = "includeTestSources")
    private boolean includeTestSources = true;

    /** Include generated source directories. */
    @Parameter(defaultValue = "false", property = "includeGeneratedSources")
    private boolean includeGeneratedSources;

    /** Include integration test projects under src/it. */
    @Parameter(defaultValue = "false", property = "includeIntegrationTestSources")
    private boolean includeIntegrationTestSources;

    /** Fail the goal after processing if any source cannot be processed. */
    @Parameter(defaultValue = "false", property = "failOnError")
    private boolean failOnError;

    /** Ant-style paths to select within this module. */
    @Parameter
    private List<String> includes;

    /** Additional Ant-style file exclusions relative to the module. */
    @Parameter
    private List<String> excludes;

    /** Annotation names to skip along with their descendants. */
    @Parameter
    private List<String> excludedAnnotations;

    /** Text for the generated file header. */
    @Parameter(property = "headerText")
    private String headerText;

    /** Source encoding, defaulting to UTF-8 when unset. */
    @Parameter(property = "encoding", defaultValue = "${project.build.sourceEncoding}")
    private String encoding;

    /** Remove redundant inheritDoc-only comments from annotated overrides. */
    @Parameter(defaultValue = "false", property = "removeInheritDoc")
    private boolean removeInheritDoc;

    /** Remove author block tags and their continuation lines. */
    @Parameter(defaultValue = "false", property = "removeAuthor")
    private boolean removeAuthor;

    /** Remove version block tags and their continuation lines. */
    @Parameter(defaultValue = "false", property = "removeVersion")
    private boolean removeVersion;

    /** Remove obsolete method parameter and void return tags. */
    @Parameter(defaultValue = "false", property = "removeObsoleteTags")
    private boolean removeObsoleteTags;

    /** Preserve capitalized acronyms in generated descriptions. */
    @Parameter(defaultValue = "false", property = "preserveAcronyms")
    private boolean preserveAcronyms;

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
            this.logger.info("Jautodoc is skipped");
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

        try {
            final List<String> classpath = new ArrayList<>();
            if (this.generateImplicitConstructors && this.project != null) {
                classpath.addAll(this.project.getCompileClasspathElements());
                configuration.setTestClasspath(this.project.getTestClasspathElements().stream()
                        .filter(java.util.Objects::nonNull).filter(path -> Files.exists(Path.of(path))).toList());
                final var outputDirectory = this.project.getBuild().getOutputDirectory();
                if (outputDirectory != null && Files.notExists(Path.of(outputDirectory))) {
                    classpath.remove(outputDirectory);
                }
            }
            final var mainRoots = this.project == null ? List.<String> of() : this.project.getCompileSourceRoots();
            final var testRoots = this.project == null ? List.<String> of() : this.project.getTestCompileSourceRoots();
            final var engine = new StandaloneJautodocEngine(configuration, classpath, mainRoots, testRoots,
                    this.logger::warn);
            final var rc = engine.process(files.stream().map(File::toPath).collect(Collectors.toList()));
            if (this.check && (rc.getModifiedCount() + rc.getFailCount() + rc.getReadOnlyCount() > 0)) {
                throw new MojoFailureException("Jautodoc check failed: " + rc.getModifiedCount() + " pending, "
                        + rc.getFailCount() + " failed, " + rc.getReadOnlyCount() + " read-only");
            }
            if (this.failOnError && rc.getFailCount() > 0) {
                throw new MojoFailureException("Unable to process " + rc.getFailCount() + " Java source files");
            }
            final var elapsed = (System.currentTimeMillis() - startClock) / 1000;
            this.logger.info("Formatting: {} {} processed, {} modified, {} failed, {} read-only skipped ({}s)",
                    rc.getProcessedCount(), rc.getProcessedCount() == 1 ? "file" : "files", rc.getModifiedCount(),
                    rc.getFailCount(), rc.getReadOnlyCount(), elapsed);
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
        configuration.setMakeUtilityConstructorsPrivate(this.makeUtilityConstructorsPrivate);
        configuration.setNormalizeIndentation(this.normalizeIndentation);
        configuration.setDryRun(this.dryRun || this.check);
        configuration.setHeaderText(this.headerText);
        if (this.encoding != null && !this.encoding.isBlank()) {
            configuration.setEncoding(this.encoding);
        }
        if (this.excludedAnnotations != null) {
            configuration.setExcludedAnnotations(this.excludedAnnotations);
        }
        configuration.setRemoveInheritDoc(this.removeInheritDoc);
        configuration.setRemoveAuthor(this.removeAuthor);
        configuration.setRemoveVersion(this.removeVersion);
        configuration.setRemoveObsoleteTags(this.removeObsoleteTags);
        configuration.setPreserveAcronyms(this.preserveAcronyms);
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
        final var properties = new Properties();
        if (this.project != null && this.project.getProperties() != null) {
            properties.putAll(this.project.getProperties());
        }
        if (this.session != null && this.session.getUserProperties() != null) {
            properties.putAll(this.session.getUserProperties());
        }
        return JavaCompilerLevel.determine(properties);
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
        final var patterns = new ArrayList<>(this.includes == null ? List.of("**/*.java") : this.includes);
        patterns.add("**/pom.xml");

        final var ds = new DirectoryScanner();
        ds.setBasedir(newBasedir);
        ds.setIncludes(patterns.toArray(new String[0]));
        final List<String> omitted = new ArrayList<>(List.of("src/test/resources/**", "src/main/resources/**"));
        if (this.excludes != null) {
            omitted.addAll(this.excludes);
        }
        if (!this.includeIntegrationTestSources) {
            omitted.add("src/it/**");
        }
        if (!this.includeTestSources) {
            omitted.add("src/test/**");
            omitted.add("**/generated-test-sources/**");
        }
        if (!this.includeGeneratedSources) {
            omitted.addAll(List.of("**/target/**", "**/generated-sources/**", "**/generated-test-sources/**"));
        }
        ds.setExcludes(omitted.toArray(String[]::new));
        ds.addDefaultExcludes();
        ds.setCaseSensitive(false);
        ds.setFollowSymlinks(false);
        ds.scan();

        final var base = newBasedir.toPath().toAbsolutePath().normalize();
        final List<Path> moduleDirectories = new ArrayList<>();
        if (this.project != null) {
            final var build = this.project.getBuild();
            if (!this.includeGeneratedSources && build != null && build.getDirectory() != null) {
                moduleDirectories.add(base.resolve(build.getDirectory()).normalize());
            }
            if (!this.includeTestSources) {
                this.project.getTestCompileSourceRoots().stream().map(base::resolve).map(Path::normalize)
                        .forEach(moduleDirectories::add);
            }
            for (final var module : this.project.getModules()) {
                var modulePath = base.resolve(module).normalize();
                if (Files.isRegularFile(modulePath)) {
                    modulePath = modulePath.getParent();
                }
                if (!modulePath.equals(base) && modulePath.startsWith(base)) {
                    moduleDirectories.add(modulePath);
                }
            }
        }
        for (final String filename : ds.getIncludedFiles()) {
            final var path = base.resolve(filename);
            if ("pom.xml".equalsIgnoreCase(path.getFileName().toString()) && !base.equals(path.getParent())
                    && !(this.includeIntegrationTestSources && path.startsWith(base.resolve("src/it")))) {
                moduleDirectories.add(path.getParent());
            }
        }
        final List<File> foundFiles = new ArrayList<>();
        for (final String filename : ds.getIncludedFiles()) {
            final var file = base.resolve(filename);
            if (!filename.toLowerCase(java.util.Locale.ROOT).endsWith(".java")) {
                continue;
            }
            if (moduleDirectories.stream().noneMatch(file::startsWith)) {
                foundFiles.add(file.toFile());
            } else {
                this.logger.debug("Skipping {} under an excluded source root or nested project", file);
            }
        }
        return foundFiles;
    }

}
