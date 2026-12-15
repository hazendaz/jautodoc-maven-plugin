/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.spi.ToolProvider;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Class SpecialSourceFileTest.
 */
class SpecialSourceFileTest {

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Instantiates a new special source file test.
     */
    SpecialSourceFileTest() {
    }

    /**
     * Generates attached documentation and is idempotent.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void generatesAttachedDocumentationAndIsIdempotent() throws Exception {
        final var nl = System.lineSeparator();
        final var root = Files.createDirectories(this.tempDir.resolve("src"));
        final var pkg = Files.createDirectories(root.resolve("example"));
        final var packageInfo = pkg.resolve("package-info.java");
        final var moduleInfo = root.resolve("module-info.java");
        final var type = pkg.resolve("Example.java");
        Files.writeString(packageInfo, "/* License */" + nl + "@Deprecated" + nl + "package example;" + nl);
        Files.writeString(moduleInfo,
                "@Deprecated" + nl + "open module example.module {" + nl + "    exports example;" + nl + "}" + nl);
        Files.writeString(type, "package example;" + nl + "/** Example type. */" + nl + "public class Example {}" + nl);
        final var config = new JautodocConfiguration();
        config.setGenerateImplicitConstructors(true);
        final var engine = new StandaloneJautodocEngine(config);

        final var result = engine.process(List.of(packageInfo, moduleInfo));
        Assertions.assertEquals(2, result.getModifiedCount());
        Assertions.assertEquals(0, result.getFailCount());
        final var packageSource = Files.readString(packageInfo);
        final var moduleSource = Files.readString(moduleInfo);
        Assertions.assertEquals(String.join(nl, "/* License */", "/**", " * The example package.", " */", "@Deprecated",
                "package example;", ""), packageSource);
        Assertions.assertEquals(String.join(nl, "/**", " * The example.module module.", " */", "@Deprecated",
                "open module example.module {", "    exports example;", "}", ""), moduleSource);
        Assertions.assertEquals(0, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
        Assertions.assertEquals(packageSource, Files.readString(packageInfo));
        Assertions.assertEquals(moduleSource, Files.readString(moduleInfo));

        final var classes = Files.createDirectories(this.tempDir.resolve("classes"));
        this.runTool("javac", "-d", classes.toString(), moduleInfo.toString(), packageInfo.toString(), type.toString());
        final var docs = this.tempDir.resolve("docs");
        this.runTool("javadoc", "-quiet", "-d", docs.toString(), moduleInfo.toString(), packageInfo.toString(),
                type.toString());
        Assertions.assertTrue(Files.readString(docs.resolve("example.module/module-summary.html"))
                .contains("The example.module module."));
        Assertions.assertTrue(Files.readString(docs.resolve("example.module/example/package-summary.html"))
                .contains("The example package."));
    }

    /**
     * Preserves existing documentation in every mode.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void preservesExistingDocumentationInEveryMode() throws Exception {
        final var packageInfo = this.tempDir.resolve("package-info.java");
        final var moduleInfo = this.tempDir.resolve("module-info.java");
        final var pkg = "/** Original package docs. */\n@Deprecated\npackage example;\n";
        final var module = "/** Original module docs. */\n@Deprecated\nmodule example.module {}\n";
        for (final var mode : JautodocMode.values()) {
            Files.writeString(packageInfo, pkg);
            Files.writeString(moduleInfo, module);
            final var config = new JautodocConfiguration();
            config.setMode(mode);
            config.setSwitchDocStyle(true);
            config.setJavaLanguageLevel(23);
            config.setUseMarkdown(true);
            final var result = new StandaloneJautodocEngine(config).process(List.of(packageInfo, moduleInfo));
            Assertions.assertEquals(0, result.getFailCount());
            Assertions.assertEquals(pkg, Files.readString(packageInfo), mode.toString());
            Assertions.assertEquals(module, Files.readString(moduleInfo), mode.toString());
        }
    }

    /**
     * Respects generation options and existing markdown.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void respectsGenerationOptionsAndExistingMarkdown() throws Exception {
        final var packageInfo = this.tempDir.resolve("package-info.java");
        final var moduleInfo = this.tempDir.resolve("module-info.java");
        Files.writeString(packageInfo, "package example;\n");
        Files.writeString(moduleInfo, "/// Existing module docs.\n@Deprecated\nmodule example.module {}\n");
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        config.setAddTodoForAutodoc(true);
        config.setCommentTypes(false);
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(1, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
        Assertions.assertEquals("/// TODO The example package.\n///\npackage example;\n",
                Files.readString(packageInfo));
        Assertions.assertEquals("/// Existing module docs.\n@Deprecated\nmodule example.module {}\n",
                Files.readString(moduleInfo));
        Assertions.assertEquals(0, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());

        Files.writeString(packageInfo, "package example;\n");
        config.setCreateDummyComment(false);
        Assertions.assertEquals(0, engine.process(List.of(packageInfo)).getModifiedCount());
        config.setCreateDummyComment(true);
        config.setHeaderOnly(true);
        Assertions.assertEquals(0, engine.process(List.of(packageInfo)).getModifiedCount());
    }

    /**
     * Header replacement does not overwrite declaration javadocs.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void headerReplacementDoesNotOverwriteDeclarationJavadocs() throws Exception {
        final var packageInfo = this.tempDir.resolve("package-info.java");
        final var moduleInfo = this.tempDir.resolve("module-info.java");
        Files.writeString(packageInfo, "/** Package docs. */\n@Deprecated\npackage example;\n");
        Files.writeString(moduleInfo, "/** Module docs. */\n@Deprecated\nmodule example.module {}\n");
        final var config = new JautodocConfiguration();
        config.setAddHeader(true);
        config.setReplaceHeader(true);
        config.setHeaderText("License");
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(2, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
        Assertions.assertEquals("/*\n * License\n */\n/** Package docs. */\n@Deprecated\npackage example;\n",
                Files.readString(packageInfo));
        Assertions.assertEquals("/*\n * License\n */\n/** Module docs. */\n@Deprecated\nmodule example.module {}\n",
                Files.readString(moduleInfo));
        Assertions.assertEquals(0, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
    }

    /**
     * Markdown documentation is recognized by javadoc.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void markdownDocumentationIsRecognizedByJavadoc() throws Exception {
        final var root = Files.createDirectories(this.tempDir.resolve("src"));
        final var pkg = Files.createDirectories(root.resolve("example"));
        final var packageInfo = pkg.resolve("package-info.java");
        final var moduleInfo = root.resolve("module-info.java");
        final var type = pkg.resolve("Example.java");
        Files.writeString(packageInfo, "@Deprecated\npackage example;\n");
        Files.writeString(moduleInfo, "@Deprecated\nmodule example.module { exports example; }\n");
        Files.writeString(type, "package example;\n/** Example type. */\npublic class Example {}\n");
        final var config = new JautodocConfiguration();
        config.setJavaLanguageLevel(23);
        config.setUseMarkdown(true);
        final var engine = new StandaloneJautodocEngine(config);
        Assertions.assertEquals(2, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
        Assertions.assertEquals(0, engine.process(List.of(packageInfo, moduleInfo)).getModifiedCount());
        final var docs = this.tempDir.resolve("docs");
        this.runTool("javadoc", "-quiet", "-source", "23", "-d", docs.toString(), moduleInfo.toString(),
                packageInfo.toString(), type.toString());
        Assertions.assertTrue(Files.readString(docs.resolve("example.module/module-summary.html"))
                .contains("The example.module module."));
        Assertions.assertTrue(Files.readString(docs.resolve("example.module/example/package-summary.html"))
                .contains("The example package."));
    }

    /**
     * Run tool.
     *
     * @param name
     *            the name
     * @param args
     *            the args
     */
    private void runTool(final String name, final String... args) {
        final var output = new StringWriter();
        final var tool = ToolProvider.findFirst(name).orElseThrow();
        final var status = tool.run(new PrintWriter(output), new PrintWriter(output), args);
        Assertions.assertEquals(0, status, output.toString());
    }
}
