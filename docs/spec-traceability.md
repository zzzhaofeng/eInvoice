# Spec Traceability

This repository keeps support claims traceable through maintained in-repo assets instead of free-form status notes.

## Canonical Assets

The main traceability assets live under `einvoice-spec/src/main/resources/spec/`:

- `normative-matrix.json`: decision ledger for supported, blocked, and evidence-gated items
- `field-catalog.json`: public field inventory
- `invoice-type-registry.json`: invoice type registration and recognition metadata
- `xml-mapping-registry.json`: structured XML node and alias mappings
- `validation-rule-catalog.json`: declared validation rules and their sources
- `qr-crc-evidence-catalog.json`: QR and CRC evidence ledger
- `pdf-layout-profiles/*.json`: profile-level layout assets

Generated closure reports under `einvoice-core/target/reports/` are the public audit layer for these assets.

## Traceability Model

| Public claim | Canonical asset | Audit mechanism |
| --- | --- | --- |
| A field is publicly supported | `field-catalog.json` | Parsing and validation regressions |
| An invoice type is registered and recognized | `invoice-type-registry.json` | Profile and parser tests |
| A capability is supported, blocked, or evidence-gated | `normative-matrix.json` | Closure reports plus catalog tests |
| An XML field mapping exists | `xml-mapping-registry.json` | XML and OFD embedded-xml regressions |
| A validation rule is active | `validation-rule-catalog.json` | `ValidationEngine` tests |
| A QR or CRC claim is promoted | `qr-crc-evidence-catalog.json` | QR closure report plus targeted regressions |
| A PDF or OFD layout family is structured | `pdf-layout-profiles/*.json` | PDF and OFD closure reports |

## How to Add or Change a Support Claim

When changing support scope, update the assets in this order:

1. Record the decision in `normative-matrix.json`.
2. Update the relevant catalog or profile assets.
3. Add or tighten regression coverage.
4. Regenerate or rerun the closure reports.
5. Update public docs only after the reports and tests agree.

## Promotion Rules

Do not promote a capability from `blocked`, `evidence-insufficient`, or `pending` unless all of the following are true:

- the repository has a stable asset entry for it
- the parser exposes the behavior on the declared public surface
- tests lock the intended behavior
- the closure reports can describe the new state without contradiction

If one of these is missing, the correct outcome is to keep the item gated and document why.
