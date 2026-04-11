# Validation Scope

This document summarizes the current public validation scope of `einvoice-platform`.

Validation behavior should be interpreted together with:

- completeness states
- field visibility
- source path boundaries

If a field is not visible on a declared path, the rule should not be treated as universally applicable.

## Current Validation Layers

### Common document rules

These rules cover fields that are normalized across formats:

- document totals and monetary consistency
- line-item amount and tax arithmetic
- common field formats and length constraints
- party and remark field limits

### Invoice-type-specific rules

These rules only apply when the corresponding typed subtree or declared public field is available:

- red invoice core fields
- differential taxation fields
- construction service fields
- real-estate sale and lease fields
- medical service structured fields
- vehicle and vessel tax collection fields

### QR rules

QR validation is path-aware:

- `qr-core-fields` applies only when the fields are visible and expected on that source path
- `qr-crc-format` applies only when CRC is visible on the source path
- `XML` and `OFD embedded-xml` do not infer hidden QR fields
- `OFD text-fallback` does not claim QR visibility by default

## Rule Applicability Principles

- A rule is only meaningful when the parser can expose the required field on the declared public surface.
- A blocked or evidence-gated field should not silently become a mandatory validation target.
- Fallback paths should not be treated as evidence of structured support.

## Deliberate Boundaries

The following areas remain intentionally limited:

- `civil_aviation` detail-field validation
- `railway` detail-field validation
- field-level validation for the `7` container-only `SpecificInformation` roots
- QR CRC promotion beyond the current `pending-warn` evidence gate

## Audit Sources

Validation scope claims should be checked against:

- `einvoice-spec/src/main/resources/spec/validation-rule-catalog.json`
- `einvoice-spec/src/main/resources/spec/normative-matrix.json`
- `einvoice-core/target/reports/qr-closure-report.json`
- parser and validation regression tests
