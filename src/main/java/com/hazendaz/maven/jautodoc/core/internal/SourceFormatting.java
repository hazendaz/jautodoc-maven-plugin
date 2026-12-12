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
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.AbstractTypeDeclaration;
import org.eclipse.jdt.core.dom.AnonymousClassDeclaration;
import org.eclipse.jdt.core.formatter.DefaultCodeFormatterConstants;

/** Shared formatting settings for generated source. */
public final class SourceFormatting {

    private final JautodocConfiguration config;

    public SourceFormatting(final JautodocConfiguration config) {
        this.config = config;
    }

    public String indent(final ASTNode node) {
        var level = 0;
        for (var parent = node.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof AbstractTypeDeclaration || parent instanceof AnonymousClassDeclaration) {
                level++;
            }
        }
        return ("tabs".equals(this.config.getIndentation()) ? "\t" : " ".repeat(this.config.getIndentationSize()))
                .repeat(level);
    }

    public void configure(final Map<String, String> options) {
        options.put(DefaultCodeFormatterConstants.FORMATTER_TAB_CHAR,
                "tabs".equals(this.config.getIndentation()) ? JavaCore.TAB : JavaCore.SPACE);
        options.put(DefaultCodeFormatterConstants.FORMATTER_TAB_SIZE,
                Integer.toString(this.config.getIndentationSize()));
        options.put(DefaultCodeFormatterConstants.FORMATTER_INDENTATION_SIZE,
                Integer.toString(this.config.getIndentationSize()));
    }

    public static String lineSeparator(final String source) {
        for (var i = 0; i < source.length(); i++) {
            if (source.charAt(i) == '\r') {
                return i + 1 < source.length() && source.charAt(i + 1) == '\n' ? "\r\n" : "\r";
            }
            if (source.charAt(i) == '\n') {
                return "\n";
            }
        }
        return "\n";
    }
}
