# Copilot instructions

## Project expectations

- This repository is a Java Maven plugin. Maven is the build system; do not introduce Gradle.
- Read the root [`AGENTS.md`](../AGENTS.md) before beginning repository work.
- Preserve the existing architecture and Java/Maven conventions. Prefer straightforward, maintainable Java, focused
  methods, and existing dependencies over new abstractions or dependencies.
- Avoid unrelated refactoring. Do not change public plugin configuration without a specific requirement, and preserve
  backward compatibility unless explicitly instructed otherwise.

## Maven plugin changes

- Account for Maven Mojo lifecycle, parameter injection, and plugin descriptor generation when changing a Mojo.
- Keep each public parameter’s XML name, user property, type, default, and documentation synchronized across the Mojo,
  generated descriptor, help output, and README.
- Do not invent parameters or expose internal implementation details as public configuration.
- Consider supported Maven versions and Maven Plugin API compatibility. Keep the generated descriptor working.

## Tests and documentation

- Add or update meaningful unit tests and Maven Plugin Testing Harness tests when behavior changes. Cover defaults,
  invalid values, edge cases, and interactions between options; do not weaken or remove tests to make a build pass.
- Verify changes with the Maven Wrapper and the smallest relevant test set, then run broader checks as appropriate.
- Keep the README and any website documentation aligned with verified behavior. Do not document unsupported
  functionality or speculative examples.
- Inspect the implementation and tests before proposing a behavior change. Report assumptions and identify behavior
  that cannot be verified.
