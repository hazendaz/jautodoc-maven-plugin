/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import com.hazendaz.maven.jautodoc.core.internal.DuplicateCommentProcessor;
import com.hazendaz.maven.jautodoc.core.internal.HeaderProcessor;
import com.hazendaz.maven.jautodoc.core.internal.JavaSourceProcessor;
import com.hazendaz.maven.jautodoc.core.internal.SourceFormatting;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.eclipse.jdt.core.ToolFactory;
import org.eclipse.jdt.core.formatter.CodeFormatter;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Standalone Jautodoc engine: processes Java source files entirely from the file system using Eclipse JDT AST / text
 * APIs, with no Eclipse workspace or {@code ResourcesPlugin} required.
 * <p>
 * Processing order per file:
 * <ol>
 * <li>Read source with the configured charset (UTF-8 by default).
 * <li>Remove duplicate comments and apply header logic ({@link DuplicateCommentProcessor}, {@link HeaderProcessor}).
 * <li>Apply Javadoc insertion/replacement ({@link JavaSourceProcessor}).
 * <li>Optionally run the Eclipse JDT formatter ({@link CodeFormatter}).
 * <li>Write back only when the content has changed.
 * </ol>
 */
public final class StandaloneJautodocEngine {

    /** The logger. */
    private static final Logger logger = LoggerFactory.getLogger(StandaloneJautodocEngine.class);

    /** The config. */
    private final JautodocConfiguration config;

    /** The failure handler. */
    private final BiConsumer<Path, Exception> failureHandler;

    /** The source-analysis classpath. */
    private final List<String> classpath;

    /** Maven's main and test source roots. */
    private final List<String> mainRoots;
    /** The test roots. */
    private final List<String> testRoots;

    /** The source-analysis warning handler. */
    private final Consumer<String> warningHandler;

    /**
     * Instantiates a new standalone jautodoc engine.
     *
     * @param config
     *            the config
     */
    public StandaloneJautodocEngine(final JautodocConfiguration config) {
        this(config, StandaloneJautodocEngine::logFailure);
    }

    /**
     * Creates an engine with a handler for individual file failures.
     *
     * @param config
     *            the configuration
     * @param failureHandler
     *            receives the file and cause of each failure
     */
    public StandaloneJautodocEngine(final JautodocConfiguration config,
            final BiConsumer<Path, Exception> failureHandler) {
        this(config, failureHandler, List.of(), StandaloneJautodocEngine.logger::warn);
    }

    /**
     * Creates an engine with the default failure handler and an explicit source-analysis classpath and warning handler.
     *
     * @param config
     *            the configuration
     * @param classpath
     *            classpath entries for resolving source types
     * @param warningHandler
     *            receives constructor-generation warnings
     */
    public StandaloneJautodocEngine(final JautodocConfiguration config, final List<String> classpath,
            final Consumer<String> warningHandler) {
        this(config, StandaloneJautodocEngine::logFailure, classpath, warningHandler);
    }

    /**
     * Creates an engine with Maven source roots for binding resolution.
     *
     * @param config
     *            the configuration
     * @param classpath
     *            the compile classpath
     * @param mainRoots
     *            the main source roots
     * @param testRoots
     *            the test source roots
     * @param warningHandler
     *            receives constructor-generation warnings
     */
    public StandaloneJautodocEngine(final JautodocConfiguration config, final List<String> classpath,
            final List<String> mainRoots, final List<String> testRoots, final Consumer<String> warningHandler) {
        this(config, StandaloneJautodocEngine::logFailure, classpath, mainRoots, testRoots, warningHandler);
    }

    /**
     * Creates an engine with an explicit source-analysis classpath and warning handler.
     *
     * @param config
     *            the configuration
     * @param failureHandler
     *            receives the file and cause of each failure
     * @param classpath
     *            classpath entries for resolving source types
     * @param warningHandler
     *            receives constructor-generation warnings
     */
    public StandaloneJautodocEngine(final JautodocConfiguration config,
            final BiConsumer<Path, Exception> failureHandler, final List<String> classpath,
            final Consumer<String> warningHandler) {
        this(config, failureHandler, classpath, List.of(), List.of(), warningHandler);
    }

    /**
     * Instantiates a new standalone jautodoc engine.
     *
     * @param config
     *            the config
     * @param failureHandler
     *            the failure handler
     * @param classpath
     *            the classpath
     * @param mainRoots
     *            the main roots
     * @param testRoots
     *            the test roots
     * @param warningHandler
     *            the warning handler
     */
    private StandaloneJautodocEngine(final JautodocConfiguration config,
            final BiConsumer<Path, Exception> failureHandler, final List<String> classpath,
            final List<String> mainRoots, final List<String> testRoots, final Consumer<String> warningHandler) {
        this.config = config;
        this.failureHandler = java.util.Objects.requireNonNull(failureHandler);
        this.classpath = List.copyOf(classpath);
        this.mainRoots = List.copyOf(mainRoots);
        this.testRoots = List.copyOf(testRoots);
        this.warningHandler = java.util.Objects.requireNonNull(warningHandler);
    }

    /**
     * Processes each file in the list and returns an aggregate result.
     *
     * @param files
     *            the files
     *
     * @return the jautodoc result
     */
    public JautodocResult process(final List<Path> files) {
        var success = 0;
        var modified = 0;
        var fail = 0;
        var readOnly = 0;

        final var sourceProcessor = new JavaSourceProcessor(this.config, this.classpath, this.mainRoots, this.testRoots,
                this.warningHandler);

        for (final Path file : files) {
            Exception failure = null;
            try {
                if (Files.notExists(file)) {
                    failure = new NoSuchFileException(file.toString(), null, "Source file does not exist");
                } else if (!Files.isReadable(file)) {
                    if (Files.notExists(file)) {
                        failure = new NoSuchFileException(file.toString(), null, "Source file does not exist");
                    } else {
                        failure = new AccessDeniedException(file.toString(), null, "Source file is not readable");
                    }
                } else if (!this.config.isDryRun() && !Files.isWritable(file)) {
                    if (Files.notExists(file)) {
                        failure = new NoSuchFileException(file.toString(), null, "Source file does not exist");
                    } else {
                        readOnly++;
                    }
                } else {
                    logger.debug("Processing {}", file);
                    final var original = Files.readString(file, this.config.getEncoding());
                    final var bom = original.startsWith("\uFEFF") ? "\uFEFF" : "";
                    final var input = original.substring(bom.length());
                    SourceFile.validate(file, input, this.config.getJavaLanguageLevel());
                    final var transformed = this.processSource(input, sourceProcessor, file);
                    final var result = bom + preserveEnding(input, transformed);

                    if (!result.equals(original)) {
                        SourceFile.validate(file, result.substring(bom.length()), this.config.getJavaLanguageLevel());
                        if (this.config.isDryRun()) {
                            logger.info("Would update {}", file);
                        } else {
                            SourceFile.replace(file, original, result, this.config.getEncoding());
                        }
                        modified++;
                    }
                    success++;
                }
            } catch (final IOException | RuntimeException e) {
                failure = e;
            }
            if (failure != null) {
                fail++;
                this.failureHandler.accept(file, failure);
            }
        }

        return new JautodocResult(files.size(), modified, success, fail, readOnly);
    }

    /**
     * Processes a source string in memory (useful for testing without touching the file system).
     *
     * @param source
     *            the source
     *
     * @return the string
     */
    public String processSource(final String source) {
        return this.processSource(source, new JavaSourceProcessor(this.config, this.classpath, this.warningHandler),
                null);
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Log failure.
     *
     * @param file
     *            the file
     * @param error
     *            the error
     */
    static void logFailure(final Path file, final Exception error) {
        if (error instanceof IOException || error instanceof SecurityException) {
            if (error instanceof NoSuchFileException || error instanceof FileNotFoundException) {
                StandaloneJautodocEngine.logger.warn("Unable to process {}: source file not found ({})", file,
                        error.toString());
            } else {
                StandaloneJautodocEngine.logger.warn("Unable to process {}: {}", file, error.toString());
            }
            StandaloneJautodocEngine.logger.debug("Failure processing {}", file, error);
        } else {
            StandaloneJautodocEngine.logger.warn("Unexpected failure processing {}", file, error);
        }
    }

    /**
     * Process source.
     *
     * @param source
     *            the source
     * @param sourceProcessor
     *            the source processor
     * @param file
     *            the source file, or null for in-memory sources
     *
     * @return the string
     */
    private String processSource(final String source, final JavaSourceProcessor sourceProcessor, final Path file) {
        var result = DuplicateCommentProcessor.process(source, !this.config.isHeaderOnly());

        // 1. Duplicate comments and header
        final var filename = file == null ? "" : file.getFileName().toString();
        result = HeaderProcessor.process(result, this.config, filename);

        // 2. Javadoc
        result = sourceProcessor.process(result, file);

        // 3. Eclipse formatter (optional)
        if (this.config.isUseEclipseFormatter()) {
            result = this.format(result);
        }

        return this.config.isNormalizeIndentation() ? new SourceFormatting(this.config).normalize(result) : result;
    }

    /**
     * Format.
     *
     * @param source
     *            the source
     *
     * @return the string
     */
    private String format(final String source) {
        final var javaVersion = Integer
                .toString(JavaSourceProcessor.parserLanguageLevel(this.config.getJavaLanguageLevel()));
        final Map<String, String> options = new HashMap<>(
                Map.of("org.eclipse.jdt.core.compiler.source", javaVersion, "org.eclipse.jdt.core.compiler.compliance",
                        javaVersion, "org.eclipse.jdt.core.compiler.codegen.targetPlatform", javaVersion));
        new SourceFormatting(this.config).configure(options);
        final var formatter = ToolFactory.createCodeFormatter(options);
        final var edit = formatter.format(CodeFormatter.K_COMPILATION_UNIT | CodeFormatter.F_INCLUDE_COMMENTS, source,
                0, source.length(), 0, SourceFormatting.lineSeparator(source));
        if (edit == null) {
            throw new IllegalStateException("Eclipse formatter could not format the source");
        }
        final var doc = new Document(source);
        try {
            edit.apply(doc);
        } catch (final BadLocationException e) {
            throw new IllegalStateException("Eclipse formatter produced an invalid edit", e);
        }
        return doc.get();
    }

    /**
     * Keep the file's original trailing line breaks, including the absence of a final newline.
     *
     * @param input
     *            original text
     * @param output
     *            transformed text
     *
     * @return transformed text with the original ending
     */
    private static String preserveEnding(final String input, final String output) {
        final var trailing = java.util.regex.Pattern.compile("[\\r\\n]*\\z");
        final var ending = trailing.matcher(input);
        ending.find();
        return trailing.matcher(output).replaceFirst(ending.group());
    }
}
