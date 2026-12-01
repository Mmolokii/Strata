# Security policy

## Supported versions

Strata is pre-alpha. Until v1.0.0, only the latest commit on `main` is supported. From v1.0.0, the latest minor release receives security fixes.

## Reporting a vulnerability

**Please don't open a public issue.** Use GitHub's private vulnerability reporting: the **Report a vulnerability** button on the [Security tab](https://github.com/Mmolokii/Strata/security/advisories/new).

Include what you can: the affected version or commit, OS and GPU, steps to reproduce, and the impact you see.

## What to expect

- Acknowledgement within 5 working days.
- An assessment and a planned fix date within 15 working days.
- Credit in the advisory and release notes, unless you'd rather stay anonymous.

## Scope

Most relevant once multiplayer exists (Phase 3):
- Crashes, hangs or memory exhaustion of a server or client caused by crafted network messages or save files.
- Ways for a client to act with authority it shouldn't have (editing chunks it can't reach, impersonating players).
- Path traversal or arbitrary file writes through world names, save files or the Atlas CLI.
- Supply-chain problems in the build or release pipeline.

Out of scope: cheating that doesn't break server authority (e.g. seeing through blocks with a modified client), and denial of service by flooding a server you host yourself.
