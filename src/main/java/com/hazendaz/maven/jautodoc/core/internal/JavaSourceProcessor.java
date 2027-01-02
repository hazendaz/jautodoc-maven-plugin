/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core.internal;

import com.google.common.base.Splitter;
import com.hazendaz.maven.jautodoc.core.JautodocConfiguration;
import com.hazendaz.maven.jautodoc.core.JautodocMode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.compiler.IProblem;
import org.eclipse.jdt.core.dom.AST;
import org.eclipse.jdt.core.dom.ASTNode;
import org.eclipse.jdt.core.dom.ASTParser;
import org.eclipse.jdt.core.dom.ASTVisitor;
import org.eclipse.jdt.core.dom.Annotation;
import org.eclipse.jdt.core.dom.AnnotationTypeDeclaration;
import org.eclipse.jdt.core.dom.AnnotationTypeMemberDeclaration;
import org.eclipse.jdt.core.dom.ArrayType;
import org.eclipse.jdt.core.dom.BodyDeclaration;
import org.eclipse.jdt.core.dom.CompilationUnit;
import org.eclipse.jdt.core.dom.EnumConstantDeclaration;
import org.eclipse.jdt.core.dom.EnumDeclaration;
import org.eclipse.jdt.core.dom.FieldDeclaration;
import org.eclipse.jdt.core.dom.ITypeBinding;
import org.eclipse.jdt.core.dom.ImportDeclaration;
import org.eclipse.jdt.core.dom.Initializer;
import org.eclipse.jdt.core.dom.Javadoc;
import org.eclipse.jdt.core.dom.MarkerAnnotation;
import org.eclipse.jdt.core.dom.MemberValuePair;
import org.eclipse.jdt.core.dom.MethodDeclaration;
import org.eclipse.jdt.core.dom.Modifier;
import org.eclipse.jdt.core.dom.Name;
import org.eclipse.jdt.core.dom.NormalAnnotation;
import org.eclipse.jdt.core.dom.RecordDeclaration;
import org.eclipse.jdt.core.dom.SimpleName;
import org.eclipse.jdt.core.dom.SimpleType;
import org.eclipse.jdt.core.dom.SingleVariableDeclaration;
import org.eclipse.jdt.core.dom.TagElement;
import org.eclipse.jdt.core.dom.TextElement;
import org.eclipse.jdt.core.dom.Type;
import org.eclipse.jdt.core.dom.TypeDeclaration;
import org.eclipse.jdt.core.dom.TypeParameter;
import org.eclipse.jdt.core.dom.VariableDeclarationFragment;
import org.eclipse.jdt.core.dom.rewrite.ASTRewrite;
import org.eclipse.jdt.core.dom.rewrite.ITrackedNodePosition;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Parses a Java source string with the Eclipse JDT AST (no workspace required), then inserts or replaces Javadoc
 * comments according to the supplied {@link JautodocConfiguration}.
 * <p>
 * Processing strategy:
 * <ol>
 * <li>Parse the source with {@link ASTParser} ({@code K_COMPILATION_UNIT}, no bindings needed).
 * <li>Walk the AST and collect {@link JavadocEdit} objects.
 * <li>Sort edits by descending offset and apply them to the source {@link StringBuilder} so that earlier offsets are
 * not disturbed.
 * </ol>
 */
public final class JavaSourceProcessor {

    /** The logger. */
    private static final Logger logger = LoggerFactory.getLogger(JavaSourceProcessor.class);

    /** The config. */
    private final JautodocConfiguration config;
    /** The generator. */
    private final CommentTextGenerator generator;
    /** The source-analysis classpath. */
    private final List<String> classpath;
    /** Maven's main and test source roots. */
    private final List<Path> mainRoots;
    /** The test roots. */
    private final List<Path> testRoots;
    /** The constructor warning handler. */
    private final Consumer<String> warningHandler;

    /**
     * Instantiates a new java source processor.
     *
     * @param config
     *            the config
     */
    public JavaSourceProcessor(final JautodocConfiguration config) {
        this(config, List.of(), JavaSourceProcessor.logger::warn);
    }

    /**
     * Creates a processor with an explicit source-analysis classpath and warning handler.
     *
     * @param config
     *            the configuration
     * @param classpath
     *            classpath entries for resolving source types
     * @param warningHandler
     *            receives constructor-generation warnings
     */
    public JavaSourceProcessor(final JautodocConfiguration config, final List<String> classpath,
            final Consumer<String> warningHandler) {
        this(config, classpath, List.of(), List.of(), warningHandler);
    }

    /**
     * Creates a processor with Maven source roots for binding resolution.
     *
     * @param config
     *            the configuration
     * @param classpath
     *            classpath entries for resolving source types
     * @param mainRoots
     *            main source roots
     * @param testRoots
     *            test source roots
     * @param warningHandler
     *            receives constructor-generation warnings
     */
    public JavaSourceProcessor(final JautodocConfiguration config, final List<String> classpath,
            final List<String> mainRoots, final List<String> testRoots, final Consumer<String> warningHandler) {
        this.config = config;
        this.generator = new CommentTextGenerator(config.isPreserveAcronyms());
        this.classpath = List.copyOf(classpath);
        this.mainRoots = JavaSourceProcessor.existingRoots(mainRoots);
        this.testRoots = JavaSourceProcessor.existingRoots(testRoots);
        this.warningHandler = java.util.Objects.requireNonNull(warningHandler);
    }

    /**
     * Processes the given Java source string and returns the (possibly modified) result.
     *
     * @param source
     *            the source
     *
     * @return the string
     */
    public String process(final String source) {
        return this.process(source, null);
    }

    /**
     * Processes source with its file location available for resolving sibling source types.
     *
     * @param source
     *            the source
     * @param file
     *            the source file, or null when processing in memory
     *
     * @return the processed source
     */
    public String process(final String source, final Path file) {
        return this.process(source, file, true, Set.of());
    }

    /**
     * Process.
     *
     * @param input
     *            the source
     * @param file
     *            the file
     * @param generateConstructors
     *            the generate constructors
     * @param generatedConstructorOffsets
     *            the generated constructor offsets
     *
     * @return the string
     */
    private String process(final String input, final Path file, final boolean generateConstructors,
            final Set<Integer> generatedConstructorOffsets) {
        if (this.config.isHeaderOnly()) {
            return input; // header-only mode: skip all Javadoc changes
        }
        if (this.config.isUseMarkdown() && this.config.getJavaLanguageLevel() < 23) {
            throw new IllegalArgumentException("Markdown Javadoc requires the project compiler source/release level "
                    + "to be Java 23 or newer; detected Java " + this.config.getJavaLanguageLevel());
        }

        final var parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setSource(input.toCharArray());
        parser.setKind(ASTParser.K_COMPILATION_UNIT);
        final var filename = file == null ? "" : file.getFileName().toString();
        final var packageInfo = "package-info.java".equals(filename);
        final var moduleInfo = "module-info.java".equals(filename);
        if (packageInfo || moduleInfo) {
            parser.setUnitName(filename);
        }

        final Map<String, String> options = JavaCore.getOptions();
        final var javaVersion = Integer
                .toString(JavaSourceProcessor.parserLanguageLevel(this.config.getJavaLanguageLevel()));
        options.put(JavaCore.COMPILER_SOURCE, javaVersion);
        options.put(JavaCore.COMPILER_COMPLIANCE, javaVersion);
        options.put(JavaCore.COMPILER_CODEGEN_TARGET_PLATFORM, javaVersion);
        new SourceFormatting(this.config).configure(options);
        parser.setCompilerOptions(options);

        var cu = (CompilationUnit) parser.createAST(null);
        final var source = DocumentationCleanup.apply(cu, input, this.config);
        if (!source.equals(input)) {
            parser.setSource(source.toCharArray());
            parser.setUnitName(filename);
            parser.setCompilerOptions(options);
            cu = (CompilationUnit) parser.createAST(null);
        }
        if (packageInfo || moduleInfo) {
            final var visitor = new JavadocVisitor(source, this.config, this.generator, Map.of(), new ArrayList<>(),
                    Set.of(), false);
            if (packageInfo && cu.getPackage() != null) {
                final var declaration = cu.getPackage();
                if (excluded(declaration.annotations(), this.config)) {
                    return source;
                }
                return visitor.documentSpecialDeclaration(declaration, declaration.getJavadoc(),
                        "The " + declaration.getName().getFullyQualifiedName() + " package.");
            }
            if (moduleInfo && cu.getModule() != null) {
                final var declaration = cu.getModule();
                return visitor.documentSpecialDeclaration(declaration, declaration.getJavadoc(),
                        "The " + declaration.getName().getFullyQualifiedName() + " module.");
            }
            return source;
        }
        final var hasRecordConstructor = new boolean[1];
        cu.accept(new ASTVisitor() {
            @Override
            public boolean visit(final MethodDeclaration node) {
                if (node.isConstructor() && node.getParent() instanceof RecordDeclaration) {
                    hasRecordConstructor[0] = true;
                }
                return true;
            }
        });
        final String initialDocumentation;
        if (hasRecordConstructor[0] && this.config.isCommentMethods()) {
            final var root = JavaSourceProcessor.sourceRoot(cu, file);
            final var unitName = root == null ? "Source.java"
                    : root.relativize(file.toAbsolutePath().normalize()).toString();
            parser.setUnitName(unitName);
            this.configureBindings(parser, root, file);
            parser.setCompilerOptions(options);
            initialDocumentation = ResolvedAst.process(parser, source, unitName, options,
                    resolved -> this.document(source, generatedConstructorOffsets, resolved));
        } else {
            initialDocumentation = this.document(source, generatedConstructorOffsets, cu);
        }

        var documented = initialDocumentation;
        if (this.config.getMode() == JautodocMode.COMPLETE) {
            final var completionParser = ASTParser.newParser(AST.getJLSLatest());
            completionParser.setSource(documented.toCharArray());
            completionParser.setCompilerOptions(options);
            final var completedUnit = (CompilationUnit) completionParser.createAST(null);
            final List<JavadocEdit> orderingEdits = new ArrayList<>();
            completedUnit.accept(new JavadocVisitor(documented, this.config, this.generator, Map.of(), orderingEdits,
                    Set.of(), true));
            orderingEdits.sort(Comparator.comparingInt((final JavadocEdit e) -> e.offset).reversed());
            final var ordered = new StringBuilder(documented);
            for (final var edit : orderingEdits) {
                ordered.replace(edit.offset, edit.offset + edit.length, edit.text);
            }
            documented = ordered.toString();
        }
        if (generateConstructors && this.config.isGenerateImplicitConstructors() && this.config.isCommentTypes()
                && this.config.isCommentMethods() && this.config.isCreateDummyComment()) {
            final var root = JavaSourceProcessor.sourceRoot(cu, file);
            final var unitName = root == null ? "Source.java"
                    : root.relativize(file.toAbsolutePath().normalize()).toString();
            return this.generateImplicitConstructors(documented, options, root, unitName, file);
        }
        return documented;
    }

    /**
     * Document.
     *
     * @param source
     *            the source
     * @param generatedConstructorOffsets
     *            the generated constructor offsets
     * @param cu
     *            the cu
     *
     * @return the string
     */
    private String document(final String source, final Set<Integer> generatedConstructorOffsets,
            final CompilationUnit cu) {
        // Pre-build field-name → existing-Javadoc-text map for getterSetterFromField feature
        final var fieldJavadocMap = this.buildFieldJavadocMap(cu, source);

        final List<JavadocEdit> edits = new ArrayList<>();
        cu.accept(new JavadocVisitor(source, this.config, this.generator, fieldJavadocMap, edits,
                generatedConstructorOffsets, false));

        // Apply in descending offset order to preserve positions
        edits.sort(Comparator.comparingInt((final JavadocEdit e) -> e.offset).reversed());

        final var sb = new StringBuilder(source);
        for (final JavadocEdit edit : edits) {
            sb.replace(edit.offset, edit.offset + edit.length, edit.text);
        }
        return sb.toString();
    }

    /**
     * Keeps the historical Java 21 parser baseline for traditional projects, while using configured Java 23+ levels for
     * Markdown comments and clamping newer language levels to the parser's latest supported version.
     *
     * @param configuredLevel
     *            the configured project level
     *
     * @return the parser level
     */
    public static int parserLanguageLevel(final int configuredLevel) {
        if (configuredLevel < 23) {
            return 21;
        }
        final var latest = JavaCore.latestSupportedJavaVersion();
        final var latestLevel = Integer.parseInt(latest);
        return Math.min(configuredLevel, latestLevel);
    }

    /**
     * Source root.
     *
     * @param cu
     *            the cu
     * @param file
     *            the file
     *
     * @return the path
     */
    private static Path sourceRoot(final CompilationUnit cu, final Path file) {
        if (file == null) {
            return null;
        }
        var root = file.toAbsolutePath().normalize().getParent();
        if (cu.getPackage() != null) {
            final var segments = Splitter.on('.').splitToList(cu.getPackage().getName().getFullyQualifiedName());
            for (var i = segments.size() - 1; i >= 0; i--) {
                if (root == null || root.getFileName() == null
                        || !root.getFileName().toString().equals(segments.get(i))) {
                    return null;
                }
                root = root.getParent();
            }
        }
        return root;
    }

    /**
     * Existing roots.
     *
     * @param roots
     *            the roots
     *
     * @return the list
     */
    private static List<Path> existingRoots(final List<String> roots) {
        return roots.stream().map(Path::of).map(path -> path.toAbsolutePath().normalize()).filter(Files::isDirectory)
                .distinct().toList();
    }

    /**
     * Configure bindings.
     *
     * @param parser
     *            the parser
     * @param inferredRoot
     *            the inferred root
     * @param file
     *            the file
     */
    private void configureBindings(final ASTParser parser, final Path inferredRoot, final Path file) {
        final var analysisClasspath = new java.util.LinkedHashSet<>(this.classpath);
        final var roots = new java.util.LinkedHashSet<>(this.mainRoots);
        if (file != null && this.testRoots.stream().anyMatch(file.toAbsolutePath().normalize()::startsWith)) {
            analysisClasspath.addAll(this.config.getTestClasspath());
            roots.addAll(this.testRoots);
        }
        if (inferredRoot != null) {
            roots.add(inferredRoot);
        }
        final var sourcePaths = roots.stream().map(Path::toString).toArray(String[]::new);
        final var encodings = roots.stream().map(root -> this.config.getEncoding().name()).toArray(String[]::new);
        parser.setEnvironment(analysisClasspath.toArray(new String[0]), sourcePaths, encodings, true);
        parser.setResolveBindings(true);
        parser.setBindingsRecovery(true);
    }

    /**
     * Generate implicit constructors.
     *
     * @param source
     *            the source
     * @param options
     *            the options
     * @param sourceRoot
     *            the source root
     * @param unitName
     *            the unit name
     * @param file
     *            the file
     *
     * @return the string
     */
    private String generateImplicitConstructors(final String source, final Map<String, String> options,
            final Path sourceRoot, final String unitName, final Path file) {
        final var parser = ASTParser.newParser(AST.getJLSLatest());
        parser.setUnitName(unitName);
        this.configureBindings(parser, sourceRoot, file);
        parser.setCompilerOptions(options);
        return ResolvedAst.process(parser, source, unitName, options,
                cu -> this.generateImplicitConstructors(source, options, unitName, cu));
    }

    // JDT exposes these structural child lists as raw Lists; the inserted node types match each list's property.
    /**
     * Generate implicit constructors.
     *
     * @param source
     *            the source
     * @param options
     *            the options
     * @param unitName
     *            the unit name
     * @param cu
     *            the cu
     *
     * @return the string
     */
    @SuppressWarnings("unchecked")
    private String generateImplicitConstructors(final String source, final Map<String, String> options,
            final String unitName, final CompilationUnit cu) {
        final var rewrite = ASTRewrite.create(cu.getAST());
        final List<ITrackedNodePosition> generatedUtilityConstructors = new ArrayList<>();
        final var visitor = new JavadocVisitor(source, this.config, this.generator, Map.of(), new ArrayList<>(),
                Set.of(), false);
        cu.accept(new ASTVisitor() {
            @Override
            public boolean preVisit2(final ASTNode node) {
                return !(node instanceof BodyDeclaration declaration)
                        || !excluded(declaration.modifiers(), JavaSourceProcessor.this.config);
            }

            @Override
            public boolean visit(final TypeDeclaration node) {
                if (node.isInterface() || !visitor.shouldCommentByVisibility(node.getModifiers())
                        || JavaSourceProcessor.hasConstructor(node)
                        || JavaSourceProcessor.hasLombokConstructor(node, cu)) {
                    return true;
                }
                if (hasTestAnnotation(node, cu) || java.util.Arrays.stream(node.getMethods())
                        .anyMatch(method -> hasTestAnnotation(method, cu))) {
                    logger.debug("Leaving test constructor implicit for {} in {}", node.getName(), unitName);
                    return true;
                }
                if (JavaSourceProcessor.hasUnresolvedSuperclass(node)) {
                    JavaSourceProcessor.this.warningHandler.accept("Skipping constructor for "
                            + node.getName().getIdentifier() + " in " + unitName + ": superclass "
                            + node.getSuperclassType() + " cannot be resolved; check the source-analysis classpath");
                    return true;
                }
                if (JavaSourceProcessor.hasInvalidDefault(cu, node)) {
                    JavaSourceProcessor.this.warningHandler
                            .accept("Skipping constructor for " + node.getName().getIdentifier() + " in " + unitName
                                    + ": invalid implicit superclass constructor call");
                    return true;
                }

                final var utilityClass = JavaSourceProcessor.isStaticUtilityClass(node);
                final var superclass = node.getSuperclassType();
                if (utilityClass && superclass != null) {
                    final var throwable = node.getAST().resolveWellKnownType("java.lang.Throwable");
                    if (throwable == null) {
                        JavaSourceProcessor.this.warningHandler.accept("Skipping constructor for "
                                + node.getName().getIdentifier() + " in " + unitName
                                + ": java.lang.Throwable cannot be resolved; check the source-analysis classpath");
                        return true;
                    }
                    if (superclass.resolveBinding().isAssignmentCompatible(throwable)) {
                        return true;
                    }
                }

                final var ast = node.getAST();
                final var constructor = ast.newMethodDeclaration();
                constructor.setConstructor(true);
                constructor.setName(ast.newSimpleName(node.getName().getIdentifier()));
                constructor.setBody(ast.newBlock());
                final var modifiers = node.getModifiers();
                if (utilityClass && JavaSourceProcessor.this.config.isMakeUtilityConstructorsPrivate()
                        && superclass == null && node.superInterfaceTypes().isEmpty() && !hasAnnotation(node)
                        && java.util.Arrays.stream(node.getMethods()).noneMatch(JavaSourceProcessor::hasAnnotation)) {
                    constructor.modifiers().add(ast.newModifier(Modifier.ModifierKeyword.PRIVATE_KEYWORD));
                    constructor.getBody().statements().add(rewrite.createStringPlaceholder(
                            "// Do not allow 'public' instantiation.", ASTNode.EMPTY_STATEMENT));
                    if (JavaSourceProcessor.this.config.isUseMarkdown()) {
                        generatedUtilityConstructors.add(rewrite.track(constructor));
                    }
                } else if (Modifier.isPublic(modifiers) || JavaSourceProcessor.isImplicitlyPublic(node)) {
                    constructor.modifiers().add(ast.newModifier(Modifier.ModifierKeyword.PUBLIC_KEYWORD));
                } else if (Modifier.isProtected(modifiers)) {
                    constructor.modifiers().add(ast.newModifier(Modifier.ModifierKeyword.PROTECTED_KEYWORD));
                } else if (Modifier.isPrivate(modifiers)) {
                    constructor.modifiers().add(ast.newModifier(Modifier.ModifierKeyword.PRIVATE_KEYWORD));
                }
                if (!JavaSourceProcessor.this.config.isUseMarkdown()) {
                    final var javadoc = ast.newJavadoc();
                    final var tag = ast.newTagElement();
                    final var text = ast.newTextElement();
                    final var prefix = JavaSourceProcessor.this.config.isAddTodoForAutodoc() ? "TODO " : "";
                    text.setText(prefix + JavaSourceProcessor.this.generator
                            .generateConstructorComment(node.getName().getIdentifier()));
                    tag.fragments().add(text);
                    javadoc.tags().add(tag);
                    constructor.setJavadoc(javadoc);
                }
                final var declarations = rewrite.getListRewrite(node, TypeDeclaration.BODY_DECLARATIONS_PROPERTY);
                final var fields = node.getFields();
                final var methods = node.getMethods();
                if (fields.length > 0) {
                    declarations.insertAfter(constructor, fields[fields.length - 1], null);
                } else if (methods.length > 0) {
                    declarations.insertBefore(constructor, methods[0], null);
                } else {
                    declarations.insertLast(constructor, null);
                }
                return true;
            }
        });
        final var document = new Document(source);
        try {
            rewrite.rewriteAST(document, options).apply(document);
        } catch (final BadLocationException e) {
            throw new IllegalStateException("Unable to insert implicit constructors", e);
        }
        final var rewritten = document.get();
        if (this.config.isUseMarkdown()) {
            final Set<Integer> offsets = new HashSet<>();
            for (final var position : generatedUtilityConstructors) {
                offsets.add(position.getStartPosition());
            }
            return this.process(rewritten, null, false, offsets);
        }
        return rewritten;
    }

    /**
     * Is static utility class.
     *
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    private static boolean isStaticUtilityClass(final TypeDeclaration node) {
        if (!Modifier.isFinal(node.getModifiers()) || node.getFields().length + node.getMethods().length == 0) {
            return false;
        }
        for (final FieldDeclaration field : node.getFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                return false;
            }
        }
        for (final MethodDeclaration method : node.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers())) {
                return false;
            }
        }
        for (final Object declaration : node.bodyDeclarations()) {
            if (declaration instanceof Initializer initializer && !Modifier.isStatic(initializer.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Has constructor.
     *
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    private static boolean hasConstructor(final TypeDeclaration node) {
        for (final MethodDeclaration method : node.getMethods()) {
            if (method.isConstructor()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Has lombok constructor.
     *
     * @param node
     *            the node
     * @param cu
     *            the cu
     *
     * @return true, if successful
     */
    private static boolean hasLombokConstructor(final TypeDeclaration node, final CompilationUnit cu) {
        for (final Object modifier : node.modifiers()) {
            if (modifier instanceof Annotation annotation) {
                if (JavaSourceProcessor.isLombokBuilderOrValueAnnotation(annotation, cu)
                        || (JavaSourceProcessor.isLombokConstructorAnnotation(annotation, cu)
                                && !JavaSourceProcessor.isLombokConstructorDisabled(annotation))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Is lombok builder or value annotation.
     *
     * @param annotation
     *            the annotation
     * @param cu
     *            the cu
     *
     * @return true, if successful
     */
    private static boolean isLombokBuilderOrValueAnnotation(final Annotation annotation, final CompilationUnit cu) {
        final var name = annotation.getTypeName().getFullyQualifiedName();
        final var simpleName = name.substring(name.lastIndexOf('.') + 1);
        return Set.of("Builder", "Value").contains(simpleName)
                && JavaSourceProcessor.isLombokAnnotation(annotation, cu, "lombok", simpleName);
    }

    /**
     * Is lombok constructor annotation.
     *
     * @param annotation
     *            the annotation
     * @param cu
     *            the cu
     *
     * @return true, if successful
     */
    private static boolean isLombokConstructorAnnotation(final Annotation annotation, final CompilationUnit cu) {
        final var name = annotation.getTypeName().getFullyQualifiedName();
        final var simpleName = name.substring(name.lastIndexOf('.') + 1);
        final String packageName;
        if (simpleName.equals("UtilityClass")) {
            packageName = "lombok.experimental";
        } else if (Set.of("NoArgsConstructor", "RequiredArgsConstructor", "AllArgsConstructor").contains(simpleName)) {
            packageName = "lombok";
        } else {
            return false;
        }
        return JavaSourceProcessor.isLombokAnnotation(annotation, cu, packageName, simpleName);
    }

    /**
     * Is lombok annotation.
     *
     * @param annotation
     *            the annotation
     * @param cu
     *            the cu
     * @param packageName
     *            the lombok package
     * @param simpleName
     *            the annotation name
     *
     * @return true, if successful
     */
    private static boolean isLombokAnnotation(final Annotation annotation, final CompilationUnit cu,
            final String packageName, final String simpleName) {
        final var name = annotation.getTypeName().getFullyQualifiedName();
        final var qualifiedName = packageName + "." + simpleName;
        final var binding = annotation.resolveTypeBinding();
        if (binding != null && !binding.isRecovered()) {
            return binding.getQualifiedName().equals(qualifiedName);
        }
        if (name.contains(".")) {
            return name.equals(qualifiedName);
        }
        var lombokOnDemand = false;
        for (final Object item : cu.imports()) {
            final var declaration = (ImportDeclaration) item;
            if (declaration.isStatic()) {
                continue;
            }
            final var imported = declaration.getName().getFullyQualifiedName();
            if (declaration.isOnDemand()) {
                lombokOnDemand |= imported.equals(packageName);
            } else if (imported.endsWith("." + simpleName)) {
                return imported.equals(qualifiedName);
            }
        }
        return lombokOnDemand
                || (cu.getPackage() != null && cu.getPackage().getName().getFullyQualifiedName().equals(packageName));
    }

    /**
     * Is lombok constructor disabled.
     *
     * @param annotation
     *            the annotation
     *
     * @return true, if successful
     */
    private static boolean isLombokConstructorDisabled(final Annotation annotation) {
        if (annotation instanceof NormalAnnotation normal) {
            for (final Object item : normal.values()) {
                final var pair = (MemberValuePair) item;
                if (pair.getName().getIdentifier().equals("access") && pair.getValue() instanceof Name name
                        && (name.getFullyQualifiedName().equals("NONE")
                                || name.getFullyQualifiedName().equals("AccessLevel.NONE")
                                || name.getFullyQualifiedName().equals("lombok.AccessLevel.NONE"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Is implicitly public.
     *
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    private static boolean isImplicitlyPublic(final TypeDeclaration node) {
        final var parent = node.getParent();
        return parent instanceof AnnotationTypeDeclaration
                || (parent instanceof TypeDeclaration type && type.isInterface());
    }

    /**
     * Has unresolved superclass.
     *
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    private static boolean hasUnresolvedSuperclass(final TypeDeclaration node) {
        final var superclass = node.getSuperclassType();
        if (superclass == null) {
            return false;
        }
        final var binding = superclass.resolveBinding();
        return binding == null || binding.isRecovered();
    }

    /**
     * Has invalid default.
     *
     * @param cu
     *            the cu
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    private static boolean hasInvalidDefault(final CompilationUnit cu, final TypeDeclaration node) {
        for (final IProblem problem : cu.getProblems()) {
            final var id = problem.getID();
            if ((id == IProblem.UndefinedConstructorInDefaultConstructor
                    || id == IProblem.NotVisibleConstructorInDefaultConstructor
                    || id == IProblem.AmbiguousConstructorInDefaultConstructor
                    || id == IProblem.UnhandledExceptionInDefaultConstructor)
                    && problem.getSourceStart() >= node.getName().getStartPosition()
                    && problem.getSourceStart() < node.getName().getStartPosition() + node.getName().getLength()) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Pre-pass: field javadoc map
    // -------------------------------------------------------------------------

    /**
     * Build field javadoc map.
     *
     * @param cu
     *            the cu
     * @param source
     *            the source
     *
     * @return the map
     */
    private Map<String, String> buildFieldJavadocMap(final CompilationUnit cu, final String source) {
        final Map<String, String> map = new HashMap<>();
        if (!this.config.isGetterSetterFromField()) {
            return map;
        }
        cu.accept(new ASTVisitor() {
            @Override
            public boolean visit(final FieldDeclaration node) {
                final var jdoc = node.getJavadoc();
                if (jdoc != null) {
                    final var text = source.substring(jdoc.getStartPosition(),
                            jdoc.getStartPosition() + jdoc.getLength());
                    for (final Object obj : node.fragments()) {
                        final var frag = (VariableDeclarationFragment) obj;
                        map.put(frag.getName().getIdentifier(), text);
                    }
                } else if (JavaSourceProcessor.this.config.getJavaLanguageLevel() >= 23
                        || JavaSourceProcessor.this.config.isSwitchDocStyle()) {
                    final var markdown = MarkdownJavadoc.find(source, node.getStartPosition());
                    if (markdown != null) {
                        for (final Object obj : node.fragments()) {
                            final var frag = (VariableDeclarationFragment) obj;
                            map.put(frag.getName().getIdentifier(), markdown.text());
                        }
                    }
                }
                return true;
            }
        });
        return map;
    }

    // =========================================================================
    // Inner visitor
    // =========================================================================

    /**
     * The Class JavadocVisitor.
     */
    private static final class JavadocVisitor extends ASTVisitor {

        /** The source. */
        private final String source;
        /** The config. */
        private final JautodocConfiguration config;
        /** The generator. */
        private final CommentTextGenerator generator;
        /** The field javadoc map. */
        private final Map<String, String> fieldJavadocMap;
        /** The edits. */
        private final List<JavadocEdit> edits;
        /** The positions of newly generated utility constructors. */
        private final Set<Integer> generatedConstructorOffsets;
        /** The formatting. */
        private final SourceFormatting formatting;
        /** The line separator. */
        private final String lineSeparator;
        /** The ordering only. */
        private final boolean orderingOnly;

        /**
         * Instantiates a new javadoc visitor.
         *
         * @param source
         *            the source
         * @param config
         *            the config
         * @param generator
         *            the generator
         * @param fieldJavadocMap
         *            the field javadoc map
         * @param edits
         *            the edits
         * @param generatedConstructorOffsets
         *            the generated constructor offsets
         * @param orderingOnly
         *            the ordering only
         */
        JavadocVisitor(final String source, final JautodocConfiguration config, final CommentTextGenerator generator,
                final Map<String, String> fieldJavadocMap, final List<JavadocEdit> edits,
                final Set<Integer> generatedConstructorOffsets, final boolean orderingOnly) {
            this.source = source;
            this.config = config;
            this.generator = generator;
            this.fieldJavadocMap = fieldJavadocMap;
            this.edits = edits;
            this.generatedConstructorOffsets = generatedConstructorOffsets;
            this.formatting = new SourceFormatting(config);
            this.lineSeparator = SourceFormatting.lineSeparator(source);
            this.orderingOnly = orderingOnly;
        }

        // ---- Type declarations ----

        /**
         * Document special declaration.
         *
         * @param node
         *            the node
         * @param existing
         *            the existing
         * @param description
         *            the description
         *
         * @return the string
         */
        private String documentSpecialDeclaration(final ASTNode node, final Javadoc existing,
                final String description) {
            if (!this.config.isCreateDummyComment() || existing != null || this.hasLeadingJavadoc(node)
                    || (this.supportsMarkdownComments()
                            && MarkdownJavadoc.find(this.source, node.getStartPosition()) != null)) {
                return this.source;
            }
            final var desc = this.config.isAddTodoForAutodoc() ? "TODO " + description : description;
            final var indent = this.formatting.indent(node);
            final var text = this.buildJavadocText(desc, List.of(), indent, false, this.config.isUseMarkdown());
            final var offset = this.lineStartOffset(node.getStartPosition());
            if (this.source.substring(offset, node.getStartPosition()).isBlank()) {
                return new StringBuilder(this.source).insert(offset, text + this.lineSeparator).toString();
            }
            return new StringBuilder(this.source)
                    .insert(node.getStartPosition(), this.lineSeparator + text + this.lineSeparator + indent)
                    .toString();
        }

        /**
         * Has leading javadoc.
         *
         * @param node
         *            the node
         *
         * @return true, if successful
         */
        private boolean hasLeadingJavadoc(final ASTNode node) {
            final var unit = (CompilationUnit) node.getRoot();
            for (final Object item : unit.getCommentList()) {
                if (item instanceof Javadoc comment) {
                    final var start = comment.getStartPosition();
                    final var end = start + comment.getLength();
                    if (start == node.getStartPosition() || (end <= node.getStartPosition()
                            && this.source.substring(end, node.getStartPosition()).isBlank())) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public boolean preVisit2(final ASTNode node) {
            return !(node instanceof BodyDeclaration declaration) || !excluded(declaration.modifiers(), this.config);
        }

        @Override
        public boolean visit(final TypeDeclaration node) {
            if (this.config.isCommentTypes() && this.shouldCommentByVisibility(node.getModifiers())) {
                final var name = node.getName().getIdentifier();
                final var desc = this.generator.generateTypeComment(name, node.isInterface(), false, false);
                this.addJavadocEdit(node, desc, this.buildTypeParameterTags(node.typeParameters()));
            }
            return true; // always recurse into body
        }

        @Override
        public boolean visit(final EnumDeclaration node) {
            if (this.config.isCommentTypes() && this.shouldCommentByVisibility(node.getModifiers())) {
                final var name = node.getName().getIdentifier();
                final var desc = this.generator.generateTypeComment(name, false, true, false);
                this.addJavadocEdit(node, desc, List.of());
            }
            return true;
        }

        @Override
        public boolean visit(final RecordDeclaration node) {
            if (this.config.isCommentTypes() && this.shouldCommentByVisibility(node.getModifiers())) {
                final var name = node.getName().getIdentifier();
                final var tags = this.buildTypeParameterTags(node.typeParameters());
                this.addParameterTags(tags, node.recordComponents());
                this.addJavadocEdit(node, "The Record " + name + ".", tags);
            }
            return true;
        }

        @Override
        public boolean visit(final AnnotationTypeDeclaration node) {
            if (this.config.isCommentTypes() && this.shouldCommentByVisibility(node.getModifiers())) {
                final var name = node.getName().getIdentifier();
                final var desc = this.generator.generateTypeComment(name, false, false, true);
                this.addJavadocEdit(node, desc, List.of());
            }
            return true;
        }

        // ---- Field declarations ----

        @Override
        public boolean visit(final EnumConstantDeclaration node) {
            if (this.config.isCommentFields() && this.config.isVisibilityPublic()) {
                var desc = this.generator.generateFieldComment(node.getName().getIdentifier());
                if (this.config.isAddTodoForAutodoc()) {
                    desc = "TODO " + desc;
                }
                this.addJavadocEdit(node, desc, List.of());
            }
            return true;
        }

        @Override
        public boolean visit(final FieldDeclaration node) {
            if (!this.config.isCommentFields() || !this.shouldCommentByVisibility(node.getModifiers())
                    || node.fragments().isEmpty()) {
                return true;
            }
            final var first = (VariableDeclarationFragment) node.fragments().get(0);
            final var fieldName = first.getName().getIdentifier();
            var desc = this.generator.generateFieldComment(fieldName);
            if (this.config.isAddTodoForAutodoc()) {
                desc = "TODO " + desc;
            }
            this.addJavadocEdit(node, desc, List.of());
            return true;
        }

        // ---- Method / constructor declarations ----

        @Override
        public boolean visit(final AnnotationTypeMemberDeclaration node) {
            if (!this.config.isCommentMethods() || !this.config.isVisibilityPublic()) {
                return true;
            }
            final var name = node.getName().getIdentifier();
            final var isGetter = this.generator.isGetter(name, 0);
            if ((this.config.isGetterSetterOnly() && !isGetter) || (this.config.isExcludeGetterSetter() && isGetter)) {
                return true;
            }
            var desc = isGetter ? this.buildGetterDesc(name) : this.generator.generateMethodComment(name);
            if (this.config.isAddTodoForAutodoc()) {
                desc = "TODO " + desc;
            }
            final var returnType = node.getType().toString();
            final var fieldName = isGetter ? this.generator.getFieldFromGetter(name) : null;
            final var returnDesc = fieldName != null && !"boolean".equals(returnType) && !"Boolean".equals(returnType)
                    ? this.generator.generateParamComment(fieldName)
                    : this.generator.generateReturnComment(returnType);
            this.addJavadocEdit(node, desc, List.of("@return " + returnDesc));
            return true;
        }

        @Override
        public boolean visit(final MethodDeclaration node) {
            // Skip methods that override/implement a parent or interface method
            if (!this.config.isCommentMethods() || this.isRecordComponentMember(node)
                    || (!this.shouldCommentByVisibility(node.getModifiers())
                            && !this.generatedConstructorOffsets.contains(node.getStartPosition()))
                    || ((this.config.isExcludeOverrides() || this.config.isRemoveInheritDoc())
                            && JavaSourceProcessor.hasOverrideAnnotation(node))) {
                return true;
            }

            final var name = node.getName().getIdentifier();
            final var paramCount = node.parameters().size();
            final var isGetter = this.generator.isGetter(name, paramCount);
            final var isSetter = this.generator.isSetter(name, paramCount);

            // Apply getter/setter filters
            if (this.config.isGetterSetterOnly() && !isGetter && !isSetter && !node.isConstructor()) {
                return true;
            }
            if (this.config.isExcludeGetterSetter() && (isGetter || isSetter)) {
                return true;
            }

            // Build description
            var desc = this.buildMethodDescription(node, name, isGetter, isSetter);
            if (this.config.isAddTodoForAutodoc()) {
                desc = "TODO " + desc;
            }

            // Build tag lines
            final var tags = this.buildMethodTags(node, isGetter);

            this.addJavadocEdit(node, desc, tags);
            return true;
        }

        /**
         * Identifies explicit members whose record component documentation is supplied by the record.
         *
         * @param node
         *            the method or constructor
         *
         * @return whether the member is an accessor or canonical constructor
         */
        private boolean isRecordComponentMember(final MethodDeclaration node) {
            if (!(node.getParent() instanceof final RecordDeclaration record)) {
                return false;
            }
            if (!node.isConstructor()) {
                if (node.parameters().isEmpty()) {
                    for (final Object item : record.recordComponents()) {
                        final var component = (SingleVariableDeclaration) item;
                        if (component.getName().getIdentifier().equals(node.getName().getIdentifier())) {
                            return true;
                        }
                    }
                }
                return false;
            }
            if (node.isCompactConstructor()) {
                return true;
            }
            if (node.parameters().size() != record.recordComponents().size()) {
                return false;
            }
            for (var i = 0; i < node.parameters().size(); i++) {
                final var parameter = (SingleVariableDeclaration) node.parameters().get(i);
                final var component = (SingleVariableDeclaration) record.recordComponents().get(i);
                if (!parameter.getName().getIdentifier().equals(component.getName().getIdentifier())
                        || !this.sameRecordComponentType(parameter, component)
                        || parameter.isVarargs() != component.isVarargs()) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Compares parameter types independently of type annotations and array dimension placement.
         *
         * @param parameter
         *            the constructor parameter
         * @param component
         *            the record component
         *
         * @return whether the types match
         */
        private boolean sameRecordComponentType(final SingleVariableDeclaration parameter,
                final SingleVariableDeclaration component) {
            final var parameterType = parameter.getType();
            final var componentType = component.getType();
            final var parameterDimensions = parameter.extraDimensions().size()
                    + (parameterType instanceof ArrayType array ? array.getDimensions() : 0);
            final var componentDimensions = component.extraDimensions().size()
                    + (componentType instanceof ArrayType array ? array.getDimensions() : 0);
            if (parameterDimensions != componentDimensions) {
                return false;
            }
            final var parameterElement = parameterType instanceof ArrayType array ? array.getElementType()
                    : parameterType;
            final var componentElement = componentType instanceof ArrayType array ? array.getElementType()
                    : componentType;
            final var parameterBinding = parameterElement.resolveBinding();
            final var componentBinding = componentElement.resolveBinding();
            final var parameterResolved = JavadocVisitor.isReliableTypeBinding(parameterBinding);
            final var componentResolved = JavadocVisitor.isReliableTypeBinding(componentBinding);
            if (parameterResolved && componentResolved) {
                return parameterBinding.isEqualTo(componentBinding);
            }
            if (parameterResolved != componentResolved) {
                return false;
            }
            return this.sameUnresolvedType(parameterElement, componentElement);
        }

        /**
         * Checks a type binding and its arguments for unresolved types.
         *
         * @param binding
         *            the type binding
         *
         * @return whether the binding can be compared reliably
         */
        private static boolean isReliableTypeBinding(final ITypeBinding binding) {
            if (binding == null || binding.isRecovered()) {
                return false;
            }
            if (binding.isArray()) {
                return JavadocVisitor.isReliableTypeBinding(binding.getElementType());
            }
            for (final var argument : binding.getTypeArguments()) {
                if (!JavadocVisitor.isReliableTypeBinding(argument)) {
                    return false;
                }
            }
            return !binding.isWildcardType() || binding.getBound() == null
                    || JavadocVisitor.isReliableTypeBinding(binding.getBound());
        }

        /**
         * Compares unresolved type syntax, resolving differing names using the compilation unit's imports.
         *
         * @param left
         *            one type
         * @param right
         *            the other type
         *
         * @return whether the types can be shown to match
         */
        private boolean sameUnresolvedType(final Type left, final Type right) {
            final var pattern = java.util.regex.Pattern
                    .compile("\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*"
                            + "(?:\\.\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*)*");
            final var leftText = this.withoutTypeAnnotations(left).toString();
            final var rightText = this.withoutTypeAnnotations(right).toString();
            final var leftNames = pattern.matcher(leftText);
            final var rightNames = pattern.matcher(rightText);
            final var leftBindings = JavadocVisitor.resolvedTypeNames(left);
            final var rightBindings = JavadocVisitor.resolvedTypeNames(right);
            var leftEnd = 0;
            var rightEnd = 0;
            final var unit = (CompilationUnit) left.getRoot();
            while (leftNames.find()) {
                if (!rightNames.find()
                        || !leftText.substring(leftEnd, leftNames.start()).replaceAll("\\s", "")
                                .equals(rightText.substring(rightEnd, rightNames.start()).replaceAll("\\s", ""))
                        || !this.sameTypeName(leftNames.group(), rightNames.group(), unit, leftBindings,
                                rightBindings)) {
                    return false;
                }
                leftEnd = leftNames.end();
                rightEnd = rightNames.end();
            }
            return !rightNames.find() && leftText.substring(leftEnd).replaceAll("\\s", "")
                    .equals(rightText.substring(rightEnd).replaceAll("\\s", ""));
        }

        /**
         * Collects resolved names even when an enclosing generic type is unresolved.
         *
         * @param type
         *            the type to inspect
         *
         * @return the resolved type names
         */
        private static Map<String, ITypeBinding> resolvedTypeNames(final Type type) {
            final Map<String, ITypeBinding> names = new HashMap<>();
            type.accept(new ASTVisitor() {
                @Override
                public boolean visit(final SimpleType node) {
                    final var binding = node.resolveBinding();
                    if (JavadocVisitor.isReliableTypeBinding(binding)) {
                        names.put(node.getName().getFullyQualifiedName(), binding.getTypeDeclaration());
                    }
                    return true;
                }
            });
            return names;
        }

        /**
         * Matches a simple or nested type name against an explicitly qualified spelling.
         *
         * @param left
         *            one name
         * @param right
         *            the other name
         * @param unit
         *            the compilation unit
         * @param leftBindings
         *            resolved names in the first type
         * @param rightBindings
         *            resolved names in the second type
         *
         * @return whether the names can be shown to match
         */
        private boolean sameTypeName(final String left, final String right, final CompilationUnit unit,
                final Map<String, ITypeBinding> leftBindings, final Map<String, ITypeBinding> rightBindings) {
            final var leftBinding = leftBindings.get(left);
            final var rightBinding = rightBindings.get(right);
            if (leftBinding != null || rightBinding != null) {
                return leftBinding != null && rightBinding != null && leftBinding.isEqualTo(rightBinding);
            }
            return left.equals(right) || this.matchesQualifiedName(left, right, unit)
                    || this.matchesQualifiedName(right, left, unit);
        }

        /**
         * Resolves a shorter name against imports without conflating different qualified names.
         *
         * @param shortName
         *            the shorter name
         * @param qualifiedName
         *            the qualified name
         * @param unit
         *            the compilation unit
         *
         * @return whether the import context identifies the same name
         */
        private boolean matchesQualifiedName(final String shortName, final String qualifiedName,
                final CompilationUnit unit) {
            if (!qualifiedName.endsWith("." + shortName)) {
                return false;
            }
            final var dot = shortName.indexOf('.');
            final var first = dot < 0 ? shortName : shortName.substring(0, dot);
            final var suffix = dot < 0 ? "" : shortName.substring(dot);
            final List<String> wildcards = new ArrayList<>();
            for (final Object item : unit.imports()) {
                final var declaration = (ImportDeclaration) item;
                final var imported = declaration.getName().getFullyQualifiedName();
                if (declaration.isOnDemand()) {
                    wildcards.add(imported);
                } else if (imported.endsWith("." + first)) {
                    return (imported + suffix).equals(qualifiedName);
                }
            }
            final var packageName = unit.getPackage() == null ? ""
                    : unit.getPackage().getName().getFullyQualifiedName();
            if (!packageName.isEmpty() && (packageName + "." + shortName).equals(qualifiedName)) {
                return true;
            }
            if (!wildcards.isEmpty()) {
                // An unresolved on-demand import may conflict with a same-package or java.lang type.
                return false;
            }
            return packageName.isEmpty() && ("java.lang." + shortName).equals(qualifiedName);
        }

        /**
         * Copies a type without annotations so that annotations do not affect signature matching.
         *
         * @param type
         *            the original type
         *
         * @return the copied type
         */
        private Type withoutTypeAnnotations(final Type type) {
            final var copy = (Type) ASTNode.copySubtree(type.getAST(), type);
            final List<ASTNode> annotations = new ArrayList<>();
            copy.accept(new ASTVisitor() {
                @Override
                public boolean preVisit2(final ASTNode node) {
                    if (node instanceof Annotation) {
                        annotations.add(node);
                        return false;
                    }
                    return true;
                }
            });
            annotations.forEach(ASTNode::delete);
            return copy;
        }

        // -------------------------------------------------------------------------
        // Description builders
        // -------------------------------------------------------------------------

        /**
         * Build method description.
         *
         * @param node
         *            the node
         * @param name
         *            the name
         * @param isGetter
         *            the is getter
         * @param isSetter
         *            the is setter
         *
         * @return the string
         */
        private String buildMethodDescription(final MethodDeclaration node, final String name, final boolean isGetter,
                final boolean isSetter) {
            if (node.isConstructor()) {
                final var parent = node.getParent();
                final var className = parent instanceof final TypeDeclaration t ? t.getName().getIdentifier() : name;
                return this.generator.generateConstructorComment(className);
            }
            if (isGetter) {
                return this.buildGetterDesc(name);
            }
            if (isSetter) {
                return this.buildSetterDesc(name);
            }
            return this.generator.generateMethodComment(name);
        }

        /**
         * Build getter desc.
         *
         * @param methodName
         *            the method name
         *
         * @return the string
         */
        private String buildGetterDesc(final String methodName) {
            if (this.config.isGetterSetterFromField()) {
                final var fieldName = this.generator.getFieldFromGetter(methodName);
                final var fieldDoc = this.fieldJavadocMap.get(fieldName);
                if (fieldDoc != null) {
                    final var raw = JavadocVisitor.extractMainDescFromJavadocText(fieldDoc,
                            this.config.isGetterSetterFromFieldFirst());
                    return "Gets the " + JavadocVisitor.lcFirst(raw);
                }
            }
            return this.generator.generateGetterComment(methodName);
        }

        /**
         * Build setter desc.
         *
         * @param methodName
         *            the method name
         *
         * @return the string
         */
        private String buildSetterDesc(final String methodName) {
            if (this.config.isGetterSetterFromField()) {
                final var fieldName = this.generator.getFieldFromSetter(methodName);
                final var fieldDoc = this.fieldJavadocMap.get(fieldName);
                if (fieldDoc != null) {
                    final var raw = JavadocVisitor.extractMainDescFromJavadocText(fieldDoc,
                            this.config.isGetterSetterFromFieldFirst());
                    return "Sets the " + JavadocVisitor.lcFirst(raw);
                }
            }
            return this.generator.generateSetterComment(methodName);
        }

        /**
         * Returns {@code s} with the first character lower-cased.
         *
         * @param s
         *            the s
         *
         * @return the string
         */
        private static String lcFirst(final String s) {
            return Character.toLowerCase(s.charAt(0)) + s.substring(1);
        }

        /**
         * Extracts the main (non-tag) description from a raw Javadoc comment string. Strips the surrounding delimiters
         * and leading {@code *} characters from each line.
         *
         * @param javadocText
         *            the javadoc text
         * @param firstSentenceOnly
         *            the first sentence only
         *
         * @return the string
         */
        private static String extractMainDescFromJavadocText(final String javadocText,
                final boolean firstSentenceOnly) {
            final var markdown = javadocText.stripLeading().startsWith("///");
            final var stripped = markdown ? javadocText : javadocText.replaceAll("^/\\*+", "").replaceAll("\\*/$", "");
            final var lines = stripped.split("\r?\n", -1);
            final var sb = new StringBuilder();
            for (final String line : lines) {
                var trimmed = line.trim();
                if (markdown && trimmed.startsWith("///")) {
                    trimmed = trimmed.substring(3).trim();
                } else if (trimmed.startsWith("*")) {
                    trimmed = trimmed.substring(1).trim();
                }
                if (trimmed.startsWith("@")) {
                    break; // stop before tags
                }
                if (!trimmed.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append(' ');
                    }
                    sb.append(trimmed);
                }
            }
            var result = sb.length() > 0 ? sb.toString() : "field";
            if (firstSentenceOnly) {
                final var dot = result.indexOf('.');
                if (dot >= 0) {
                    result = result.substring(0, dot + 1);
                }
            }
            return result;
        }

        // -------------------------------------------------------------------------
        // Tag builders
        // -------------------------------------------------------------------------

        /**
         * Build method tags.
         *
         * @param node
         *            the node
         * @param isGetter
         *            the is getter
         *
         * @return the list
         */
        private List<String> buildMethodTags(final MethodDeclaration node, final boolean isGetter) {
            final List<String> tags = this.buildTypeParameterTags(node.typeParameters());

            this.addParameterTags(tags, node.parameters());

            // @return (non-void, non-constructor)
            if (node.getReturnType2() != null) {
                final var retType = node.getReturnType2().toString();
                if (!"void".equals(retType)) {
                    String returnDesc;
                    // Boolean getters use "true, if successful" unconditionally
                    if (!isGetter || "boolean".equals(retType) || "Boolean".equals(retType)) {
                        returnDesc = this.generator.generateReturnComment(retType);
                    } else {
                        // For other getters derive @return text from field name
                        final var methodName = node.getName().getIdentifier();
                        final var fieldName = this.generator.getFieldFromGetter(methodName);
                        returnDesc = this.generator.generateParamComment(fieldName);
                    }
                    tags.add("@return " + returnDesc);
                }
            }

            // @throws
            for (final Object obj : node.thrownExceptionTypes()) {
                final var exType = (Type) obj;
                final var exName = exType.toString();
                tags.add("@throws " + exName + " " + this.generator.generateThrowsComment(exName));
            }

            return tags;
        }

        /**
         * Adds tags for method parameters or record components.
         *
         * @param tags
         *            the tags to append to
         * @param parameters
         *            the parameter declarations
         */
        private void addParameterTags(final List<String> tags, final List<?> parameters) {
            for (final Object obj : parameters) {
                final var param = (SingleVariableDeclaration) obj;
                final var name = param.getName().getIdentifier();
                tags.add("@param " + name + " " + this.generator.generateParamComment(name));
            }
        }

        /**
         * Build type parameter tags.
         *
         * @param parameters
         *            the parameters
         *
         * @return the list
         */
        private List<String> buildTypeParameterTags(final List<?> parameters) {
            final List<String> tags = new ArrayList<>();
            for (final Object item : parameters) {
                final var name = ((TypeParameter) item).getName().getIdentifier();
                tags.add("@param <" + name + "> " + this.generator.generateParamComment(name));
            }
            return tags;
        }

        // -------------------------------------------------------------------------
        // Edit builders
        // -------------------------------------------------------------------------

        /**
         * Add javadoc edit.
         *
         * @param node
         *            the node
         * @param description
         *            the description
         * @param tagLines
         *            the tag lines
         */
        private void addJavadocEdit(final BodyDeclaration node, final String description, final List<String> tagLines) {
            // Optionally suppress description
            final var desc = this.config.isCreateDummyComment() ? description : "";

            // If nothing to write, skip
            if (desc.isEmpty() && tagLines.isEmpty()) {
                return;
            }

            final var isField = node instanceof FieldDeclaration || node instanceof EnumConstantDeclaration;

            final var existing = node.getJavadoc();
            final var existingStartsWithMarkdown = existing != null && this.source
                    .substring(existing.getStartPosition(), existing.getStartPosition() + existing.getLength())
                    .stripLeading().startsWith("///");
            final var markdown = this.supportsMarkdownComments()
                    ? existingStartsWithMarkdown ? MarkdownJavadoc.find(this.source, existing.getStartPosition())
                            : existing == null ? MarkdownJavadoc.find(this.source, node.getStartPosition()) : null
                    : null;
            final var mode = this.config.getMode();

            if (this.orderingOnly) {
                if (markdown != null) {
                    final var ordered = MarkdownJavadoc.order(markdown.text(), markdown.indentation(), tagLines,
                            this.lineSeparator);
                    if (!ordered.equals(markdown.text())) {
                        this.edits.add(new JavadocEdit(markdown.startOffset(),
                                markdown.endOffset() - markdown.startOffset(), ordered));
                    }
                } else if (existing != null) {
                    this.orderJavadoc(node, existing, tagLines);
                }
                return;
            }

            if (markdown != null) {
                this.processMarkdownJavadoc(node, markdown, desc, tagLines, isField, mode);
                return;
            }

            if (existing != null) {
                switch (mode) {
                    case KEEP -> {
                        return; // leave as-is
                    }
                    case REPLACE -> {
                        if (!this.config.isGetterSetterFromField() || this.config.isGetterSetterFromFieldReplace()
                                || !this.isGetterOrSetter(node)) {
                            final var off = existing.getStartPosition();
                            final var len = existing.getLength();
                            final var indent = this.formatting.indent(node);
                            final var targetMarkdown = this.config.isSwitchDocStyle() && this.config.isUseMarkdown();
                            final var text = this.buildJavadocText(desc, tagLines, indent, isField, targetMarkdown);
                            this.replaceExistingComment(off, len, text, indent);
                        }
                        return;
                    }
                    case COMPLETE -> {
                        if (this.config.isSwitchDocStyle() && this.config.isUseMarkdown()) {
                            final var off = existing.getStartPosition();
                            final var len = existing.getLength();
                            final var indent = this.formatting.indent(node);
                            final var raw = this.source.substring(off, off + len);
                            final var markdownText = MarkdownJavadoc.fromJavadoc(raw, indent, this.lineSeparator);
                            final var completed = MarkdownJavadoc.complete(markdownText, indent, desc, tagLines,
                                    this.lineSeparator);
                            this.replaceExistingComment(off, len, completed, indent);
                        } else {
                            this.completeJavadoc(node, existing, desc, tagLines, isField);
                        }
                        return;
                    }
                    default -> {
                        return;
                    }
                }

            }

            // No existing Javadoc → insert new one
            final var indent = this.formatting.indent(node);
            final var javadocText = this.buildJavadocText(desc, tagLines, indent, isField, this.config.isUseMarkdown());
            final var insertOffset = this.lineStartOffset(node.getStartPosition());
            if (this.source.substring(insertOffset, node.getStartPosition()).isBlank()) {
                this.edits.add(new JavadocEdit(insertOffset, 0, javadocText + this.lineSeparator));
            } else {
                this.edits.add(new JavadocEdit(node.getStartPosition(), 0,
                        this.lineSeparator + javadocText + this.lineSeparator + indent));
            }
        }

        /**
         * Order javadoc.
         *
         * @param node
         *            the node
         * @param existing
         *            the existing
         * @param requiredTags
         *            the required tags
         */
        private void orderJavadoc(final BodyDeclaration node, final Javadoc existing, final List<String> requiredTags) {
            final var start = existing.getStartPosition();
            final var raw = this.source.substring(start, start + existing.getLength());
            final List<Integer> tags = new ArrayList<>();
            for (final Object item : existing.tags()) {
                final var tag = (TagElement) item;
                if (tag.getTagName() != null) {
                    tags.add(tag.getStartPosition() - start);
                }
            }
            final var close = raw.length() - 2;
            var end = close;
            while (end > 0 && raw.charAt(end - 1) != '\n' && raw.charAt(end - 1) != '\r') {
                end--;
            }
            if (!raw.substring(end, close).isBlank()) {
                end = close;
                while (end > 0 && (raw.charAt(end - 1) == ' ' || raw.charAt(end - 1) == '\t')) {
                    end--;
                }
            }
            final var ordered = BlockTagOrdering.order(raw, tags, end, requiredTags, this.lineSeparator,
                    this.existingIndent(node, existing) + " * ");
            if (!ordered.equals(raw)) {
                this.edits.add(new JavadocEdit(start, existing.getLength(), ordered));
            }
        }

        /**
         * Supports markdown comments.
         *
         * @return true, if successful
         */
        private boolean supportsMarkdownComments() {
            return this.config.getJavaLanguageLevel() >= 23 || this.config.isSwitchDocStyle();
        }

        /**
         * Process markdown javadoc.
         *
         * @param node
         *            the node
         * @param markdown
         *            the markdown
         * @param description
         *            the description
         * @param tagLines
         *            the tag lines
         * @param isField
         *            the is field
         * @param mode
         *            the mode
         */
        private void processMarkdownJavadoc(final BodyDeclaration node, final MarkdownJavadoc markdown,
                final String description, final List<String> tagLines, final boolean isField, final JautodocMode mode) {
            if (mode == JautodocMode.KEEP) {
                return;
            }
            if (mode == JautodocMode.REPLACE) {
                if (!this.config.isGetterSetterFromField() || this.config.isGetterSetterFromFieldReplace()
                        || !this.isGetterOrSetter(node)) {
                    final var targetMarkdown = !this.config.isSwitchDocStyle() || this.config.isUseMarkdown();
                    final var text = this.buildJavadocText(description, tagLines, markdown.indentation(), isField,
                            targetMarkdown);
                    this.edits.add(new JavadocEdit(markdown.startOffset(),
                            markdown.endOffset() - markdown.startOffset(), text));
                }
                return;
            }

            final var completed = markdown.complete(description, tagLines, this.lineSeparator);
            if (this.config.isSwitchDocStyle() && !this.config.isUseMarkdown()) {
                final var text = MarkdownJavadoc.toJavadoc(completed, markdown.indentation(), this.lineSeparator);
                this.edits.add(
                        new JavadocEdit(markdown.startOffset(), markdown.endOffset() - markdown.startOffset(), text));
            } else if (!completed.equals(markdown.text())) {
                this.edits.add(new JavadocEdit(markdown.startOffset(), markdown.endOffset() - markdown.startOffset(),
                        completed));
            }
        }

        /**
         * Replace existing comment.
         *
         * @param offset
         *            the offset
         * @param length
         *            the length
         * @param text
         *            the text
         * @param indentation
         *            the indentation
         */
        private void replaceExistingComment(final int offset, final int length, final String text,
                final String indentation) {
            final var lineStart = this.lineStartOffset(offset);
            if (this.source.substring(lineStart, offset).isBlank()) {
                this.edits.add(new JavadocEdit(lineStart, offset - lineStart + length, text));
            } else {
                this.edits.add(new JavadocEdit(offset, length, text.substring(indentation.length())));
            }
        }

        /**
         * Returns true when the body declaration is a getter or setter method.
         *
         * @param node
         *            the node
         *
         * @return true, if successful
         */
        private boolean isGetterOrSetter(final BodyDeclaration node) {
            if (!(node instanceof final MethodDeclaration md)) {
                return false;
            }
            final var name = md.getName().getIdentifier();
            final var params = md.parameters().size();
            return this.generator.isGetter(name, params) || this.generator.isSetter(name, params);
        }

        // ---- COMPLETE-mode description and tag completion ----

        /**
         * Complete missing description and tags.
         *
         * @param node
         *            the node
         * @param existing
         *            the existing
         * @param description
         *            the generated description
         * @param requiredTags
         *            the required tags
         * @param isField
         *            whether the declaration uses field formatting
         */
        private void completeJavadoc(final BodyDeclaration node, final Javadoc existing, final String description,
                final List<String> requiredTags, final boolean isField) {
            // Collect already-present tags
            final Set<String> presentParams = new HashSet<>();
            final Set<String> presentThrows = new HashSet<>();
            var hasReturn = false;
            var hasDescription = false;
            var firstTag = -1;

            for (final Object obj : existing.tags()) {
                final var tag = (TagElement) obj;
                final var tagName = tag.getTagName();
                if (tagName == null) {
                    for (final Object fragment : tag.fragments()) {
                        if (!(fragment instanceof TextElement text) || !text.getText().isBlank()) {
                            hasDescription = true;
                        }
                    }
                    continue;
                }
                if (firstTag < 0) {
                    firstTag = tag.getStartPosition();
                }
                if ("@param".equals(tagName) && !tag.fragments().isEmpty()) {
                    final var rawTag = this.source.substring(tag.getStartPosition(),
                            tag.getStartPosition() + tag.getLength());
                    final var genericMatcher = java.util.regex.Pattern
                            .compile("@param\\s*<\\s*(\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*)\\s*>")
                            .matcher(rawTag);
                    if (genericMatcher.find()) {
                        presentParams.add("<" + genericMatcher.group(1) + ">");
                        continue;
                    }
                    final var first = tag.fragments().get(0);
                    if (first instanceof SimpleName simpleName) {
                        presentParams.add(simpleName.getIdentifier());
                    }
                } else if ("@throws".equals(tagName) || "@exception".equals(tagName)) {
                    if (!tag.fragments().isEmpty()) {
                        presentThrows.add(tag.fragments().get(0).toString().trim());
                    }
                } else if ("@return".equals(tagName)) {
                    hasReturn = true;
                }
            }

            // Determine which required tags are missing
            final List<String> missing = new ArrayList<>();
            for (final String tagLine : requiredTags) {
                if (tagLine.startsWith("@param ")) {
                    final var spaceAt = tagLine.indexOf(' ', 7);
                    final var pName = spaceAt >= 0 ? tagLine.substring(7, spaceAt) : tagLine.substring(7);
                    if (!presentParams.contains(pName)) {
                        missing.add(tagLine);
                    }
                } else if (tagLine.startsWith("@throws ")) {
                    final var spaceAt = tagLine.indexOf(' ', 8);
                    final var exName = spaceAt >= 0 ? tagLine.substring(8, spaceAt) : tagLine.substring(8);
                    if (presentThrows.stream()
                            .noneMatch(name -> BlockTagOrdering.matchesException(exName, name, requiredTags))) {
                        missing.add(tagLine);
                    }
                } else if (tagLine.startsWith("@return ") && !hasReturn) {
                    missing.add(tagLine);
                }
            }

            if (!hasDescription && !description.isEmpty()) {
                if (firstTag < 0) {
                    final var indent = this.formatting.indent(node);
                    final var text = this.buildJavadocText(description, missing, indent, isField, false);
                    this.replaceExistingComment(existing.getStartPosition(), existing.getLength(), text, indent);
                    return;
                }
                if (this.isSingleLineJavadoc(existing)) {
                    final var indent = this.existingIndent(node, existing);
                    final var raw = this.source.substring(existing.getStartPosition(),
                            existing.getStartPosition() + existing.getLength());
                    final var inner = raw.substring(3, raw.length() - 2).trim();
                    final var sb = new StringBuilder();
                    sb.append(indent).append("/**").append(this.lineSeparator);
                    sb.append(indent).append(" * ").append(description).append(this.lineSeparator);
                    sb.append(indent).append(" *").append(this.lineSeparator);
                    sb.append(indent).append(" * ").append(inner).append(this.lineSeparator);
                    for (final String line : missing) {
                        sb.append(indent).append(" * ").append(line).append(this.lineSeparator);
                    }
                    sb.append(indent).append(" */");
                    this.replaceExistingComment(existing.getStartPosition(), existing.getLength(), sb.toString(),
                            indent);
                    return;
                }
                final var indent = this.existingIndent(node, existing);
                final var tagLineStart = this.lineStartOffset(firstTag);
                final var openingLineStart = this.lineStartOffset(existing.getStartPosition());
                if (tagLineStart == openingLineStart) {
                    final var insert = this.lineSeparator + indent + " * " + description + this.lineSeparator + indent
                            + " *" + this.lineSeparator + indent + " *";
                    this.edits.add(new JavadocEdit(existing.getStartPosition() + 3, 0, insert));
                } else {
                    this.edits.add(new JavadocEdit(tagLineStart, 0,
                            indent + " * " + description + this.lineSeparator + indent + " *" + this.lineSeparator));
                }
            }
            if (missing.isEmpty()) {
                return;
            }

            // Replace the closing line's indentation instead of leaving it on a blank line.
            final var indent = this.formatting.indent(node);
            final var closePos = existing.getStartPosition() + existing.getLength() - 2; // points at '*' of '*/'
            final var closeLineStart = this.lineStartOffset(closePos);
            final var closingOnOwnLine = this.source.substring(closeLineStart, closePos).isBlank();
            var editStart = closePos;
            if (closingOnOwnLine) {
                editStart = closeLineStart;
            } else {
                while (editStart > existing.getStartPosition() + 3
                        && (this.source.charAt(editStart - 1) == ' ' || this.source.charAt(editStart - 1) == '\t')) {
                    editStart--;
                }
            }
            final var sb = new StringBuilder();
            if (!closingOnOwnLine) {
                sb.append(this.lineSeparator);
            }
            if (firstTag < 0 && hasDescription) {
                final var previousEnd = closingOnOwnLine ? closeLineStart : editStart;
                var previousStart = previousEnd;
                if (closingOnOwnLine && previousStart > 0 && this.source.charAt(previousStart - 1) == '\n') {
                    previousStart--;
                }
                if (closingOnOwnLine && previousStart > 0 && this.source.charAt(previousStart - 1) == '\r') {
                    previousStart--;
                }
                final var previousLineStart = this.lineStartOffset(previousStart);
                final var previousLine = this.source.substring(previousLineStart, previousStart).trim();
                if (closingOnOwnLine && previousLine.isEmpty()) {
                    editStart = previousLineStart;
                    sb.append(indent).append(" *").append(this.lineSeparator);
                } else if (!"*".equals(previousLine)) {
                    sb.append(indent).append(" *").append(this.lineSeparator);
                }
            }
            for (final String line : missing) {
                sb.append(indent).append(" * ").append(line).append(this.lineSeparator);
            }
            sb.append(indent).append(' ');
            this.edits.add(new JavadocEdit(editStart, closePos - editStart, sb.toString()));
        }

        /**
         * Existing indent.
         *
         * @param node
         *            the node
         * @param existing
         *            the existing
         *
         * @return the string
         */
        private String existingIndent(final BodyDeclaration node, final Javadoc existing) {
            final var start = existing.getStartPosition();
            final var leading = this.source.substring(this.lineStartOffset(start), start);
            return leading.isBlank() ? leading : this.formatting.indent(node);
        }

        /**
         * Is single line javadoc.
         *
         * @param existing
         *            the existing
         *
         * @return true, if successful
         */
        private boolean isSingleLineJavadoc(final Javadoc existing) {
            final var raw = this.source.substring(existing.getStartPosition(),
                    existing.getStartPosition() + existing.getLength());
            return !raw.contains("\n") && !raw.contains("\r");
        }

        // -------------------------------------------------------------------------
        // Formatting helpers
        // -------------------------------------------------------------------------

        /**
         * Build javadoc text.
         *
         * @param description
         *            the description
         * @param tagLines
         *            the tag lines
         * @param indent
         *            the indent
         * @param isField
         *            the is field
         * @param markdown
         *            the markdown
         *
         * @return the string
         */
        private String buildJavadocText(final String description, final List<String> tagLines, final String indent,
                final boolean isField, final boolean markdown) {
            final var hasDesc = !description.isEmpty();
            // Fields never have generated block tags. Empty descriptions are filtered by addJavadocEdit.
            if (isField && this.config.isSingleLineComment()) {
                return indent + (markdown ? "/// " + description : "/** " + description + " */");
            }
            final var marker = indent + (markdown ? "///" : " *");
            final var sb = new StringBuilder();
            if (!markdown) {
                sb.append(indent).append("/**").append(this.lineSeparator);
            }
            if (hasDesc) {
                sb.append(marker).append(' ').append(description).append(this.lineSeparator);
                if (!tagLines.isEmpty()) {
                    sb.append(marker).append(this.lineSeparator);
                }
            }
            for (final String tag : tagLines) {
                sb.append(marker).append(' ').append(tag).append(this.lineSeparator);
            }
            return sb.append(indent).append(markdown ? "///" : " */").toString();
        }

        /**
         * Returns the offset of the first character on the line that contains {@code pos}.
         *
         * @param pos
         *            the pos
         *
         * @return the int
         */
        private int lineStartOffset(final int pos) {
            var p = pos - 1;
            while (p >= 0 && this.source.charAt(p) != '\n' && this.source.charAt(p) != '\r') {
                p--;
            }
            return p + 1; // character after the '\n', or 0 if no '\n' found
        }

        // ---- Visibility filter ----

        /**
         * Should comment by visibility.
         *
         * @param modifiers
         *            the modifiers
         *
         * @return true, if successful
         */
        private boolean shouldCommentByVisibility(final int modifiers) {
            if (Modifier.isPublic(modifiers)) {
                return this.config.isVisibilityPublic();
            }
            if (Modifier.isProtected(modifiers)) {
                return this.config.isVisibilityProtected();
            }
            if (Modifier.isPrivate(modifiers)) {
                return this.config.isVisibilityPrivate();
            }
            return this.config.isVisibilityPackage(); // package-private
        }
    }

    /**
     * Checks for framework annotations.
     *
     * @param node
     *            candidate class or method
     *
     * @return whether an annotation could indicate framework-managed construction
     */
    private static boolean hasAnnotation(final BodyDeclaration node) {
        for (final Object modifier : node.modifiers()) {
            if (modifier instanceof Annotation) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks declaration-level documentation exclusions.
     *
     * @param modifiers
     *            annotations and modifiers of a declaration
     * @param config
     *            processing options
     *
     * @return whether to skip documentation for this declaration and its descendants
     */
    static boolean excluded(final List<?> modifiers, final JautodocConfiguration config) {
        for (final Object item : modifiers) {
            if (item instanceof Annotation annotation) {
                final var name = annotation.getTypeName().getFullyQualifiedName();
                final var simple = name.substring(name.lastIndexOf('.') + 1);
                if (config.getExcludedAnnotations().contains(name)
                        || config.getExcludedAnnotations().contains(simple)) {
                    return true;
                }
                if ("SuppressWarnings".equals(simple) && annotation.toString().contains("\"jautodoc\"")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** JUnit annotations that identify a test container or an executable test. */
    private static final Set<String> TEST_ANNOTATIONS = Set.of("Test", "RepeatedTest", "ParameterizedTest",
            "TestFactory", "TestTemplate", "Nested", "RunWith", "Testable", "ParameterizedClass");

    /**
     * Recognizes imported and qualified JUnit annotations.
     *
     * @param declaration
     *            candidate class or method
     * @param unit
     *            containing compilation unit
     *
     * @return whether a JUnit test annotation is present
     */
    private static boolean hasTestAnnotation(final BodyDeclaration declaration, final CompilationUnit unit) {
        for (final Object modifier : declaration.modifiers()) {
            if (modifier instanceof Annotation annotation) {
                final var name = annotation.getTypeName().getFullyQualifiedName();
                final var simple = name.substring(name.lastIndexOf('.') + 1);
                if (!TEST_ANNOTATIONS.contains(simple)) {
                    continue;
                }
                if (name.startsWith("org.junit.")) {
                    return true;
                }
                for (final Object item : unit.imports()) {
                    final var imported = (ImportDeclaration) item;
                    final var path = imported.getName().getFullyQualifiedName();
                    if (path.startsWith("org.junit.") && (imported.isOnDemand() || path.endsWith("." + name))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Returns true when the method declaration has an {@code @Override} annotation.
     *
     * @param node
     *            the node
     *
     * @return true, if successful
     */
    static boolean hasOverrideAnnotation(final MethodDeclaration node) {
        for (final Object mod : node.modifiers()) {
            if (mod instanceof MarkerAnnotation markerAnnotation) {
                final var name = markerAnnotation.getTypeName().getFullyQualifiedName();
                if ("Override".equals(name) || "java.lang.Override".equals(name)) {
                    return true;
                }
            }
        }
        return false;
    }

}
