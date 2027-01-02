# Release notes

## Unreleased — migration from 0.5.0

Run the new plugin with `-DdryRun=true` first. Inspect the pending file list, then apply changes on a clean
branch and review the diff. Compile, run tests and generate Javadoc. Run `-Dcheck=true` to confirm that another
pass would produce no changes.

### Behavior changes

- The Maven goal resolves test dependencies before execution. Main sources still use the compile classpath.
- Generated constructors preserve accessibility by default. To request private constructors for eligible static
  utilities, opt in with `makeUtilityConstructorsPrivate`. JUnit test containers retain implicit constructors.
- Default scanning skips build directories, standard generated sources, resource trees, integration fixtures,
  and nested projects with a POM. Check `includes`, `excludes`, and the source selection switches when migrating.
- Complete mode fills empty parameter, return and exception tags, including `@exception`. Simple and qualified
  spellings match when there is a single candidate for that exception name.
- Files are checked for syntax errors before and after processing. Writes require an atomic move in the original
  directory. On failure, the original is left in place. Use `failOnError` for strict builds.
- Formatting remains optional. The full Eclipse formatter also formats comments. Use `normalizeIndentation`
  to normalize leading whitespace separately.

### Opt-in cleanup

The `removeAuthor`, `removeVersion`, `removeInheritDoc` and `removeObsoleteTags` options default to false.
For inherited documentation only standalone markers on annotated override methods are removed. Review stale
parameter descriptions before removal because a parameter may have been renamed. Use `preserveAcronyms`
to retain uppercase abbreviations in generated text. See the [configuration guide](README.md) for examples.
