# Gerygone design

_Approved on 30 December 2026. Updated with what the first implementation showed._

Gerygone is an open source Java library that hardens JSON request payloads with one annotation on the request class. It rejects or cleans suspicious text while Jackson reads the JSON, before application code sees it.

## Decisions

| Decision | Outcome |
| --- | --- |
| Minimum Java version | Java 21 |
| Platforms | Spring Boot 4, Quarkus 4 and Quarkus 3.40. Quarkus 3.40 applications must run on Java 21 |
| Jackson versions | 3, plus 2 for Quarkus 3.40 |
| Reject or clean | Configurable in the annotation |
| `SQL` check in version 1 | Included as opt-in and marked experimental |
| Field annotation | Replaces the class policy for that field |
| Licence | Apache 2.0 |

## Goals and non-goals

The library reduces what reaches the application. It does not replace the defence at the point of use.

**Goals**

- One class annotation covers the whole payload, with overrides per field.
- The same annotations and behaviour on Spring Boot and Quarkus, with Jackson 2 or Jackson 3.
- Anything the library cannot cover fails at startup instead of passing silently.

**Non-goals**

- Preventing SQL injection. [OWASP's primary defence](https://cheatsheetseries.owasp.org/cheatsheets/SQL_Injection_Prevention_Cheat_Sheet.html) is parameterised queries, and the README must say so at the top.
- Replacing output encoding for HTML.
- Checking query parameters, headers, path variables or non-JSON bodies in version 1.

## Annotation API

Two annotations are enough: `@Sanitised` sets a policy and `@Unsanitised` opts a field out with a stated reason.

```java
@Sanitised(checks = {HIDDEN_CHARS, CONTROL_CHARS, MONGO_OPERATORS}, onViolation = REJECT)
public record CommentRequest(
        @Sanitised(checks = {LOOKALIKES, HIDDEN_CHARS}, onViolation = REJECT) String username,
        @Sanitised(checks = {HTML, HIDDEN_CHARS}, onViolation = CLEAN) String comment,
        @Unsanitised(reason = "hashed, never rendered") String password,
        Map<String, Object> metadata) {}
```

```java
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface Sanitised {
    Check[] checks() default {Check.HIDDEN_CHARS, Check.CONTROL_CHARS, Check.MONGO_OPERATORS};
    String[] custom() default {};
    Action onViolation() default Action.REJECT;
}

public enum Action { REJECT, CLEAN, REPORT }
```

Rules that resolve overlapping annotations:

1. A field annotation replaces the class policy for that field and everything under it. The two are not merged, so any class-level check the field still needs must be repeated on it.
2. A nested class without an annotation inherits the policy of the field that holds it.
3. A nested class with its own `@Sanitised` uses its own policy.
4. `@Unsanitised` must give a reason. A blank reason fails at startup.

## Behaviour

The policy is enforced on the JSON parser, not on individual fields after binding. When Jackson starts to read an annotated class, Gerygone wraps the parser, so string values and map keys below that point pass through the checks. The exceptions are listed under [Gaps found by the prototype](#gaps-found-by-the-prototype) and in the README.

A prototype of this design covered records, plain classes, lists, nested classes without an annotation, map keys, `Map<String, Object>` and `JsonNode`. It gave the same results on Jackson 2.21.8 and 3.1.9. It proved the interception only: apart from rejecting `$` keys, the checks were placeholders.

### Actions

| Action | Effect | Use it for |
| --- | --- | --- |
| `REJECT` | Stops reading and raises a Jackson binding exception | The default |
| `CLEAN` | Replaces the value and continues | HTML, hidden and control characters, and line breaks |
| `REPORT` | Leaves the value unchanged and emits an event | Measuring false positives before enforcing |

- A rejected request returned HTTP 400 in prototypes on Spring Boot 4.2.1, Quarkus 3.40.2 and Quarkus 4.0.2, with no extra exception handler.
- The exception and the event carry the JSON path and the check that failed, never the offending value. This avoids leaking secrets or forging log lines.
- Map keys are never cleaned, because two keys could collapse into one. Under `CLEAN`, a bad key is rejected.

### Gaps found by the prototype

| Case | Outcome in version 0.1 |
| --- | --- |
| `@JsonUnwrapped` fields | Refused at startup |
| `char[]` fields | Checked |
| Subtypes whose type property is not first | Field policies hold wherever the type property is |
| Delegating `@JsonCreator` | Class policies apply. Field policies are refused, because there are no names to match |
| Builders | Supported when the annotations are on the builder, otherwise refused |
| `EXTERNAL_PROPERTY` type ids, `TokenBuffer` fields | Refused at startup |

### Scope of effect

The annotation applies wherever that `ObjectMapper` reads the class. If the same class is read from a message queue or a database column, those reads are checked too. Dedicated request classes avoid surprises.

## Checks and version 1 scope

Version 1 ships seven checks. Three are on by default because they should rarely flag legitimate data, which the test corpus must confirm. The other four are chosen field by field.

| Check | Default | Looks for | Allowed actions |
| --- | --- | --- | --- |
| `HIDDEN_CHARS` | On | Zero-width and bidirectional control characters, except joiners in valid emoji and scripts that need them, and zero-width spaces next to a Thai, Lao, Khmer or Burmese letter | All |
| `CONTROL_CHARS` | On | Control characters other than tab and line breaks | All |
| `MONGO_OPERATORS` | On | Map or `JsonNode` keys starting with `$` | `REJECT`, `REPORT`; `CLEAN` acts as `REJECT` |
| `LINE_BREAKS` | Off | Line breaks in single-line fields, which can forge log entries | All |
| `LOOKALIKES` | Off | Mixed scripts that imitate another word, for identifiers only | `REJECT`, `REPORT` |
| `HTML` | Off | Markup: any tag under `REJECT`, tags outside an allow-list under `CLEAN` | All |
| `SQL` (experimental) | Off | Text shaped like SQL injection | `REJECT`, `REPORT` |

A combination outside the last column fails at startup. The one exception is `MONGO_OPERATORS` under `CLEAN`: it only examines keys, so it rejects them as described above.

- **`LOOKALIKES` has limits.** ICU4J caught a Cyrillic letter inside `paypal`, but not a word written entirely in Cyrillic lookalikes. Catching those needs a comparison against known names.
- **`SQL` stays noisy.** The 2017 `sql-injection-safe` library rejected 7 of 8 harmless sentences and accepted 4 of 7 injection-style strings in a small test.
- **Two checks were loosened after measuring false positives.** On public text, `HIDDEN_CHARS` rejected 7.7% of Khmer and 6.8% of Burmese sentences, because writers put zero-width spaces between words. Accepting one next to a letter of those scripts cut that to 0.3% and 0.7%, counting the rule on runs below. In `SQL`, `is`, `like` and `between` now count as a comparison only when a SQL operand follows. That cut flags on ordinary English posts from 0.27% to 0.08%, and the number of sqlmap-derived attack strings caught did not change.
- **`HIDDEN_CHARS` limits hidden text that could reach a language model.** Every default ignorable character in Unicode is a violation unless the text around it needs it, and never two in a row outside emoji. Tag characters are accepted only in the flags of England, Scotland and Wales, and ideographic selectors only up to `U+E010F`, which covers all but 21 of the 29,437 registered variants. Some languages need invisible characters, so one per visible character can remain. Visible instructions are not covered.
- **`MONGO_OPERATORS` does not cover string templates.** [CVE-2026-59342](https://spring.io/security/cve-2026-59342) shows injection through ordinary strings in certain Spring Data MongoDB queries.

**Left for later:** path traversal, spreadsheet formulas and URL allow-lists.

**Left out:** length, depth and size limits. Jakarta Validation's `@Size` and Jackson's own read limits already cover them.

## Modules

One core holds all the rules, and each Jackson version gets a thin adapter. Arrows point to the module depended on.

```mermaid
flowchart TD
    Q3["gerygone-quarkus3<br/>Extension for Quarkus 3.40"] --> J2["gerygone-jackson2<br/>Parser wrapper, Jackson 2"]
    Q4["gerygone-quarkus<br/>Extension for Quarkus 4"] --> J3["gerygone-jackson3<br/>Parser wrapper, Jackson 3"]
    SB["gerygone-spring-boot<br/>Starter for Spring Boot 4"] --> J3
    J2 --> CORE["gerygone-core<br/>Annotations, policy, built-in checks"]
    J3 --> CORE
    UNI["gerygone-unicode (optional)<br/>LOOKALIKES, using ICU4J"] --> CORE
    HTML["gerygone-html (optional)<br/>HTML, using the OWASP sanitizer"] --> CORE
```

- **Two adapters are necessary.** Jackson 3 [moved to the `tools.jackson` package](https://spring.io/blog/2025/10/07/introducing-jackson-3-support-in-spring/), so one binary cannot serve both.
- **Jackson 2 has a natural end date.** It is included for Quarkus 3.40, whose [fixes run until the end of September 2027](https://quarkus.io/blog/quarkus-4-0-released/).
- **Heavy dependencies are optional.** Using `LOOKALIKES` or `HTML` without its module fails at startup.
- **Custom checks** plug into the core through a small service interface, discovered with the JDK service loader.

Each framework module only registers the Jackson module and maps configuration, such as a switch that turns every policy to `REPORT` during rollout.

## Testing

One shared test suite runs against both Jackson adapters, so their behaviour cannot drift apart.

- **Coverage tests** for every way a string can enter a class, including the known gaps above.
- **A legitimate-text corpus** of names, addresses and comments in many scripts. Each check gets a published false-positive rate.
- **Integration tests** on Spring Boot 4, Quarkus 3.40 and Quarkus 4, all on Java 21.
- **Benchmarks** against plain Jackson, before any performance claim.

## Risks

| Risk | Response |
| --- | --- |
| Teams stop parameterising queries because the annotation is there | State the limits first in the README and in the `SQL` check's Javadoc |
| Quarkus's reflection-free Jackson option bypasses the wrapper | Tested on Quarkus 3.40.2 and 4.0.2 with a class whose deserialiser was generated: the policies hold. Quarkus did not generate deserialisers for the records in the tests |
| Native images lose annotation data | Not tested. The Quarkus extension registers annotated classes for reflection; the Spring module adds no hints yet |
| Parser wrapping slows large payloads | Measured: reading takes about 60% longer with the default checks, or roughly 40 µs on 14 KB. Classes without annotations are unaffected |
