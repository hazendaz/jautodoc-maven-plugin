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
import org.eclipse.jdt.core.dom.Block;
import org.eclipse.jdt.core.dom.DoStatement;
import org.eclipse.jdt.core.dom.EnhancedForStatement;
import org.eclipse.jdt.core.dom.ForStatement;
import org.eclipse.jdt.core.dom.IfStatement;
import org.eclipse.jdt.core.dom.WhileStatement;
import org.eclipse.jdt.core.formatter.DefaultCodeFormatterConstants;

/** Shared formatting settings for generated source. */
public final class SourceFormatting {

    private final JautodocConfiguration config;

    public SourceFormatting(final JautodocConfiguration config) {
        this.config = config;
    }

    public String indent(final ASTNode node) {
        var level = 0;
        var child = node;
        for (var parent = node.getParent(); parent != null; child = parent, parent = parent.getParent()) {
            if (parent instanceof AbstractTypeDeclaration || parent instanceof AnonymousClassDeclaration
                    || (parent instanceof Block && child.getLocationInParent() == Block.STATEMENTS_PROPERTY)
                    || SourceFormatting.isUnbracedBody(parent, child)) {
                level++;
            }
        }
        return ("tabs".equals(this.config.getIndentation()) ? "\t" : " ".repeat(this.config.getIndentationSize()))
                .repeat(level);
    }

    private static boolean isUnbracedBody(final ASTNode parent, final ASTNode child) {
        if (child instanceof Block) {
            return false;
        }
        if (parent instanceof IfStatement statement) {
            // An else-if remains at the same indentation level as its enclosing if.
            return child == statement.getThenStatement()
                    || (child == statement.getElseStatement() && !(child instanceof IfStatement));
        }
        return (parent instanceof ForStatement forStatement && child == forStatement.getBody())
                || (parent instanceof EnhancedForStatement enhancedFor && child == enhancedFor.getBody())
                || (parent instanceof WhileStatement whileStatement && child == whileStatement.getBody())
                || (parent instanceof DoStatement doStatement && child == doStatement.getBody());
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
