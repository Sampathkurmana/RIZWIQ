<?php
ini_set('display_errors', 0);
error_reporting(E_ALL);
// REQUEST: GET /download.php?file_id=XX&version=original (or preview, thumb)
// REQUEST: DELETE /download.php?file_id=XX
// Serves secure media downloads and cleans physical resources upon deletion requests.

header('Access-Control-Allow-Origin: *');
require_once __DIR__ . '/db.php';
require_once __DIR__ . '/auth.php';

$method = $_SERVER['REQUEST_METHOD'];

if ($method !== 'GET' && $method !== 'DELETE') {
    header('Content-Type: application/json');
    http_response_code(405);
    echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
    exit();
}

// Authenticate Request
$token = JWT::getBearerToken();
if (!$token) {
    header('Content-Type: application/json');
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
        header('Content-Type: application/json');
        http_response_code(403);
        echo json_encode(["status" => "error", "message" => "Invalid authorization credentials"]);
        exit();
    }
} catch (Exception $e) {
    header('Content-Type: application/json');
    http_response_code(401);
    echo json_encode(["status" => "error", "message" => "Unauthorized access: " . $e->getMessage()]);
    exit();
}

// Check parameters
if (!isset($_GET['file_id'])) {
    header('Content-Type: application/json');
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Missing required parameter: file_id"]);
    exit();
}

$file_id = intval($_GET['file_id']);

if ($method === 'GET') {
    // 1. Process secure file download
    try {
        $stmt = $db->prepare("SELECT * FROM files_metadata WHERE id = ? AND device_uuid = ?");
        $stmt->execute([$file_id, $device_uuid]);
        $file = $stmt->fetch();

        if (!$file) {
            header('Content-Type: application/json');
            http_response_code(404);
            echo json_encode(["status" => "error", "message" => "File not found or access denied"]);
            exit();
        }

        $version = isset($_GET['version']) ? trim($_GET['version']) : 'original'; // 'original', 'preview', 'thumb'
        $file_path = $file['storage_path'];

        if ($version === 'thumb' && $file['thumbnail_path']) {
            $file_path = $file['thumbnail_path'];
        } elseif ($version === 'preview' && $file['preview_path']) {
            $file_path = $file['preview_path'];
        }

        $full_path = __DIR__ . '/' . $file_path;

        if (!file_exists($full_path)) {
            header('Content-Type: application/json');
            http_response_code(404);
            echo json_encode(["status" => "error", "message" => "File binary not found on storage server"]);
            exit();
        }

        // Determine content-type header — prefer DB-stored mime_type, fallback to extension map
        $db_mime = isset($file['mime_type']) ? $file['mime_type'] : null;
        $ext = strtolower(pathinfo($full_path, PATHINFO_EXTENSION));
        $content_types = [
            'webp'  => 'image/webp',
            'jpg'   => 'image/jpeg',
            'jpeg'  => 'image/jpeg',
            'png'   => 'image/png',
            'gif'   => 'image/gif',
            'heic'  => 'image/heic',
            'heif'  => 'image/heif',
            'mp3'   => 'audio/mpeg',
            'm4a'   => 'audio/mp4',
            'aac'   => 'audio/aac',
            'opus'  => 'audio/ogg',
            'ogg'   => 'audio/ogg',
            'wav'   => 'audio/wav',
            'flac'  => 'audio/flac',
            'amr'   => 'audio/amr',
            'mp4'   => 'video/mp4',
            'mkv'   => 'video/x-matroska',
            'webm'  => 'video/webm',
            '3gp'   => 'video/3gpp',
            'avi'   => 'video/x-msvideo',
            'zip'   => 'application/zip',
            'rar'   => 'application/vnd.rar',
            '7z'    => 'application/x-7z-compressed',
            'tar'   => 'application/x-tar',
            'gz'    => 'application/gzip',
            'pdf'   => 'application/pdf',
            'apk'   => 'application/vnd.android.package-archive',
            'doc'   => 'application/msword',
            'docx'  => 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
            'xls'   => 'application/vnd.ms-excel',
            'xlsx'  => 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
            'ppt'   => 'application/vnd.ms-powerpoint',
            'pptx'  => 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
            'txt'   => 'text/plain',
            'csv'   => 'text/csv',
            'json'  => 'application/json',
            'xml'   => 'application/xml',
        ];
        $content_type = ($db_mime && $db_mime !== 'application/octet-stream')
            ? $db_mime
            : (isset($content_types[$ext]) ? $content_types[$ext] : 'application/octet-stream');

        header('Content-Type: ' . $content_type);
        header('Content-Length: ' . filesize($full_path));
        header('Content-Disposition: attachment; filename="' . basename($file['file_name']) . '"');
        readfile($full_path);
        exit();

    } catch (Exception $e) {
        header('Content-Type: application/json');
        http_response_code(500);
        echo json_encode(["status" => "error", "message" => "Download error: " . $e->getMessage()]);
    }

} elseif ($method === 'DELETE') {
    // 2. Process file deletion
    try {
        $stmt = $db->prepare("SELECT * FROM files_metadata WHERE id = ? AND device_uuid = ?");
        $stmt->execute([$file_id, $device_uuid]);
        $file = $stmt->fetch();

        if (!$file) {
            header('Content-Type: application/json');
            http_response_code(404);
            echo json_encode(["status" => "error", "message" => "File not found or access denied"]);
            exit();
        }

        $file_hash = $file['file_hash'];
        $storage_path = $file['storage_path'];
        $thumb_path = $file['thumbnail_path'];
        $preview_path = $file['preview_path'];

        // Remove row from DB first
        $stmt = $db->prepare("DELETE FROM files_metadata WHERE id = ?");
        $stmt->execute([$file_id]);

        // Check if other records still point to the same hash (SHA256 Deduplication check)
        $stmt = $db->prepare("SELECT COUNT(*) as refs FROM files_metadata WHERE file_hash = ?");
        $stmt->execute([$file_hash]);
        $refs = $stmt->fetch()['refs'];

        if ($refs == 0) {
            // Delete actual physical files since no other references remain
            if ($storage_path && file_exists(__DIR__ . '/' . $storage_path)) {
                unlink(__DIR__ . '/' . $storage_path);
            }
            if ($thumb_path && file_exists(__DIR__ . '/' . $thumb_path)) {
                unlink(__DIR__ . '/' . $thumb_path);
            }
            if ($preview_path && file_exists(__DIR__ . '/' . $preview_path)) {
                unlink(__DIR__ . '/' . $preview_path);
            }
        }

        header('Content-Type: application/json');
        echo json_encode([
            "status" => "success",
            "message" => "File deleted successfully",
            "physical_deleted" => ($refs == 0)
        ]);
        exit();

    } catch (Exception $e) {
        header('Content-Type: application/json');
        http_response_code(500);
        echo json_encode(["status" => "error", "message" => "Deletion error: " . $e->getMessage()]);
    }
}
