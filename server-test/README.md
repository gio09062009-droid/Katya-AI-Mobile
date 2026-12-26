# Katya Memory — isolated server test workspace

This directory is a version-controlled **test copy** of the currently deployed `katia-memory` Worker.

## Safety boundary

- `worker.js` is a source snapshot of the deployed Worker as inspected on 2026-12-26.
- It is **not** deployed by this commit.
- Do not connect this test code to the production `katia-db` D1 database.
- Do not add production tokens, API keys, or other secrets to this repository.
- Do not execute the pairing SQL draft against production.
- Production Worker, D1 data, secrets, and routes remain unchanged.

## Current baseline

The snapshot supports session creation and CRUD for saved memories. It does not yet contain device pairing, device revocation, or session-to-device enforcement.

## Next implementation stage

1. Add the pairing and device-management routes against the reviewed draft schema in `../docs/SHARED-MEMORY-PAIRING-MIGRATION-DRAFT.sql`.
2. Add automated tests with a local/test-only D1 database and verify atomic one-time code claiming, expiry, rate limiting, revocation, and memory isolation.
3. Create a separate Cloudflare test Worker and a separate D1 database only after explicit approval. Never bind this test Worker to production D1.
4. Only after the test version passes, prepare a separate production migration and rollout plan for approval.

## Snapshot provenance

Source was read from the deployed Cloudflare Worker script `katia-memory` using its read-only script-content endpoint. No production resource was modified.
