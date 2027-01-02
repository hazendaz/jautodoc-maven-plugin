/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The Class CommentTextGeneratorTest.
 */
class CommentTextGeneratorTest {

    /** The generator. */
    private final CommentTextGenerator generator = new CommentTextGenerator();

    /**
     * Instantiates a new comment text generator test.
     */
    CommentTextGeneratorTest() {
    }

    /**
     * Requires capitalized properties and correct arity.
     */
    @Test
    void requiresCapitalizedPropertiesAndCorrectArity() {
        for (final var name : new String[] { "get", "is", "getaway", "issue" }) {
            Assertions.assertFalse(generator.isGetter(name, 0), name);
        }
        for (final var name : new String[] { "set", "settle", "reset" }) {
            Assertions.assertFalse(generator.isSetter(name, 1), name);
        }
        Assertions.assertFalse(generator.isGetter("isReady", 1));
        Assertions.assertFalse(generator.isSetter("setReady", 0));
        Assertions.assertTrue(generator.isGetter("isReady", 0));
        Assertions.assertTrue(generator.isSetter("setReady", 1));
    }

    /**
     * Falls back to method name when there is no property.
     */
    @Test
    void fallsBackToMethodNameWhenThereIsNoProperty() {
        Assertions.assertNull(generator.getFieldFromGetter("get"));
        Assertions.assertNull(generator.getFieldFromGetter("is"));
        Assertions.assertNull(generator.getFieldFromSetter("set"));
        Assertions.assertEquals("Checks if is is.", generator.generateGetterComment("is"));
        Assertions.assertEquals("Gets the read count.", generator.generateGetterComment("readCount"));
        Assertions.assertEquals("Sets the write count.", generator.generateSetterComment("writeCount"));
    }

    /**
     * Handles empty names trailing separators and acronyms.
     */
    @Test
    void handlesEmptyNamesTrailingSeparatorsAndAcronyms() {
        Assertions.assertEquals("", generator.splitCamelCaseLower(null));
        Assertions.assertEquals(".", generator.generateMethodComment(""));
        Assertions.assertEquals("parse xml", generator.splitCamelCaseLower("parse$XML_"));
        Assertions.assertEquals("user id", generator.splitCamelCaseLower("userID"));
        Assertions.assertEquals("the list", generator.generateReturnComment("List<String>"));
        Assertions.assertEquals("true, if successful", generator.generateReturnComment("Boolean"));
        Assertions.assertEquals("the io exception", generator.generateThrowsComment("java.io.IOException"));
    }
}
