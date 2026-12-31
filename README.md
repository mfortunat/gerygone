# Gerygone

Gerygone hardens JSON request payloads with one annotation. It rejects or cleans suspicious text while Jackson reads the JSON, before your code sees it.

> **Gerygone does not prevent injection.** Keep using parameterised queries for SQL, typed filters for MongoDB and output encoding for HTML. Gerygone reduces what reaches them.

The name comes from a small Australian bird that throws cuckoo chicks out of its nest.

**Status:** 0.1.0-SNAPSHOT, not yet published to Maven Central. Java 21 or later.

## Use it

```java
@Sanitised
public record CommentRequest(
        @Sanitised(checks = {Check.LOOKALIKES, Check.HIDDEN_CHARS}) String username,
        @Sanitised(checks = {Check.HTML, Check.HIDDEN_CHARS}, onViolation = Action.CLEAN) String comment,
        @Unsanitised(reason = "hashed, never rendered") String password,
        Map<String, Object> metadata) {}
```

A request that breaks a policy gets HTTP 400. The log names the check and the JSON path, never the offending text.

Build it with `mvn install`, then add the dependency for your framework:

| Platform | Artifact (group `io.github.mfortunat.gerygone`) |
| --- | --- |
| Spring Boot 4 | `gerygone-spring-boot` |
| Quarkus 4 | `gerygone-quarkus` |
| Quarkus 3.40 | `gerygone-quarkus3` |
| Plain Jackson 3 | `gerygone-jackson3` |
| Plain Jackson 2 | `gerygone-jackson2` |

The example above also needs `gerygone-unicode` and `gerygone-html`, because it uses `LOOKALIKES` and `HTML`. Without them it fails at startup.

With plain Jackson, register the module yourself, after any others:

```java
var gerygone = new GerygoneModule();
var mapper = JsonMapper.builder().addModule(gerygone).build();
gerygone.validate(mapper, List.of(CommentRequest.class)); // optional: find mistakes at startup
```

## Checks

| Check | Default | Finds | `CLEAN` |
| --- | --- | --- | --- |
| `HIDDEN_CHARS` | On | Zero-width, bidirectional and other invisible characters, except where emoji and scripts need them, such as word breaks in Khmer | Removes them |
| `CONTROL_CHARS` | On | Control characters other than tab and line breaks, and malformed Unicode | Removes them |
| `MONGO_OPERATORS` | On | Map and tree keys that start with `$` | Rejects them |
| `LINE_BREAKS` | Off | Line breaks, for single-line fields | Replaces each run with a space |
| `LOOKALIKES` | Off | Mixed scripts and styled letters, for identifiers. Needs `gerygone-unicode` | Not allowed |
| `HTML` | Off | Markup. Needs `gerygone-html` | Keeps formatting, blocks and links |
| `SQL` | Off | Text shaped like SQL injection. **Experimental** | Not allowed |

## Actions

- `REJECT` (the default) stops reading and fails the request.
- `CLEAN` replaces the value. Keys are rejected instead, because two keys could collapse into one.
- `REPORT` changes nothing and tells the `ViolationListener` beans. The default listener logs a warning.

To measure before you enforce, set `gerygone.report-only=true`. Every policy then behaves as `REPORT`.

## How policies combine

1. A field annotation **replaces** the class policy for that field and everything under it. Repeat any class-level check the field still needs.
2. A nested class without an annotation inherits the policy of the field that holds it.
3. A nested class with its own `@Sanitised` uses its own policy.
4. `@Unsanitised` must give a reason.

Annotations that cannot be honoured stop the application at startup. Spring Boot looks in the application's own packages and Quarkus in its index. Set `gerygone.validate-on-startup=false` to turn this off in Spring Boot.

## Your own checks

Implement `io.github.mfortunat.gerygone.spi.TextCheck`, list it in `META-INF/services`, and name it with `@Sanitised(custom = "my-check")`.

## Limits

- **`SQL` misses attacks and flags harmless text.** It flagged 0.08% of 568,550 public reviews, answers and comments, and 9% of 16,000 programming questions. Try it with `REPORT` first.
- **`HIDDEN_CHARS` accepts single invisible characters that a script or an emoji needs**, such as joiners in Persian and Hindi and zero-width spaces in Khmer. Two names in those scripts can look the same and still differ, and a sender could encode a few bits per visible character. Outside emoji, two in a row are always a violation.
- **`HIDDEN_CHARS` accepts only the England, Scotland and Wales tag flags.** Other regional flags, such as Texas, are violations.
- **Visible instructions to a language model are not covered.** Treat text that you pass to one as untrusted.
- **`LOOKALIKES` judges the whole value.** Do not use it on free text or company names: a Greek sentence that mentions `email` counts as mixed script.
- **`LOOKALIKES` accepts a word written entirely in one other script**, even if every letter looks Latin. Compare new names against existing ones to catch those.
- **`HTML` with `CLEAN` returns HTML** when the text contains markup, so `&` becomes `&amp;`. Text without markup is unchanged.
- **The policy applies wherever the mapper reads the class**, including message queues. Use dedicated request classes.
- **Refused at startup or first use:** `@JsonUnwrapped`, `EXTERNAL_PROPERTY` type ids and `TokenBuffer` fields under a policy; field policies on array-shaped classes or delegating creators; annotations on enums and collections; annotations on a class that has a builder (put them on the builder).
- **Not checked:** binary data, custom deserialisers that read raw characters, and maps or trees read through Jackson default typing when the type id is not first.
- **A type id property that starts with `$`** is rejected by `MONGO_OPERATORS`.
- **Native images have not been tested.**

## Cost

A JMH run on one shared cloud machine, Java 21 and Jackson 3.1.9. Treat it as a rough guide, and run `mvn -pl gerygone-benchmarks exec:exec` on yours.

| Payload | Plain Jackson | Default checks | Module installed, class not annotated |
| --- | --- | --- | --- |
| About 0.3 KB | 2.1 µs | 3.5 µs | 2.1 µs |
| About 14 KB | 75 µs | 118 µs | 76 µs |

## Build

```shell
mvn verify
```

The [design document](docs/design.md) explains the decisions. The licence is [Apache 2.0](LICENSE).
