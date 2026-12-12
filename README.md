Jautodoc Maven Plugin
=====================

[![Java CI](https://github.com/hazendaz/jautodoc-maven-plugin/actions/workflows/ci.yaml/badge.svg)](https://github.com/hazendaz/jautodoc-maven-plugin/actions/workflows/ci.yaml)
[![Coverage Status](https://coveralls.io/repos/github/hazendaz/jautodoc-maven-plugin/badge.svg?branch=master)](https://coveralls.io/github/hazendaz/jautodoc-maven-plugin?branch=master)
[![Maven Central](https://img.shields.io/maven-central/v/com.github.hazendaz.maven/jautodoc-maven-plugin.svg)](https://central.sonatype.com/artifact/com.github.hazendaz.maven/jautodoc-maven-plugin)
[![Eclipse](https://img.shields.io/badge/license-Eclipse-blue.svg)](https://www.eclipse.org/legal/epl-v10.html)

![hazendaz](src/site/resources/images/hazendaz-banner.jpg)

Jautodoc Maven Plugin provides maven integration for eclipse jautodoc plugin.

JAutodoc is an Eclipse Plugin for automatically adding Javadoc and file headers to your source code.

See [jautodoc](https://github.com/mkesting/jautodoc/)

Example Usage

```xml
<plugin>
    <groupId>com.github.hazendaz.maven</groupId>
    <artifactId>jautodoc-maven-plugin</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <configuration>
        <generateImplicitConstructors>true</generateImplicitConstructors>
    </configuration>
    <executions>
        <execution>
            <id>jautodoc</id>
            <goals>
                <goal>jautodoc</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

`generateImplicitConstructors` defaults to `false`. When enabled, it adds documented no-argument constructors for
eligible classes that otherwise rely on Java's implicit default constructor, avoiding the Javadoc default-constructor
warning. Type and method commenting, the class visibility filter, and `createDummyComment` must be enabled; `headerOnly`
disables generation. Existing constructors, interfaces, annotations, enums, and records are left unchanged. Classes
using Lombok's `@NoArgsConstructor`, `@RequiredArgsConstructor`, or `@AllArgsConstructor` are also left to Lombok,
unless constructor generation is disabled with `access = AccessLevel.NONE`. Classes using Lombok's
`@UtilityClass` are also left to Lombok. Classes are skipped with a warning if JDT
detects an invalid implicit superclass call or cannot resolve their superclass. JDT resolves sibling
sources in the same source root and JDK classes, but not the project's full classpath or other source roots, so some
otherwise eligible subclasses may be skipped.

Constructors are inserted after the last field, or before the first method if there are no fields. If methods already
precede fields, the last field takes precedence; existing declarations are never reordered.

Generated Javadoc and constructors use `indentation` (`spaces` or `tabs`, default `spaces`) and
`indentationSize` (positive number of spaces per level, default `4`). Existing source indentation is not
rewritten unless the optional `useEclipseFormatter` is enabled. Line endings are preserved.

The default `complete` mode adds missing comments and fills in missing method and constructor `@param`,
`@return`, and `@throws` tags. Existing descriptions and already-present tags are retained.

The INFO summary reports files considered, files modified and successfully written, failures, read-only skips,
and elapsed time. Files excluded by the directory scanner are not included in these counts.
Unchanged files are not rewritten.

For two-space indentation:

```xml
<configuration>
    <indentation>spaces</indentation>
    <indentationSize>2</indentationSize>
</configuration>
```

For tabs:

```xml
<configuration>
    <indentation>tabs</indentation>
</configuration>
```

This project is a work in progress based off jautodoc using public eclipse api's.  Parts of code needed rewritten due to jautodoc not being in central and hard requirement on eclipse workspace.  This project does not require the eclipse workspace.

This is under beta until parity between the eclipse plugin and this plugin can be reached.

Outstanding issues
- The auto generated content is not the same currently.
- But with listeners and 'get' styled tests currently do not occur here like with jautodoc but making mention so it doesn't pop up later.
