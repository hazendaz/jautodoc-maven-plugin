/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.tools.ToolProvider;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IndentationTest {

    @TempDir
    Path tempDir;

    @Test
    void defaultAndExplicitStylesGenerateCompilableStableSource() throws Exception {
        checkStyle(new JautodocConfiguration(), "    ");
        final var spaces = new JautodocConfiguration();
        spaces.setIndentation("spaces");
        spaces.setIndentationSize(2);
        checkStyle(spaces, "  ");
        spaces.setIndentationSize(4);
        checkStyle(spaces, "    ");
        final var tabs = new JautodocConfiguration();
        tabs.setIndentation("tabs");
        checkStyle(tabs, "\t");
    }

    private void checkStyle(final JautodocConfiguration config, final String unit) throws Exception {
        config.setGenerateImplicitConstructors(true);
        final var source = "public class Example {\n" + "\tint value;\n" + "    void method(int arg) {}\n"
                + "\tclass Inner {\n" + "\t\tint innerValue;\n" + "\t}\n" + "}\n";
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource(source);
        Assertions.assertTrue(result.contains(unit + "public Example()"), result);
        Assertions.assertTrue(result.contains(unit + "/** The value. */\n\tint value;"), result);
        Assertions.assertTrue(result.contains(unit + "/**\n" + unit + " * Method."), result);
        Assertions.assertTrue(result.contains(unit + unit + "/** The inner value. */"), result);
        Assertions.assertTrue(result.contains(unit + unit + "Inner()"), result);
        Assertions.assertTrue(result.contains("\tclass Inner {\n"), result);
        Assertions.assertTrue(result.contains("\t\tint innerValue;\n"), result);
        Assertions.assertTrue(result.contains("    void method(int arg) {}\n"), result);
        Assertions.assertEquals(result, engine.processSource(result));
        final var file = this.tempDir.resolve("Example.java");
        Files.writeString(file, result);
        final var diagnostics = new ByteArrayOutputStream();
        Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsInvalidConfiguration() {
        final var config = new JautodocConfiguration();
        Assertions.assertTrue(
                Assertions.assertThrows(IllegalArgumentException.class, () -> config.setIndentation("space"))
                        .getMessage().contains("indentation"));
        Assertions
                .assertTrue(Assertions.assertThrows(IllegalArgumentException.class, () -> config.setIndentationSize(0))
                        .getMessage().contains("indentationSize"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> config.setIndentation(null));
        Assertions.assertThrows(IllegalArgumentException.class, () -> config.setIndentationSize(-1));
    }

    @Test
    void preservesLineEndingsForHeadersCommentsAndConstructors() {
        for (final var separator : new String[] { "\r\n", "\r", "\n" }) {
            final var config = new JautodocConfiguration();
            config.setGenerateImplicitConstructors(true);
            config.setAddHeader(true);
            config.setHeaderText("Header\nSecond line");
            final var engine = new StandaloneJautodocEngine(config);
            final var source = "class Example {" + separator + "  int value;" + separator + "}" + separator;
            final var result = engine.processSource(source);
            Assertions.assertFalse(result.replace(separator, "").contains("\n"), result);
            Assertions.assertFalse(result.replace(separator, "").contains("\r"), result);
            Assertions.assertEquals(result, engine.processSource(result));
        }
    }

    @Test
    void replacementAndCompletionDoNotDuplicateIndentation() {
        final var config = new JautodocConfiguration();
        config.setMode(JautodocMode.REPLACE);
        final var engine = new StandaloneJautodocEngine(config);
        final var source = "class Example {\r\n\t/** Old. */\r\n    int method(int arg) { return arg; }\r\n}\r\n";
        final var result = engine.processSource(source);
        Assertions.assertTrue(result.contains("\r\n    /**\r\n     *"), result);
        Assertions.assertEquals(result, engine.processSource(result));
        config.setMode(JautodocMode.COMPLETE);
        final var completed = engine.processSource(source);
        Assertions.assertTrue(completed.contains("\r\n     * @param arg"), completed);
        Assertions.assertEquals(completed, engine.processSource(completed));
    }

    @Test
    void inlineDeclarationsAndOptionalFormatterUseConfiguredIndentation() {
        final var config = new JautodocConfiguration();
        config.setIndentationSize(2);
        final var engine = new StandaloneJautodocEngine(config);
        final var result = engine.processSource("class Example { int value; void run() {} }\n");
        Assertions.assertTrue(result.contains("\n  /** The value. */\n  int value;"), result);
        Assertions.assertTrue(result.contains("\n  /**\n   * Run."), result);
        Assertions.assertEquals(result, engine.processSource(result));
        config.setUseEclipseFormatter(true);
        final var formatted = engine.processSource("class Example {\nint value;\n}\n");
        Assertions.assertTrue(formatted.contains("\n  int value;"), formatted);
        Assertions.assertFalse(formatted.contains("\t"), formatted);
    }
}
