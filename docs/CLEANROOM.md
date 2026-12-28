# How Weir was built: the clean-room process

Weir reimplements the user-visible behavior of the Niagara Launcher, a closed-source Android launcher. It
does not copy that app's code, resources, text or artwork. Weir is not affiliated with or endorsed by the
makers of Niagara Launcher. This document describes how the work was separated and what was checked.

## Two teams

| Team | Saw the original app's internals? | Produced |
|---|---|---|
| Specification team | Yes | Functional specifications, acceptance criteria, answers to questions, and test reports |
| Implementation team | No | All of the code, resources and documentation in this repository |

The implementation team was a set of AI coding agents (Claude Code) started only through a sandbox
launcher. The specification team was the project owner working with separate AI sessions.

## The gate

The only way information reached the implementation team was a gate. Each document had to pass:

1. an automated leak scan that compares it against the original app's decompiled identifiers and strings;
2. a written review by an independent reviewer that ends in an approval;
3. a logged release, recording the SHA-256 of the released file and of its review.

Allowed through the gate:
- user-visible behavior, described in the project's own words;
- functional parameters the owner chose, such as timings;
- Android platform facts;
- acceptance criteria.

Not allowed:
- code, pseudo-code or structure from the original, including class and method names;
- resource names or IDs;
- verbatim UI text;
- the original's icons, artwork, fonts or other assets (fonts and artwork from other projects may pass if their
  license is open and has been checked; they are listed in [CREDITS.md](CREDITS.md));
- server endpoints;
- the original's visual design: its exact layouts, colors and measured dimensions. Some sizes in the
  specifications, starting with the media controls in 0.7.0, are Weir's own rounded values, chosen after
  looking at the original on screen;
- the original product's name.

Test reports went back through the same gate. They describe only what the Weir build did ("pass", or
"scrubbing the strip to M did not move the list"), never how the original behaves.

Reviewers also rejected subtler copying: ranking, sorting and selection rules reworded from the original's
internals count as its design even without names or strings, so the specifications state goals and leave
classifiers, sort orders and thresholds to the implementers. Their choices are recorded in
[DECISIONS.md](DECISIONS.md).

## Technical isolation

The implementation agents ran in a bubblewrap sandbox with their own PID, IPC, UTS, user and network
namespaces.

Inside the sandbox they could see only the system's read-only files, a JDK, a private Android SDK, this
repository, the released gate documents (read-only) and their own home folder. They could not see the
specification team's files, the original app, its decompiled code, or any reverse-engineering tools. A
self-test run inside the sandbox recorded the mount table, confirmed each of those paths was absent, and
found no APK, dex, smali or mapping files.

The sandbox had no direct network access. Its only route out was an HTTPS proxy that allowed the Claude
API, Gradle and Maven repositories, and Android's open-source code site, refused everything else, and
logged every request. Web search and web fetch were turned off, and the agents' standing rules forbade
looking up the original product.

The agents tested on a stock Android emulator inside the sandbox, which could not reach any real phone.
They used their own Claude credentials, separate from the specification team's.

## Records kept

The project keeps, privately:
- every released gate document, its review and the release ledger;
- every command used to start the implementation agents;
- the sandbox self-test results and the proxy log;
- the implementation agents' full transcripts, with SHA-256 hashes taken at each milestone.

## Limits

- This describes a process. It is not a legal opinion.
- The implementation agents are the same model family as the specification team's. As far as we know, the
  original's source code was never published, but we can't inspect what a model was trained on, so we can't
  rule out that it saw something about the product. The agents were told not to identify or recall it.
- Trademark is separate from copyright: Weir uses its own name, icon and branding.
