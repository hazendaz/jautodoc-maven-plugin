# JAutodoc Maven Plugin

[![Java CI](https://github.com/hazendaz/jautodoc-maven-plugin/actions/workflows/ci.yaml/badge.svg)](https://github.com/hazendaz/jautodoc-maven-plugin/actions/workflows/ci.yaml)
[![Coverage Status](https://coveralls.io/repos/github/hazendaz/jautodoc-maven-plugin/badge.svg?branch=master)](https://coveralls.io/github/hazendaz/jautodoc-maven-plugin?branch=master)
[![Maven Central](https://img.shields.io/maven-central/v/com.github.hazendaz.maven/jautodoc-maven-plugin.svg)](https://central.sonatype.com/artifact/com.github.hazendaz.maven/jautodoc-maven-plugin)
[![License: EPL 2.0](https://img.shields.io/badge/license-EPL%202.0-blue.svg)](https://www.eclipse.org/legal/epl-v20.html)

![hazendaz](src/site/resources/images/hazendaz-banner.jpg)

JAutodoc Maven Plugin scans Java source files and generates or maintains traditional Javadoc or Java Markdown
documentation comments. It can also process file headers through Maven or its standalone engine. It runs as a Maven goal and
does not require an Eclipse installation, an Eclipse workspace, or the original Eclipse plugin.

The project is a separate Maven implementation inspired by the
[original Eclipse JAutodoc project](https://github.com/mkesting/jautodoc/). It uses Eclipse JDT libraries for Java source
parsing and formatting, but does not embed or require the original Eclipse plugin. Behavior is implemented and tested
here; full feature parity with Eclipse JAutodoc is not claimed.

## Status and compatibility

| Requirement | Value |
| --- | --- |
| Java | Java 25 or newer (the project POM sets the compiler release to 25) |
| Maven | 3.9.0 or newer |
| License | Eclipse Public License 2.0 ([LICENSE](LICENSE)) |
| Maven coordinates | `com.github.hazendaz.maven:jautodoc-maven-plugin` |

These examples use the development build. Install it from this checkout with `./mvnw install` before using it in another project. For a published build, use its matching documentation.

- [Maven Central artifact](https://central.sonatype.com/artifact/com.github.hazendaz.maven/jautodoc-maven-plugin)
- [GitHub repository](https://github.com/hazendaz/jautodoc-maven-plugin)
- [Issue tracker](https://github.com/hazendaz/jautodoc-maven-plugin/issues)
- [EPL 2.0 license text](https://www.eclipse.org/legal/epl-v20.html)

## Installation and usage

Declare the plugin in your project’s `pom.xml`. The goal defaults to Maven’s `process-sources` phase, so the execution
below runs automatically as part of the normal lifecycle:

```xml
<build>
    <plugins>
        <plugin>
            <groupId>com.github.hazendaz.maven</groupId>
            <artifactId>jautodoc-maven-plugin</artifactId>
            <version>0.5.1-SNAPSHOT</version>
            <configuration>
                <mode>complete</mode>
                <commentTypes>true</commentTypes>
                <commentFields>true</commentFields>
                <commentMethods>true</commentMethods>
            </configuration>
            <executions>
                <execution>
                    <id>generate-javadoc-comments</id>
                    <phase>process-sources</phase>
                    <goals>
                        <goal>jautodoc</goal>
                    </goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```


`generateImplicitConstructors` defaults to `false`. When enabled, it adds documented no-argument constructors for
eligible classes that otherwise rely on Java's implicit default constructor, avoiding the Javadoc default-constructor
warning. Type and method commenting, the class visibility filter, and `createDummyComment` must be enabled; `headerOnly`
disables generation. Existing constructors, interfaces, annotations, enums, and records are left unchanged. Classes
using Lombok's `@NoArgsConstructor`, `@RequiredArgsConstructor`, or `@AllArgsConstructor` are also left to Lombok,
unless constructor generation is disabled with `access = AccessLevel.NONE`. Classes using Lombok's
`@UtilityClass` are also left to Lombok. Classes are skipped with a warning if JDT
detects an invalid implicit superclass call or cannot resolve their superclass. For Maven projects, JDT resolves types
using the project's compile and test classpaths and configured source roots, as well as JDK classes. Parent projects
do not process sources inside declared child modules; each module uses its own dependencies and source roots.

Generated constructors preserve the accessibility of the implicit constructor by default. Setting
`makeUtilityConstructorsPrivate=true` opts into a change that can break callers. It applies only to final classes
with at least one field or method, exclusively static fields and methods, no instance initializer, no explicit
superclass or interfaces, and no annotations on the class or its methods. Static-only throwable subclasses
retain their implicit constructors. Classes with recognized JUnit test or container annotations retain their implicit constructors. Their declarations and test methods still receive documentation.

Constructors are inserted after the last field, or before the first method if there are no fields. If methods already
precede fields, the last field takes precedence; existing declarations are never reordered.

The explicit phase is optional because `jautodoc` already declares `process-sources` as its default phase. You can also
invoke the goal directly from a Maven project directory:

```shell
mvn com.github.hazendaz.maven:jautodoc-maven-plugin:0.5.1-SNAPSHOT:jautodoc
```

The goal scans the configured base directory (by default `${project.basedir}`) recursively for Java files. It modifies
source files in place; review and commit the resulting source changes as appropriate. A Maven project is required.
When invoked at a multi-module reactor root, Maven runs the goal separately for each project; declared child module
directories are excluded from the parent scan so each child is processed with its own configuration and classpath.
Record declarations are documented as types, with component `@param` tags generated in declaration order. Existing
comments follow the selected `mode`, just like other type and member documentation.

For `package-info.java` and `module-info.java`, the goal adds missing package or module documentation before any
annotations. Existing documentation is preserved in every mode, including `replace`. These comments are independent
of type/member and visibility filters; `createDummyComment`, `addTodoForAutodoc`, `useMarkdown`, and `headerOnly`
apply. In a reactor, each child module processes its own files with its own settings; run the goal in the relevant
module or across the reactor from its root.

### Common configurations

Generate TODO-prefixed comments for public members, omit package/protected/private members and getter/setter methods,
and use two-space indentation:

```xml
<configuration>
    <commentPublic>true</commentPublic>
    <commentPackage>false</commentPackage>
    <commentProtected>false</commentProtected>
    <commentPrivate>false</commentPrivate>
    <excludeGetterSetter>true</excludeGetterSetter>
    <addTodoForAutodoc>true</addTodoForAutodoc>
    <indentation>spaces</indentation>
    <indentationSize>2</indentationSize>
</configuration>
```

Keep existing Javadocs unchanged while adding comments only where absent, and restrict method comments to getters,
setters, and constructors:

```xml
<configuration>
    <mode>keep</mode>
    <commentGetterSetterOnly>true</commentGetterSetterOnly>
</configuration>
```

This uses default settings for type and method commenting, dummy descriptions, and visibility. Set those options
explicitly if the project needs different behavior.

Derive generated getter and setter descriptions from the corresponding field’s Javadoc, use its first sentence, and
leave existing getter/setter Javadocs untouched when replacement is requested:

```xml
<configuration>
    <mode>replace</mode>
    <getterSetterFromField>true</getterSetterFromField>
    <getterSetterFromFieldFirst>true</getterSetterFromFieldFirst>
    <getterSetterFromFieldReplace>false</getterSetterFromFieldReplace>
</configuration>
```

With `mode` set to `replace`, other existing comments are replaced. The final setting applies only to existing
getter/setter comments when field-derived descriptions are enabled.

The optional Eclipse formatter formats the compilation unit, not just generated comments. It may therefore reformat
existing source; enable it only when that broader change is acceptable:

```xml
<configuration>
    <useEclipseFormatter>true</useEclipseFormatter>
</configuration>
```

Skip processing or select a mode from the command line using the corresponding Maven user properties:

```shell
mvn com.github.hazendaz.maven:jautodoc-maven-plugin:0.5.1-SNAPSHOT:jautodoc -Dskip=true
mvn com.github.hazendaz.maven:jautodoc-maven-plugin:0.5.1-SNAPSHOT:jautodoc -Dmode=keep
```

### Markdown Javadoc

Markdown documentation comments use consecutive `///` lines (Java 23+, JEP 467):

```java
///
/// Returns the configured name.
///
/// The name is shown in **bold** in generated reports.
///
/// @return the configured name
///
public String getName() {
    return name;
}
```

Traditional `/** ... */` Javadoc remains the default. Enable Markdown for newly generated comments with
`<useMarkdown>true</useMarkdown>`; this does not convert existing comments. Existing comments keep their current format
when completed or replaced. To explicitly convert existing comments as well, set `<switchDocStyle>true</switchDocStyle>`.
For example, convert existing comments to Markdown while generating new ones in that style:

```xml
<configuration>
    <useMarkdown>true</useMarkdown>
    <switchDocStyle>true</switchDocStyle>
</configuration>
```

Set `useMarkdown` to `false` and leave `switchDocStyle` enabled to convert existing Markdown comments back to
traditional Javadoc. The comment `mode` still applies: `keep` leaves existing comments unchanged, while `complete` and
`replace` can perform the requested conversion.

Markdown comments require the **project's configured Java source/release level to be 23 or newer**. The plugin checks
compiler properties: `maven.compiler.release`, otherwise the lower of `maven.compiler.source` and
`maven.compiler.target`. Test compilation uses `maven.compiler.testRelease` or the lower of
`maven.compiler.testSource` and `maven.compiler.testTarget`, and inherits the main level when no test-specific property
is set. When a source/target pair is used, each missing value is assumed to be Java 8, including for test-specific
overrides. Maven command-line user properties override project properties, including references such as
`<maven.compiler.release>${java.version}</maven.compiler.release>`. Compiler settings written only as plugin XML or
arbitrary compiler arguments are not inspected; use these standard properties when enabling Markdown. If no compiler
level is configured, Java 8 is assumed. The JVM running Maven does not determine the project's language level: a build
running on JDK 25 still rejects Markdown when the project targets Java 17. A request to generate Markdown for an older
project fails with a configuration error rather than writing unsupported source syntax. Since the scanner processes
both main and test Java files, the lower of their detected levels is used.

The generated Markdown format retains Javadoc tags such as `@param`, `@return`, and `@throws`. Existing Markdown text,
including fenced code and inline formatting, is preserved when the plugin completes missing descriptions or tags.

## Configuration reference

Every parameter below belongs to the `jautodoc` Mojo. User properties are unprefixed Maven properties, usable as
`-Dproperty=value`. Defaults and parameter names were checked against the generated Maven plugin descriptor and Mojo
annotations.

### Execution and file scanning

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<skip>` | `skip` | `boolean` | `false` | Skip the goal without scanning or changing files. |
| `<basedir>` | None; Maven-injected and read-only | `java.io.File` | `${project.basedir}` | Root directory scanned recursively for `**/*.java`. It is not user-configurable. The scanner uses default excludes, matches case-insensitively, and does not follow symbolic links. |

Files that are not found by the directory scanner are not counted. For files passed to the engine, it reads and writes
using the configured encoding, skips read-only files, and writes only when the processed content changes. Individual file failures are logged;
the final summary reports processed, modified, failed, and read-only-skipped counts.

### Source selection and safe previews

| Parameter | Default | Behavior |
|---|---|---|
| `includeTestSources` | true | Include `src/test` and registered test roots. |
| `includeGeneratedSources` | false | Allow Maven build directories, `target`, `generated-sources` and `generated-test-sources`. |
| `includeIntegrationTestSources` | false | Allow projects under `src/it`. |
| `excludes` | empty | Additional Ant patterns, e.g. `<excludes><exclude>vendor/**</exclude></excludes>`. |
| `excludedAnnotations` | Generated | Replace the annotation list with simple or source-qualified names, e.g. `<excludedAnnotations><excludedAnnotation>Internal</excludedAnnotation></excludedAnnotations>`. |
| `normalizeIndentation` | false | Convert leading spaces and tabs to the configured style at the same visual column. Preserve text blocks and comment contents. |
| `encoding` | project.build.sourceEncoding or UTF-8 | Charset for source files. |
| `dryRun` | false | Preview changes without writes. Modified counts describe pending edits. |
| `check` | false | Fail on pending edits or file errors without writing. |
| `makeUtilityConstructorsPrivate` | false | Allow private constructors for eligible utility classes when generation is enabled. |

Use the parameter name as the command-line property for scalar options, e.g. `-DdryRun=true` or `-Dcheck=true`.
Resource directories under `src/main/resources` and `src/test/resources` are excluded. Mark a declaration with
`@SuppressWarnings("jautodoc")` to skip its Javadoc and constructor generation, including nested declarations.
This marker requires no extra artifact. File-wide header processing and formatting still apply. Use path exclusions
to prevent any file changes. In complete mode empty parameter, return and exception descriptions are filled in
both comment styles. Existing descriptions and continuation lines are preserved.

### Selecting sources and cleaning existing documentation

`includes` is an optional list of Ant patterns relative to the project directory. The default is `**/*.java`.
Only Java files qualify, even with a broader pattern. Exclusions take precedence. Independent nested projects
with a POM are skipped along with declared child modules. Run the goal from each project you intend to edit.

```xml
<configuration>
    <includes>
        <include>src/main/java/**/*.java</include>
        <include>src/test/java/**/*.java</include>
    </includes>
    <excludes>
        <exclude>**/generated/**</exclude>
    </excludes>
    <dryRun>true</dryRun>
    <failOnError>true</failOnError>
    <removeInheritDoc>true</removeInheritDoc>
    <removeAuthor>true</removeAuthor>
    <removeVersion>true</removeVersion>
</configuration>
```

The following boolean parameters also accept same-name command-line properties. All default to `false`.

| Parameter | Effect when enabled |
|---|---|
| `failOnError` | Process all files and then fail the goal on any processing error. Read-only skips are reported separately. |
| `removeInheritDoc` | Remove an entire comment containing only `{@inheritDoc}` on an `@Override` method. Leave annotated overrides out of generation to avoid replacing inherited text. |
| `removeAuthor` | Remove `@author` block tags and their continuation lines. |
| `removeVersion` | Remove `@version` block tags and their continuation lines. |
| `removeObsoleteTags` | Remove method `@param` tags for absent parameters or type parameters and `@return` tags on constructors and void methods. Review renamed parameters before opting in. |
| `preserveAcronyms` | Retain uppercase words such as URI, XML and HTTP in newly generated descriptions. |

Cleanup runs before generation, including in `keep` mode. It respects annotation exclusions and is disabled in
`headerOnly` mode. It can remove a comment that becomes empty. Use `-DdryRun=true` before enabling cleanup on
a working tree. The [standard doclet](https://docs.oracle.com/en/java/javase/25/docs/specs/javadoc/doc-comment-spec.html)
inherits omitted method documentation where possible. Explicit inheritance within prose and references to a specific
supertype remain meaningful. The plugin keeps those uses. It never removes exception tags solely because an exception
is absent from a method signature, since unchecked exceptions can still be documented.

### File safety and troubleshooting

File processing preserves the UTF-8 byte-order mark and trailing line breaks. The plugin checks input and transformed
Java for syntax errors and stages changed files in their original directories. If the file changes during processing
or the filesystem cannot replace it atomically, the plugin reports a file error. Resolve parser errors, encoding
mismatches or directory permissions before retrying. The syntax check does not replace compilation or tests.
Use Maven's `-X` output to inspect individual files. For missing constructors, check the source roots, superclass
dependencies, visibility filters and test annotations.

### Processing mode and visibility

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<mode>` | `mode` | `java.lang.String` | `complete` | How existing Javadocs are handled; see [Processing modes](#processing-modes). |
| `<commentPublic>` | `commentPublic` | `boolean` | `true` | Include public declarations. |
| `<commentPackage>` | `commentPackage` | `boolean` | `true` | Include package-private declarations. |
| `<commentProtected>` | `commentProtected` | `boolean` | `true` | Include protected declarations. |
| `<commentPrivate>` | `commentPrivate` | `boolean` | `true` | Include private declarations. |
| `<commentTypes>` | `commentTypes` | `boolean` | `true` | Generate comments for classes, interfaces, enums, and annotation types. |
| `<commentFields>` | `commentFields` | `boolean` | `true` | Generate comments for field declarations and enum constants. |
| `<commentMethods>` | `commentMethods` | `boolean` | `true` | Generate comments for methods, explicit constructors, and annotation elements. |

Visibility settings apply to the declaration being documented. Turning off `<commentMethods>` also disables implicit
constructor generation. `<headerOnly>true</headerOnly>` skips Javadoc processing altogether.

### Processing modes

Mode values are case-insensitive. Null, blank, or unrecognized values fall back to `complete`; they are not rejected as
configuration errors.

| Mode | Behavior |
| --- | --- |
| `complete` | Add Javadocs where none exist. For existing Javadocs, add a missing description and applicable missing type-parameter, parameter, return, and exception tags while preserving existing descriptions and tags. |
| `keep` | Preserve existing Javadocs after any explicit cleanup and add generated Javadocs only where one is absent. |
| `replace` | Replace existing Javadocs with generated descriptions and tags. If `<createDummyComment>false</createDummyComment>` suppresses the description and a method has no tags to write, no new Javadoc is produced. |

In all modes, generation remains subject to visibility, type/field/method switches, and the getter/setter filters.
In `complete` mode, block tags are ordered with type parameters and then value parameters in declaration order,
followed by return, exception, see, since, deprecated, and other tags. Existing tag text, including custom tags and
continuation lines, is retained. The same ordering applies to traditional and Markdown comments.

### Documentation format

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<useMarkdown>` | `useMarkdown` | `boolean` | `false` | Generate new comments using Java Markdown Javadoc (`///`). Requires the detected project compiler level to be Java 23 or newer. The check uses the standard `maven.compiler.*` and `maven.compiler.test*` properties, not plugin XML. Existing comments are not converted unless `<switchDocStyle>true</switchDocStyle>` is set. |
| `<switchDocStyle>` | `switchDocStyle` | `boolean` | `false` | Convert existing comments between Markdown and traditional Javadoc to match `<useMarkdown>`. With the default `false`, existing comments retain their current format. `keep` does not convert existing comments. |

### Methods, constructors, and generated descriptions

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<generateImplicitConstructors>` | `generateImplicitConstructors` | `boolean` | `false` | Add documented no-argument constructors for eligible class declarations that otherwise have an implicit default constructor. See [Implicit constructors](#implicit-constructors). |
| `<commentGetterSetterOnly>` | `commentGetterSetterOnly` | `boolean` | `false` | Restrict method comments to name/arity-recognized getters and setters; constructors are still eligible. |
| `<excludeGetterSetter>` | `excludeGetterSetter` | `boolean` | `false` | Do not comment name/arity-recognized getters or setters. This filter wins over `commentGetterSetterOnly`. |
| `<excludeOverrides>` | `excludeOverrides` | `boolean` | `true` | Skip methods with an explicit `@Override` or `@java.lang.Override` marker annotation. It does not infer overrides without that annotation. |
| `<createDummyComment>` | `createDummyComment` | `boolean` | `true` | Generate a short description from a declaration’s name. When false, comments with no generated tags are omitted; methods with required tags can still receive Javadoc. |
| `<addTodoForAutodoc>` | `addTodoForAutodoc` | `boolean` | `false` | Prefix newly generated descriptions with `TODO`. It does not rewrite existing descriptions in `complete` or `keep` mode. |
| `<getterSetterFromField>` | `getterSetterFromField` | `boolean` | `false` | Derive getter/setter descriptions from a matching field’s existing Javadoc when available; otherwise use the generated name-based description. |
| `<getterSetterFromFieldFirst>` | `getterSetterFromFieldFirst` | `boolean` | `false` | Use only the first sentence of the field description. Relevant only when `getterSetterFromField` is enabled. |
| `<getterSetterFromFieldReplace>` | `getterSetterFromFieldReplace` | `boolean` | `true` | When `getterSetterFromField` is enabled, `replace` mode can replace existing getter/setter Javadocs with field-derived descriptions. Set false to preserve those existing getter/setter comments. |

Getter/setter recognition uses naming and parameter-count heuristics: `getX`/`isX` with no parameters and `setX`
with one parameter. It does not perform bean-property or return-type validation.

Generated descriptions are based on names (for example, `processFile` becomes `Process file.`). For methods and
constructors the plugin generates `@param` tags for parameters, `@return` for non-void methods and annotation elements,
and `@throws` tags for declared exception types. Generic classes, interfaces, methods, and constructors also receive
`@param <T>` tags for type parameters. These are brief name/type-derived descriptions, not inferred explanations of
method behavior.
For a multi-variable field declaration, the description is based on the first variable name because the Javadoc belongs
to the whole declaration.

### Comment formatting and indentation

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<singleLineComment>` | `singleLineComment` | `boolean` | `true` | Use a single-line Javadoc for newly generated fields when a description is present and there are no tags. It does not make method or type comments single-line. |
| `<indentation>` | `indentation` | `java.lang.String` | `spaces` | Indentation style for generated source; accepted values are `spaces` and `tabs`. Other values fail Mojo configuration validation. |
| `<indentationSize>` | `indentationSize` | `int` | `4` | Spaces per indentation level when using spaces, and the formatter’s tab/indentation size. Must be greater than zero. |
| `<useEclipseFormatter>` | `useEclipseFormatter` | `boolean` | `false` | Run the Eclipse JDT code formatter over the whole compilation unit after header and Javadoc processing. |

Generated comments and constructors use the detected line separator from the source (LF, CRLF, or CR). Existing
indentation can also be normalized separately with `normalizeIndentation`. The source
parser keeps its Java 21 baseline for traditional projects and uses the configured Java 23+ level for Markdown
projects, capped at the latest syntax level supported by the bundled Eclipse JDT. The plugin itself requires Java 25
to run; that runtime requirement is independent of the project's compiler level.

### File headers

| XML element | User property | Type | Default | Description |
| --- | --- | --- | --- | --- |
| `<addHeader>` | `addHeader` | `boolean` | `false` | Enable header processing in the engine. |
| `<replaceHeader>` | `replaceHeader` | `boolean` | `false` | With `<addHeader>true</addHeader>` and nonblank header text, replace a detected leading block-comment header. |
| `<multiCommentHeader>` | `multiCommentHeader` | `boolean` | `false` | With header processing enabled and nonblank header text, use `/** ... */` rather than `/* ... */`. |
| `<headerOnly>` | `headerOnly` | `boolean` | `false` | Skip all Javadoc and implicit-constructor processing after the header pass. |
| `<headerText>` | `headerText` | `String` | empty | Supply plain header text without block delimiters. Enable `addHeader` to use it. |

Blank header text leaves existing headers unchanged. For example, use `<addHeader>true</addHeader>` with
`<headerText>Copyright Example</headerText>`.

At the engine level, a detected header is the first block comment after leading whitespace. An existing header is kept
unless replacement is enabled; otherwise nonblank configured text is wrapped in a block comment.

## Feature details and limitations

### Javadoc generation and existing comments

The plugin documents classes, interfaces, enums, enum constants, annotation types and elements, fields, methods, and
explicit constructors, subject to configuration filters. Enum constants and annotation elements are treated as public
for visibility filtering. It generates short descriptions from declaration names. It preserves comments and tags
according to the selected mode. It does not claim semantic documentation or complete feature parity with Eclipse
JAutodoc.

Record components are documented on the record declaration. The parser uses a Java 21 baseline and selects a newer JDT language level for Java 23 and later.

### Implicit constructors

When enabled, the engine adds a documented no-argument constructor to eligible class declarations that have no declared
constructor. It does not generate constructors for interfaces, annotation types, enums, or records, nor does it change
classes with any explicit constructor. It also requires type comments, method comments, dummy descriptions, and the
class’s visibility setting to be enabled. `headerOnly` disables it.

Generated constructors match the class’s accessibility. They are inserted after the last field, before the first method
when there are no fields, or at the end when neither exists. If methods precede fields, the last field still determines
the insertion point; existing declarations are not reordered.

Maven resolves test dependencies before the goal runs, even when constructor generation is disabled.
Main sources use the compile classpath. For files under registered test roots the engine also resolves
test and runtime dependencies and sibling test sources. Keep test roots inside the module base directory. The goal
does not process sources in declared child modules during a parent project's run; each module uses its own classpath
and source roots. The standalone engine uses the JDK and inferred source root unless supplied an explicit classpath.
Classes whose superclass cannot be resolved, or whose implicit super-constructor call would be invalid (for example,
because a superclass requires arguments or has an inaccessible constructor), are skipped with distinct warnings.

### File scanning, writes, and errors

The Mojo scans the base directory for `**/*.java`, including Java files outside Maven’s standard source directories.
Plexus `DirectoryScanner` default excludes apply, case matching is disabled, and symbolic links are not followed.
Read-only files are counted as skipped. Unchanged files are not rewritten. File-processing failures are counted and
reported without stopping subsequent files. Expected filesystem failures are logged concisely, with stack traces
available at debug level; unexpected failures include diagnostic stack traces. Scanner-excluded files do not appear in
the summary.

## Development

Run `./mvnw clean verify` to merge Surefire and Maven Invoker coverage into `target/jacoco.exec` and generate `target/site/jacoco/index.html`.

The repository includes a Maven Wrapper. Build with JDK 25 and use the wrapper rather than requiring a separately
installed Maven:

```shell
git clone https://github.com/hazendaz/jautodoc-maven-plugin.git
cd jautodoc-maven-plugin
./mvnw verify
```

Useful focused commands:

```shell
./mvnw test
./mvnw package
./mvnw org.apache.maven.plugins:maven-plugin-plugin:3.16.0:descriptor
```

Packaging runs the configured `maven-plugin-plugin` descriptor and help-goal generation. The descriptor is generated
under `target/classes/META-INF/maven/plugin.xml`. To inspect goal parameters after installing the local build, run:

```shell
./mvnw install
./mvnw jautodoc:help -Ddetail=true -Dgoal=jautodoc
```

Unit tests exercise the standalone source-processing engine and its edge cases. Maven Plugin Testing Harness tests
exercise Mojo parameter injection and generated plugin help. `./mvnw verify` also runs Maven Invoker integration tests
against a multi-module reactor and an individual child. Contributions should include focused regression tests for behavior
changes and keep this README consistent with the Mojo and descriptor.

## Additional resources

- [Source repository](https://github.com/hazendaz/jautodoc-maven-plugin)
- [Issue tracker](https://github.com/hazendaz/jautodoc-maven-plugin/issues)
- [Original Eclipse JAutodoc project](https://github.com/mkesting/jautodoc/)
- [Maven Central artifact](https://central.sonatype.com/artifact/com.github.hazendaz.maven/jautodoc-maven-plugin)
- [Eclipse Public License 2.0](LICENSE) ([official license text](https://www.eclipse.org/legal/epl-v20.html))
