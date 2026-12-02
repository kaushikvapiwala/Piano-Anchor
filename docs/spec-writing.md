# Writing specs

Only spec-writing sessions read this (an Opus session, or Codex at high effort). The rest of the protocol is in
[agent-workflow.md](agent-workflow.md).

## Steps
1. Pick the slice kind (decision-heavy or mechanical, see `agent-workflow.md`).
2. **Decision-heavy, attended or `grill` mode only:** invoke the `grilling` skill if available, otherwise ask
   rounds of numbered questions, each with a recommended answer worded so "yes" accepts. Cover API shape, error
   model, edge cases, tunable values, test cases and scope. Facts are your job (roadmap, ADRs, `AGENTS.md`, code,
   a Haiku scout in Claude Code); only real decisions go to the owner. If nothing is open, say so in one line and
   write the spec. Write every agreed decision into the spec, so the implementer never has to ask. Before any UI
   question, read `docs/ui/` and the owner's design mock (the "Piano Coach Mockup" artifact; list artifacts to
   find it): screens follow the mock, so ask only where they differ from it or from `docs/ui/`.
3. **Mechanical:** no grilling. Decide yourself and add an **"Assumptions"** section to the issue listing each
   choice and why; the owner can override by commenting.
4. **Build vs. buy before every spec.** For each non-trivial piece, check: existing code, then a dependency
   already in `gradle/libs.versions.toml`, then a well-known library (a scout gathers 2-3 candidates with
   licence, KMP support, last release, size, verbatim). Use a library if it is maintained, licence-compatible
   (Apache-2.0/MIT/BSD/EPL; never GPL/AGPL/LGPL), KMP-capable for shared modules, and replaces real code; the PR
   adds an ADR. Build only with a stated reason. `core/*` and `engine` stay free of non-kotlinx libraries.
5. Facts that go into a spec must come back **verbatim with their source**, and the spec writer checks them first.
6. Post the issue labelled `spec` (+ `ready` once approved).

## Spec template (every field required)
- Goal (1-2 lines) and out of scope
- Modules/files to create or touch
- **Hexagon placement** (ADR 0003, `docs/ARCHITECTURE.md`): each new type's layer: domain (`core/model`,
  `engine`), port (`core/ports` `*Port` + `<Port>ContractTest` in `testing/` + `Fake*`), driven adapter
  (`*Adapter` running the contract test; libraries live here), driving adapter (`feature/*`, tools), or
  composition root (`app-*`, Koin wiring only). Dependencies point inward only
- Public API: exact Kotlin signatures (types, nullability, suspend/Flow, error model)
- Behaviour rules + named `Tunables` entries (value, unit, why, source)
- Tests: named cases with input -> expected output; contract tests for any port/adapter. For pure logic
  (engine, model, ports), write the test code itself in a Kotlin block, ready to paste; the implementer starts
  by adding it unchanged and making it pass
- **Size:** split any spec likely to change more than about 400 lines or more than 3 modules into specs that
  each ship on their own (dependencies in brackets)
- **Build vs. buy:** pieces, candidates considered, choice and why
- Repo docs to add or update (algorithm and protocol notes under `docs/`, ADR for a new dependency)
- **Data-flow check:** for every output (file, UI, request), an existing port or type carries the data it needs.
  For a schedule based on the last attempt, name the read that includes aided attempts and attempts with slips.
- Done when: `fastCheck` green, listed tests pass, docs updated, PR conventions met
- **Note text in specs:** a passage with a pickup still ends on a full bar (the parser refuses a short last bar), and
  `pickupTicks` is in ticks (a quarter is 960). Add up every bar's lengths before posting.

## Public safety and approval
Issues are public: facts go in in your own words. Decision-heavy specs: the owner approves the draft before
posting. Mechanical specs: check public-safety, post with Assumptions.
