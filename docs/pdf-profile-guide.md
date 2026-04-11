# PDF Profile Guide

PDF support in this repository is profile-driven.

Each profile should define, or be able to point to:

- invoice type family
- recognition assumptions
- anchor-based public fields
- remark block behavior where applicable
- table regions and column definitions
- multi-page continuation rules where applicable
- explicit fallback boundaries

## Current Main-Path Policy

For declared structured families:

- public fields should come from `layout-anchor`
- remark-only fields should come from `remark-section`
- standard line items should come from `layout-table`
- `layout-region` and `template-lines` are fallback paths, not success criteria

## Current Status

The latest PDF closure report shows:

- `23` registered profiles
- `21` stable structured layout main-path families
- `0` `template-lines` main-path families
- `2` explicit header-only boundary families: `civil_aviation`, `railway`

## Profile Design Notes

- Profiles should stay small and auditable.
- Shared interpreter behavior should be preferred over profile-specific parser branches.
- If a family requires recognition before layout parsing, that gate must be documented explicitly.
- If a field falls back from layout to text, the degraded reason should remain observable.
