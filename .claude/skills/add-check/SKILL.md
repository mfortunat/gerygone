---
name: add-check
description: Add a new check to Gerygone, or change what an existing one finds. Use for new values of the Check enum and new TextCheck implementations.
---

# Add a check

1. Settle these points first, and ask if the request leaves any open:
   - What it finds, with examples of attacks and of harmless text that looks similar.
   - Whether cleaning can give a safe value. If not, `canClean()` stays false and `CLEAN` is refused.
   - Whether it examines values, keys or both.
   - Whether it needs a library. If so, it belongs in its own module, not in `gerygone-core`.
   - New checks are off by default. Turning one on by default changes every user's API, so it needs explicit approval.
2. Write the tests first: attacks, harmless text and, if it cleans, that cleaning twice gives the same result.
3. Implement `TextCheck`. Its `id()` is the name of the `Check` constant.
4. Register it:
   - In `gerygone-core`: add it to `BuiltInChecks.all()`.
   - In an optional module: list it in `META-INF/services/io.github.mfortunat.gerygone.spi.TextCheck`, and add the module to `CheckRegistry.MODULES` so that the error names it.
5. Add the `Check` constant with Javadoc that states its limits.
6. Add hostile text to the timing test in `BuiltInChecksTest`, or an equivalent test in the optional module.
7. Add a case to `AdapterContract`, so that both Jackson adapters prove it works end to end.
8. Update the checks table and limits in `README.md`, and `docs/design.md`.
9. Run `mvn verify`, and report any harmless text that the check still flags.
