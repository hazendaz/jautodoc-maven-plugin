/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.Comment;
import org.eclipse.jdt.core.dom.CompilationUnit;

/**
 * Removes consecutive content-equivalent Javadocs and repeated file license headers from Java source.
 */
public final class DuplicateCommentProcessor {

    /** The whitespace. */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    /** The license marker. */
    private static final Pattern LICENSE_MARKER = Pattern.compile("(?i)spdx-license-identifier|copyright|license");

    /**
     * Instantiates a new duplicate comment processor.
     */
    private DuplicateCommentProcessor() {
    }

    /**
     * Removes duplicate comments while preserving distinct documentation and source formatting.
     *
     * @param source
     *            the source text
     * @param removeDuplicateJavadocs
     *            whether consecutive duplicate Javadocs should be removed
     *
     * @return the source with duplicate comments removed
     */
    public static String process(final String source, final boolean removeDuplicateJavadocs) {
        final var parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setSource(source.toCharArray());
        parser.setKind(ASTParser.K_COMPILATION_UNIT);
        final var unit = (CompilationUnit) parser.createAST(null);
        final var rawComments = unit.getCommentList();
        if (rawComments == null || rawComments.size() < 2) {
            return source;
        }
        final List<Comment> comments = new ArrayList<>();
        for (final Object comment : rawComments) {
            comments.add((Comment) comment);
        }

        final Set<Range> removals = new HashSet<>();
        for (var index = 1; index < comments.size(); index++) {
            final var previous = comments.get(index - 1);
            final var current = comments.get(index);
            if (!DuplicateCommentProcessor.onlyWhitespaceBetween(source, previous, current)) {
                continue;
            }

            if (removeDuplicateJavadocs && previous.isDocComment() && current.isDocComment()
                    && DuplicateCommentProcessor.sameComment(source, previous, current)) {
                removals.add(new Range(previous.getStartPosition() + previous.getLength(),
                        current.getStartPosition() + current.getLength()));
            }
        }

        DuplicateCommentProcessor.removeDuplicateLicenseHeaders(source, comments, removals);
        if (removals.isEmpty()) {
            return source;
        }

        final var orderedRemovals = new ArrayList<>(removals);
        orderedRemovals.sort(Comparator.comparingInt(Range::start).reversed());
        final var result = new StringBuilder(source);
        for (final var removal : orderedRemovals) {
            result.delete(removal.start(), removal.end());
        }
        return result.toString();
    }

    /**
     * Remove duplicate license headers.
     *
     * @param source
     *            the source
     * @param comments
     *            the comments
     * @param removals
     *            the removals
     */
    private static void removeDuplicateLicenseHeaders(final String source, final List<Comment> comments,
            final Set<Range> removals) {
        if (comments.isEmpty()) {
            return;
        }

        var previous = comments.get(0);
        if (!DuplicateCommentProcessor.isWhitespace(source, 0, previous.getStartPosition())
                || !DuplicateCommentProcessor.isLicenseHeader(source, previous)) {
            return;
        }
        for (var index = 1; index < comments.size(); index++) {
            final var current = comments.get(index);
            if (!DuplicateCommentProcessor.isLicenseHeader(source, current)
                    || !DuplicateCommentProcessor.onlyWhitespaceBetween(source, previous, current)
                    || !DuplicateCommentProcessor.sameComment(source, previous, current)) {
                return;
            }
            removals.add(new Range(previous.getStartPosition() + previous.getLength(),
                    current.getStartPosition() + current.getLength()));
            previous = current;
        }
    }

    /**
     * Is whitespace.
     *
     * @param source
     *            the source
     * @param start
     *            the start
     * @param end
     *            the end
     *
     * @return true, if successful
     */
    private static boolean isWhitespace(final String source, final int start, final int end) {
        for (var index = start; index < end; index++) {
            if (!Character.isWhitespace(source.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Is license header.
     *
     * @param source
     *            the source
     * @param comment
     *            the comment
     *
     * @return true, if successful
     */
    private static boolean isLicenseHeader(final String source, final Comment comment) {
        if (!comment.isBlockComment() && !comment.isDocComment()) {
            return false;
        }
        final var start = comment.getStartPosition();
        return DuplicateCommentProcessor.LICENSE_MARKER.matcher(source.substring(start, start + comment.getLength()))
                .find();
    }

    /**
     * Only whitespace between.
     *
     * @param source
     *            the source
     * @param previous
     *            the previous
     * @param current
     *            the current
     *
     * @return true, if successful
     */
    private static boolean onlyWhitespaceBetween(final String source, final Comment previous, final Comment current) {
        final var start = previous.getStartPosition() + previous.getLength();
        final var end = current.getStartPosition();
        if (start > end) {
            return false;
        }
        for (var index = start; index < end; index++) {
            if (!Character.isWhitespace(source.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Same comment.
     *
     * @param source
     *            the source
     * @param left
     *            the left
     * @param right
     *            the right
     *
     * @return true, if successful
     */
    private static boolean sameComment(final String source, final Comment left, final Comment right) {
        final var leftStart = left.getStartPosition();
        final var rightStart = right.getStartPosition();
        return DuplicateCommentProcessor.normalize(source.substring(leftStart, leftStart + left.getLength())).equals(
                DuplicateCommentProcessor.normalize(source.substring(rightStart, rightStart + right.getLength())));
    }

    /**
     * Normalize.
     *
     * @param comment
     *            the comment
     *
     * @return the string
     */
    private static String normalize(final String comment) {
        final var body = comment.substring(2, comment.length() - 2);
        final var lines = body.split("\\R", -1);
        final var normalized = new StringBuilder();
        for (final var line : lines) {
            var content = line.strip();
            if (content.startsWith("*")) {
                content = content.substring(1).stripLeading();
            }
            if (!content.isEmpty()) {
                if (!normalized.isEmpty()) {
                    normalized.append(' ');
                }
                normalized.append(content);
            }
        }
        return DuplicateCommentProcessor.WHITESPACE.matcher(normalized).replaceAll(" ").trim();
    }

    /**
     * The Record Range.
     *
     * @param start
     *            the start
     * @param end
     *            the end
     */
    private record Range(int start, int end) {
    }
}
