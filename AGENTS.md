# Agent Guidelines

Instructions for AI assistants working on this project.

---

## Project Overview

`tedee-automation` is a Spring Boot backend for automating a Tedee smart lock, built as a GraalVM Native Image and shipped as a Docker container via GitHub Container Registry.

**Tech stack:** Java 25, Spring Boot, Lombok, AssertJ (BDD), ArchUnit, PITest, Spotless (Google Java format), GraalVM.

**Architecture:** Hexagonal (Ports & Adapters) with DDD and CQRS. See `ARCHITECTURE.md` for full details.

---

## Quality Standards

These standards apply to all code in this project and are the basis for any code review.

### TDD
- Every piece of implementation code must have a corresponding test.
- Tests must test behavior, not implementation details.
- Test cross-cutting behavior at the component that owns it. For example, cover Telegram authorization and command registration through the bot and registrar rather than duplicating those tests for each command; test each command's own behavior and wiring separately.
- Test method names: `should_doSomething_whenCondition` (snake_case with camelCase segments). `doSomething` is a verb + object describing observable behavior (e.g., `returnHandler`, `throwException`). `whenCondition` is the relevant precondition or context (e.g., `whenHandlerIsRegistered`). Never use `_to...`, `_by...`, or `_and...` as a third segment.
- Use `BDDAssertions` from AssertJ: `then(...)` and `thenThrownBy(...)`. Never `assertThat` or `assertThatThrownBy`.
- When a test has more than one assertion, use `BDDSoftAssertions` via `@ExtendWith(SoftAssertionsExtension.class)` and `@InjectSoftAssertions`, replacing `then(...)` with `softly.then(...)`.
- When tests assert a cohesive group of attributes repeatedly (such as custom metrics or complex domain/adapter outcomes), prefer a custom fluent AssertJ assertion (`extends AbstractAssert`, e.g. `thenIntegrationMetrics(...)`) over private helper methods with multiple positional parameters. Keep custom `AbstractAssert` classes direct and `final` without passing `BDDSoftAssertions` into them.
- Never use `Thread.sleep` in tests (static analysis flags it). Coordinate threads with latches, barriers or futures, and wait for conditions with Awaitility.
- Concurrency tests must bound every wait on a future, latch or condition with a timeout, release blocked collaborators in a `finally`, and join background work on the test thread so failures in other threads fail the test instead of being swallowed.
- When a test method would declare checked exceptions, use Lombok's `@SneakyThrows` instead of adding `throws` to the signature.
- The subject under test in every test class must be named `sut`.
- Name the captured result of the operation under test `actual` (and the expected value `expected`), consistently across tests.
- When a test class covers several operations or behaviours of the subject (e.g. one per public method), group its tests with `@Nested` classes named after the operation or behaviour. Keep the shared setup (`sut`, mocks, Spring context configuration) in the outer class; nested classes inherit it. Classes with a single cohesive behaviour do not need `@Nested`.
- Use `@ParameterizedTest` with `@ValueSource` (or `@MethodSource`) when multiple inputs trigger the same behavior. Avoid duplicating test methods for equivalent cases.
- Do not parameterize or duplicate behavior tests across multiple locales (`Locale.ENGLISH`, Spanish, etc.). Test localized behavior with a single locale (`Locale.ENGLISH`); multi-locale resolution is already covered by `LocalizedMessagesTest`.
- Do not couple behavior tests to the exact wording of editable localization catalogs. Use controlled messages to verify message keys, arguments, and behavior; when testing real catalog templates, assert required dynamic content without fixing their prose, unless the wording itself is an explicit requirement.
- Value object tests only cover guard clauses (invalid input). Do not test successful construction — that is covered indirectly when the value object is used.
- For infrastructure and concurrency components (dispatchers, workers, locks, schedulers) the main test is an integration test against the real collaborators (real database, real locks, real Spring wiring), organized by observable behavior rather than by class. Do not write one mock-based unit test class per collaborator. Reserve targeted, non-collaborative tests with test doubles for infrastructure failures that cannot be provoked naturally without distorting the normal tests (lost connections, failing storage calls), usually by wrapping the real collaborator with a failing decorator.
- Test domain and application logic with **collaborative (sociable) unit tests** at the use-case boundary (the handler). The handler is the `sut`, exercised with a **real aggregate**; mock only the port (the I/O boundary). Never mock business logic — assert aggregate behaviour *through* the use case, inspecting the aggregate handed to `save(...)` (e.g. via `ArgumentCaptor` and immutable `domainEvents()`), not mutable getters.
- Give an aggregate its own direct test only when its invariants grow complex. Simple behaviour stays expressed as use-case scenarios; do not duplicate it in a separate aggregate test.
- Every test of a persistence adapter (`@RepositoryTest`) must be annotated with `@AssertHibernateSQLCount` declaring the exact number of statements (`selects`, `inserts`, `updates`, `deletes`). Counts include the statements executed on `flush`, and unspecified types are asserted as 0. The only exception is a test that expects the flush itself to fail (e.g. an optimistic locking conflict), because the listener re-flushes the stale session after the test.

### Clean Code
- **SOLID**: single responsibility, open/closed, no god objects.
- **DRY**: extract shared logic; never copy-paste across classes or modules.
- **OOP**: encapsulate state, prefer instance methods over static utilities when state is involved.
- Small methods, descriptive names, no magic numbers or strings.
- No dead code.
- Prefer the simplest JDK construct over hand-rolled concurrency: for example a fixed-size executor with a virtual-thread factory instead of a manual `Semaphore` with `try/finally`, and `forEach` over a collection instead of an index loop with bookkeeping.
- Use `final` on all fields and parameters where the value is not reassigned. Use `var` for local variables, unless doing so would require an explicit unchecked cast — in that case, declare the explicit type instead.
- Final by default: every concrete class is `final` unless it is explicitly designed for extension. Leaf exceptions, handlers, buses, adapters, registrars and aggregates are all `final`. The only classes left non-final are those Spring proxies with CGLIB — `@Configuration`, `@AutoConfiguration` and `@SpringBootApplication` classes with `@Bean` methods — since a subclassing proxy cannot extend a final class. Concrete aggregates being final is enforced at build time by ArchUnit.
- Package-private by default: keep internal package collaborators (such as concrete adapter implementations, AOP interceptors, and `BeanPostProcessor` classes) package-private; only declare a type or member `public` when it is part of the package's cross-package contract.
- Use 2-space indentation.
- Do not write comments that restate what the code already says. Only comment to explain a non-obvious decision or constraint that cannot be expressed in the code itself.
- An intentionally empty method body must contain `// No-op`.
- Use Lombok to remove boilerplate: `@RequiredArgsConstructor` for constructor injection. Never write constructors or getters by hand when Lombok can generate them.
- Write embedded JSON strings (e.g. in tests) using Java text blocks (`"""`) instead of escaped quotes (`\"`). When a JSON object or array has more than one attribute or element, format it across multiple lines with 2-space indentation for human readability.

### Architecture
- `domain` layer must not depend on Spring or `adapter` — enforced at build time by ArchUnit.
- Shared building blocks in `org.sanmibuh.ddd` and `org.sanmibuh.framework` must stay generic and never depend on application packages (`org.sanmibuh.tedee`) — enforced at build time by ArchUnit.
- Domain rule violations must extend `DomainException`.
- Cross-aggregate coupling at adapter level is forbidden.
- Commands and queries use only primitive or standard Java types (`String`, `UUID`, etc.). They must not reference domain value objects or aggregates. The handler is responsible for constructing domain objects from those primitives.

### Non-null by default (NullAway)
- The `org.sanmibuh` packages are non-null by default, enforced at compile time by NullAway as an error (`-Xep:NullAway:ERROR`, `AnnotatedPackages=org.sanmibuh`). Treat every field, parameter, and return type as non-null unless it is explicitly annotated `@Nullable`.
- Never add defensive null checks (e.g. `Objects.requireNonNull`, `if (x == null)`) on non-`@Nullable` values: passing `null` there is a compile error, not a runtime risk, so the check is dead code.
- A field that is non-null but not initialized in the constructor (e.g. a Spring lifecycle field) must be annotated `@SuppressWarnings("NullAway.Init")`.
- Prefer primitive types (`int`, `long`, `boolean`) over their boxed counterparts when the value is conceptually always present. Value object guard clauses only cover domain-invalid values, not `null`.
- When reviewing, do not flag potential `NullPointerException` for passing `null` to a non-`@Nullable` parameter or constructor.

### Documentation
- `ARCHITECTURE.md` must always reflect the current state of the project.
- Update it when a module or package is added, renamed, or removed, when a key design decision changes, or when a new workflow or release mechanism is introduced.
- Do not hard-wrap Markdown prose. Write one paragraph per line and let editors and renderers soft-wrap it; this keeps diffs and `git blame` clean. The 120-char limit applies to code, not to `.md` text.

---

## For interactive agents making code changes

### Language
- Always write all repository artifacts in English: GitHub issues, pull requests, commit messages, code comments, documentation, and any file content. This applies even when the conversation with the user is in another language.

### Session continuity
- Track implementation plans and progress directly in a comment on the corresponding GitHub issue (marked with `<!-- implementation-plan -->`), never in local temporary files such as `WIP.md`.
- At the start of a session, resolve the active issue number (from the user prompt or the `<type>/GH-<issue>-<name>` branch name), read the issue and its `<!-- implementation-plan -->` comment if one exists, and continue from the next unchecked step.
- When asked to implement an issue, post a comment on the GitHub issue starting with `<!-- implementation-plan -->` containing the planned steps as Markdown checkboxes (`- [ ]`) and any design decisions before writing any code.
- Check off a plan step only when every acceptance criterion it claims is covered by a passing test; list criteria that remain untested explicitly instead of ticking the step.
- As work progresses, edit that same issue comment in place to check off completed steps (`- [x]`) and record new design decisions so the issue retains the full implementation history.

### Commits
- **Never create git commits.** The user reviews changes and commits manually.
- Prepare each improvement as a clean, self-contained change ready to commit, then stop and wait.
- Always present suggested commit messages inside a fenced `text` code block (` ```text `) so the UI renders a one-click copy button without surrounding quotes.

### TDD process

Use the `tdd` skill for any implementation task: load it with the `skill` tool at the start of each coding session.

Apply TDD for all implementation work: domain logic, use cases, services, and adapters.

When evolving an existing API, do not introduce temporary overloads or compatibility methods solely to make a RED test compile. If the desired behavior cannot be tested against the existing API without such artificial scaffolding, update the tests, signature, and consumers together in one self-contained change; verify the new behavior with focused tests. Pure refactors preserve behavior and use existing tests without requiring a new failing test. Retain compatibility only when it is an actual requirement.

Tests that only verify behavior already implemented (for example integration or failure-mode characterization tests) may pass immediately; say so explicitly instead of presenting them as a RED step, and treat any failure as a finding about the implementation.

Skip TDD for pure configuration that contains no logic and no decision that can break silently: Spring `@Configuration` classes, `application.yml`, static GraalVM hint files (`reflect-config.json`), Dockerfile, and build descriptors.

Do apply TDD when configuration encodes an explicit decision that can break silently — for example, a `RuntimeHintsRegistrar` that lists specific types to register: if a type is missing the native binary fails at runtime, not at compile time. A test using `RuntimeHintsPredicates` makes that contract explicit and catches omissions early.

During intermediate TDD checkpoints, run the focused tests relevant to the change, expanding the selection when the impact is broader or uncertain. Run the full verification and mutation testing at the end of the implementation, not at every checkpoint.

### LSP

Java LSP (`jdtls`) is enabled via `opencode.json`. OpenCode will automatically start it when editing `.java` files and use its diagnostics as feedback. No additional configuration is needed.

### Mutation testing
- Run mutation testing at the end of implementation via `make pitest`, not at intermediate TDD checkpoints. It restores the incremental history from the orphan `coverage-data` branch and mirrors CI exactly.
- Do not run `./mvnw pitest:mutationCoverage` (or the raw `org.pitest:pitest-maven:mutationCoverage` goal) directly unless you deliberately want a non-incremental run without history.
- The mutation score is held at 100%. To handle an unavoidable **equivalent mutant** (one no test can kill because it does not change observable behavior), extract the offending expression into a small private method whose name ends in `PITEquivalent`. The `pitest-maven` config excludes `*PITEquivalent` methods project-wide (`pom.xml`), so this suffix is a deliberate, load-bearing marker. Never rename or inline a `*PITEquivalent` method to "clean it up" — that reintroduces the equivalent mutant and breaks the 100% gate. See `ARCHITECTURE.md` for details. The exclusion covers only mutations inside the marked method: removing a call to it is still mutated, so a redundant check whose call site survives must be deleted rather than extracted.

### File operations
- When renaming a file, always use `git mv <old> <new>` instead of creating a new file and deleting the old one. This preserves Git history.

### Before finishing
- Run `make format` to auto-format all code. This is mandatory for both AI-generated and human-authored changes.
- At the end of an implementation that changes code, run `./mvnw verify` and `make pitest` — all checks must pass.
- After all implementation steps are committed and verified, announce that the task is complete and perform a **Session Retrospective**: review developer feedback, corrections, and lessons learned during the session to identify any improvements to AI instructions (`AGENTS.md`, `.opencode/skills/**`) or ArchUnit rules. If updates are warranted, apply them as a separate self-contained change and wait for the developer's review and commit.
