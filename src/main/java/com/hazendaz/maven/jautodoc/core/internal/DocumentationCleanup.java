/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.BodyDeclaration;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.Javadoc;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.ModuleDeclaration;
import org.eclipse.jdt.core.dom.PackageDeclaration;
import org.eclipse.jdt.core.dom.SingleVariableDeclaration;
import org.eclipse.jdt.core.dom.TagElement;
import org.eclipse.jdt.core.dom.TypeParameter;

/** Removes explicitly selected documentation items at parser-confirmed offsets. */
final class DocumentationCleanup extends ASTVisitor {
    /** Java parameter names, including Unicode and dollar signs. */
    private static final String IDENTIFIER = "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*";
    /** Block tag and optional parameter or type parameter. */
    private static final Pattern ITEM = Pattern
            .compile("@([\\w-]+)(?:\\h+(<\\h*" + IDENTIFIER + "\\h*>|" + IDENTIFIER + "))?");
    /** Unmodified compilation unit text. */
    private final String source;
    /** Selected cleanup options. */
    private final JautodocConfiguration config;
    /** Changes relative to the original text. */
    private final List<JavadocEdit> edits = new ArrayList<>();

    /**
     * Collect edits against a single source snapshot.
     *
     * @param source
     *            original Java text
     * @param config
     *            selected cleanup options
     */
    private DocumentationCleanup(final String source, final JautodocConfiguration config) {
        this.source = source;
        this.config = config;
    }

    /**
     * Apply edits in reverse order to preserve offsets.
     *
     * @param unit
     *            parsed source
     * @param source
     *            original Java text
     * @param config
     *            selected cleanup options
     *
     * @return cleaned source
     */
    static String apply(final CompilationUnit unit, final String source, final JautodocConfiguration config) {
        if (!config.isRemoveAuthor() && !config.isRemoveVersion() && !config.isRemoveInheritDoc()
                && !config.isRemoveObsoleteTags()) {
            return source;
        }
        final var cleanup = new DocumentationCleanup(source, config);
        unit.accept(cleanup);
        final var result = new StringBuilder(source);
        cleanup.edits.sort(Comparator.comparingInt((JavadocEdit edit) -> edit.offset).reversed());
        for (final var edit : cleanup.edits) {
            result.replace(edit.offset, edit.offset + edit.length, edit.text);
        }
        return result.toString();
    }

    @Override
    public boolean preVisit2(final ASTNode node) {
        if (node instanceof BodyDeclaration body) {
            return inspect(body, body.modifiers(), body.getJavadoc());
        }
        if (node instanceof PackageDeclaration pkg) {
            return inspect(pkg, pkg.annotations(), pkg.getJavadoc());
        }
        if (node instanceof ModuleDeclaration module) {
            // JDT may record the module comment only in the compilation unit's comment list.
            var doc = module.getJavadoc();
            if (doc == null) {
                for (final Object comment : ((CompilationUnit) module.getRoot()).getCommentList()) {
                    if (comment instanceof Javadoc candidate
                            && candidate.getStartPosition() == module.getStartPosition()) {
                        doc = candidate;
                        break;
                    }
                }
            }
            return inspect(module, module.annotations(), doc);
        }
        return true;
    }

    /**
     * Check a declaration and honor exclusions for its entire subtree.
     *
     * @param node
     *            declaration
     * @param modifiers
     *            declaration modifiers
     * @param doc
     *            attached documentation
     *
     * @return whether to visit children
     */
    private boolean inspect(final ASTNode node, final List<?> modifiers, final Javadoc doc) {
        if (JavaSourceProcessor.excluded(modifiers, config)) {
            return false;
        }
        if (doc != null && doc.getLength() >= 5 && source.startsWith("/**", doc.getStartPosition())) {
            final var starts = new ArrayList<Integer>();
            for (final Object item : doc.tags()) {
                final var tag = (TagElement) item;
                if (tag.getTagName() != null) {
                    starts.add(tag.getStartPosition() - doc.getStartPosition());
                }
            }
            edit(node, doc.getStartPosition(),
                    source.substring(doc.getStartPosition(), doc.getStartPosition() + doc.getLength()), starts, false);
        } else if (config.getJavaLanguageLevel() >= 23 || config.isSwitchDocStyle()) {
            final var md = MarkdownJavadoc.find(source, node.getStartPosition());
            if (md != null && (md.endOffset() > node.getStartPosition()
                    || source.substring(md.endOffset(), node.getStartPosition()).isBlank())) {
                edit(node, md.startOffset(), md.text(), MarkdownJavadoc.tagOffsets(md.text()), true);
            }
        }
        return true;
    }

    /**
     * Remove selected tag ranges and discard newly empty comments.
     *
     * @param node
     *            declaration
     * @param start
     *            comment offset
     * @param text
     *            comment text
     * @param tags
     *            relative tag offsets
     * @param markdown
     *            whether the comment uses Markdown
     */
    private void edit(final ASTNode node, final int start, final String text, final List<Integer> tags,
            final boolean markdown) {
        final var result = new StringBuilder(text);
        int end = markdown ? text.length() : text.length() - 2;
        for (int i = tags.size() - 1; i >= 0; i--) {
            final int tag = tags.get(i);
            final int line = Math.max(text.lastIndexOf('\n', tag), text.lastIndexOf('\r', tag)) + 1;
            final int from = !markdown && line == 0 ? tag : line;
            if (remove(node, text.substring(tag))) {
                int until = end;
                if (!markdown && end == text.length() - 2) {
                    final int closing = Math.max(text.lastIndexOf('\n', end), text.lastIndexOf('\r', end)) + 1;
                    if (closing > tag && text.substring(closing, end).isBlank()) {
                        until = closing;
                    }
                }
                result.delete(from, until);
            }
            end = from;
        }
        final String updated = result.toString();
        final String content = (markdown ? updated : updated.substring(3, updated.length() - 2))
                .replaceAll(markdown ? "(?m)^\\h*///" : "(?m)^\\h*\\*", "").strip();
        final boolean redundant = config.isRemoveInheritDoc() && node instanceof MethodDeclaration method
                && JavaSourceProcessor.hasOverrideAnnotation(method) && content.equals("{@inheritDoc}");
        if (redundant || (!updated.equals(text) && content.isEmpty())) {
            final int line = Math.max(source.lastIndexOf('\n', start - 1), source.lastIndexOf('\r', start - 1)) + 1;
            int next = start + text.length();
            if (source.substring(line, start).isBlank() && next < source.length()
                    && "\r\n".indexOf(source.charAt(next)) >= 0) {
                next += source.startsWith("\r\n", next) ? 2 : 1;
                edits.add(new JavadocEdit(line, next - line, ""));
            } else {
                edits.add(new JavadocEdit(start, text.length(), ""));
            }
        } else if (!updated.equals(text)) {
            edits.add(new JavadocEdit(start, text.length(), updated.stripTrailing()));
        }
    }

    /**
     * Check whether the selected options permit removal.
     *
     * @param node
     *            declaration
     * @param text
     *            text starting at the tag
     *
     * @return whether to remove the tag
     */
    private boolean remove(final ASTNode node, final String text) {
        final var tag = ITEM.matcher(text);
        if (!tag.lookingAt()) {
            return false;
        }
        final var name = tag.group(1);
        if ("author".equals(name)) {
            return config.isRemoveAuthor();
        }
        if ("version".equals(name)) {
            return config.isRemoveVersion();
        }
        if (!config.isRemoveObsoleteTags() || !(node instanceof MethodDeclaration method)) {
            return false;
        }
        if ("return".equals(name)) {
            return method.isConstructor() || "void".equals(String.valueOf(method.getReturnType2()));
        }
        if (!"param".equals(name) || tag.group(2) == null) {
            return false;
        }
        final var key = tag.group(2).replaceAll("\\s", "");
        for (final Object item : method.parameters()) {
            if (((SingleVariableDeclaration) item).getName().getIdentifier().equals(key)) {
                return false;
            }
        }
        for (final Object item : method.typeParameters()) {
            if (("<" + ((TypeParameter) item).getName() + ">").equals(key)) {
                return false;
            }
        }
        return true;
    }
}
