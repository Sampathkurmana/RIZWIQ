<?php
ini_set('display_errors', 0);
error_reporting(E_ALL);
// POST /register_device.php
// Registers or updates a device and returns a JWT token.
//
// Auth model:
//   - A child device's FIRST registration mints a random `pair_secret`. The backend
//     stores only its SHA-256 hash and returns the plaintext secret ONCE to the child.
//   - A parent ("ParentViewer") may only obtain a token by presenting that pair_secret.
//   This prevents anyone who merely knows a device_uuid from minting a viewer token.
//
// Rollout: keep REQUIRE_PAIR_SECRET = false until every child device has re-registered
// (populating parent_pair_hash), then flip it to true to enforce.

define('REQUIRE_PAIR_SECRET', false);

header('Content-Type: application/json');
require_once __DIR__ . '/db.php';
require_once __DIR__ . '/auth.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    http_response_code(405);
    echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
    exit();
}

$input = json_decode(file_get_contents('php://input'), true);

if (!isset($input['device_uuid']) || !isset($input['device_name'])) {
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Missing required fields: device_uuid, device_name"]);
    exit();
}

$device_uuid = trim($input['device_uuid']);
$device_name = trim($input['device_name']);
$os_version  = isset($input['os_version']) ? trim($input['os_version']) : null;
$pair_secret = isset($input['pair_secret']) ? trim($input['pair_secret']) : null;
$is_parent   = ($device_name === 'ParentViewer');

$db = Database::getConnection();

try {
    // Look up the device.
    $stmt = $db->prepare("SELECT jwt_secret, parent_pair_hash FROM devices WHERE device_uuid = ?");
    $stmt->execute([$device_uuid]);
    $device = $stmt->fetch();

    $new_pair_secret = null; // returned to the child only when (re)generated

    if ($device) {
        $jwt_secret = $device['jwt_secret'];

        if ($is_parent) {
            // ── Parent viewer requesting access ──
            if (REQUIRE_PAIR_SECRET) {
                $stored_hash = $device['parent_pair_hash'];
                if (!$stored_hash) {
                    // Device hasn't been migrated yet — refuse rather than fall back insecurely.
                    http_response_code(409);
                    echo json_encode(["status" => "error", "message" => "Device not provisioned for secure pairing yet"]);
                    exit();
                }
                if (!$pair_secret || !hash_equals($stored_hash, hash('sha256', $pair_secret))) {
                    http_response_code(403);
                    echo json_encode(["status" => "error", "message" => "Invalid pairing credentials"]);
                    exit();
                }
            }
            // else: legacy behaviour during migration window (flag off)
        } else {
            // ── Child re-registration: refresh details ──
            $stmt = $db->prepare("UPDATE devices SET device_name = ?, os_version = ? WHERE device_uuid = ?");
            $stmt->execute([$device_name, $os_version, $device_uuid]);

            // Backfill a pair secret for legacy devices that don't have one yet.
            if (empty($device['parent_pair_hash'])) {
                $new_pair_secret = bin2hex(random_bytes(32));
                $stmt = $db->prepare("UPDATE devices SET parent_pair_hash = ? WHERE device_uuid = ?");
                $stmt->execute([hash('sha256', $new_pair_secret), $device_uuid]);
            }
        }
    } else {
        // ── First-time registration ──
        if ($is_parent) {
            // A parent cannot bootstrap a device that the child has never registered.
            http_response_code(404);
            echo json_encode(["status" => "error", "message" => "Device not registered"]);
            exit();
        }
        $jwt_secret      = bin2hex(random_bytes(32));
        $new_pair_secret = bin2hex(random_bytes(32));
        $stmt = $db->prepare("INSERT INTO devices (device_uuid, device_name, os_version, jwt_secret, parent_pair_hash) VALUES (?, ?, ?, ?, ?)");
        $stmt->execute([$device_uuid, $device_name, $os_version, $jwt_secret, hash('sha256', $new_pair_secret)]);
    }

    // Issue the JWT.
    $payload = [
        "device_uuid"   => $device_uuid,
        "role"          => $is_parent ? "viewer" : "device",
        "registered_at" => time()
    ];
    $token = JWT::encode($payload, $jwt_secret);

    $response = [
        "status"  => "success",
        "message" => "Device registered successfully",
        "token"   => $token
    ];
    // Only ever returned to the child, only at (re)generation time.
    if ($new_pair_secret !== null) {
        $response["pair_secret"] = $new_pair_secret;
    }
    echo json_encode($response);
} catch (Exception $e) {
    error_log('register_device error: ' . $e->getMessage());
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Registration error"]);
}
