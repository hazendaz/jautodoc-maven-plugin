# Agent development guide

This guide applies to coding agents working in this repository. Read it before changing code or documentation.

## Project architecture

The main code is under `src/main/java/com/hazendaz/maven/jautodoc`.

- **Maven Mojo integration — `JautodocMojo`:** declares the `jautodoc` goal, receives Maven parameters, validates and
  maps them into the engine configuration, scans the configured base directory for Java files, invokes the engine,
  and logs per-file failures and the aggregate result. The goal defaults to `process-sources`.
- **Configuration model — `core/JautodocConfiguration` and `core/JautodocMode`:** hold the processing options consumed
  by the engine. The mode enum defines `complete`, `keep`, and `replace`; the configuration validates indentation
  style and positive indentation size.
- **Standalone engine — `core/StandaloneJautodocEngine`:** reads files as UTF-8, applies header processing, applies
  Java-source Javadoc edits, optionally formats the result, and writes only changed content. It does not use an Eclipse
  workspace.
- **Java source processing — `core/internal/JavaSourceProcessor`:** parses source with Eclipse JDT’s AST parser,
  visits type/field/method declarations, and applies Javadoc edits while preserving source offsets. It also generates
  eligible implicit constructors using JDT binding resolution and AST rewriting.
- **Comment generation — `core/internal/CommentTextGenerator`:** converts declaration names, parameters, return types,
  and declared exceptions into short generated descriptions and tags.
- **Header processing — `core/internal/HeaderProcessor`:** prepends or replaces the leading block-comment header when
  enabled and given nonblank header text. The configuration model has header text, but the current Mojo does not expose
  it; consequently the Maven goal cannot currently supply usable header text.
- **Supporting classes:** `JavadocEdit` represents source edits; `SourceFormatting` calculates generated indentation
  and line separators; `JautodocResult` aggregates processing counts; `package-info.java` documents the package.

Tests live in `src/test/java`, with source fixtures under `src/test/resources`. `JautodocMojoTest` and
`HelpMojoTest` use the Maven Plugin Testing Harness. Engine, indentation, and implicit-constructor tests exercise the
source transformation and file-processing behavior directly. The Maven Invoker integration test in `src/it` exercises
real reactor and single-module Maven invocations.

## Technology stack

- **Java:** the POM sets compilation and test release to Java 25. Use JDK 25 to run the supported build.
- **Maven:** Maven 3.9.0 is the plugin’s minimum, declared in the POM and generated descriptor. The Maven Wrapper uses
  Maven 3.10.3.
- **Maven Plugin API:** Maven Core/API and Maven Plugin Annotations 3.16.0 support Mojo lifecycle integration,
  parameter injection, and descriptor generation.
- **Eclipse JDT:** `org.eclipse.jdt.core` supplies Java AST parsing, binding support, AST rewriting, and the optional
  code formatter. `org.eclipse.jface.text` supplies document and text-edit infrastructure. These libraries run
  independently of the Eclipse IDE and workspace.
- **Tests:** JUnit Jupiter is used for tests; Mockito is used for mocks and log verification.
- **Maven Plugin Testing Harness:** `@MojoTest`, `@InjectMojo`, and `@MojoParameter` test plugin parameter injection,
  configured executions, and generated help behavior.

The POM also uses Plexus Utils `DirectoryScanner` for recursive Java-file discovery. Do not add a dependency on the
original Eclipse plugin’s unavailable SNAPSHOT artifacts.

## Development workflow

Use the Maven Wrapper and JDK 25:

```shell
./mvnw verify
```

Targeted and build commands:

```shell
# Run the full test suite
./mvnw test

# Run standalone-engine and source-processing tests
./mvnw -Dtest=StandaloneJautodocEngineTest,ImplicitConstructorTest,IndentationTest test

# Run Mojo and generated-help harness tests
./mvnw -Dtest=JautodocMojoTest,HelpMojoTest test

# Run all tests, including the Maven Invoker reactor integration test
./mvnw verify

# Package the plugin
./mvnw package

# Generate the Maven plugin descriptor explicitly
./mvnw org.apache.maven.plugins:maven-plugin-plugin:3.16.0:descriptor

# After installing the local plugin, inspect goals and all parameters
./mvnw install
./mvnw jautodoc:help -Ddetail=true -Dgoal=jautodoc
```

The `package` lifecycle also runs the POM’s configured descriptor and help-goal executions. The generated descriptor is
`target/classes/META-INF/maven/plugin.xml`; use it to verify goal metadata and parameter defaults.

## Coding conventions

- Follow the existing Java formatting and package structure.
- Preserve existing SPDX license identifiers and copyright headers when editing Java files.
- Use descriptive names and focused methods; prefer existing helpers and patterns.
- Handle exceptions explicitly and preserve the distinction between Mojo configuration failures, execution failures,
  and per-file processing errors.
- Avoid unnecessary dependencies and unrelated refactoring.
- Keep Maven plugin configuration explicit, documented, and synchronized with generated metadata.
- Preserve the established public Mojo parameter names, properties, and defaults unless a requested change intentionally
  updates that contract.

## Testing guidance

The unit tests in `src/test/java/com/hazendaz/maven/jautodoc/core` exercise the standalone engine, AST transformations,
formatting, file writes, and result counts without requiring a Maven project fixture. The Maven Plugin Testing Harness
tests in `src/test/java/com/hazendaz/maven/jautodoc` inject the actual Mojo and test Maven XML configuration and
parameter values. `HelpMojoTest` verifies generated goal and parameter help. Maven Invoker tests in `src/it` run during
`verify`, with test projects and the staged plugin isolated under `target`.

When adding or changing behavior, select the appropriate level and add regression coverage:

- **Mojo parameter injection and defaults:** use `@InjectMojo` and `@MojoParameter`; verify parameter mapping and
  defaults rather than only testing the configuration model.
- **Validation:** test invalid indentation styles and non-positive indentation sizes, including configurations with no
  source files.
- **Java transformations:** use focused source strings or existing golden fixtures to verify generated comments,
  mode behavior, filters, and interactions between options.
- **Existing comments:** cover absent, complete, partial, single-line, and blank-line Javadocs; confirm preservation,
  completion, or replacement according to mode.
- **Headers:** test the engine’s supplied-header-text behavior, replacement policy, and `headerOnly`; do not imply the
  Mojo can configure header text until it exposes that input.
- **File scanning:** exercise the Mojo scanner, default excludes, and symlink behavior where practical.
- **Read-only files and errors:** verify skipped/read/write-failure counts and that per-file errors are surfaced in
  logs and results.
- **Implicit constructors:** test explicit constructors, eligible class kinds, visibility, declaration insertion
  positions, unresolved/inaccessible/argument-taking super constructors, sibling-source resolution, and idempotence.
- **Formatting:** cover LF, CRLF, and CR; spaces/tabs; source stability when the optional formatter is disabled; and
  compilation of transformed fixtures where useful.

Preserve source formatting and existing comments unless the requested behavior explicitly changes them. Do not weaken
tests or remove assertions to make a build pass.

## Important constraints

- Do not introduce a requirement for an Eclipse installation or workspace. The plugin uses Eclipse JDT and related
  text libraries as standalone Java dependencies.
- Do not reintroduce dependencies on unavailable SNAPSHOT artifacts from the original Eclipse plugin.
- Do not assume the Maven implementation and Eclipse JAutodoc have identical behavior or claim complete parity.
- Preserve the Maven plugin’s public configuration contract and consider Maven lifecycle and API compatibility.
- Keep README and website claims aligned with the implementation and generated plugin descriptor. In particular,
  document that the Maven Mojo currently lacks a header-text parameter.
