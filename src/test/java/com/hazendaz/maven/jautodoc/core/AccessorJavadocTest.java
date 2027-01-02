/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Tests accessor descriptions derived from field documentation.
 */
class AccessorJavadocTest {

    /**
     * Instantiates a new accessor javadoc test.
     */
    AccessorJavadocTest() {
    }

    /**
     * Accessor configuration.
     *
     * @return the jautodoc configuration
     */
    private static JautodocConfiguration accessorConfiguration() {
        final var config = new JautodocConfiguration();
        config.setGetterSetterFromField(true);
        config.setCommentFields(false);
        config.setCommentTypes(false);
        return config;
    }

    /**
     * Shares field description across fragments without copying tags.
     */
    @Test
    void sharesFieldDescriptionAcrossFragmentsWithoutCopyingTags() {
        final var source = """
                class Range {
                    /**
                     * Boundary in
                     * milliseconds. Inclusive.
                     * @since 2
                     */
                    int start, end;
                    int getStart() { return start; }
                    void setEnd(int value) { end = value; }
                }
                """;
        final var config = accessorConfiguration();
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        Assertions.assertTrue(result.contains("Gets the boundary in milliseconds. Inclusive."));
        Assertions.assertTrue(result.contains("Sets the boundary in milliseconds. Inclusive."));
        Assertions.assertEquals(result.indexOf("@since"), result.lastIndexOf("@since"));
        Assertions.assertEquals(result, engine.processSource(result));

        config.setGetterSetterFromFieldFirst(true);
        final var abbreviated = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertTrue(abbreviated.contains("Gets the boundary in milliseconds."));
        Assertions.assertTrue(abbreviated.contains("Sets the boundary in milliseconds."));
        Assertions.assertEquals(abbreviated.indexOf("Inclusive."), abbreviated.lastIndexOf("Inclusive."));
    }

    /**
     * Reads markdown fields during conversion and falls back for undocumented fields.
     */
    @Test
    void readsMarkdownFieldsDuringConversionAndFallsBackForUndocumentedFields() {
        final var config = accessorConfiguration();
        config.setSwitchDocStyle(true);
        config.setGetterSetterFromFieldFirst(true);
        final var result = new StandaloneJautodocEngine(config).processSource("""
                class Options {
                    /// Active
                    /// status
                    /// @since 3
                    boolean enabled;
                    int retryCount;
                    boolean isEnabled() { return enabled; }
                    void setEnabled(boolean flag) { enabled = flag; }
                    int getRetryCount() { return retryCount; }
                    void setRetryCount(int count) { retryCount = count; }
                }
                """);
        Assertions.assertTrue(result.contains("Gets the active status"), result);
        Assertions.assertTrue(result.contains("Sets the active status"), result);
        Assertions.assertTrue(result.contains("Gets the retry count."), result);
        Assertions.assertTrue(result.contains("Sets the retry count."), result);
    }

    /**
     * Protects only accessors when replacing mixed comment styles.
     */
    @Test
    void protectsOnlyAccessorsWhenReplacingMixedCommentStyles() {
        final var source = """
                class Options {
                    /** Current limit. */
                    int limit;
                    /** Custom reader. */
                    int getLimit() { return limit; }
                    /// Custom writer.
                    void setLimit(int value) { limit = value; }
                    /// Old summary.
                    void reset() {}
                    /** Old description. */
                    void clear() {}
                }
                """;
        final var config = accessorConfiguration();
        config.setJavaLanguageLevel(23);
        config.setMode(JautodocMode.REPLACE);
        config.setGetterSetterFromFieldReplace(false);
        final var preserved = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertTrue(preserved.contains("/** Custom reader. */"));
        Assertions.assertTrue(preserved.contains("/// Custom writer."));
        Assertions.assertTrue(preserved.contains("/// Reset."), preserved);
        Assertions.assertFalse(preserved.contains("Old description."));

        config.setGetterSetterFromFieldReplace(true);
        config.setSwitchDocStyle(true);
        final var converted = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertFalse(converted.contains("///"), converted);
        Assertions.assertFalse(converted.contains("Custom"));
        Assertions.assertTrue(converted.contains("Gets the current limit."));
        Assertions.assertTrue(converted.contains("Sets the current limit."));
    }

    /**
     * Splits identifier separators in todo comments.
     */
    @Test
    void splitsIdentifierSeparatorsInTodoComments() {
        final var config = new JautodocConfiguration();
        config.setAddTodoForAutodoc(true);
        final var result = new StandaloneJautodocEngine(config).processSource("""
                enum State {
                    IN_PROGRESS;
                    int _$retry__count;
                    int $$;
                }
                """);
        Assertions.assertTrue(result.contains("TODO The in progress."), result);
        Assertions.assertTrue(result.contains("TODO The retry count."), result);
        Assertions.assertTrue(result.contains("TODO The $$."), result);
    }

    /**
     * Filters annotation members by accessor name.
     */
    @Test
    void filtersAnnotationMembersByAccessorName() {
        final var source = """
                @interface Settings {
                    int getLimit();
                    String value();
                }
                """;
        final var config = accessorConfiguration();
        config.setGetterSetterOnly(true);
        config.setAddTodoForAutodoc(true);
        final var getters = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertTrue(getters.contains("TODO Gets the limit."), getters);
        Assertions.assertTrue(getters.contains("@return the limit"), getters);
        Assertions.assertFalse(getters.contains("TODO Value."));

        config.setGetterSetterOnly(false);
        config.setExcludeGetterSetter(true);
        final var others = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertTrue(others.contains("TODO Value."), others);
        Assertions.assertFalse(others.contains("Gets the limit."));
    }
}
