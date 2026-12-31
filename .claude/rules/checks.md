---
paths:
  - "gerygone-core/src/**/engine/*Check*.java"
  - "gerygone-unicode/src/**/*.java"
  - "gerygone-html/src/**/*.java"
---

# Checks

- The caller of the API chooses the text, so a check must run in time proportional to its length. Avoid nested or unbounded quantifiers in regular expressions, and bound every look-behind or look-ahead scan.
- Add new hostile shapes to the timing test in `BuiltInChecksTest`. If it exceeds its limit, fix the check, not the limit.
- Checks are shared between threads. Keep them stateless.
- `clean` returns the same instance when there is nothing to clean, and cleaning its own output changes nothing.
- Test harmless text as carefully as attacks: names such as O'Brien, emoji joined with zero-width joiners, right-to-left and Indic scripts, `a < b`.
- Write invisible and lookalike characters as `\u` escapes in source and tests, never literally.
