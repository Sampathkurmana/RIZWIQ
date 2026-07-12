-- Migration: add per-device parent pairing secret hash.
-- Closes the IDOR where knowing a device_uuid alone is enough to obtain a viewer token.
-- The plaintext pair_secret is never stored; only its SHA-256 hash is kept here.
-- Run once against the live database, then re-register every child device so each
-- row gets a hash populated, and finally set REQUIRE_PAIR_SECRET = true in register_device.php.

ALTER TABLE `devices`
    ADD COLUMN `parent_pair_hash` VARCHAR(64) DEFAULT NULL AFTER `jwt_secret`;
