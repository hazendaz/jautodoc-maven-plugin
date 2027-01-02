/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Source-range operations for Java Markdown documentation comments. */
final class MarkdownJavadoc {

    /** The block tag. */
    private static final Pattern BLOCK_TAG = Pattern.compile("^@([A-Za-z][A-Za-z0-9_-]*)(?:\\s+(.*))?$");

    /** The start offset. */
    private final int startOffset;
    /** The end offset. */
    private final int endOffset;
    /** The indentation. */
    private final String indentation;
    /** The text. */
    private final String text;

    /**
     * Instantiates a new markdown javadoc.
     *
     * @param startOffset
     *            the start offset
     * @param endOffset
     *            the end offset
     * @param indentation
     *            the indentation
     * @param text
     *            the text
     */
    private MarkdownJavadoc(final int startOffset, final int endOffset, final String indentation, final String text) {
        this.startOffset = startOffset;
        this.endOffset = endOffset;
        this.indentation = indentation;
        this.text = text;
    }

    /**
     * Start offset.
     *
     * @return the int
     */
    int startOffset() {
        return this.startOffset;
    }

    /**
     * End offset.
     *
     * @return the int
     */
    int endOffset() {
        return this.endOffset;
    }

    /**
     * Indentation.
     *
     * @return the string
     */
    String indentation() {
        return this.indentation;
    }

    /**
     * Text.
     *
     * @return the string
     */
    String text() {
        return this.text;
    }

    /**
     * Finds the immediately preceding consecutive {@code ///} comment block.
     *
     * @param source
     *            the complete source
     * @param declarationOffset
     *            the start of the declaration
     *
     * @return the documentation comment, or null when none is attached
     */
    static MarkdownJavadoc find(final String source, final int declarationOffset) {
        var lineStart = MarkdownJavadoc.lineStartOffset(source, declarationOffset);
        final var currentLineEnd = MarkdownJavadoc.lineEndOffset(source, lineStart);
        final var currentLine = source.substring(lineStart, currentLineEnd);
        final var currentMarker = MarkdownJavadoc.firstNonWhitespace(currentLine);
        if (currentMarker < currentLine.length() && currentLine.startsWith("///", currentMarker)) {
            var end = currentLineEnd;
            var nextLineStart = MarkdownJavadoc.nextLineStart(source, currentLineEnd);
            while (nextLineStart < source.length()) {
                final var nextLineEnd = MarkdownJavadoc.lineEndOffset(source, nextLineStart);
                final var nextLine = source.substring(nextLineStart, nextLineEnd);
                final var marker = MarkdownJavadoc.firstNonWhitespace(nextLine);
                if (marker >= nextLine.length() || !nextLine.startsWith("///", marker)) {
                    break;
                }
                end = nextLineEnd;
                nextLineStart = MarkdownJavadoc.nextLineStart(source, nextLineEnd);
            }
            return new MarkdownJavadoc(lineStart, end, currentLine.substring(0, currentMarker),
                    source.substring(lineStart, end));
        }

        var commentStart = -1;
        var commentEnd = -1;
        var indentation = "";

        while (lineStart > 0) {
            final var previous = MarkdownJavadoc.previousLine(source, lineStart);
            if (previous == null) {
                break;
            }
            final var line = source.substring(previous.start(), previous.end());
            if (line.isBlank()) {
                break;
            }

            final var firstNonWhitespace = MarkdownJavadoc.firstNonWhitespace(line);
            if (line.startsWith("///", firstNonWhitespace)) {
                commentStart = previous.start();
                if (commentEnd < 0) {
                    commentEnd = previous.end();
                    indentation = line.substring(0, firstNonWhitespace);
                }
                lineStart = previous.start();
                continue;
            }
            if (commentStart >= 0) {
                break;
            }
            return null;
        }

        if (commentStart < 0) {
            return null;
        }
        return new MarkdownJavadoc(commentStart, commentEnd, indentation, source.substring(commentStart, commentEnd));
    }

    /**
     * Completes a Markdown comment without rewriting any existing source line.
     *
     * @param description
     *            the generated description
     * @param requiredTags
     *            the required tags
     * @param lineSeparator
     *            the source line separator
     *
     * @return the completed comment text
     */
    String complete(final String description, final List<String> requiredTags, final String lineSeparator) {
        return MarkdownJavadoc.complete(this.text, this.indentation, description, requiredTags, lineSeparator);
    }

    /**
     * Complete.
     *
     * @param text
     *            the text
     * @param indentation
     *            the indentation
     * @param description
     *            the description
     * @param requiredTags
     *            the required tags
     * @param lineSeparator
     *            the line separator
     *
     * @return the string
     */
    static String complete(final String text, final String indentation, final String description,
            final List<String> requiredTags, final String lineSeparator) {
        var completed = text;
        final var parsed = MarkdownJavadoc.parse(completed);
        if (!parsed.hasDescription() && !description.isEmpty()) {
            final var insertion = parsed.firstTagOffset() >= 0 ? parsed.firstTagOffset()
                    : MarkdownJavadoc.lines(completed).get(0).end();
            final String textToInsert;
            if (parsed.firstTagOffset() >= 0) {
                textToInsert = indentation + "/// " + description + lineSeparator + indentation + "///" + lineSeparator;
            } else {
                textToInsert = lineSeparator + indentation + "/// " + description;
            }
            completed = MarkdownJavadoc.insert(completed, insertion, textToInsert);
        }

        final var afterDescription = MarkdownJavadoc.parse(completed);
        final var missing = MarkdownJavadoc.missingTags(requiredTags, afterDescription);
        if (!missing.isEmpty()) {
            final var lines = MarkdownJavadoc.lines(completed);
            final var insertion = afterDescription.openFenceOffset() >= 0 ? afterDescription.openFenceOffset()
                    : MarkdownJavadoc.tagInsertionOffset(completed, lines);
            final var textToInsert = MarkdownJavadoc.tagInsertion(completed, lines, insertion, missing, indentation,
                    lineSeparator, afterDescription.openFenceOffset() >= 0);
            completed = MarkdownJavadoc.insert(completed, insertion, textToInsert);
        }
        return MarkdownJavadoc.order(completed, indentation, requiredTags, lineSeparator);
    }

    /**
     * Order.
     *
     * @param text
     *            the text
     * @param indentation
     *            the indentation
     * @param requiredTags
     *            the required tags
     * @param lineSeparator
     *            the line separator
     *
     * @return the string
     */
    static String order(final String text, final String indentation, final List<String> requiredTags,
            final String lineSeparator) {
        final var parsed = MarkdownJavadoc.parse(text);
        final var lines = MarkdownJavadoc.lines(text);
        final var end = parsed.openFenceOffset() >= 0 ? parsed.openFenceOffset()
                : MarkdownJavadoc.tagInsertionOffset(text, lines);
        return BlockTagOrdering.order(text, parsed.tagOffsets(), end, requiredTags, lineSeparator,
                indentation + "/// ");
    }

    /**
     * Converts a traditional Javadoc comment to Markdown comment lines.
     *
     * @param javadoc
     *            the traditional comment text
     * @param indentation
     *            the declaration indentation
     * @param lineSeparator
     *            the source line separator
     *
     * @return the Markdown comment text
     */
    static String fromJavadoc(final String javadoc, final String indentation, final String lineSeparator) {
        final var inner = javadoc.substring(3, javadoc.length() - 2);
        final var lines = MarkdownJavadoc.lines(inner);
        final var converted = new ArrayList<String>(lines.size());
        for (final var line : lines) {
            var content = line.text();
            final var first = MarkdownJavadoc.firstNonWhitespace(content);
            if (first < content.length() && content.charAt(first) == '*') {
                content = content.substring(first + 1);
                if (content.startsWith(" ")) {
                    content = content.substring(1);
                }
            } else if (converted.isEmpty() && content.startsWith(" ")) {
                content = content.substring(1);
            }
            if (converted.isEmpty()) {
                content = MarkdownJavadoc.stripOneTrailingSpace(content);
            }
            converted.add(indentation + "///" + (content.isEmpty() ? "" : " " + content));
        }
        return String.join(lineSeparator, converted);
    }

    /**
     * Converts Markdown comment lines to a traditional Javadoc comment.
     *
     * @param markdown
     *            the Markdown comment text
     * @param indentation
     *            the declaration indentation
     * @param lineSeparator
     *            the source line separator
     *
     * @return the traditional comment text
     */
    static String toJavadoc(final String markdown, final String indentation, final String lineSeparator) {
        final var lines = MarkdownJavadoc.lines(markdown);
        final var content = lines.stream().map(line -> MarkdownJavadoc.content(line.text())).toList();
        var firstContent = 0;
        var lastContent = content.size() - 1;
        while (firstContent <= lastContent && content.get(firstContent).isBlank()) {
            firstContent++;
        }
        while (lastContent >= firstContent && content.get(lastContent).isBlank()) {
            lastContent--;
        }
        final var parsed = MarkdownJavadoc.parse(markdown);
        var firstTagLine = -1;
        for (var i = 0; i < lines.size(); i++) {
            if (lines.get(i).start() == parsed.firstTagOffset()) {
                firstTagLine = i;
                break;
            }
        }
        final var converted = new ArrayList<String>(lines.size() + 2);
        converted.add(indentation + "/**");
        for (var i = firstContent; i <= lastContent; i++) {
            if (i == firstTagLine && i > firstContent && !content.get(i - 1).isBlank()
                    && MarkdownJavadoc.blockTag(content.get(i - 1).stripLeading()) == null) {
                converted.add(indentation + " *");
            }
            final var lineContent = content.get(i);
            converted.add(indentation + " *" + (lineContent.isEmpty() ? "" : " " + lineContent));
        }
        converted.add(indentation + " */");
        return String.join(lineSeparator, converted);
    }

    /**
     * Parse.
     *
     * @param comment
     *            the comment
     *
     * @return the parsed
     */
    private static Parsed parse(final String comment) {
        final var lines = MarkdownJavadoc.lines(comment);
        final Set<String> params = new HashSet<>();
        final Set<String> throwsTags = new HashSet<>();
        var hasReturn = false;
        var firstTagOffset = -1;
        var openFenceOffset = -1;
        var fenceChar = '\0';
        var fenceLength = 0;
        var hasDescription = false;
        final List<Integer> tagOffsets = new ArrayList<>();

        for (final var line : lines) {
            final var content = MarkdownJavadoc.content(line.text());
            final var trimmed = content.stripLeading();
            if (fenceChar != '\0') {
                if (MarkdownJavadoc.isFence(trimmed, fenceChar, fenceLength)) {
                    fenceChar = '\0';
                    fenceLength = 0;
                    openFenceOffset = -1;
                }
                continue;
            }

            if (MarkdownJavadoc.indentationWidth(content) >= 4) {
                if (firstTagOffset < 0 && !trimmed.isBlank()) {
                    hasDescription = true;
                }
                continue;
            }

            final var tag = MarkdownJavadoc.blockTag(trimmed);
            if (tag != null) {
                tagOffsets.add(line.end() - trimmed.length());
                if (firstTagOffset < 0) {
                    firstTagOffset = line.start();
                }
                switch (tag.name()) {
                    case "param" -> {
                        final var name = MarkdownJavadoc.parameterName(tag.argument());
                        if (name != null) {
                            params.add(name);
                        }
                    }
                    case "return" -> hasReturn = true;
                    case "throws", "exception" -> {
                        final var name = MarkdownJavadoc.firstWord(tag.argument());
                        if (name != null) {
                            throwsTags.add(name);
                        }
                    }
                }
                continue;
            }

            final var fence = MarkdownJavadoc.fence(trimmed);
            if (fence != null) {
                fenceChar = fence.character();
                fenceLength = fence.length();
                openFenceOffset = line.start();
                if (firstTagOffset < 0) {
                    hasDescription = true;
                }
                continue;
            }
            if (firstTagOffset < 0 && !trimmed.isBlank()) {
                hasDescription = true;
            }
        }
        return new Parsed(params, throwsTags, hasReturn, hasDescription, firstTagOffset, openFenceOffset, tagOffsets);
    }

    /**
     * Missing tags.
     *
     * @param requiredTags
     *            the required tags
     * @param parsed
     *            the parsed
     *
     * @return the list
     */
    private static List<String> missingTags(final List<String> requiredTags, final Parsed parsed) {
        final var missing = new ArrayList<String>();
        for (final var tag : requiredTags) {
            if (tag.startsWith("@param ")) {
                final var name = MarkdownJavadoc.parameterName(tag.substring(7));
                if (name != null && !parsed.params().contains(name)) {
                    missing.add(tag);
                }
            } else if (tag.startsWith("@throws ")) {
                final var name = MarkdownJavadoc.firstWord(tag.substring(8));
                if (name != null && parsed.throwsTags().stream()
                        .noneMatch(existing -> BlockTagOrdering.matchesException(name, existing, requiredTags))) {
                    missing.add(tag);
                }
            } else if (tag.startsWith("@return ") && !parsed.hasReturn()) {
                missing.add(tag);
            }
        }
        return missing;
    }

    /**
     * Tag insertion.
     *
     * @param comment
     *            the comment
     * @param lines
     *            the lines
     * @param insertion
     *            the insertion
     * @param tags
     *            the tags
     * @param indentation
     *            the indentation
     * @param lineSeparator
     *            the line separator
     * @param beforeFence
     *            the before fence
     *
     * @return the string
     */
    private static String tagInsertion(final String comment, final List<Line> lines, final int insertion,
            final List<String> tags, final String indentation, final String lineSeparator, final boolean beforeFence) {
        final var previousLine = MarkdownJavadoc.lineBefore(lines, insertion);
        final var previousContent = previousLine == null ? "" : MarkdownJavadoc.content(previousLine.text()).trim();
        final var previousTag = MarkdownJavadoc.blockTag(previousContent) != null;
        final var atLineStart = insertion < comment.length()
                && (insertion == 0 || comment.charAt(insertion - 1) == '\n' || comment.charAt(insertion - 1) == '\r');
        final var builder = new StringBuilder();
        if (!atLineStart) {
            builder.append(lineSeparator);
        }
        if (!previousContent.isEmpty() && !previousTag) {
            builder.append(indentation).append("///").append(lineSeparator);
        }
        for (final var tag : tags) {
            builder.append(indentation).append("/// ").append(tag).append(lineSeparator);
        }
        if (beforeFence) {
            builder.append(indentation).append("///").append(lineSeparator);
        } else if (insertion == comment.length()) {
            builder.setLength(builder.length() - lineSeparator.length());
        }
        return builder.toString();
    }

    /**
     * Tag insertion offset.
     *
     * @param comment
     *            the comment
     * @param lines
     *            the lines
     *
     * @return the int
     */
    private static int tagInsertionOffset(final String comment, final List<Line> lines) {
        for (var i = lines.size() - 1; i >= 0; i--) {
            if (!MarkdownJavadoc.content(lines.get(i).text()).isBlank()) {
                return i + 1 < lines.size() ? lines.get(i + 1).start() : comment.length();
            }
        }
        return comment.length();
    }

    /**
     * Lines.
     *
     * @param text
     *            the text
     *
     * @return the list
     */
    private static List<Line> lines(final String text) {
        final var result = new ArrayList<Line>();
        var start = 0;
        for (var i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n' || text.charAt(i) == '\r') {
                result.add(new Line(start, i, text.substring(start, i)));
                if (text.charAt(i) == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                start = i + 1;
            }
        }
        result.add(new Line(start, text.length(), text.substring(start)));
        return result;
    }

    /**
     * Content.
     *
     * @param line
     *            the line
     *
     * @return the string
     */
    private static String content(final String line) {
        final var start = MarkdownJavadoc.firstNonWhitespace(line);
        if (!line.startsWith("///", start)) {
            return "";
        }
        var contentStart = start + 3;
        if (contentStart < line.length() && line.charAt(contentStart) == ' ') {
            contentStart++;
        }
        return line.substring(contentStart);
    }

    /**
     * Block tag.
     *
     * @param text
     *            the text
     *
     * @return the tag
     */
    private static Tag blockTag(final String text) {
        final Matcher matcher = MarkdownJavadoc.BLOCK_TAG.matcher(text);
        return matcher.matches() ? new Tag(matcher.group(1), matcher.group(2)) : null;
    }

    /**
     * Parameter name.
     *
     * @param argument
     *            the argument
     *
     * @return the string
     */
    private static String parameterName(final String argument) {
        if (argument == null || argument.isBlank()) {
            return null;
        }
        final var value = argument.stripLeading();
        if (value.startsWith("<")) {
            final var end = value.indexOf('>');
            return end < 0 ? null : value.substring(0, end + 1).replaceAll("\\s", "");
        }
        return MarkdownJavadoc.firstWord(value);
    }

    /**
     * First word.
     *
     * @param text
     *            the text
     *
     * @return the string
     */
    private static String firstWord(final String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        final var value = text.stripLeading();
        var end = 0;
        while (end < value.length() && !Character.isWhitespace(value.charAt(end))) {
            end++;
        }
        return value.substring(0, end);
    }

    /**
     * Fence.
     *
     * @param text
     *            the text
     *
     * @return the fence
     */
    private static Fence fence(final String text) {
        if (text.startsWith("```") || text.startsWith("~~~")) {
            final var character = text.charAt(0);
            var length = 1;
            while (length < text.length() && text.charAt(length) == character) {
                length++;
            }
            return new Fence(character, length);
        }
        return null;
    }

    /**
     * Is fence.
     *
     * @param text
     *            the text
     * @param character
     *            the character
     * @param minimumLength
     *            the minimum length
     *
     * @return true, if successful
     */
    private static boolean isFence(final String text, final char character, final int minimumLength) {
        if (text.isEmpty() || text.charAt(0) != character) {
            return false;
        }
        var length = 0;
        while (length < text.length() && text.charAt(length) == character) {
            length++;
        }
        if (length < minimumLength) {
            return false;
        }
        for (var i = length; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Line before.
     *
     * @param lines
     *            the lines
     * @param offset
     *            the offset
     *
     * @return the line
     */
    private static Line lineBefore(final List<Line> lines, final int offset) {
        for (var i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).end() <= offset) {
                return lines.get(i);
            }
        }
        return null;
    }

    /**
     * First non whitespace.
     *
     * @param value
     *            the value
     *
     * @return the int
     */
    private static int firstNonWhitespace(final String value) {
        var index = 0;
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
    }

    /**
     * Indentation width.
     *
     * @param value
     *            the value
     *
     * @return the int
     */
    private static int indentationWidth(final String value) {
        var width = 0;
        for (var i = 0; i < value.length(); i++) {
            if (value.charAt(i) == ' ') {
                width++;
            } else if (value.charAt(i) == '\t') {
                width += 4 - width % 4;
            } else {
                break;
            }
        }
        return width;
    }

    /**
     * Strip one trailing space.
     *
     * @param value
     *            the value
     *
     * @return the string
     */
    private static String stripOneTrailingSpace(final String value) {
        return value.endsWith(" ") ? value.substring(0, value.length() - 1) : value;
    }

    /**
     * Insert.
     *
     * @param source
     *            the source
     * @param offset
     *            the offset
     * @param insertion
     *            the insertion
     *
     * @return the string
     */
    private static String insert(final String source, final int offset, final String insertion) {
        return source.substring(0, offset) + insertion + source.substring(offset);
    }

    /**
     * Line start offset.
     *
     * @param source
     *            the source
     * @param offset
     *            the offset
     *
     * @return the int
     */
    private static int lineStartOffset(final String source, final int offset) {
        var index = offset - 1;
        while (index >= 0 && source.charAt(index) != '\n' && source.charAt(index) != '\r') {
            index--;
        }
        return index + 1;
    }

    /**
     * Line end offset.
     *
     * @param source
     *            the source
     * @param start
     *            the start
     *
     * @return the int
     */
    private static int lineEndOffset(final String source, final int start) {
        var index = start;
        while (index < source.length() && source.charAt(index) != '\n' && source.charAt(index) != '\r') {
            index++;
        }
        return index;
    }

    /**
     * Next line start.
     *
     * @param source
     *            the source
     * @param lineEnd
     *            the line end
     *
     * @return the int
     */
    private static int nextLineStart(final String source, final int lineEnd) {
        if (lineEnd >= source.length()) {
            return source.length();
        }
        var next = lineEnd + 1;
        if (source.charAt(lineEnd) == '\r' && next < source.length() && source.charAt(next) == '\n') {
            next++;
        }
        return next;
    }

    /**
     * Previous line.
     *
     * @param source
     *            the source
     * @param lineStart
     *            the line start
     *
     * @return the previous line
     */
    private static PreviousLine previousLine(final String source, final int lineStart) {
        var end = lineStart - 1;
        if (source.charAt(end) == '\n' && end > 0 && source.charAt(end - 1) == '\r') {
            end--;
        }
        end--;
        if (end < 0) {
            return null;
        }
        var start = end;
        while (start >= 0 && source.charAt(start) != '\n' && source.charAt(start) != '\r') {
            start--;
        }
        return new PreviousLine(start + 1, end + 1);
    }

    /**
     * The Record Line.
     *
     * @param start
     *            the start
     * @param end
     *            the end
     * @param text
     *            the text
     */
    private record Line(int start, int end, String text) {
    }

    /**
     * The Record PreviousLine.
     *
     * @param start
     *            the start
     * @param end
     *            the end
     */
    private record PreviousLine(int start, int end) {
    }

    /**
     * The Record Tag.
     *
     * @param name
     *            the name
     * @param argument
     *            the argument
     */
    private record Tag(String name, String argument) {
    }

    /**
     * The Record Fence.
     *
     * @param character
     *            the character
     * @param length
     *            the length
     */
    private record Fence(char character, int length) {
    }

    /**
     * The Record Parsed.
     *
     * @param params
     *            the params
     * @param throwsTags
     *            the throws tags
     * @param hasReturn
     *            the has return
     * @param hasDescription
     *            the has description
     * @param firstTagOffset
     *            the first tag offset
     * @param openFenceOffset
     *            the open fence offset
     * @param tagOffsets
     *            the tag offsets
     */
    private record Parsed(Set<String> params, Set<String> throwsTags, boolean hasReturn, boolean hasDescription,
            int firstTagOffset, int openFenceOffset, List<Integer> tagOffsets) {
    }

    /**
     * Return block tag offsets outside examples and fenced code.
     *
     * @param text
     *            Markdown comment
     *
     * @return relative tag offsets
     */
    static List<Integer> tagOffsets(final String text) {
        return parse(text).tagOffsets();
    }
}
