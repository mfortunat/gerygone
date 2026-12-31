---
paths:
  - "gerygone-quarkus/**"
  - "gerygone-quarkus3/**"
---

# Quarkus extensions

- `runtime` holds what the application uses. `deployment` holds build steps and tests.
- The two extensions differ only in package names, versions and Jackson types. Make each change in both.
- The Gerygone customizer must run last, so that it wraps what other customizers add.
- `ReflectionFreeTest` checks that policies hold when Quarkus generates deserialisers. Quarkus generated none for the records tested, so keep a plain class in that test.
- Tests set `quarkus.http.test-port` to 0. Keep that in new tests, or the two suites collide when they run together.
- Native images have not been tested. Do not claim support.
