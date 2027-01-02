/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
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
        if (starts.isEmpty()) {
            return text;
        }
        final var descriptions = descriptions(required);
        final var completed = new StringBuilder();
        final var tags = new ArrayList<Entry>();
        final var firstLineStart = lineStart(text, starts.get(0));
        final var firstPrefix = text.substring(firstLineStart, starts.get(0));
        final var openingLine = firstPrefix.stripLeading().startsWith("/**");
        final var firstStart = openingLine ? starts.get(0) : firstLineStart;
        for (var i = 0; i < starts.size(); i++) {
            final var start = i == 0 ? firstStart : lineStart(text, starts.get(i));
            final var next = i + 1 < starts.size() ? lineStart(text, starts.get(i + 1)) : end;
            if (next <= starts.get(i)) {
                return text;
            }
            final var matcher = TAG.matcher(text.substring(starts.get(i), next));
            if (!matcher.lookingAt()) {
                return text;
            }
            // Only parser-identified block tags qualify. A continuation or inline link counts as content.
            final int offset = starts.get(i);
            final var body = text.substring(offset, next);
            final var key = body.replaceAll("(?m)^\\h*(?:\\*|///)\\h*", "").stripTrailing()
                    .replaceFirst("^@exception\\b", "@throws").replaceAll("\\s+", " ")
                    .replaceAll("<\\s*([^<>\\s]+)\\s*>", "<$1>");
            final var description = description(key, descriptions, required);
            var chunk = text.substring(start, next);
            if (description != null) {
                final int insertion = offset - start + body.lines().findFirst().orElseThrow().stripTrailing().length();
                chunk = new StringBuilder(chunk).insert(insertion, description).toString();
            }
            completed.append(chunk);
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
            return text.substring(0, firstStart) + completed + text.substring(end);
        }
        final var endsWithNewline = (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r');
        final var result = new StringBuilder();
        if (openingLine) {
            result.append(text.substring(0, starts.get(0)).stripTrailing()).append(lineSeparator);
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
                    && (matcher.group(2).replaceAll("\\s", "").equals(tag.argument())
                            || "throws".equals(matcher.group(1))
                                    && matchesException(matcher.group(2), tag.argument(), required))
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

    /**
     * Indexes generated descriptions for completing existing tags.
     *
     * @param required
     *            tags generated from the declaration
     *
     * @return description suffixes keyed by tag and, where applicable, argument
     */
    private static java.util.Map<String, String> descriptions(final List<String> required) {
        final var result = new java.util.HashMap<String, String>();
        for (final var line : required) {
            final var split = line.startsWith("@return ") ? 7 : line.indexOf(' ', line.indexOf(' ') + 1);
            if (split > 0 && !line.substring(split).isBlank()) {
                result.put(line.substring(0, split), line.substring(split));
            }
        }
        return result;
    }

    /**
     * Match abbreviated names only when a single declared exception can have that spelling.
     *
     * @param declared
     *            declared exception
     * @param documented
     *            exception name in the comment
     * @param required
     *            generated tags
     *
     * @return whether both names match
     */
    static boolean matchesException(final String declared, final String documented, final List<String> required) {
        if (declared.equals(documented)) {
            return true;
        }
        final var simple = declared.substring(declared.lastIndexOf('.') + 1);
        if (!((declared.equals(simple) && documented.endsWith("." + simple)) || documented.equals(simple))) {
            return false;
        }
        return required.stream().filter(line -> line.startsWith("@throws ")).map(line -> line.split(" ", 3)[1])
                .filter(name -> name.equals(simple) || name.endsWith("." + simple)).count() == 1;
    }

    /**
     * Look up a missing description without rewriting the user's exception spelling.
     *
     * @param key
     *            tag and argument
     * @param descriptions
     *            generated descriptions
     * @param required
     *            generated tags
     *
     * @return matching description or null
     */
    private static String description(final String key, final java.util.Map<String, String> descriptions,
            final List<String> required) {
        if (key.startsWith("@throws ") && key.indexOf(' ', 8) < 0) {
            for (final var item : descriptions.entrySet()) {
                if (item.getKey().startsWith("@throws ")
                        && matchesException(item.getKey().substring(8), key.substring(8), required)) {
                    return item.getValue();
                }
            }
        }
        return descriptions.get(key);
    }
}
