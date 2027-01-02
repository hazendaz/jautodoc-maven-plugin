/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;

import java.util.List;
import java.util.Map;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.AbstractTypeDeclaration;
import org.eclipse.jdt.core.dom.AnonymousClassDeclaration;
import org.eclipse.jdt.core.dom.Block;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.DoStatement;
import org.eclipse.jdt.core.dom.EnhancedForStatement;
import org.eclipse.jdt.core.dom.ForStatement;
import org.eclipse.jdt.core.dom.IfStatement;
import org.eclipse.jdt.core.dom.SwitchCase;
import org.eclipse.jdt.core.dom.SwitchExpression;
import org.eclipse.jdt.core.dom.SwitchStatement;
import org.eclipse.jdt.core.dom.WhileStatement;
import org.eclipse.jdt.core.formatter.DefaultCodeFormatterConstants;

/** Shared formatting settings for generated source. */
public final class SourceFormatting {

    /** The config. */
    private final JautodocConfiguration config;

    /**
     * Instantiates a new source formatting.
     *
     * @param config
     *            the config
     */
    public SourceFormatting(final JautodocConfiguration config) {
        this.config = config;
    }

    /**
     * Indent.
     *
     * @param node
     *            the node
     *
     * @return the string
     */
    public String indent(final ASTNode node) {
        var level = 0;
        var child = node;
        for (var parent = node.getParent(); parent != null; child = parent, parent = parent.getParent()) {
            if (parent instanceof AbstractTypeDeclaration || parent instanceof AnonymousClassDeclaration
                    || (parent instanceof Block && child.getLocationInParent() == Block.STATEMENTS_PROPERTY)
                    || SourceFormatting.isUnbracedBody(parent, child)) {
                level++;
            }
            level += SourceFormatting.switchIndent(parent, child);
        }
        return ("tabs".equals(this.config.getIndentation()) ? "\t" : " ".repeat(this.config.getIndentationSize()))
                .repeat(level);
    }

    /**
     * Switch indent.
     *
     * @param parent
     *            the parent
     * @param child
     *            the child
     *
     * @return the int
     */
    private static int switchIndent(final ASTNode parent, final ASTNode child) {
        final List<?> statements;
        if (parent instanceof SwitchStatement statement
                && child.getLocationInParent() == SwitchStatement.STATEMENTS_PROPERTY) {
            statements = statement.statements();
        } else if (parent instanceof SwitchExpression expression
                && child.getLocationInParent() == SwitchExpression.STATEMENTS_PROPERTY) {
            statements = expression.statements();
        } else {
            return 0;
        }
        final var index = statements.indexOf(child);
        for (var i = index - 1; i >= 0; i--) {
            if (statements.get(i) instanceof SwitchCase label) {
                // A case block or rule starts at the label level; colon-group statements are one level deeper.
                final var sameLineBlock = child instanceof Block && i == index - 1
                        && parent.getRoot() instanceof CompilationUnit unit
                        && unit.getLineNumber(label.getStartPosition() + label.getLength() - 1) == unit
                                .getLineNumber(child.getStartPosition());
                return label.isSwitchLabeledRule() || sameLineBlock ? 1 : 2;
            }
        }
        return 0;
    }

    /**
     * Is unbraced body.
     *
     * @param parent
     *            the parent
     * @param child
     *            the child
     *
     * @return true, if successful
     */
    // ASTNode.equals is identity-based; these checks identify the exact statement body in the parsed tree.
    @SuppressWarnings("ReferenceEquality")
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

    /**
     * Configure.
     *
     * @param options
     *            the options
     */
    public void configure(final Map<String, String> options) {
        options.put(DefaultCodeFormatterConstants.FORMATTER_TAB_CHAR,
                "tabs".equals(this.config.getIndentation()) ? JavaCore.TAB : JavaCore.SPACE);
        options.put(DefaultCodeFormatterConstants.FORMATTER_TAB_SIZE,
                Integer.toString(this.config.getIndentationSize()));
        options.put(DefaultCodeFormatterConstants.FORMATTER_INDENTATION_SIZE,
                Integer.toString(this.config.getIndentationSize()));
    }

    /**
     * Line separator.
     *
     * @param source
     *            the source
     *
     * @return the string
     */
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

    /**
     * Normalize leading whitespace at token boundaries, leaving text blocks and comment contents intact.
     *
     * @param source
     *            original compilation unit
     *
     * @return source with normalized indentation
     */
    public String normalize(final String source) {
        final var scanner = org.eclipse.jdt.core.ToolFactory.createScanner(true, false, false,
                JavaCore.latestSupportedJavaVersion());
        scanner.setSource(source.toCharArray());
        final var result = new StringBuilder(source.length());
        final int size = this.config.getIndentationSize();
        int copied = 0;
        try {
            while (scanner.getNextToken() != org.eclipse.jdt.core.compiler.ITerminalSymbols.TokenNameEOF) {
                final int token = scanner.getCurrentTokenStartPosition();
                int start = token;
                while (start > 0 && (source.charAt(start - 1) == ' ' || source.charAt(start - 1) == '\t')) {
                    start--;
                }
                if (start == token || start > 0 && "\r\n".indexOf(source.charAt(start - 1)) < 0) {
                    continue;
                }
                int width = 0;
                for (int i = start; i < token; i++) {
                    width += source.charAt(i) == '\t' ? size - width % size : 1;
                }
                result.append(source, copied, start);
                if ("tabs".equals(this.config.getIndentation())) {
                    result.append("\t".repeat(width / size));
                    width %= size;
                }
                result.append(" ".repeat(width));
                copied = token;
            }
        } catch (final org.eclipse.jdt.core.compiler.InvalidInputException ex) {
            throw new IllegalArgumentException("Cannot normalize malformed Java input", ex);
        }
        return result.append(source, copied, source.length()).toString();
    }
}
