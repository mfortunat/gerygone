---
paths:
  - "gerygone-jackson2/**/*.java"
  - "gerygone-jackson3/**/*.java"
  - "gerygone-testkit/**/*.java"
---

# Jackson adapters

- `SanitisingParser` checks names in `nextToken()` and values when their text is read. Every other way to move forward or read text must go through those methods.
- `getStringCharacters()` (`getTextCharacters()` in Jackson 2) is deliberately unchecked. Jackson uses it to buffer values whose type id has not been read yet, and they are checked when they are replayed. Checking there would apply the wrong policy.
- `everyReadingMethodIsReviewed` fails when a Jackson version adds a reading method. Work out whether the method can let text through before you add its name to the reviewed list.
- Test shared behaviour in `AdapterContract`, with its request classes in `Payloads`, so that both adapters run it. Keep a test in one adapter only when it needs that version's own types.
- Cover late type ids: put the `type` property after the text it governs.
