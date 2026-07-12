# Pairing-secret rollout (closes the register_device IDOR)

## The problem
Previously, `register_device.php` issued a `ParentViewer` token to **anyone** who knew a
`device_uuid`. UUIDs are semi-predictable (built from device model + IMEI) and travel through
Firebase, so this was an Insecure Direct Object Reference: an attacker could mint a token and
read/delete another child's files.

## The fix (this changeset)
- Each child mints a 256-bit random `pair_secret` on first registration. The backend stores only
  `SHA-256(pair_secret)` in `devices.parent_pair_hash` and returns the plaintext **once**.
- The child caches it and publishes it to RTDB `devices/<uuid>/pairSecret` for the paired parent.
- The parent must present `pair_secret` to obtain a viewer token. Knowing only the `device_uuid`
  is no longer sufficient.
- Gated by `define('REQUIRE_PAIR_SECRET', ...)` in `register_device.php`, default **false** so
  deploying changes nothing until you cut over.

## Rollout order (do NOT skip the migration window)
1. Run `migrations_pair_secret.sql` against the live DB (adds the `parent_pair_hash` column).
2. Deploy the updated PHP files to `/kss/` (flag still **false** → fully backward compatible).
3. Ship the updated child + parent APKs. Let every active child device sync at least once —
   each re-registration backfills `parent_pair_hash` and publishes `pairSecret`.
4. Verify in the DB that `parent_pair_hash` is non-NULL for all active devices.
5. Set `REQUIRE_PAIR_SECRET = true` and redeploy `register_device.php`. Enforcement is now live.

Rollback: set the flag back to `false` and redeploy if a legacy client can't pair.

## REMAINING DEPENDENCY — Firebase rules (required for the fix to be real)
`pairSecret` is delivered over RTDB. If your database rules let any client read
`devices/<uuid>/pairSecret`, an attacker who knows the UUID can still read the secret — the hole
is only moved, not closed. You MUST restrict reads. The correct end state is a parent-ownership
model: every device row carries the owning parent's `auth.uid`, and only that uid can read the
device subtree. Anonymous auth (current setup) cannot express this safely.

Minimum acceptable RTDB rules once an `ownerUid` is recorded per device:

```json
{
  "rules": {
    "devices": {
      "$uuid": {
        ".read":  "auth != null && data.child('ownerUid').val() === auth.uid",
        ".write": "auth != null && (!data.exists() || data.child('ownerUid').val() === auth.uid)",
        "pairSecret": {
          ".read": "auth != null && data.parent().child('ownerUid').val() === auth.uid"
        }
      }
    }
  }
}
```

Until per-parent identity + `ownerUid` exists, treat this fix as "raises the bar" (random secret
instead of guessable UUID) rather than "fully closed."
