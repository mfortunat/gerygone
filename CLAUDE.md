# Gerygone

A Java library that hardens JSON request payloads. `@Sanitised` on a request class makes Jackson reject, clean or report suspicious text while it reads.

@README.md describes the behaviour and limits. Read `docs/design.md` before you change behaviour: it records decisions that are already settled.

## Commands

```shell
mvn verify                                          # everything, about a minute
mvn -pl gerygone-jackson3 -am verify                # one module and what it depends on
mvn -pl gerygone-core test -Dtest=BuiltInChecksTest # one test class
mvn -pl gerygone-benchmarks -am install -DskipTests && mvn -pl gerygone-benchmarks exec:exec # JMH
```

Always pass `-am` with `-pl` for modules other than `gerygone-core`. Without it, Maven uses whatever versions of the other modules were last installed. Paths for the nested modules look like `gerygone-quarkus/deployment`.

## Modules

| Module | Holds |
| --- | --- |
| `gerygone-core` | Annotations, policy engine and built-in checks. Has no dependencies, and no Jackson types |
| `gerygone-unicode`, `gerygone-html` | Optional checks, kept apart because they need ICU4J and the OWASP sanitizer |
| `gerygone-testkit` | Contract tests that both Jackson adapters run. Not published |
| `gerygone-jackson3`, `gerygone-jackson2` | Adapters with the same structure |
| `gerygone-spring-boot` | Spring Boot 4, on Jackson 3 |
| `gerygone-quarkus`, `gerygone-quarkus3` | Quarkus 4 on Jackson 3, and Quarkus 3.40 on Jackson 2 |
| `gerygone-benchmarks` | JMH comparison with plain Jackson. Not published |

## Rules that must hold

- **Never claim that Gerygone prevents injection**, in code, documentation or commit messages. It is input hardening.
- **Fail closed.** An annotation that cannot be honoured throws `GerygoneConfigurationException`. Never ignore one silently.
- **Never put the offending text in a log, exception or `Violation`.** Name the check and the JSON path only.
- **`SQL` stays off by default and experimental.** `SQL` and `LOOKALIKES` cannot be used with `CLEAN`.
- **Keys are never cleaned**, only rejected or reported, because two keys could collapse into one.
- **A field annotation replaces the class policy.** They are not merged.
- **Change both Jackson adapters together**, and both Quarkus extensions together.

## Conventions

- Java 21 is the minimum. Do not use newer APIs or preview features.
- Use British spelling in our own names (`Sanitised`), and Jackson's spelling where a class extends one of its types (`SanitisingDeserializer`).
- Write all documentation in Markdown. When behaviour changes, update the README, and `docs/design.md` if a decision changed.
- Ask before you add a dependency, change a default or change the public API.
- If a requirement is unclear, ask instead of assuming.
