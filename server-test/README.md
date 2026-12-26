# Katya Memory test Worker

Isolated Cloudflare test resources created with explicit approval on 2026-12-26.

- Worker: `katia-memory-test`
- URL: https://katia-memory-test.gio09062009.workers.dev
- D1 database: `katia-memory-test`
- D1 UUID: `4ef053fb-1325-4e21-b2f5-3fe7850b1284`
- D1 binding: `KATIA_MEMORY_DB`
- Production Worker `katia-memory` and production D1 `katia-db` were not changed.

## Test Worker endpoints

- `GET /health`
- `POST /v1/session`
- `POST /v1/pairings` (authenticated)
- `POST /v1/pairings/claim` (one-time code)
- `GET /v1/devices` (authenticated)
- `DELETE /v1/devices/:device_id` (authenticated)
- Existing memory routes: `GET/POST /v1/memories`, `DELETE /v1/memories/:id`, `DELETE /v1/memories`.

Pairing codes are 128-bit random hex values, stored as SHA-256 hashes, expire after five minutes, and can be claimed once. Android device tokens are stored as hashes in D1. Revocation disables sessions associated with the device. The Worker uses a separate test-only D1 database.

## Verification status

Cloudflare confirmed the Worker upload, workers.dev subdomain enablement, and D1 binding. The D1 database has nine tables. The public endpoint has not yet passed an HTTP smoke test from this environment; the Cloudflare API execution sandbox blocks outbound requests to workers.dev. Do not connect either Katya client to this test Worker until endpoint tests and client-side pairing changes are complete.
