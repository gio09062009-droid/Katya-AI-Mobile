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


## End-to-end HTTP smoke test

A no-dependency Node.js script is available at `server-test/smoke-test.mjs`.

Requirements: Node.js 18 or newer (built-in `fetch`).

From the repository root, run:

```sh
node server-test/smoke-test.mjs
```

The script tests the real HTTP routes against the isolated test Worker:
- creates a temporary web session and a test memory;
- creates a pairing code and claims it as an Android device;
- verifies both sessions read and write the same profile's memories;
- verifies a pairing code cannot be reused;
- revokes the Android device and verifies its token receives HTTP 401;
- verifies revocation does not delete the user's memories.

It soft-deletes the test memories and revokes the test device in a cleanup step. It leaves a disposable test profile and audit events in the test database. It never calls the production Worker or production D1.

Do not point the live Web or Android clients at this test Worker. Run the smoke test first and inspect every result before client integration.


### Run it from Android (Termux)

If you do not have a computer, open Termux and run:

```sh
pkg update -y
pkg install nodejs curl -y
curl -L "https://raw.githubusercontent.com/gio09062009-droid/Katya-AI-Mobile/feat/shared-memory-foundation/server-test/smoke-test.mjs" -o smoke-test.mjs
node smoke-test.mjs
```

The final line should say: `RESULTADO: todas las pruebas de emparejamiento pasaron.`
If any check fails, copy the complete output and share it before connecting either app.
