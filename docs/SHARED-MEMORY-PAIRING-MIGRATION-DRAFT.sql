-- DRAFT ONLY — DO NOT EXECUTE AGAINST PRODUCTION YET.
-- Reviewed against the current katia-db schema on 2026-12-26.
-- This migration is not deployed and requires a reviewed Worker implementation.

CREATE TABLE IF NOT EXISTS user_devices (
  device_id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  device_name TEXT NOT NULL,
  platform TEXT NOT NULL CHECK (platform IN ('android')),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  last_seen_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  revoked_at TEXT,
  FOREIGN KEY (user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
  CHECK (length(device_name) BETWEEN 1 AND 80)
);

CREATE INDEX IF NOT EXISTS idx_user_devices_user_active
  ON user_devices(user_id, revoked_at, created_at);

CREATE TABLE IF NOT EXISTS device_sessions (
  session_id TEXT PRIMARY KEY,
  device_id TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  FOREIGN KEY (session_id) REFERENCES user_sessions(session_id) ON DELETE CASCADE,
  FOREIGN KEY (device_id) REFERENCES user_devices(device_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_device_sessions_device
  ON device_sessions(device_id);

CREATE TABLE IF NOT EXISTS pairing_codes (
  pairing_id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  created_by_session_id TEXT NOT NULL,
  code_hash TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  expires_at TEXT NOT NULL,
  claimed_at TEXT,
  claimed_device_id TEXT,
  FOREIGN KEY (user_id) REFERENCES user_profiles(user_id) ON DELETE CASCADE,
  FOREIGN KEY (created_by_session_id) REFERENCES user_sessions(session_id) ON DELETE CASCADE,
  FOREIGN KEY (claimed_device_id) REFERENCES user_devices(device_id) ON DELETE SET NULL,
  CHECK (length(code_hash) = 64)
);

CREATE INDEX IF NOT EXISTS idx_pairing_codes_user_created
  ON pairing_codes(user_id, created_at);

CREATE TABLE IF NOT EXISTS pairing_rate_limits (
  scope_hash TEXT PRIMARY KEY,
  window_start INTEGER NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 0,
  CHECK (length(scope_hash) = 64),
  CHECK (attempts >= 0)
);

-- Implementation notes:
-- 1. Generate a 128-bit one-time code using a cryptographically secure RNG.
-- 2. Store SHA-256(code), never the plaintext code.
-- 3. Claim using one conditional UPDATE ... WHERE claimed_at IS NULL
--    AND expires_at > now AND creator session is still valid, in a D1 batch.
-- 4. Create the device, its new user_sessions row, and device_sessions mapping
--    in the same atomic D1 batch as the successful claim.
-- 5. On revocation, set user_devices.revoked_at and revoke every mapped
--    user_sessions row. Never delete the user's memories.
-- 6. The Worker authenticate() function must reject sessions mapped to a
--    device whose revoked_at is not NULL.
-- 7. This draft deliberately does not alter existing tables or data.
