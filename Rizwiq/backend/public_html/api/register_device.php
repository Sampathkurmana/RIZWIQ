<?php
// POST /api/register_device.php
// Registers or updates device tracking record and returns JWT token

header('Content-Type: application/json');
require_once __DIR__ . '/../../config/db.php';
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
$os_version = isset($input['os_version']) ? trim($input['os_version']) : null;

$db = Database::getConnection();

try {
    // Check if device already exists
    $stmt = $db->prepare("SELECT jwt_secret FROM devices WHERE device_uuid = ?");
    $stmt->execute([$device_uuid]);
    $device = $stmt->fetch();

    if ($device) {
        $jwt_secret = $device['jwt_secret'];
        // Update device info
        $stmt = $db->prepare("UPDATE devices SET device_name = ?, os_version = ? WHERE device_uuid = ?");
        $stmt->execute([$device_name, $os_version, $device_uuid]);
    } else {
        // Create new secure signing salt
        $jwt_secret = bin2hex(random_bytes(32));
        // Insert device info
        $stmt = $db->prepare("INSERT INTO devices (device_uuid, device_name, os_version, jwt_secret) VALUES (?, ?, ?, ?)");
        $stmt->execute([$device_uuid, $device_name, $os_version, $jwt_secret]);
    }

    // Generate JWT Token
    $payload = [
        "device_uuid" => $device_uuid,
        "registered_at" => time()
    ];
    $token = JWT::encode($payload, $jwt_secret);

    echo json_encode([
        "status" => "success",
        "message" => "Device registered successfully",
        "token" => $token
    ]);
} catch (Exception $e) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Registration error: " . $e->getMessage()]);
}
