---
name: upgrade-platforms
description: Upgrade Jackson, Spring Boot, Quarkus, ICU4J or the OWASP sanitizer in Gerygone.
---

# Upgrade a platform

1. Versions are properties in the root `pom.xml`. Look up current releases instead of relying on memory.
2. Keep these pairs aligned:
   - `jackson3.version` with what the chosen Spring Boot and Quarkus 4 versions manage.
   - `jackson2.version` with what `quarkus3.version` manages.
   - `quarkus3.version` stays on the 3.40 LTS line.
3. Upgrade one platform at a time and run `mvn verify` after each.
4. If `everyReadingMethodIsReviewed` fails, Jackson has added a way to read text. Read its source, then override it in `SanitisingParser` or record why it is safe. Never add a name just to make the test pass.
5. After an ICU4J or OWASP upgrade, look for changes in what is flagged or kept, not only for failures.
6. After a Jackson upgrade, run the benchmark and update the README figures if they have moved.
7. Update versions mentioned in `README.md` and `docs/design.md`.
