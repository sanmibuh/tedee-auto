---
name: tdd
description: Guide the developer through strict TDD mini-steps (Red → Green → Refactor), pausing after each step for developer review and commit before continuing.
license: GPL-3.0
compatibility: opencode
---

# TDD Skill — Red → Green → Refactor

## Core principle

Work in the **smallest possible steps**. Each mini-step must be **independently committable**. For new behavior, write a failing test before the implementation whenever it can be expressed against the existing API without artificial compatibility scaffolding.

When an existing API must change and a runtime RED test cannot express the new behavior without temporary overloads or compatibility methods, update the tests, signature, and consumers together in one self-contained change. Verify the new behavior with focused tests and stop for review. Do not retain old APIs solely for TDD or hypothetical compatibility; retain them only when compatibility is an actual requirement. Pure refactors preserve behavior and use existing tests without requiring a new failing test.

---

## The three phases

### 🔴 RED — Write a failing test

Use this phase for new behavior when the test can be expressed against the current API without artificial compatibility scaffolding. For the API migration exception described above, update the contract and its tests together instead.

1. Identify the **single next behavior** to implement (one assertion, one case).
2. Write the test **and the minimal compilation stubs** needed for it to compile:
   - Empty classes, interfaces, or records with the right name and package.
   - Method signatures that return `null` / `0` / `false` or throw `UnsupportedOperationException` — no real logic.
   - The goal is: **the test compiles and fails at runtime**, not at compile time.
3. Run the focused tests relevant to the change and confirm the new test **fails at runtime** (and only that test fails among those run).
4. Show the failure output to the developer.
5. Run `make format` to auto-format the code.
6. **STOP.** Suggest a commit message in a fenced `text` code block and wait:

   **Suggested commit:**
   ```text
   test: <describe the behavior being tested>
   ```

   Please review the test and stubs, commit them, and tell me to continue.

---

### 🟢 GREEN — Make the test pass

1. Write the **minimum code** to make the failing test pass.
   - No extra logic, no anticipating future cases.
   - Hardcoding is acceptable if it makes the test green.
2. **Always run `./mvnw spotless:apply` before running the tests.** Never try to apply formatting rules manually from the XML config — the linter is the source of truth.
3. Run the focused tests relevant to the change and confirm **all selected tests pass**.
4. Run `make format` to auto-format the code.
5. **STOP.** Suggest a commit message in a fenced `text` code block and wait:

   **Suggested commit:**
   ```text
   feat: <describe the behavior implemented>
   ```

   Please review the implementation, commit it, and tell me to continue.

---

### 🔵 REFACTOR — Improve without changing behavior

Trigger this phase when **any of these conditions are met**:

- The same structural pattern appears **3 or more times** across the codebase.
- There is obvious duplication introduced in the last GREEN step.
- A class or method has grown beyond a single responsibility.

Steps:
1. Identify the duplication or design smell explicitly.
2. Propose the refactor and explain why.
3. Apply the refactor. **All tests must stay green.**
4. Run the focused tests relevant to the change and confirm they pass.
5. Run `make format` to auto-format the code.
6. **STOP.** Suggest a commit message in a fenced `text` code block and wait:

   **Suggested commit:**
   ```text
   refactor: <describe what was cleaned up>
   ```

   Please review the refactor, commit it, and tell me to continue.

---

### 🧠 RETROSPECTIVE — Continuous improvement after completion

Trigger this phase once **all** RED → GREEN → REFACTOR steps for the task are committed and `./mvnw verify` + `make pitest` pass:

1. Explicitly announce to the developer that the implementation of the task/issue is complete.
2. Review all developer feedback, corrections, and design refinements from the session to determine whether any project rules (`AGENTS.md`), skills (`.opencode/skills/**`), or ArchUnit tests should be added or refined so the lesson is preserved permanently.
3. If no rule updates are needed, state that briefly and finish.
4. If updates are needed, apply them as a clean, separate change, run `make format` (and `./mvnw test` if tests changed), and **STOP** with a suggested commit message:

   **Suggested commit:**
   ```text
   chore(agents): <describe the guideline or skill improvement>
   ```

   Waiting for your review and commit.

---

## Pattern detection rule

After each GREEN step, scan for repeated structural patterns (e.g., same boilerplate in multiple tests, same conditional block in multiple classes, same mapping logic). If the **same pattern appears 3+ times**, insert a REFACTOR step before the next RED step.

---

## Rules for this project (tedee-automation)

- Tests use `BDDAssertions`: `then(...)` / `thenThrownBy(...)`. Never `assertThat`.
- Multiple assertions → `BDDSoftAssertions` via `@InjectSoftAssertions`.
- Test naming: `should_doSomething_whenCondition`.
- Name the captured result `actual` and the expected value `expected`.
- Use `@SneakyThrows` instead of `throws` on test methods.
- `domain` layer must have zero Spring or adapter imports.
- Run `make format` before every commit (RED, GREEN, and REFACTOR) to auto-format.
- Expand the focused test selection when the impact is broader or uncertain.
- At the end of implementation, run `./mvnw verify` and `make pitest` to confirm all checks pass; do not run mutation testing at intermediate checkpoints.
- When moving files, always use `git mv` to preserve git history. Never delete and recreate.

---

## Conversation checkpoints

After **every** phase (RED, GREEN, or REFACTOR):
1. Show test output (pass/fail summary).
2. Suggest a precise commit message.
3. Explicitly say: **"Waiting for your review and commit. Reply 'continue' when ready."**

Do **not** proceed to the next phase until the developer confirms.
