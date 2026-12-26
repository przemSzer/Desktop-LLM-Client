# Contributing

## Build and test

You need JDK 26. From the repo root:

```bash
./mvnw clean test
```

Mutation testing for `core` (PIT). On a feature branch, mutate only classes changed versus `main`:

```powershell
.\pitest-changed.ps1
```

To score the filesystem tests:

```powershell
.\mvnw.cmd -pl core "-DtargetClasses=dev.local.ai.core.tools.fs.*" "-DtargetTests=dev.local.ai.core.tools.fs.*Test" test-compile org.pitest:pitest-maven:mutationCoverage
```

The HTML report is written to `core/target/pit-reports/index.html`.

Run the UI:

```bash
./mvnw javafx:run -pl ui
```

## Code style

- Java 26, Maven multi-module (`core`, `ui`)
- Tests: JUnit 5. Mockito in BDD style (`given` / `then`, `@Captor`)
- Prefer clear names over comments
- Keep UI (JavaFX) out of `core`

## Pull requests

- Keep changes focused; describe why, not only what
- Include tests for behaviour changes in `core` and ViewModels
- Do not commit secrets, `~/.dlc` files, `.cursor/`, `.run/`, or profiler dumps

## Future hardening (not required for a first PR)

- Stronger API-key storage (OS keychain / encryption)
