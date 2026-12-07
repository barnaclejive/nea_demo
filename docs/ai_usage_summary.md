# AI usage summary

A short answer to each thing the brief asks for. The [project log](project_log.md) has the fuller story, phase by phase.

## Which AI tools

- **Claude Code** (Anthropic's CLI coding agent) for everything: analysis, design, code, tests, running the stack, and documentation.
- **Claude's design canvas** for the UI mock-ups.
- **Claude Code sub-agents** for the main build, running in parallel.

## How I worked with it

A few habits did most of the work:

- **Understand first, then build.** I had the AI profile the seed data and write down what it found before anything was built. That document became the spec for the data generator.
- **Make it ask me questions.** Before each big step I told it to ask clarifying questions. Its questions regularly raised decisions I hadn't thought to make.
- **Make it check its own work, and say what it couldn't check.** Tests, but also running the real thing at real volume and looking at the rendered pages.
- **Keep a running log.** A standing rule in `CLAUDE.md` tells the AI to keep the project log current, separating my decisions from its proposals.
- **Design before code.** Mock-ups first, then a build plan, then an API contract, then code.

## Example prompts and workflows

Paraphrased, in the order they happened:

| What I asked | What I got back |
| --- | --- |
| Show me real examples of the missing, late and anomalous data the brief mentions | A measured profile of the seed data with example rows, which became the generator's spec |
| Build a data generator with a time range and a data-quality dial, and ask me questions first | Three questions (fleet size, file layout, re-runs), then a generator that reproduces every issue type |
| Set up a Spring Boot website and a separate API with MySQL and role-based login; ask questions first | Four questions, then the two-service foundation. My answers changed the authentication design |
| Give me several UI options for technical ops users, modelled on established monitoring tools | Three directions modelled on real monitoring tools. I picked a combination of two |
| Do we have enough to build? How would you split the work? | An honest "the UI is specified, the backend isn't", with a list of open decisions and a default for each |
| Finish the remaining steps using sub-agents in parallel | An API contract written first, then five agents: API, shell, packaging, and two page agents |
| I'm new to this industry; make the UI explain its own terms | About 35 plain-language help texts, kept in one place |

## What AI helped with

- **Profiling data** and turning it into a spec.
- **Surfacing decisions and risks.** The clearest example: it flagged that MySQL isn't a good fit for telemetry and suggested a time-series database. I agree, and chose MySQL anyway for time reasons.
- **Comparable design options, fast,** before any code existed.
- **Building in parallel.** With a written contract, the API and the pages were built at the same time by separate agents and fit together first time.
- **Measuring, not assuming.** It caught a query that got slower with every file loaded by timing the real load. All the tests had passed.
