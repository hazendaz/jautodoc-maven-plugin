/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** Orders source ranges, retaining each tag's original text and continuation lines. */
final class BlockTagOrdering {

    /** The tag. */
    private static final Pattern TAG = Pattern.compile(
            "@([\\w-]+)(?:\\s+(<\\s*\\p{javaJavaIdentifierStart}" + "\\p{javaJavaIdentifierPart}*\\s*>|[^\\s]+))?");

    /**
     * Instantiates a new block tag ordering.
     */
    private BlockTagOrdering() {
    }

    /**
     * Order.
     *
     * @param text
     *            the text
     * @param starts
     *            the starts
     * @param end
     *            the end
     * @param required
     *            the required
     * @param lineSeparator
     *            the line separator
     * @param marker
     *            the marker
     *
     * @return the string
     */
    static String order(final String text, final List<Integer> starts, final int end, final List<String> required,
            final String lineSeparator, final String marker) {
        if (starts.size() < 2) {
            return text;
        }
        final var tags = new ArrayList<Entry>();
        final var firstLineStart = lineStart(text, starts.get(0));
        final var firstPrefix = text.substring(firstLineStart, starts.get(0));
        final var openingLine = firstPrefix.stripLeading().startsWith("/**");
        final var firstStart = openingLine ? starts.get(0) : firstLineStart;
        for (var i = 0; i < starts.size(); i++) {
            final var start = i == 0 ? firstStart : lineStart(text, starts.get(i));
            final var next = i + 1 < starts.size() ? lineStart(text, starts.get(i + 1)) : end;
            if (next < starts.get(i) || start > starts.get(i)) {
                return text;
            }
            final var matcher = TAG.matcher(text.substring(starts.get(i), next));
            if (!matcher.lookingAt()) {
                return text;
            }
            var chunk = text.substring(start, next);
            if (openingLine && i == 0) {
                chunk = marker + chunk;
            }
            final var name = matcher.group(1);
            final var argument = matcher.group(2) == null ? "" : matcher.group(2).replaceAll("\\s", "");
            tags.add(new Entry(name, argument, chunk));
        }
        final var sorted = new ArrayList<>(tags);
        sorted.sort(Comparator.comparingInt(BlockTagOrdering::group)
                .thenComparingInt(tag -> declarationIndex(tag, required)));
        if (sorted.equals(tags)) {
            return text;
        }
        final var endsWithNewline = end > firstStart && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r');
        final var result = new StringBuilder();
        if (openingLine) {
            result.append(text, 0, starts.get(0)).append(lineSeparator);
            // Do not retain whitespace between the opening delimiter and the first tag.
            final var openingEnd = result.length() - lineSeparator.length();
            var trimmedEnd = openingEnd;
            while (trimmedEnd > 0 && (result.charAt(trimmedEnd - 1) == ' ' || result.charAt(trimmedEnd - 1) == '\t')) {
                trimmedEnd--;
            }
            result.delete(trimmedEnd, openingEnd);
        } else {
            result.append(text, 0, firstStart);
        }
        for (final var tag : sorted) {
            result.append(tag.text());
            if (!tag.text().endsWith("\n") && !tag.text().endsWith("\r")) {
                result.append(lineSeparator);
            }
        }
        if (!endsWithNewline) {
            result.setLength(result.length() - lineSeparator.length());
        }
        return result.append(text.substring(end)).toString();
    }

    /**
     * Group.
     *
     * @param tag
     *            the tag
     *
     * @return the int
     */
    private static int group(final Entry tag) {
        return switch (tag.name()) {
            case "param" -> tag.argument().startsWith("<") ? 0 : 1;
            case "return" -> 2;
            case "throws", "exception" -> 3;
            case "see" -> 4;
            case "since" -> 5;
            case "deprecated" -> 6;
            default -> 7;
        };
    }

    /**
     * Declaration index.
     *
     * @param tag
     *            the tag
     * @param required
     *            the required
     *
     * @return the int
     */
    private static int declarationIndex(final Entry tag, final List<String> required) {
        if (!tag.name().equals("param") && !tag.name().equals("throws") && !tag.name().equals("exception")) {
            return 0;
        }
        for (var i = 0; i < required.size(); i++) {
            final var matcher = TAG.matcher(required.get(i));
            if (matcher.lookingAt() && matcher.group(2) != null
                    && matcher.group(2).replaceAll("\\s", "").equals(tag.argument())
                    && (matcher.group(1).equals(tag.name())
                            || (matcher.group(1).equals("throws") && tag.name().equals("exception")))) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    /**
     * Line start.
     *
     * @param text
     *            the text
     * @param offset
     *            the offset
     *
     * @return the int
     */
    private static int lineStart(final String text, final int offset) {
        var index = offset;
        while (index > 0 && text.charAt(index - 1) != '\n' && text.charAt(index - 1) != '\r') {
            index--;
        }
        return index;
    }

    /**
     * The Record Entry.
     *
     * @param name
     *            the name
     * @param argument
     *            the argument
     * @param text
     *            the text
     */
    private record Entry(String name, String argument, String text) {
    }
}
