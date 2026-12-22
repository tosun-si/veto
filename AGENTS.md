<!-- agents-md-manager:start — managed section, do not edit by hand -->
# Veto — Project context

> Project-level context for AI coding agents (GitHub Copilot, Claude Code,
> Cursor…). **Conventions live in the referenced skills; this file only holds what
> is NOT in a skill and NOT derivable from code.**

## Identity

- **Domain**: open-source library (Maven Central `fr.groupbees:veto`)
- **Project**: Veto
- **Purpose**: immutable and composable validation for Java 17+, without dependencies
- **Repo layout**: standalone single-module Maven repo

## Conventions — source of truth (referenced, NOT copied)

- `commit-open-source` — commit message style for this personal open-source repo
- `tag-opensource` — semver `vX.Y.Z` tags, release-prep (pom version + README snippets)

## Project specifics (not in any skill, not derivable from code)

- **Java 17 baseline**: the public API needs records and sealed types (Java 17). Never use Java 21+ syntax in `src/main` (switch with record patterns, `getFirst()`…): Java 17 projects (Spring Boot 3) are part of the audience. Java 21 syntax is only tested in `src/test/java21`.
- **No runtime dependency in the core**: integrations (Spring, Kotlin, Beam…) go in separate modules, never in the core.
- **Invariants, part of the contract**: a validator is immutable (every method returns a new one); the validation never throws because of the validated object (a throwing rule gives a violation with the exception as `cause`); `rejectedValue` stays out of `Violation.toString()` (sensitive values in the logs).
- **`Check.then`, not `and`**: a generic `and(Check)` is ambiguous with `Predicate.and` for the compiler. Don't rename it back.
- **README snippets must compile** against the library: compile and run them before changing the README.
- **Positioning vs YAVI stays honest**: YAVI is broader (i18n, Kotlin, Spring) and is recommended for these needs; Veto's case is modern Java, plain `Predicate`s and a small API.
- **Release**: an annotated tag `vX.Y.Z` on `main` runs `release.yml` (Maven Central through the `release` profile, then the GitHub Release). The tag must match the pom version, so the release-prep PR sets it. No `-SNAPSHOT`: `main` keeps the last released version until the next release-prep PR. Secrets are in the `veto_ci_cd` environment.
- **Pre-1.0 (0.x)**: the API can still change; from 1.0, backward compatible outside a major version.
<!-- agents-md-manager:end -->

<!-- Free zone — add durable, project-specific notes below. -->
<!-- Keep code-derivable facts (structure, deps, schedule) OUT. -->
