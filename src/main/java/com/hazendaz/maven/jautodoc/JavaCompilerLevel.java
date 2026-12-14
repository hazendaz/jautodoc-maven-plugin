/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc;

import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves the Java level declared by the standard Maven Compiler Plugin properties. */
final class JavaCompilerLevel {

    /** The property reference. */
    private static final Pattern PROPERTY_REFERENCE = Pattern.compile("\\$\\{([^}]+)}");
    /** The java version. */
    private static final Pattern JAVA_VERSION = Pattern
            .compile("^(?:1\\.)?(\\d+)(?:[-+._][A-Za-z0-9][A-Za-z0-9.+_-]*)?$");

    /**
     * Instantiates a new java compiler level.
     */
    private JavaCompilerLevel() {
    }

    /**
     * Determine.
     *
     * @param properties
     *            the properties
     *
     * @return the int
     */
    static int determine(final Properties properties) {
        final var mainLevel = JavaCompilerLevel.compilationLevel(properties, "maven.compiler.release",
                "maven.compiler.source", "maven.compiler.target", 8);
        final var testLevel = JavaCompilerLevel.compilationLevel(properties, "maven.compiler.testRelease",
                "maven.compiler.testSource", "maven.compiler.testTarget", mainLevel);
        return Math.min(mainLevel, testLevel);
    }

    /**
     * Compilation level.
     *
     * @param properties
     *            the properties
     * @param releaseProperty
     *            the release property
     * @param sourceProperty
     *            the source property
     * @param targetProperty
     *            the target property
     * @param defaultLevel
     *            the default level
     *
     * @return the int
     */
    private static int compilationLevel(final Properties properties, final String releaseProperty,
            final String sourceProperty, final String targetProperty, final int defaultLevel) {
        final var release = JavaCompilerLevel.setting(properties, releaseProperty);
        if (release != null) {
            return JavaCompilerLevel.parseVersion(release, releaseProperty);
        }

        final var source = JavaCompilerLevel.setting(properties, sourceProperty);
        final var target = JavaCompilerLevel.setting(properties, targetProperty);
        if (source == null && target == null) {
            return defaultLevel;
        }
        final var sourceLevel = source == null ? 8 : JavaCompilerLevel.parseVersion(source, sourceProperty);
        final var targetLevel = target == null ? 8 : JavaCompilerLevel.parseVersion(target, targetProperty);
        return Math.min(sourceLevel, targetLevel);
    }

    /**
     * Setting.
     *
     * @param properties
     *            the properties
     * @param name
     *            the name
     *
     * @return the string
     */
    private static String setting(final Properties properties, final String name) {
        final var value = properties.getProperty(name);
        return value == null ? null : JavaCompilerLevel.resolve(value, name, properties);
    }

    /**
     * Resolve.
     *
     * @param value
     *            the value
     * @param setting
     *            the setting
     * @param properties
     *            the properties
     *
     * @return the string
     */
    private static String resolve(String value, final String setting, final Properties properties) {
        for (var depth = 0; depth < 10; depth++) {
            final Matcher matcher = JavaCompilerLevel.PROPERTY_REFERENCE.matcher(value);
            if (!matcher.find()) {
                return value.trim();
            }
            final var resolved = new StringBuilder();
            do {
                final var propertyName = matcher.group(1);
                final var propertyValue = properties.getProperty(propertyName);
                if (propertyValue == null) {
                    throw new IllegalArgumentException(
                            "Unable to resolve Maven property ${" + propertyName + "} referenced by " + setting);
                }
                matcher.appendReplacement(resolved, Matcher.quoteReplacement(propertyValue));
            } while (matcher.find());
            matcher.appendTail(resolved);
            value = resolved.toString();
        }
        throw new IllegalArgumentException(
                "Unable to resolve Maven property expressions in " + setting + ": " + value.trim());
    }

    /**
     * Parse version.
     *
     * @param value
     *            the value
     * @param setting
     *            the setting
     *
     * @return the int
     */
    private static int parseVersion(final String value, final String setting) {
        final var matcher = JavaCompilerLevel.JAVA_VERSION.matcher(value.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "Unable to determine Java language level from " + setting + ": " + value);
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (final NumberFormatException e) {
            throw new IllegalArgumentException("Unable to determine Java language level from " + setting + ": " + value,
                    e);
        }
    }
}
