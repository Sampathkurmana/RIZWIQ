<?php
// GET /api/list_files.php
// Lists files uploaded by the authenticated device with pagination and type filtering

header('Content-Type: application/json');
require_once __DIR__ . '/../../config/db.php';
require_once __DIR__ . '/auth.php';

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    http_response_code(405);
    echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
    exit();
}

// Authenticate Request
$token = JWT::getBearerToken();
if (!$token) {
    http_response_code(401);
    echo json_encode(["status" => "error", "message" => "Authorization Bearer token required"]);
    exit();
}

$db = Database::getConnection();

try {
    $parts = explode('.', $token);
    if (count($parts) !== 3) {
        throw new Exception("Invalid token structure");
    }
    $payload = json_decode(JWT::base64UrlDecode($parts[1]), true);
    if (!isset($payload['device_uuid'])) {
        throw new Exception("Device UUID not present in token payload");
    }
    $device_uuid = $payload['device_uuid'];

    $stmt = $db->prepare("SELECT jwt_secret FROM devices WHERE device_uuid = ?");
    $stmt->execute([$device_uuid]);
    $device = $stmt->fetch();

    if (!$device || !JWT::decode($token, $device['jwt_secret'])) {
        http_response_code(403);
        echo json_encode(["status" => "error", "message" => "Invalid authorization credentials"]);
        exit();
    }
} catch (Exception $e) {
    http_response_code(401);
    echo json_encode(["status" => "error", "message" => "Unauthorized access: " . $e->getMessage()]);
    exit();
}

// Fetch query filters
$file_type = isset($_GET['file_type']) ? trim($_GET['file_type']) : null;
$page = isset($_GET['page']) ? max(1, intval($_GET['page'])) : 1;
$limit = isset($_GET['limit']) ? min(100, max(1, intval($_GET['limit']))) : 20;
$offset = ($page - 1) * $limit;

try {
    $query = "SELECT id, file_name, file_type, original_size, compressed_size, compression_ratio, created_at, storage_path, thumbnail_path, preview_path FROM files_metadata WHERE device_uuid = ?";
    $params = [$device_uuid];

    if ($file_type) {
        $query .= " AND file_type = ?";
        $params[] = $file_type;
    }

    $query .= " ORDER BY created_at DESC LIMIT ? OFFSET ?";
    
    // Bind parameters manually due to integer offsets
    $stmt = $db->prepare($query);
    
    $bind_idx = 1;
    $stmt->bindValue($bind_idx++, $device_uuid, PDO::PARAM_STR);
    if ($file_type) {
        $stmt->bindValue($bind_idx++, $file_type, PDO::PARAM_STR);
    }
    $stmt->bindValue($bind_idx++, $limit, PDO::PARAM_INT);
    $stmt->bindValue($bind_idx++, $offset, PDO::PARAM_INT);
    
    $stmt->execute();
    $files = $stmt->fetchAll();

    // Add count query for metadata
    $count_query = "SELECT COUNT(*) as total FROM files_metadata WHERE device_uuid = ?";
    $count_params = [$device_uuid];
    if ($file_type) {
        $count_query .= " AND file_type = ?";
        $count_params[] = $file_type;
    }
    $count_stmt = $db->prepare($count_query);
    $count_stmt->execute($count_params);
    $total_records = $count_stmt->fetch()['total'];
    $total_pages = ceil($total_records / $limit);

    echo json_encode([
        "status" => "success",
        "page" => $page,
        "limit" => $limit,
        "total_records" => $total_records,
        "total_pages" => $total_pages,
        "data" => $files
    ]);

} catch (Exception $e) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Failed to fetch files: " . $e->getMessage()]);
}
