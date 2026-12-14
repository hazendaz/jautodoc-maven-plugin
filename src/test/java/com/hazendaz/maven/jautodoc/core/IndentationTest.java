/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import com.hazendaz.maven.jautodoc.core.internal.SourceFormatting;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import javax.tools.ToolProvider;

import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.FieldDeclaration;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.eclipse.jdt.core.dom.VariableDeclarationFragment;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Class IndentationTest.
 */
class IndentationTest {

    /**
     * Instantiates a new indentation test.
     */
    IndentationTest() {
    }

    /** The temp dir. */
    @TempDir
    Path tempDir;

    /**
     * Default and explicit styles generate compilable stable source.
     *
     * @throws Exception
     *             the exception
     */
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

    /**
     * Check style.
     *
     * @param config
     *            the config
     * @param unit
     *            the unit
     *
     * @throws Exception
     *             the exception
     */
    private void checkStyle(final JautodocConfiguration config, final String unit) throws Exception {
        config.setGenerateImplicitConstructors(true);
        final var source = """
                public class Example {
                \tint value;
                    void method(int arg) {}
                \tclass Inner {
                \t\tint innerValue;
                \t}
                }
                """;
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

    /**
     * Rejects invalid configuration.
     */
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

    /**
     * Preserves line endings for headers comments and constructors.
     */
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

    /**
     * Replacement and completion do not duplicate indentation.
     */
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

    /**
     * Inline declarations and optional formatter use configured indentation.
     */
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

    /**
     * Local declarations account for enclosing method blocks.
     */
    @Test
    void localDeclarationsAccountForEnclosingMethodBlocks() {
        final var source = """
                class Example {
                    void outer() {
                        if (true) {
                            class Local {
                                int value;
                                void run() {
                                    class Nested {
                                        int nestedValue;
                                        void nestedRun() {}
                                    }
                                }
                            }
                        }
                    }
                }
                """;
        final var parser = ASTParser.newParser(AST.JLS21);
        parser.setSource(source.toCharArray());
        parser.setKind(ASTParser.K_COMPILATION_UNIT);
        final var unit = (CompilationUnit) parser.createAST(null);
        for (final var style : new String[] { "spaces", "tabs" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation(style);
            final var formatting = new SourceFormatting(config);
            final Map<String, String> indentation = new HashMap<>();
            unit.accept(new ASTVisitor() {
                @Override
                public boolean visit(final TypeDeclaration node) {
                    indentation.put(node.getName().getIdentifier(), formatting.indent(node));
                    return true;
                }

                @Override
                public boolean visit(final FieldDeclaration node) {
                    final var field = (VariableDeclarationFragment) node.fragments().get(0);
                    indentation.put(field.getName().getIdentifier(), formatting.indent(node));
                    return true;
                }

                @Override
                public boolean visit(final MethodDeclaration node) {
                    indentation.put(node.getName().getIdentifier(), formatting.indent(node));
                    return true;
                }
            });
            final var indent = "spaces".equals(style) ? "    " : "\t";
            Assertions.assertEquals(Map.of("Example", "", "outer", indent, "Local", indent.repeat(3), "value",
                    indent.repeat(4), "run", indent.repeat(4), "Nested", indent.repeat(5), "nestedValue",
                    indent.repeat(6), "nestedRun", indent.repeat(6)), indentation);
        }
    }

    /**
     * Initializer local classes preserve source and generate compilable stable javadoc.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void initializerLocalClassesPreserveSourceAndGenerateCompilableStableJavadoc() throws Exception {
        final var source = """
                /** Outer. */
                class Example {
                \tstatic {
                    if (true) {
                \t\tclass Local {
                      int value;
                \t\t\tvoid run() {}
                      {
                \t\t\t\tclass Nested {
                          int nestedValue;
                \t\t\t\t\tvoid nestedRun() {}
                        }
                      }
                    }
                  }
                \t}
                }
                """;
        for (final var style : new String[] { "spaces", "tabs" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation(style);
            final var indent = "spaces".equals(style) ? "    " : "\t";
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);
            final var comments = new String[] {
                    indent.repeat(3) + "/**\n" + indent.repeat(3) + " * The Class Local.\n" + indent.repeat(3)
                            + " */\n",
                    indent.repeat(4) + "/** The value. */\n",
                    indent.repeat(4) + "/**\n" + indent.repeat(4) + " * Run.\n" + indent.repeat(4) + " */\n",
                    indent.repeat(5) + "/**\n" + indent.repeat(5) + " * The Class Nested.\n" + indent.repeat(5)
                            + " */\n",
                    indent.repeat(6) + "/** The nested value. */\n",
                    indent.repeat(6) + "/**\n" + indent.repeat(6) + " * Nested run.\n" + indent.repeat(6) + " */\n" };
            var original = result;
            for (final var comment : comments) {
                Assertions.assertTrue(original.contains(comment), result);
                original = original.replace(comment, "");
            }
            Assertions.assertEquals(source, original);
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Example.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Documents method local and anonymous classes with indented constructors.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void documentsMethodLocalAndAnonymousClassesWithIndentedConstructors() throws Exception {
        final var source = """
                class Example {
                    Object instance = new Object() {
                        int anonymousValue;
                        void anonymousMethod() {
                            class InAnonymous {
                                int localValue;
                                void localMethod() {}
                            }
                        }
                        class InField {}
                    };
                    void outer() {
                        if (true) {
                            class Local {
                                int value;
                                void run() {
                                    Object object = new Object() {
                                        int deepValue;
                                        void deepMethod() {}
                                    };
                                    class Nested {
                                        int nestedValue;
                                        void nestedMethod() {}
                                    }
                                }
                            }
                        }
                    }
                }
                """;
        for (final var indent : new String[] { "    ", "  ", "\t" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation("\t".equals(indent) ? "tabs" : "spaces");
            config.setIndentationSize("  ".equals(indent) ? 2 : 4);
            config.setGenerateImplicitConstructors(true);
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);

            assertComment(result, indent, 2, "The anonymous value.");
            assertComment(result, indent, 2, "Anonymous method.");
            assertComment(result, indent, 3, "The Class InAnonymous.");
            assertComment(result, indent, 4, "The local value.");
            assertComment(result, indent, 4, "Local method.");
            assertConstructor(result, indent, 4, "InAnonymous", "in anonymous");
            assertComment(result, indent, 2, "The Class InField.");
            assertConstructor(result, indent, 3, "InField", "in field");
            assertComment(result, indent, 3, "The Class Local.");
            assertComment(result, indent, 4, "The value.");
            assertComment(result, indent, 4, "Run.");
            assertConstructor(result, indent, 4, "Local", "local");
            assertComment(result, indent, 6, "The deep value.");
            assertComment(result, indent, 6, "Deep method.");
            assertComment(result, indent, 5, "The Class Nested.");
            assertComment(result, indent, 6, "The nested value.");
            assertComment(result, indent, 6, "Nested method.");
            assertConstructor(result, indent, 6, "Nested", "nested");
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Example.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Nested declarations are visited when their enclosing members are filtered.
     */
    @Test
    void nestedDeclarationsAreVisitedWhenTheirEnclosingMembersAreFiltered() {
        final var config = new JautodocConfiguration();
        config.setVisibilityPrivate(false);
        final var source = """
                class Example {
                    private Object hidden = new Object() {
                        int value;
                    };
                    @Override
                    public String toString() {
                        class Local {
                            int nestedValue;
                        }
                        return "";
                    }
                }
                """;
        final var result = new StandaloneJautodocEngine(config).processSource(source);
        Assertions.assertFalse(result.contains("The hidden."), result);
        Assertions.assertFalse(result.contains("To string."), result);
        assertComment(result, "    ", 2, "The value.");
        assertComment(result, "    ", 2, "The Class Local.");
        assertComment(result, "    ", 3, "The nested value.");
    }

    /**
     * Inline local and anonymous declarations remain compilable and stable.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void inlineLocalAndAnonymousDeclarationsRemainCompilableAndStable() throws Exception {
        final var source = "class Example { Object item = new Object() { int value; "
                + "void run() { class Local { int count; } } }; }\n";
        for (final var style : new String[] { "spaces", "tabs" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation(style);
            config.setGenerateImplicitConstructors(true);
            final var unit = "spaces".equals(style) ? "    " : "\t";
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);
            assertComment(result, unit, 2, "The value.");
            assertComment(result, unit, 2, "Run.");
            assertComment(result, unit, 3, "The Class Local.");
            assertComment(result, unit, 4, "The count.");
            assertConstructor(result, unit, 4, "Local", "local");
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Example.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Distinguishes control conditions from unbraced bodies.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void distinguishesControlConditionsFromUnbracedBodies() throws Exception {
        final var source = """
                class Outer {
                    void method(boolean flag) {
                        class Direct {
                            int value;
                        }
                        Object result = null;
                        if (new Object() {
                            int condition;
                        }.hashCode() == 0)
                            result = new Object() {
                                int ifValue;
                                void work() {
                                    class Local {
                                        int localValue;
                                    }
                                }
                            };
                        else if (flag)
                            result = new Object() {
                                int elseValue;
                            };
                        for (int i = 0; i < 1; i++)
                            result = new Object() {
                                int forValue;
                            };
                        for (String item : new String[] { "item" })
                            result = new Object() {
                                int enhancedValue;
                            };
                        while (flag)
                            result = new Object() {
                                int whileValue;
                            };
                        do
                            result = new Object() {
                                int doValue;
                            };
                        while (false);
                    }
                }
                """;
        for (final var unit : new String[] { "    ", "  ", "\t" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation("\t".equals(unit) ? "tabs" : "spaces");
            config.setIndentationSize("  ".equals(unit) ? 2 : 4);
            config.setGenerateImplicitConstructors(true);
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);
            assertComment(result, unit, 2, "The Class Direct.");
            assertComment(result, unit, 3, "The value.");
            assertConstructor(result, unit, 3, "Direct", "direct");
            assertComment(result, unit, 3, "The condition.");
            assertComment(result, unit, 4, "The if value.");
            assertComment(result, unit, 4, "Work.");
            assertComment(result, unit, 5, "The Class Local.");
            assertComment(result, unit, 6, "The local value.");
            assertConstructor(result, unit, 6, "Local", "local");
            assertComment(result, unit, 4, "The else value.");
            assertComment(result, unit, 4, "The for value.");
            assertComment(result, unit, 4, "The enhanced value.");
            assertComment(result, unit, 4, "The while value.");
            assertComment(result, unit, 4, "The do value.");
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Outer.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Enum members and constant bodies keep their indentation.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void enumMembersAndConstantBodiesKeepTheirIndentation() throws Exception {
        final var source = """
                enum Kind {
                    ONE {
                        int constantValue;
                        void constantMethod() {}
                    },
                    TWO;
                    int value;
                    void method() {
                        class Local {
                            int localValue;
                        }
                    }
                    class Inner {}
                }
                """;
        for (final var unit : new String[] { "    ", "\t" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation("\t".equals(unit) ? "tabs" : "spaces");
            config.setGenerateImplicitConstructors(true);
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);
            assertComment(result, unit, 2, "The constant value.");
            assertComment(result, unit, 2, "Constant method.");
            assertComment(result, unit, 1, "The value.");
            assertComment(result, unit, 1, "Method.");
            assertComment(result, unit, 2, "The Class Local.");
            assertComment(result, unit, 3, "The local value.");
            assertConstructor(result, unit, 3, "Local", "local");
            assertComment(result, unit, 1, "The Class Inner.");
            assertConstructor(result, unit, 2, "Inner", "inner");
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Kind.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Switch groups indent local and nested declarations.
     *
     * @throws Exception
     *             the exception
     */
    @Test
    void switchGroupsIndentLocalAndNestedDeclarations() throws Exception {
        final var source = """
                class Example {
                    void statement(int value) {
                        switch (new Object() {
                            int selector;
                        }.hashCode() + value) {
                            case 0:
                                class StatementLocal {
                                    int statementValue;
                                    class StatementNested {
                                        int nestedValue;
                                    }
                                }
                                break;
                            case 1: {
                                class BlockLocal {
                                    int blockValue;
                                }
                                break;
                            }
                            case 2:
                                int count = 0;
                                {
                                    class NestedBlock {
                                        int nestedBlockValue;
                                    }
                                }
                                break;
                            case 3:
                                {
                                    class NextLineBlock {
                                        int nextLineValue;
                                    }
                                }
                                break;
                            default:
                                break;
                        }
                    }
                    int expression(int value) {
                        return switch (value) {
                            case 0:
                                class ExpressionLocal {
                                    int expressionValue;
                                    class ExpressionNested {
                                        void nestedMethod() {}
                                    }
                                }
                                yield 1;
                            default:
                                yield 0;
                        };
                    }
                    void rule(int value) {
                        switch (value) {
                            case 0 -> {
                                class RuleLocal {
                                    int ruleValue;
                                }
                            }
                            case 1 -> System.out.println(new Object() {
                                int arrowValue;
                            });
                            default -> {}
                        }
                    }
                }
                """;
        for (final var unit : new String[] { "    ", "  ", "\t" }) {
            final var config = new JautodocConfiguration();
            config.setIndentation("\t".equals(unit) ? "tabs" : "spaces");
            config.setIndentationSize("  ".equals(unit) ? 2 : 4);
            config.setGenerateImplicitConstructors(true);
            final var engine = new StandaloneJautodocEngine(config);
            final var result = engine.processSource(source);
            assertComment(result, unit, 3, "The selector.");
            assertComment(result, unit, 4, "The Class StatementLocal.");
            assertComment(result, unit, 5, "The statement value.");
            assertComment(result, unit, 5, "The Class StatementNested.");
            assertComment(result, unit, 6, "The nested value.");
            assertComment(result, unit, 4, "The Class BlockLocal.");
            assertComment(result, unit, 5, "The block value.");
            assertComment(result, unit, 5, "The Class NestedBlock.");
            assertComment(result, unit, 6, "The nested block value.");
            assertComment(result, unit, 5, "The Class NextLineBlock.");
            assertComment(result, unit, 6, "The next line value.");
            assertComment(result, unit, 4, "The Class ExpressionLocal.");
            assertComment(result, unit, 5, "The expression value.");
            assertComment(result, unit, 5, "The Class ExpressionNested.");
            assertComment(result, unit, 6, "Nested method.");
            assertComment(result, unit, 4, "The Class RuleLocal.");
            assertComment(result, unit, 5, "The rule value.");
            assertComment(result, unit, 4, "The arrow value.");
            assertConstructor(result, unit, 5, "StatementLocal", "statement local");
            assertConstructor(result, unit, 6, "StatementNested", "statement nested");
            assertConstructor(result, unit, 5, "BlockLocal", "block local");
            assertConstructor(result, unit, 6, "NestedBlock", "nested block");
            assertConstructor(result, unit, 6, "NextLineBlock", "next line block");
            assertConstructor(result, unit, 5, "ExpressionLocal", "expression local");
            assertConstructor(result, unit, 6, "ExpressionNested", "expression nested");
            assertConstructor(result, unit, 5, "RuleLocal", "rule local");
            Assertions.assertEquals(result, engine.processSource(result));
            final var file = this.tempDir.resolve("Example.java");
            Files.writeString(file, result);
            final var diagnostics = new ByteArrayOutputStream();
            Assertions.assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, diagnostics, "-d",
                    this.tempDir.toString(), file.toString()), diagnostics.toString(StandardCharsets.UTF_8));
        }
    }

    /**
     * Assert comment.
     *
     * @param source
     *            the source
     * @param unit
     *            the unit
     * @param level
     *            the level
     * @param text
     *            the text
     */
    private static void assertComment(final String source, final String unit, final int level, final String text) {
        final var indent = unit.repeat(level);
        final var multiline = "\n" + indent + "/**\n" + indent + " * " + text + "\n" + indent + " */";
        final var singleline = "\n" + indent + "/** " + text + " */";
        Assertions.assertTrue(source.contains(multiline) || source.contains(singleline), source);
    }

    /**
     * Assert constructor.
     *
     * @param source
     *            the source
     * @param unit
     *            the unit
     * @param level
     *            the level
     * @param name
     *            the name
     * @param description
     *            the description
     */
    private static void assertConstructor(final String source, final String unit, final int level, final String name,
            final String description) {
        Assertions.assertTrue(source.contains("\n" + unit.repeat(level) + name + "()"), source);
        assertComment(source, unit, level, "Instantiates a new " + description + ".");
    }
}
