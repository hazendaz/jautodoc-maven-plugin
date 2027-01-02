/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import com.hazendaz.maven.jautodoc.core.internal.JavaSourceProcessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.CompilationUnit;

/** Checks the exact source being changed and stages edits beside the original file. */
final class SourceFile {
    /** Prevent instantiation. */
    private SourceFile() {
    }

    /**
     * Reject syntax errors before replacing a source file.
     *
     * @param file
     *            source path
     * @param source
     *            Java text
     * @param languageLevel
     *            configured Java release
     *
     * @throws IOException
     *             if the parser detects a syntax error
     */
    static void validate(final Path file, final String source, final int languageLevel) throws IOException {
        final var parser = ASTParser.newParser(AST.getJLSLatest());
        final var level = Integer.toString(JavaSourceProcessor.parserLanguageLevel(languageLevel));
        parser.setCompilerOptions(Map.of(JavaCore.COMPILER_SOURCE, level, JavaCore.COMPILER_COMPLIANCE, level,
                JavaCore.COMPILER_CODEGEN_TARGET_PLATFORM, level));
        parser.setUnitName(file.getFileName().toString());
        parser.setSource(source.toCharArray());
        final var unit = (CompilationUnit) parser.createAST(null);
        for (final var problem : unit.getProblems()) {
            if (problem.isError() && (problem.getID() & IProblem.Syntax) != 0) {
                throw new IOException(
                        "Java syntax error at line " + problem.getSourceLineNumber() + ": " + problem.getMessage());
            }
        }
    }

    /**
     * Stage changes beside the original and require atomic replacement.
     *
     * @param file
     *            source path
     * @param original
     *            text read before editing
     * @param result
     *            transformed text
     * @param encoding
     *            source charset
     *
     * @throws IOException
     *             if staging or replacement fails or the original changed
     */
    static void replace(final Path file, final String original, final String result,
            final java.nio.charset.Charset encoding) throws IOException {
        final var staged = Files.createTempFile(file.toAbsolutePath().getParent(), ".jautodoc-", ".tmp");
        try {
            Files.copy(file, staged, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            Files.writeString(staged, result, encoding);
            if (Files.isSymbolicLink(file) || !original.equals(Files.readString(file, encoding))) {
                throw new IOException("Source changed during processing");
            }
            Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
    }
}
