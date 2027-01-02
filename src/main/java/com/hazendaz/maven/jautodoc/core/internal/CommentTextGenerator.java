/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Generates Javadoc description strings from Java element names using Eclipse JAutodoc-compatible camelCase splitting.
 * <p>
 * All generated text matches the patterns produced by the Eclipse JAutodoc plugin so that migrating from the IDE plugin
 * to the Maven plugin produces identical output.
 */
final class CommentTextGenerator {

    // -------------------------------------------------------------------------
    // Type-level generators
    // -------------------------------------------------------------------------

    /**
     * Instantiates a new comment text generator.
     */
    CommentTextGenerator() {
        this(false);
    }

    /** Keep uppercase words when requested. */
    private final boolean preserveAcronyms;

    /**
     * Configure identifier splitting.
     *
     * @param preserveAcronyms
     *            retain uppercase words
     */
    CommentTextGenerator(final boolean preserveAcronyms) {
        this.preserveAcronyms = preserveAcronyms;
    }

    /**
     * Generate type comment.
     *
     * @param name
     *            the name
     * @param isInterface
     *            the is interface
     * @param isEnum
     *            the is enum
     * @param isAnnotation
     *            the is annotation
     *
     * @return the string
     */
    String generateTypeComment(final String name, final boolean isInterface, final boolean isEnum,
            final boolean isAnnotation) {
        if (isInterface) {
            return "The Interface " + name + ".";
        }
        if (isEnum) {
            return "The Enum " + name + ".";
        }
        if (isAnnotation) {
            return "The Annotation " + name + ".";
        }
        return "The Class " + name + ".";
    }

    // -------------------------------------------------------------------------
    // Field-level generators
    // -------------------------------------------------------------------------

    /**
     * Generate field comment.
     *
     * @param fieldName
     *            the field name
     *
     * @return the string
     */
    String generateFieldComment(final String fieldName) {
        return "The " + this.splitCamelCaseLower(fieldName) + ".";
    }

    // -------------------------------------------------------------------------
    // Method/constructor-level generators
    // -------------------------------------------------------------------------

    /**
     * Generate constructor comment.
     *
     * @param className
     *            the class name
     *
     * @return the string
     */
    String generateConstructorComment(final String className) {
        return "Instantiates a new " + this.splitCamelCaseLower(className) + ".";
    }

    /**
     * Returns true when the method name and zero-parameter count indicate a getter.
     *
     * @param methodName
     *            the method name
     * @param paramCount
     *            the param count
     *
     * @return true, if is getter
     */
    boolean isGetter(final String methodName, final int paramCount) {
        if (paramCount != 0) {
            return false;
        }
        return (methodName.startsWith("get") && methodName.length() > 3 && Character.isUpperCase(methodName.charAt(3)))
                || (methodName.startsWith("is") && methodName.length() > 2
                        && Character.isUpperCase(methodName.charAt(2)));
    }

    /**
     * Returns true when the method name and single-parameter count indicate a setter.
     *
     * @param methodName
     *            the method name
     * @param paramCount
     *            the param count
     *
     * @return true, if is setter
     */
    boolean isSetter(final String methodName, final int paramCount) {
        return paramCount == 1 && methodName.startsWith("set") && methodName.length() > 3
                && Character.isUpperCase(methodName.charAt(3));
    }

    /**
     * Extracts the field name from a getter method name ({@code getFoo} → {@code foo}, {@code isBar} → {@code bar}).
     *
     * @param methodName
     *            the method name
     *
     * @return the field from getter
     */
    String getFieldFromGetter(final String methodName) {
        if (methodName.startsWith("get") && methodName.length() > 3) {
            return Character.toLowerCase(methodName.charAt(3)) + methodName.substring(4);
        }
        if (methodName.startsWith("is") && methodName.length() > 2) {
            return Character.toLowerCase(methodName.charAt(2)) + methodName.substring(3);
        }
        return null;
    }

    /**
     * Extracts the field name from a setter method name ({@code setFoo} → {@code foo}).
     *
     * @param methodName
     *            the method name
     *
     * @return the field from setter
     */
    String getFieldFromSetter(final String methodName) {
        if (methodName.startsWith("set") && methodName.length() > 3) {
            return Character.toLowerCase(methodName.charAt(3)) + methodName.substring(4);
        }
        return null;
    }

    /**
     * Generate getter comment.
     *
     * @param methodName
     *            the method name
     *
     * @return the string
     */
    String generateGetterComment(final String methodName) {
        if (methodName.startsWith("is")) {
            final var field = this.getFieldFromGetter(methodName);
            final var target = field != null ? this.splitCamelCaseLower(field) : this.splitCamelCaseLower(methodName);
            return "Checks if is " + target + ".";
        }
        final var field = this.getFieldFromGetter(methodName);
        final var target = field != null ? this.splitCamelCaseLower(field) : this.splitCamelCaseLower(methodName);
        return "Gets the " + target + ".";
    }

    /**
     * Generate setter comment.
     *
     * @param methodName
     *            the method name
     *
     * @return the string
     */
    String generateSetterComment(final String methodName) {
        final var field = this.getFieldFromSetter(methodName);
        final var target = field != null ? this.splitCamelCaseLower(field) : this.splitCamelCaseLower(methodName);
        return "Sets the " + target + ".";
    }

    /**
     * Generate method comment.
     *
     * @param methodName
     *            the method name
     *
     * @return the string
     */
    String generateMethodComment(final String methodName) {
        return this.capitalize(this.splitCamelCaseLower(methodName)) + ".";
    }

    // -------------------------------------------------------------------------
    // Tag text generators
    // -------------------------------------------------------------------------

    /**
     * Generate param comment.
     *
     * @param paramName
     *            the param name
     *
     * @return the string
     */
    String generateParamComment(final String paramName) {
        return "the " + this.splitCamelCaseLower(paramName);
    }

    /**
     * Generate return comment.
     *
     * @param returnTypeName
     *            the return type name
     *
     * @return the string
     */
    String generateReturnComment(final String returnTypeName) {
        // Special-case booleans to match JAutodoc Eclipse plugin output
        if ("boolean".equals(returnTypeName) || "Boolean".equals(returnTypeName)) {
            return "true, if successful";
        }
        // Strip generic parameters for the description, e.g. "List<String>" -> "list"
        final var baseType = returnTypeName.contains("<") ? returnTypeName.substring(0, returnTypeName.indexOf('<'))
                : returnTypeName;
        return "the " + this.splitCamelCaseLower(baseType);
    }

    /**
     * Generate throws comment.
     *
     * @param exceptionName
     *            the exception name
     *
     * @return the string
     */
    String generateThrowsComment(final String exceptionName) {
        // Strip package prefix if present
        final var simple = exceptionName.contains(".") ? exceptionName.substring(exceptionName.lastIndexOf('.') + 1)
                : exceptionName;
        return "the " + this.splitCamelCaseLower(simple);
    }

    // -------------------------------------------------------------------------
    // CamelCase splitting helpers
    // -------------------------------------------------------------------------

    /**
     * Split camel case lower.
     *
     * @param name
     *            the name
     *
     * @return the string
     */
    String splitCamelCaseLower(final String name) {
        final var words = this.splitWords(name);
        if (words.isEmpty()) {
            return name != null ? name : "";
        }
        final var sb = new StringBuilder();
        for (var i = 0; i < words.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            final var word = words.get(i);
            sb.append(this.preserveAcronyms && word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT)) ? word
                    : word.toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    /**
     * Capitalize.
     *
     * @param s
     *            the s
     *
     * @return the string
     */
    private String capitalize(final String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Splits an identifier into its constituent words by camelCase transitions and underscore separators.
     * <p>
     * Examples:
     * <ul>
     * <li>{@code myField} → [my, Field]
     * <li>{@code XMLParser} → [XML, Parser]
     * <li>{@code _privateVar} → [private, Var]
     * </ul>
     *
     * @param name
     *            the name
     *
     * @return the list
     */
    private List<String> splitWords(final String name) {
        final List<String> words = new ArrayList<>();
        if (name == null || name.isEmpty()) {
            return words;
        }

        // Skip leading underscores/dollars
        var start = 0;
        while (start < name.length() && (name.charAt(start) == '_' || name.charAt(start) == '$')) {
            start++;
        }
        if (start == name.length()) {
            words.add(name);
            return words;
        }

        var word = new StringBuilder();
        for (var i = start; i < name.length(); i++) {
            final var c = name.charAt(i);

            // Underscore or dollar sign is a word separator
            if (c == '_' || c == '$') {
                if (word.length() > 0) {
                    words.add(word.toString());
                    word = new StringBuilder();
                }
                continue;
            }

            if (Character.isUpperCase(c) && word.length() > 0) {
                final var prev = word.charAt(word.length() - 1);
                if (!Character.isUpperCase(prev)
                        || (i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1)))) {
                    // lowerToUpper transition: "myFoo" -> split before F
                    words.add(word.toString());
                    word = new StringBuilder();
                }
            }
            word.append(c);
        }
        if (word.length() > 0) {
            words.add(word.toString());
        }
        return words;
    }
}
