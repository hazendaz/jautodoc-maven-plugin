/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2027 hazendaz
 */
package com.hazendaz.maven.jautodoc.core;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Processing options for the standalone JAutodoc engine.
 */
public final class JautodocConfiguration {

    // ---- Processing mode ----

    /** Javadoc processing mode (complete / keep / replace). */
    private JautodocMode mode = JautodocMode.COMPLETE;

    // ---- Header options ----

    /** Whether to add a file header. */
    private boolean addHeader;

    /** Whether to replace an existing file header. */
    private boolean replaceHeader;

    /** Whether the file header should use multi-line comment style (/* rather than /**). */
    private boolean multiCommentHeader;

    /** When true only header operations are performed; no Javadoc is generated. */
    private boolean headerOnly;

    /** The literal header text to insert (may contain newlines; the engine wraps it in a comment block). */
    private String headerText = "";

    // ---- Visibility filters ----

    /** Comment public members. */
    private boolean visibilityPublic = true;

    /** Comment package-private members. */
    private boolean visibilityPackage = true;

    /** Comment protected members. */
    private boolean visibilityProtected = true;

    /** Comment private members. */
    private boolean visibilityPrivate = true;

    // ---- Member-type filters ----

    /** Comment type declarations (classes, interfaces, enums). */
    private boolean commentTypes = true;

    /** Comment field declarations. */
    private boolean commentFields = true;

    /** Comment method declarations. */
    private boolean commentMethods = true;

    /** Generate documented constructors for classes with implicit default constructors. */
    private boolean generateImplicitConstructors;

    /** Only comment getter and setter methods (and constructors). */
    private boolean getterSetterOnly;

    /** Exclude getter and setter methods from commenting. */
    private boolean excludeGetterSetter;

    /** Exclude methods that override or implement a parent/interface method (@Override). */
    private boolean excludeOverrides = true;

    // ---- Comment-generation options ----

    /** Generate a dummy description comment from the element name. */
    private boolean createDummyComment = true;

    /** Emit field comments as a single-line /** comment. */
    private boolean singleLineComment = true;

    /** Prefix generated comments with TODO. */
    private boolean addTodoForAutodoc;

    /** Format the output using the Eclipse JDT formatter after Javadoc insertion. */
    private boolean useEclipseFormatter;

    /** Indentation style for generated source. */
    private String indentation = "spaces";

    /** Number of spaces per indentation level. */
    private int indentationSize = 4;

    // ---- Getter/setter-from-field options ----

    /** Derive getter/setter descriptions from the corresponding field's Javadoc. */
    private boolean getterSetterFromField;

    /** Use only the first sentence of the field's Javadoc for getter/setter descriptions. */
    private boolean getterSetterFromFieldFirst;

    /** Replace existing getter/setter Javadoc when deriving from field. */
    private boolean getterSetterFromFieldReplace = true;

    /** Generate new documentation comments using Java Markdown Javadoc syntax. */
    private boolean useMarkdown;

    /** Convert existing documentation comments to the configured format. */
    private boolean switchDocStyle;

    /** Java language level of the project being processed. */
    private int javaLanguageLevel = 21;

    /** Remove redundant inheritDoc-only comments from annotated overrides. */
    private boolean removeInheritDoc;
    /** Remove author block tags and their continuation lines. */
    private boolean removeAuthor;
    /** Remove version block tags and their continuation lines. */
    private boolean removeVersion;
    /** Remove obsolete method parameter and void return tags. */
    private boolean removeObsoleteTags;
    /** Preserve capitalized acronyms in generated descriptions. */
    private boolean preserveAcronyms;
    /** Whether eligible utility constructors may be made private. */
    private boolean makeUtilityConstructorsPrivate;
    /** Whether to normalize leading indentation. */
    private boolean normalizeIndentation;
    /** Whether to report pending changes without writing. */
    private boolean dryRun;
    /** The source character set. */
    private Charset encoding = StandardCharsets.UTF_8;
    /** Annotation names that suppress documentation for a subtree. */
    private List<String> excludedAnnotations = List.of("Generated");
    /** Additional binding paths for test sources. */
    private List<String> testClasspath = List.of();

    /**
     * Instantiates a new jautodoc configuration.
     */
    public JautodocConfiguration() {
    }

    // =========================================================================
    // Getters & setters
    // =========================================================================

    /**
     * Gets the indentation style.
     *
     * @return spaces or tabs
     */
    public String getIndentation() {
        return this.indentation;
    }

    /**
     * Sets the indentation style.
     *
     * @param indentation
     *            spaces or tabs
     */
    public void setIndentation(final String indentation) {
        if (!"spaces".equals(indentation) && !"tabs".equals(indentation)) {
            throw new IllegalArgumentException("indentation must be 'spaces' or 'tabs': " + indentation);
        }
        this.indentation = indentation;
    }

    /**
     * Gets the number of spaces per indentation level.
     *
     * @return the indentation size
     */
    public int getIndentationSize() {
        return this.indentationSize;
    }

    /**
     * Sets the number of spaces per indentation level.
     *
     * @param indentationSize
     *            a positive number
     */
    public void setIndentationSize(final int indentationSize) {
        if (indentationSize < 1) {
            throw new IllegalArgumentException("indentationSize must be greater than zero: " + indentationSize);
        }
        this.indentationSize = indentationSize;
    }

    /**
     * Gets the mode.
     *
     * @return the mode
     */
    public JautodocMode getMode() {
        return this.mode;
    }

    /**
     * Sets the mode.
     *
     * @param mode
     *            the new mode
     */
    public void setMode(final JautodocMode mode) {
        this.mode = mode != null ? mode : JautodocMode.COMPLETE;
    }

    /**
     * Checks if is adds the header.
     *
     * @return true, if is adds the header
     */
    public boolean isAddHeader() {
        return this.addHeader;
    }

    /**
     * Sets the adds the header.
     *
     * @param addHeader
     *            the new adds the header
     */
    public void setAddHeader(final boolean addHeader) {
        this.addHeader = addHeader;
    }

    /**
     * Checks if is replace header.
     *
     * @return true, if is replace header
     */
    public boolean isReplaceHeader() {
        return this.replaceHeader;
    }

    /**
     * Sets the replace header.
     *
     * @param replaceHeader
     *            the new replace header
     */
    public void setReplaceHeader(final boolean replaceHeader) {
        this.replaceHeader = replaceHeader;
    }

    /**
     * Checks if is multi comment header.
     *
     * @return true, if is multi comment header
     */
    public boolean isMultiCommentHeader() {
        return this.multiCommentHeader;
    }

    /**
     * Sets the multi comment header.
     *
     * @param multiCommentHeader
     *            the new multi comment header
     */
    public void setMultiCommentHeader(final boolean multiCommentHeader) {
        this.multiCommentHeader = multiCommentHeader;
    }

    /**
     * Checks if is header only.
     *
     * @return true, if is header only
     */
    public boolean isHeaderOnly() {
        return this.headerOnly;
    }

    /**
     * Sets the header only.
     *
     * @param headerOnly
     *            the new header only
     */
    public void setHeaderOnly(final boolean headerOnly) {
        this.headerOnly = headerOnly;
    }

    /**
     * Gets the header text.
     *
     * @return the header text
     */
    public String getHeaderText() {
        return this.headerText;
    }

    /**
     * Sets the header text.
     *
     * @param headerText
     *            the new header text
     */
    public void setHeaderText(final String headerText) {
        this.headerText = headerText != null ? headerText : "";
    }

    /**
     * Checks if is visibility public.
     *
     * @return true, if is visibility public
     */
    public boolean isVisibilityPublic() {
        return this.visibilityPublic;
    }

    /**
     * Sets the visibility public.
     *
     * @param visibilityPublic
     *            the new visibility public
     */
    public void setVisibilityPublic(final boolean visibilityPublic) {
        this.visibilityPublic = visibilityPublic;
    }

    /**
     * Checks if is visibility package.
     *
     * @return true, if is visibility package
     */
    public boolean isVisibilityPackage() {
        return this.visibilityPackage;
    }

    /**
     * Sets the visibility package.
     *
     * @param visibilityPackage
     *            the new visibility package
     */
    public void setVisibilityPackage(final boolean visibilityPackage) {
        this.visibilityPackage = visibilityPackage;
    }

    /**
     * Checks if is visibility protected.
     *
     * @return true, if is visibility protected
     */
    public boolean isVisibilityProtected() {
        return this.visibilityProtected;
    }

    /**
     * Sets the visibility protected.
     *
     * @param visibilityProtected
     *            the new visibility protected
     */
    public void setVisibilityProtected(final boolean visibilityProtected) {
        this.visibilityProtected = visibilityProtected;
    }

    /**
     * Checks if is visibility private.
     *
     * @return true, if is visibility private
     */
    public boolean isVisibilityPrivate() {
        return this.visibilityPrivate;
    }

    /**
     * Sets the visibility private.
     *
     * @param visibilityPrivate
     *            the new visibility private
     */
    public void setVisibilityPrivate(final boolean visibilityPrivate) {
        this.visibilityPrivate = visibilityPrivate;
    }

    /**
     * Checks if is comment types.
     *
     * @return true, if is comment types
     */
    public boolean isCommentTypes() {
        return this.commentTypes;
    }

    /**
     * Sets the comment types.
     *
     * @param commentTypes
     *            the new comment types
     */
    public void setCommentTypes(final boolean commentTypes) {
        this.commentTypes = commentTypes;
    }

    /**
     * Checks if is comment fields.
     *
     * @return true, if is comment fields
     */
    public boolean isCommentFields() {
        return this.commentFields;
    }

    /**
     * Sets the comment fields.
     *
     * @param commentFields
     *            the new comment fields
     */
    public void setCommentFields(final boolean commentFields) {
        this.commentFields = commentFields;
    }

    /**
     * Checks if is comment methods.
     *
     * @return true, if is comment methods
     */
    public boolean isCommentMethods() {
        return this.commentMethods;
    }

    /**
     * Sets the comment methods.
     *
     * @param commentMethods
     *            the new comment methods
     */
    public void setCommentMethods(final boolean commentMethods) {
        this.commentMethods = commentMethods;
    }

    /**
     * Checks whether implicit constructors should be made explicit.
     *
     * @return true if documented default constructors should be generated
     */
    public boolean isGenerateImplicitConstructors() {
        return this.generateImplicitConstructors;
    }

    /**
     * Sets whether implicit constructors should be made explicit.
     *
     * @param generateImplicitConstructors
     *            whether to generate documented default constructors
     */
    public void setGenerateImplicitConstructors(final boolean generateImplicitConstructors) {
        this.generateImplicitConstructors = generateImplicitConstructors;
    }

    /**
     * Checks if is getter setter only.
     *
     * @return true, if is getter setter only
     */
    public boolean isGetterSetterOnly() {
        return this.getterSetterOnly;
    }

    /**
     * Sets the getter setter only.
     *
     * @param getterSetterOnly
     *            the new getter setter only
     */
    public void setGetterSetterOnly(final boolean getterSetterOnly) {
        this.getterSetterOnly = getterSetterOnly;
    }

    /**
     * Checks if is exclude getter setter.
     *
     * @return true, if is exclude getter setter
     */
    public boolean isExcludeGetterSetter() {
        return this.excludeGetterSetter;
    }

    /**
     * Sets the exclude getter setter.
     *
     * @param excludeGetterSetter
     *            the new exclude getter setter
     */
    public void setExcludeGetterSetter(final boolean excludeGetterSetter) {
        this.excludeGetterSetter = excludeGetterSetter;
    }

    /**
     * Checks if is exclude overrides.
     *
     * @return true, if is exclude overrides
     */
    public boolean isExcludeOverrides() {
        return this.excludeOverrides;
    }

    /**
     * Sets the exclude overrides.
     *
     * @param excludeOverrides
     *            the new exclude overrides
     */
    public void setExcludeOverrides(final boolean excludeOverrides) {
        this.excludeOverrides = excludeOverrides;
    }

    /**
     * Checks if is creates the dummy comment.
     *
     * @return true, if is creates the dummy comment
     */
    public boolean isCreateDummyComment() {
        return this.createDummyComment;
    }

    /**
     * Sets the creates the dummy comment.
     *
     * @param createDummyComment
     *            the new creates the dummy comment
     */
    public void setCreateDummyComment(final boolean createDummyComment) {
        this.createDummyComment = createDummyComment;
    }

    /**
     * Checks if is single line comment.
     *
     * @return true, if is single line comment
     */
    public boolean isSingleLineComment() {
        return this.singleLineComment;
    }

    /**
     * Sets the single line comment.
     *
     * @param singleLineComment
     *            the new single line comment
     */
    public void setSingleLineComment(final boolean singleLineComment) {
        this.singleLineComment = singleLineComment;
    }

    /**
     * Checks if is adds the todo for autodoc.
     *
     * @return true, if is adds the todo for autodoc
     */
    public boolean isAddTodoForAutodoc() {
        return this.addTodoForAutodoc;
    }

    /**
     * Sets the adds the todo for autodoc.
     *
     * @param addTodoForAutodoc
     *            the new adds the todo for autodoc
     */
    public void setAddTodoForAutodoc(final boolean addTodoForAutodoc) {
        this.addTodoForAutodoc = addTodoForAutodoc;
    }

    /**
     * Checks if is use eclipse formatter.
     *
     * @return true, if is use eclipse formatter
     */
    public boolean isUseEclipseFormatter() {
        return this.useEclipseFormatter;
    }

    /**
     * Sets the use eclipse formatter.
     *
     * @param useEclipseFormatter
     *            the new use eclipse formatter
     */
    public void setUseEclipseFormatter(final boolean useEclipseFormatter) {
        this.useEclipseFormatter = useEclipseFormatter;
    }

    /**
     * Checks if is getter setter from field.
     *
     * @return true, if is getter setter from field
     */
    public boolean isGetterSetterFromField() {
        return this.getterSetterFromField;
    }

    /**
     * Sets the getter setter from field.
     *
     * @param getterSetterFromField
     *            the new getter setter from field
     */
    public void setGetterSetterFromField(final boolean getterSetterFromField) {
        this.getterSetterFromField = getterSetterFromField;
    }

    /**
     * Checks if is getter setter from field first.
     *
     * @return true, if is getter setter from field first
     */
    public boolean isGetterSetterFromFieldFirst() {
        return this.getterSetterFromFieldFirst;
    }

    /**
     * Sets the getter setter from field first.
     *
     * @param getterSetterFromFieldFirst
     *            the new getter setter from field first
     */
    public void setGetterSetterFromFieldFirst(final boolean getterSetterFromFieldFirst) {
        this.getterSetterFromFieldFirst = getterSetterFromFieldFirst;
    }

    /**
     * Checks if is getter setter from field replace.
     *
     * @return true, if is getter setter from field replace
     */
    public boolean isGetterSetterFromFieldReplace() {
        return this.getterSetterFromFieldReplace;
    }

    /**
     * Sets the getter setter from field replace.
     *
     * @param getterSetterFromFieldReplace
     *            the new getter setter from field replace
     */
    public void setGetterSetterFromFieldReplace(final boolean getterSetterFromFieldReplace) {
        this.getterSetterFromFieldReplace = getterSetterFromFieldReplace;
    }

    /**
     * Checks whether new documentation should use Markdown comments.
     *
     * @return true when Markdown comments should be generated
     */
    public boolean isUseMarkdown() {
        return this.useMarkdown;
    }

    /**
     * Sets whether new documentation should use Markdown comments.
     *
     * @param useMarkdown
     *            whether Markdown comments should be generated
     */
    public void setUseMarkdown(final boolean useMarkdown) {
        this.useMarkdown = useMarkdown;
    }

    /**
     * Checks whether existing comments should be converted to the configured format.
     *
     * @return true when existing comments should be converted
     */
    public boolean isSwitchDocStyle() {
        return this.switchDocStyle;
    }

    /**
     * Sets whether existing comments should be converted to the configured format.
     *
     * @param switchDocStyle
     *            whether existing comments should be converted
     */
    public void setSwitchDocStyle(final boolean switchDocStyle) {
        this.switchDocStyle = switchDocStyle;
    }

    /**
     * Gets the project's Java language level.
     *
     * @return the Java language level
     */
    public int getJavaLanguageLevel() {
        return this.javaLanguageLevel;
    }

    /**
     * Sets the project's Java language level used for parsing.
     *
     * @param javaLanguageLevel
     *            the Java language level
     */
    public void setJavaLanguageLevel(final int javaLanguageLevel) {
        if (javaLanguageLevel < 1) {
            throw new IllegalArgumentException("javaLanguageLevel must be greater than zero: " + javaLanguageLevel);
        }
        this.javaLanguageLevel = javaLanguageLevel;
    }

    /**
     * Returns the utility constructor access policy.
     *
     * @return whether eligible utility constructors may be made private
     */
    public boolean isMakeUtilityConstructorsPrivate() {
        return this.makeUtilityConstructorsPrivate;
    }

    /**
     * Sets the utility constructor access policy.
     *
     * @param value
     *            whether eligible utility constructors may be made private
     */
    public void setMakeUtilityConstructorsPrivate(final boolean value) {
        this.makeUtilityConstructorsPrivate = value;
    }

    /**
     * Returns the indentation normalization setting.
     *
     * @return whether to normalize leading indentation
     */
    public boolean isNormalizeIndentation() {
        return this.normalizeIndentation;
    }

    /**
     * Sets the indentation normalization setting.
     *
     * @param value
     *            whether to normalize leading indentation
     */
    public void setNormalizeIndentation(final boolean value) {
        this.normalizeIndentation = value;
    }

    /**
     * Returns the preview mode.
     *
     * @return whether to report pending changes without writing
     */
    public boolean isDryRun() {
        return this.dryRun;
    }

    /**
     * Sets the preview mode.
     *
     * @param value
     *            whether to report pending changes without writing
     */
    public void setDryRun(final boolean value) {
        this.dryRun = value;
    }

    /**
     * Returns the source encoding.
     *
     * @return the source character set
     */
    public Charset getEncoding() {
        return this.encoding;
    }

    /**
     * Sets the source encoding.
     *
     * @param name
     *            the source charset name
     */
    public void setEncoding(final String name) {
        this.encoding = Charset.forName(name);
    }

    /**
     * Returns the annotation exclusion list.
     *
     * @return annotation names that suppress documentation for a subtree
     */
    public List<String> getExcludedAnnotations() {
        return this.excludedAnnotations;
    }

    /**
     * Sets the annotation exclusion list.
     *
     * @param names
     *            annotation names that suppress documentation for a subtree
     */
    public void setExcludedAnnotations(final List<String> names) {
        this.excludedAnnotations = List.copyOf(names);
    }

    /**
     * Returns the test classpath.
     *
     * @return additional binding paths for test sources
     */
    public List<String> getTestClasspath() {
        return this.testClasspath;
    }

    /**
     * Sets the test classpath.
     *
     * @param paths
     *            additional binding paths for test sources
     */
    public void setTestClasspath(final List<String> paths) {
        this.testClasspath = List.copyOf(paths);
    }

    /**
     * Remove redundant inheritDoc-only comments from annotated overrides.
     *
     * @return whether this option is enabled
     */
    public boolean isRemoveInheritDoc() {
        return this.removeInheritDoc;
    }

    /**
     * Remove redundant inheritDoc-only comments from annotated overrides.
     *
     * @param enabled
     *            whether to enable this option
     */
    public void setRemoveInheritDoc(final boolean enabled) {
        this.removeInheritDoc = enabled;
    }

    /**
     * Remove author block tags and their continuation lines.
     *
     * @return whether this option is enabled
     */
    public boolean isRemoveAuthor() {
        return this.removeAuthor;
    }

    /**
     * Remove author block tags and their continuation lines.
     *
     * @param enabled
     *            whether to enable this option
     */
    public void setRemoveAuthor(final boolean enabled) {
        this.removeAuthor = enabled;
    }

    /**
     * Remove version block tags and their continuation lines.
     *
     * @return whether this option is enabled
     */
    public boolean isRemoveVersion() {
        return this.removeVersion;
    }

    /**
     * Remove version block tags and their continuation lines.
     *
     * @param enabled
     *            whether to enable this option
     */
    public void setRemoveVersion(final boolean enabled) {
        this.removeVersion = enabled;
    }

    /**
     * Remove obsolete method parameter and void return tags.
     *
     * @return whether this option is enabled
     */
    public boolean isRemoveObsoleteTags() {
        return this.removeObsoleteTags;
    }

    /**
     * Remove obsolete method parameter and void return tags.
     *
     * @param enabled
     *            whether to enable this option
     */
    public void setRemoveObsoleteTags(final boolean enabled) {
        this.removeObsoleteTags = enabled;
    }

    /**
     * Preserve capitalized acronyms in generated descriptions.
     *
     * @return whether this option is enabled
     */
    public boolean isPreserveAcronyms() {
        return this.preserveAcronyms;
    }

    /**
     * Preserve capitalized acronyms in generated descriptions.
     *
     * @param enabled
     *            whether to enable this option
     */
    public void setPreserveAcronyms(final boolean enabled) {
        this.preserveAcronyms = enabled;
    }
}
