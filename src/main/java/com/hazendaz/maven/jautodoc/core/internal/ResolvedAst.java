/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.eclipse.jdt.core.IJavaElement;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.internal.compiler.batch.FileSystem.Classpath;
import org.eclipse.jdt.internal.core.BasicCompilationUnit;
import org.eclipse.jdt.internal.core.DefaultWorkingCopyOwner;
import org.eclipse.jdt.internal.core.JavaModelManager;
import org.eclipse.jdt.internal.core.dom.ICompilationUnitResolver;

/**
 * Owns the standalone JDT classpath while bindings are in use. JDT's parser does not expose the classpath or close its
 * name environment, so this uses its internal resolver and classpath construction. Recheck this integration when
 * updating JDT.
 */
final class ResolvedAst implements AutoCloseable {

    /** The binding-recovery flag used by JDT's compilation unit resolver. */
    private static final int BINDINGS_RECOVERY = 4;

    /** The classpath. */
    private final List<Classpath> classpath;

    /**
     * Instantiates a new resolved ast.
     *
     * @param classpath
     *            the classpath
     */
    private ResolvedAst(final List<Classpath> classpath) {
        this.classpath = classpath;
    }

    /**
     * Process.
     *
     * @param <T>
     *            the t
     * @param parser
     *            the parser
     * @param source
     *            the source
     * @param unitName
     *            the unit name
     * @param options
     *            the options
     * @param action
     *            the action
     *
     * @return the t
     */
    static <T> T process(final ASTParser parser, final String source, final String unitName,
            final Map<String, String> options, final Function<CompilationUnit, T> action) {
        try (var owned = new ResolvedAst(ResolvedAst.classpath(parser))) {
            final var resolver = ResolvedAst.resolver(parser);
            final var unit = new BasicCompilationUnit(source.toCharArray(), null, unitName, (IJavaElement) null);
            final var owner = DefaultWorkingCopyOwner.PRIMARY;
            final var ast = JavaModelManager.cacheZipFiles(
                    () -> resolver.toCompilationUnit(unit, true, null, owned.classpath, -1, AST.getJLSLatest(),
                            Map.copyOf(options), owner, owner, ResolvedAst.BINDINGS_RECOVERY, null));
            return action.apply(ast);
        }
    }

    /**
     * Classpath.
     *
     * @param parser
     *            the parser
     *
     * @return the list
     */
    private static List<Classpath> classpath(final ASTParser parser) {
        try {
            // JDT's standalone resolver does not close the classpath it builds internally.
            final var method = ASTParser.class.getDeclaredMethod("getClasspath");
            method.setAccessible(true);
            final var entries = (List<?>) method.invoke(parser);
            final List<Classpath> result = new ArrayList<>(entries.size());
            for (final var entry : entries) {
                result.add(Classpath.class.cast(entry));
            }
            return result;
        } catch (final InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            if (e.getCause() instanceof Error cause) {
                throw cause;
            }
            throw new IllegalStateException("Unable to create the JDT classpath", e.getCause());
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to access the JDT classpath", e);
        }
    }

    /**
     * Resolver.
     *
     * @param parser
     *            the parser
     *
     * @return the i compilation unit resolver
     */
    private static ICompilationUnitResolver resolver(final ASTParser parser) {
        try {
            final var field = ASTParser.class.getDeclaredField("unitResolver");
            field.setAccessible(true);
            return ICompilationUnitResolver.class.cast(field.get(parser));
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to access the JDT compilation unit resolver", e);
        }
    }

    @Override
    public void close() {
        for (final var entry : this.classpath) {
            entry.reset();
        }
    }
}
