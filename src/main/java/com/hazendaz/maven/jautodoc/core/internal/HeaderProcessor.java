/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;

import java.util.Map;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.Javadoc;

/**
 * Handles file-header insertion and replacement without requiring an Eclipse workspace.
 * <p>
 * A "header" is a block comment that appears before the package declaration. Only the very first block comment in the
 * file is treated as a potential header; Javadoc on the package declaration is left untouched.
 */
public final class HeaderProcessor {

    /**
     * Instantiates a new header processor.
     */
    private HeaderProcessor() {
    }

    /**
     * Processes the header section of a Java source string according to {@code config}.
     * <p>
     * No-ops when:
     * <ul>
     * <li>{@code addHeader} is false, or</li>
     * <li>{@code headerText} is blank.
     * </ul>
     *
     * @param source
     *            the source text
     * @param config
     *            the configuration
     *
     * @return the source text with header applied; identical to the input when no action is needed
     */
    public static String process(final String source, final JautodocConfiguration config) {
        return HeaderProcessor.process(source, config, "");
    }

    /**
     * Processes a header, optionally preserving a leading package or module Javadoc.
     *
     * @param source
     *            the source text
     * @param config
     *            the configuration
     * @param filename
     *            the source filename
     *
     * @return the source with the header applied
     */
    public static String process(final String source, final JautodocConfiguration config, final String filename) {
        if (!config.isAddHeader() || config.getHeaderText() == null || config.getHeaderText().isBlank()) {
            return source;
        }

        final var lineSeparator = SourceFormatting.lineSeparator(source);
        final var newHeader = HeaderProcessor.buildHeaderComment(config, lineSeparator);
        final var existingEnd = HeaderProcessor.findExistingHeaderEnd(source);

        if (existingEnd >= 0) {
            if (("package-info.java".equals(filename) || "module-info.java".equals(filename))
                    && HeaderProcessor.isDeclarationJavadoc(source, config, filename, existingEnd)) {
                return newHeader + lineSeparator + source;
            }
            if (!config.isReplaceHeader()) {
                return source; // keep existing header
            }
            // Replace existing header, stripping any leading blank lines between it and the rest
            final var remainder = source.substring(existingEnd);
            // Strip only the immediately following newline(s) so we can re-add one
            var skip = 0;
            if ((skip < remainder.length() && remainder.charAt(skip) == '\n')
                    || (skip < remainder.length() && remainder.charAt(skip) == '\r')) {
                if (remainder.charAt(skip) == '\r' && skip + 1 < remainder.length()
                        && remainder.charAt(skip + 1) == '\n') {
                    skip += 2;
                } else {
                    skip++;
                }
            }
            return newHeader + lineSeparator + remainder.substring(skip);
        }

        // No existing header - prepend
        return newHeader + lineSeparator + source;
    }

    /**
     * Is declaration javadoc.
     *
     * @param source
     *            the source
     * @param config
     *            the config
     * @param filename
     *            the filename
     * @param commentEnd
     *            the comment end
     *
     * @return true, if successful
     */
    private static boolean isDeclarationJavadoc(final String source, final JautodocConfiguration config,
            final String filename, final int commentEnd) {
        final var parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setSource(source.toCharArray());
        parser.setUnitName(filename);
        final Map<String, String> options = JavaCore.getOptions();
        final var level = Integer.toString(JavaSourceProcessor.parserLanguageLevel(config.getJavaLanguageLevel()));
        options.put(JavaCore.COMPILER_SOURCE, level);
        options.put(JavaCore.COMPILER_COMPLIANCE, level);
        parser.setCompilerOptions(options);
        final var unit = (CompilationUnit) parser.createAST(null);
        final ASTNode declaration = unit.getModule() != null ? unit.getModule() : unit.getPackage();
        if (declaration == null) {
            return false;
        }
        for (final Object item : unit.getCommentList()) {
            if (item instanceof Javadoc comment && comment.getStartPosition() + comment.getLength() == commentEnd) {
                final var start = declaration.getStartPosition();
                return comment.getStartPosition() == start
                        || (commentEnd <= start && source.substring(commentEnd, start).isBlank());
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Package-visible helpers (used by tests and JavaSourceProcessor)
    // -------------------------------------------------------------------------

    /**
     * Returns the character offset immediately after the closing {@code *
     /
    } of an existing header comment,or* {@code -1}if the file does not begin with a block comment.*
     * <p>
     * * Only the first non-whitespace token is inspected;if it is not {@code /*} the method returns {@code -1}.
     *
     * @param source
     *            the source
     *
     * @return the character offset after the closing delimiter, or -1
     */
    static int findExistingHeaderEnd(final String source) {
        var pos = 0;
        // Skip leading whitespace
        while (pos < source.length() && Character.isWhitespace(source.charAt(pos))) {
            pos++;
        }
        if (pos + 1 >= source.length() || source.charAt(pos) != '/' || source.charAt(pos + 1) != '*') {
            return -1; // file doesn't start with a block comment
        }
        final var closeIdx = source.indexOf("*/", pos + 2);
        if (closeIdx < 0) {
            return -1;
        }
        return closeIdx + 2;
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Build header comment.
     *
     * @param config
     *            the config
     * @param lineSeparator
     *            the line separator
     *
     * @return the string
     */
    private static String buildHeaderComment(final JautodocConfiguration config, final String lineSeparator) {
        final var text = config.getHeaderText().trim();
        final var open = config.isMultiCommentHeader() ? "/**" : "/*";
        final var sb = new StringBuilder(open).append(lineSeparator);
        for (final String line : text.split("\\r\\n|\\r|\\n", -1)) {
            if (line.isEmpty()) {
                sb.append(" *").append(lineSeparator);
            } else {
                sb.append(" * ").append(line).append(lineSeparator);
            }
        }
        sb.append(" */");
        return sb.toString();
    }
}
