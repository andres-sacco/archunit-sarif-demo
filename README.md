# archunit-sarif-demo

A prototype that turns [ArchUnit](https://www.archunit.org) rule results into a SARIF 2.1.0 log, plus a
generation-time manifest, so they can be imported into [Archify](https://github.com/tt-a1i/archify) Code Analysis as
external diagnostics. No change to Archify is needed: it uses Archify's existing SARIF import.

## What it maps

| ArchUnit | SARIF / manifest | Archify |
|---|---|---|
| rule (`getDescription()` + an id you choose, e.g. `LAYER-01`) | `tool.driver.rules[]`, `result.ruleId` | kept as `external.ruleId` and shown on the finding |
| violation (`EvaluationResult.handleViolations` → `Dependency` / `JavaAccess` / `JavaClass`, `SourceCodeLocation`) | primary location (file + line); target class as a `relatedLocation` | source excerpt at that line; related file listed |
| violation message (`Method <com.example…OrderController.get(java.lang.String)> calls method <…> in (OrderController.java:14)`) | `message.text`: the rule id and one sentence without packages, angle brackets or the source suffix (`LAYER-01: Method OrderController.get(String) calls method OrderRepository.findById(String)`); the original in `properties.archunitMessage` | shown as the finding title |
| violation frozen by `FreezingArchRule` | `suppressions: [{kind: "external"}]` | counted as suppressed, not as an open finding |
| source files of the imported classes, hashed at test time | manifest: `scope.files`, raw-byte SHA-256, `toolVersion`, `configDigest`, `command` | `binding: "verified"`, `coverage.complete: true`; `changed` once a file is edited |

Field-type violations have no line number in ArchUnit (it reports line 0), so they get a file-level location.

## Layout

- `src/main/java/com/example/shop`: a small layered project with intentional violations. The controller uses the
  repository and the payment client directly, and `PriceCalculator` doesn't end in `Service`.
- `src/test/java/.../SarifReport.java`: the converter. `SarifReportTest.java` covers the finding titles.
- `src/test/java/.../ArchitectureSarifTest.java`: three rules (`LAYER-01`, `CLIENT-01`, and `NAMING-01`, which is
  frozen), wired to the converter.
- `analysis.config.json`: the SARIF source for Archify. `architecture.json`: an Archify architecture diagram that maps
  each layer to its package.
- `docs/`: the Archify proposal and two screenshots of the Archify viewer.

## Run it

Requires JDK 21+ and Maven.

```bash
mvn test
```

This writes `target/archunit.sarif` and `target/archunit.manifest.json`. Then, from the `archify/` directory of an
Archify checkout:

```bash
node bin/archify.mjs code-analysis check <path-to-this-repo> --language java --config <path-to-this-repo>/analysis.config.json --out <path-to-this-repo>/.analysis --json
node bin/archify.mjs code-analysis serve <path-to-this-repo> --language java --ir <path-to-this-repo>/architecture.json --config <path-to-this-repo>/analysis.config.json --out /tmp/archunit-view
```

`check` exits with 1 because the imported findings are warnings and the default gate is `--fail-on warning`.

Tested with ArchUnit 1.5.1 and Archify 3.3.5 (`main` at `e49d268`).

## Status

This is a prototype, not a released library. The converter lives in the test sources, rule ids are set by hand, and
source roots default to `src/main/java`. Feedback on the shape of the output is welcome in the Archify proposal.

## License

MIT
