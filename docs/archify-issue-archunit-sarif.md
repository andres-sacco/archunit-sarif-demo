Title: [Proposal]: ArchUnit results in Code Analysis via SARIF: a community converter and three small gaps

## What practical problem are you trying to solve?

Java/Spring teams often encode their architecture rules in ArchUnit tests rather than in a separate config: layer access (controller → service → repository), "only the client layer calls external APIs", naming and annotation conventions, and `FreezingArchRule` baselines for known violations. These rules run with the unit tests and fail the build, but their results only exist as test-failure text.

In our case (details generalized because the repositories are private), several Spring Boot services share one ArchUnit rule library. Each rule has a stable id that appears in its failure message. When a rule breaks, the reader gets a list of class names and line numbers in the test output, with no view of where those violations sit in the architecture.

Archify Code Analysis supports Java and can show imported findings on the component diagram, so these results fit there, next to its native findings.

## Why are the current capabilities insufficient?

- `boundaries.layers` / `rules` cover glob-based layer dependencies, but can't express what ArchUnit rules commonly check: annotations, class roles, naming, field or method access, or the frozen-violation store. Rewriting the rules in Archify's config would also duplicate the rules the build actually enforces.
- ArchUnit has no SARIF output, and I found no existing converter that keeps rule identity, source locations and frozen violations.

## What I tested

On `main` at `e49d268`, I tried a small public-shaped demo: a layered Java project with deliberate violations, three ArchUnit 1.5.1 rules, and a prototype converter (~200 lines, run as a JUnit 5 test) that writes SARIF 2.1.0 plus the generation-time manifest. It was imported with `external.sources` (`format: "sarif"`) through `code-analysis check` and `serve --ir`. **No Archify change was needed.** What worked:

| ArchUnit side | What the converter writes | What Archify did |
|---|---|---|
| rule (`getDescription()` + an author-chosen id such as `LAYER-01`) | `tool.driver.rules[]`, `result.ruleId` | kept `external.ruleId: "LAYER-01"` and showed "ArchUnit LAYER-01" in the finding |
| violation (`EvaluationResult.handleViolations` → `Dependency` / `JavaAccess` / `JavaClass`, `SourceCodeLocation`) | primary location (file + line), target class as a `relatedLocation` | source excerpt at the right line; the related file is listed with role `related` |
| violation already frozen by `FreezingArchRule` | `suppressions: [{kind: "external"}]` | `suppressed: 1`, not an open finding |
| scanned sources hashed at test time | manifest: `scope.files`, raw-byte hashes, `toolVersion`, `configDigest` (rule ids + descriptions), `command` | `binding: "verified"`, `coverage.complete: true`, no notices |
| source edited after the report | (nothing) | `binding: "changed"`, `external/source-changed` |

ArchUnit limitation: field-type violations have no line number (ArchUnit reports line 0), so the converter emits a file-level location for them. Archify handled that correctly.

Archify's own analysis independently flagged the same two edges as "code dependencies not drawn on the diagram" (Controller → Repository, Controller → Payment client), so the native and imported views reinforced each other.

## What outcome would improve this?

**1. A community `wrapper` package (no core change).** I'd publish the converter in a public repository with the demo project, and then submit only `community/packages/<name>.json` to `dev`, with the SARIF report, the import receipt and screenshots as evidence. Optionally, one line in `EXTERNAL-DIAGNOSTICS.md` naming it as a way to produce SARIF for Java.

**2. Three things I'd like the maintainers' view on.** None of them blocks route 1:

- **Category.** ArchUnit layer violations arrive as `conventions/archunit`, and the overview shows "Boundary violations: Not configured" even though six layer violations are open. Is there an existing way (a SARIF rule property or tag) for an external rule to count as a boundary finding, or would that be a separate proposal?
- **Component counts.** With the IR mapped, Controller shows 6 findings, and Repository and Payment client show 3 each. The related (target) locations seem to count toward the target component as well. Is that intended for related-only locations? For dependency rules the violation belongs to the source side.
- **Titles.** The finding title is ArchUnit's full message (`Method <com.example…> calls method <…> in (OrderController.java:14)`). The converter could put a shorter text in `message.text` and keep the original in `properties`, but I'd rather follow Archify's convention if there is one.

## Related issues or PRs

- #1334 — [Proposal]: Review external diagnostics in Code Analysis (and its candidate PR #1322): the SARIF import this builds on.
- Searches for "archunit", "SARIF java" and "layer rules java" in issues and PRs found nothing else related.

## Safe to share

- [x] I removed secrets, private source, and personal or customer data.

---

AI disclosure: Claude Code (Claude Opus 5.5) reviewed Archify's docs, wrote the demo project and the prototype converter, ran the import and drafted this proposal. I reviewed the results and the text and can answer questions on them.
