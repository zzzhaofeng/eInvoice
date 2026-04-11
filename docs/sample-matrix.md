# Sample Matrix Strategy

This repository uses a sample matrix to keep parser claims tied to reproducible evidence.

The sample matrix is not a marketing list. It is a coverage checklist for regression design.

## Coverage Dimensions

Track each sample or fixture by:

- source format: `PDF`, `OFD`, `XML`
- source path: `pdf-layout`, `ofd-embedded-xml`, `ofd-layout`, `ofd-layout-text`, `xml-structured`
- invoice type and profile
- blue vs red invoice behavior when relevant
- single-page vs multi-page behavior
- main-path vs fallback-path expectation
- QR visibility state
- `SpecificInformation` scope
- expected field sources and degraded reasons

## Recommended Sample Categories

| Category | Purpose | Minimum assertions |
| --- | --- | --- |
| Gold sample | Locks a stable public main path | `extractionMode`, `layoutProfileId`, key field values, `fieldSources`, `degradedReasons` |
| Parity sample | Locks `PDF` and `OFD layout` against the same family | Same public fields and same source strategies where parity is promised |
| Structured XML sample | Locks direct XML mapping behavior | Typed fields, root `fieldSources`, and completeness states |
| Negative sample | Proves a gate or fallback boundary | Explicit blocked state, `NOT_VISIBLE`, or degraded path behavior |
| Synthetic fixture | Audits a parser edge without needing a real document | Deterministic geometry, parity, continuation, or QR visibility assertions |
| Evidence-gated sample | Captures a known but not yet promotable behavior | Report row, warning behavior, and promotion conditions |

## What to Record

For each sample or fixture, record:

- what behavior it proves
- which report or regression it feeds
- whether it is public support evidence or only an internal edge-case guard
- whether it can promote a capability or only confirm a current gate

## Promotion Rules

A sample can help promote a support claim only when:

- the relevant field or capability is represented in the in-repo spec assets
- the parser behavior is locked by regression tests
- the generated closure reports can reflect the promoted state without contradiction

If any of those are missing, the sample may still be useful for guardrails, but it should not be treated as public support evidence.

## What Not to Do

- Do not treat debug-only `raw` payloads as support evidence.
- Do not promote a blocked capability from a single local observation.
- Do not add samples without also deciding which report or regression they are meant to strengthen.
