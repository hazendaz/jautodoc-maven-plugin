/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The Class MarkdownBoundaryTest.
 */
class MarkdownBoundaryTest {

    /**
     * Instantiates a new markdown boundary test.
     */
    MarkdownBoundaryTest() {
    }

    /**
     * Finds comments from either end across line separators.
     */
    @Test
    void findsCommentsFromEitherEndAcrossLineSeparators() {
        for (final var sep : List.of("\n", "\r", "\r\n")) {
            final var text = "\t///One" + sep + "\t/// Two";
            final var source = "class A {" + sep + text + sep + "int i;";
            Assertions.assertEquals(text, MarkdownJavadoc.find(text, 0).text());
            Assertions.assertEquals(text, MarkdownJavadoc.find(source, source.indexOf("int")).text());
            Assertions.assertNull(MarkdownJavadoc.find(sep, sep.length()));
            Assertions.assertNull(MarkdownJavadoc.find(text + sep + sep + "int i;", text.length() + 2 * sep.length()));
        }
    }

    /**
     * Converts multiline and compact comments.
     */
    @Test
    void convertsMultilineAndCompactComments() {
        Assertions.assertEquals("///\n/// First\n///\n/// Second\n///",
                MarkdownJavadoc.fromJavadoc("/**\r\n * First\r\n *\r\n *Second\r\n*/", "", "\n"));
        Assertions.assertEquals("/// Compact", MarkdownJavadoc.fromJavadoc("/**Compact*/", "", "\n"));
        Assertions.assertEquals("/**\n */", MarkdownJavadoc.toJavadoc("///\n///", "", "\n"));
        Assertions.assertEquals("/**\n * Text\n */", MarkdownJavadoc.toJavadoc("///Text\n///", "", "\n"));
        Assertions.assertEquals("/**\n * @return value\n */", MarkdownJavadoc.toJavadoc("/// @return value", "", "\n"));
        final var expected = "/**\n * Summary\n *\n * @return value\n */";
        for (final var gap : List.of("\n", "\n///\n")) {
            Assertions.assertEquals(expected,
                    MarkdownJavadoc.toJavadoc("/// Summary" + gap + "/// @return value", "", "\n"));
        }
    }

    /**
     * Ignores malformed tags without losing valid ones.
     */
    @Test
    void ignoresMalformedTagsWithoutLosingValidOnes() {
        final var source = "/// @param\n/// @param <T\n/// @throws\n/// @exception E\n/// @param x";
        final var tags = List.of("@param ", "@throws ", "@see Example", "@throws E error", "@param x value",
                "@param y other");
        Assertions.assertEquals(
                "/// @param <T\n/// @param x value\n/// @param y other\n/// @param\n/// @exception E error\n/// @throws",
                MarkdownJavadoc.complete(source, "", "", tags, "\n"));
        Assertions.assertEquals("///\n/// @return value",
                MarkdownJavadoc.complete("///", "", "", List.of("@return value"), "\n"));
    }

    /**
     * Keeps inserted tags outside code examples.
     */
    @Test
    void keepsInsertedTagsOutsideCodeExamples() {
        final var tags = List.of("@return value");
        final var open = "/// ~~~\r///\r/// ~~~text\r/// @return example";
        Assertions.assertEquals("/// @return value\r///\r" + open, MarkdownJavadoc.complete(open, "", "", tags, "\r"));
        final var source = "/// ~~\r/// \t\r/// \tcode\r/// @param x\r/// \t@return example\r///";
        Assertions.assertEquals(source + " @return value\r///", MarkdownJavadoc.complete(source, "", "", tags, "\r"));
    }

    /**
     * Retains unrecognized and overlapping tags.
     */
    @Test
    void retainsUnrecognizedAndOverlappingTags() {
        final var text = "/** @param x @return value */";
        Assertions.assertEquals(text,
                BlockTagOrdering.order(text, List.of(4, 13), text.length(), List.of(), "\n", " * "));
        final var invalid = "/// unknown\n/// @param x";
        Assertions.assertEquals(invalid,
                BlockTagOrdering.order(invalid, List.of(4, 16), invalid.length(), List.of(), "\n", "/// "));
    }

    /**
     * Sorts exception aliases and keeps unknown arguments last.
     */
    @Test
    void sortsExceptionAliasesAndKeepsUnknownArgumentsLast() {
        final var text = "/**\t@exception B\r * @throws A\r * @throws\r";
        final var tags = List.of("invalid", "@return", "@param B", "@throws A", "@throws B");
        Assertions.assertEquals("/**\r * @throws A\r * @exception B\r * @throws\r",
                BlockTagOrdering.order(text, List.of(text.indexOf('@'), text.indexOf("@throws"), text.lastIndexOf('@')),
                        text.length(), tags, "\r", " * "));
    }
}
