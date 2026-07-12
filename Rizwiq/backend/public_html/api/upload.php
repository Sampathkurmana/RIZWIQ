<?php
// POST /api/upload.php
// Handles file uploads, image WebP compression, SHA256 deduplication, and 80% automatic cleanup

header('Content-Type: application/json');
require_once __DIR__ . '/../../config/db.php';
require_once __DIR__ . '/auth.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    http_response_code(405);
    echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
    exit();
}

// 1. Authenticate Request
$token = JWT::getBearerToken();
if (!$token) {
    http_response_code(401);
    echo json_encode(["status" => "error", "message" => "Authorization Bearer token required"]);
    exit();
}

$db = Database::getConnection();

// Validate token against active registered devices
try {
    // We decode with a temporary base validation or query db secrets
    // Retrieve registered device secrets to decode properly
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

// 2. Validate Multipart Form Upload
if (!isset($_FILES['file']) || !isset($_POST['file_type'])) {
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Missing upload properties: 'file' or 'file_type'"]);
    exit();
}

$file_type = trim($_POST['file_type']); // 'image', 'screenshot', 'audio', 'video', 'doc'
$valid_types = ['image', 'screenshot', 'audio', 'video', 'doc'];
if (!in_array($file_type, $valid_types)) {
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Invalid file_type value"]);
    exit();
}

$tmp_file = $_FILES['file']['tmp_name'];
$original_name = basename($_FILES['file']['name']);
$original_size = $_FILES['file']['size'];

if (!is_uploaded_file($tmp_file)) {
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Failed to locate uploaded temporary file"]);
    exit();
}

// 3. SHA256 Deduplication Algorithm
$file_hash = hash_file('sha256', $tmp_file);

try {
    $stmt = $db->prepare("SELECT * FROM files_metadata WHERE file_hash = ? LIMIT 1");
    $stmt->execute([$file_hash]);
    $duplicate = $stmt->fetch();

    if ($duplicate) {
        // Create references link instead of storing file again
        $stmt = $db->prepare("INSERT INTO files_metadata (device_uuid, file_name, file_type, original_size, compressed_size, compression_ratio, storage_path, thumbnail_path, preview_path, file_hash) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
        $stmt->execute([
            $device_uuid,
            $original_name,
            $file_type,
            $original_size,
            $duplicate['compressed_size'],
            $duplicate['compression_ratio'],
            $duplicate['storage_path'],
            $duplicate['thumbnail_path'],
            $duplicate['preview_path'],
            $file_hash
        ]);

        echo json_encode([
            "status" => "success",
            "message" => "Upload completed (Deduplicated link generated)",
            "deduplicated" => true,
            "file_id" => $db->lastInsertId()
        ]);
        exit();
    }
} catch (Exception $e) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Deduplication lookup failed: " . $e->getMessage()]);
    exit();
}

// 4. Folder structure verification
$types_dir = [
    'image' => 'images',
    'screenshot' => 'images',
    'audio' => 'audios',
    'video' => 'videos',
    'doc' => 'docs'
];
$sub_dir = $types_dir[$file_type];
$base_dir = __DIR__ . '/../uploads/' . $sub_dir;
$upload_dir = $base_dir . '/' . $device_uuid;

if (!file_exists($upload_dir)) {
    mkdir($upload_dir, 0755, true);
}

// Initialize target paths
$relative_storage_path = 'uploads/' . $sub_dir . '/' . $device_uuid . '/' . uniqid() . '_' . $original_name;
$target_storage_path = __DIR__ . '/../' . $relative_storage_path;

$relative_thumb_path = null;
$relative_preview_path = null;

// 5. Compression Pipeline
if ($file_type === 'image' || $file_type === 'screenshot') {
    // Target as WEBP
    $webp_name = pathinfo($original_name, PATHINFO_FILENAME) . '_' . uniqid() . '.webp';
    $relative_storage_path = 'uploads/' . $sub_dir . '/' . $device_uuid . '/' . $webp_name;
    $target_storage_path = __DIR__ . '/../' . $relative_storage_path;

    // Load original image
    $img_info = getimagesize($tmp_file);
    if ($img_info === false) {
        http_response_code(400);
        echo json_encode(["status" => "error", "message" => "Invalid image layout payload"]);
        exit();
    }

    $mime = $img_info['mime'];
    if ($mime == 'image/jpeg') {
        $source_img = imagecreatefromjpeg($tmp_file);
    } elseif ($mime == 'image/png') {
        $source_img = imagecreatefrompng($tmp_file);
        imagepalettetotruecolor($source_img); // Keep transparent layers if flattening
    } else {
        $source_img = imagecreatefromstring(file_get_contents($tmp_file));
    }

    if (!$source_img) {
        http_response_code(400);
        echo json_encode(["status" => "error", "message" => "Unsupported image layout representation"]);
        exit();
    }

    $orig_w = imagesx($source_img);
    $orig_h = imagesy($source_img);

    // Create thumbnail (200px max)
    $thumb_max = 200;
    if ($orig_w > $orig_h) {
        $thumb_w = $thumb_max;
        $thumb_h = floor($orig_h * ($thumb_max / $orig_w));
    } else {
        $thumb_h = $thumb_max;
        $thumb_w = floor($orig_w * ($thumb_max / $orig_h));
    }
    $thumb_img = imagecreatetruecolor($thumb_w, $thumb_h);
    imagecopyresampled($thumb_img, $source_img, 0, 0, 0, 0, $thumb_w, $thumb_h, $orig_w, $orig_h);
    
    // Create thumbnails folder
    $relative_thumb_path = 'thumbnails/' . $device_uuid . '_' . $webp_name;
    $target_thumb_path = __DIR__ . '/../' . $relative_thumb_path;
    if (!file_exists(dirname($target_thumb_path))) {
        mkdir(dirname($target_thumb_path), 0755, true);
    }
    imagewebp($thumb_img, $target_thumb_path, 70);
    imagedestroy($thumb_img);

    // Create preview (720px max)
    $prev_max = 720;
    if ($orig_w > $orig_h) {
        $prev_w = $prev_max;
        $prev_h = floor($orig_h * ($prev_max / $orig_w));
    } else {
        $prev_h = $prev_max;
        $prev_w = floor($orig_w * ($prev_max / $orig_h));
    }
    $prev_img = imagecreatetruecolor($prev_w, $prev_h);
    imagecopyresampled($prev_img, $source_img, 0, 0, 0, 0, $prev_w, $prev_h, $orig_w, $orig_h);
    
    // Create previews folder
    $relative_preview_path = 'previews/' . $device_uuid . '_' . $webp_name;
    $target_preview_path = __DIR__ . '/../' . $relative_preview_path;
    if (!file_exists(dirname($target_preview_path))) {
        mkdir(dirname($target_preview_path), 0755, true);
    }
    imagewebp($prev_img, $target_preview_path, 75);
    imagedestroy($prev_img);

    // Resize original down to 1280x960 if large
    $max_w = 1280;
    $max_h = 960;
    if ($orig_w > $max_w || $orig_h > $max_h) {
        $ratio = min($max_w / $orig_w, $max_h / $orig_h);
        $new_w = floor($orig_w * $ratio);
        $new_h = floor($orig_h * $ratio);
        $resized_img = imagecreatetruecolor($new_w, $new_h);
        imagecopyresampled($resized_img, $source_img, 0, 0, 0, 0, $new_w, $new_h, $orig_w, $orig_h);
        imagewebp($resized_img, $target_storage_path, 80);
        imagedestroy($resized_img);
    } else {
        imagewebp($source_img, $target_storage_path, 80);
    }
    imagedestroy($source_img);

} elseif ($file_type === 'audio') {
    // Child compresses audio to AAC/OPUS 32kbps on Android before upload
    move_uploaded_file($tmp_file, $target_storage_path);

} elseif ($file_type === 'video') {
    // Child compresses video to H.264 480p on Android before upload.
    // We just save the optimized payload file directly.
    move_uploaded_file($tmp_file, $target_storage_path);
    
    // Try to extract preview image if ffmpeg is available (best effort fallback)
    $webp_name = pathinfo($original_name, PATHINFO_FILENAME) . '_' . uniqid() . '.webp';
    $relative_preview_path = 'previews/' . $device_uuid . '_' . $webp_name;
    $target_preview_path = __DIR__ . '/../' . $relative_preview_path;
    if (!file_exists(dirname($target_preview_path))) {
        mkdir(dirname($target_preview_path), 0755, true);
    }
    
    $ffmpeg = shell_exec("which ffmpeg 2>&1");
    if ($ffmpeg && !str_contains($ffmpeg, "not found")) {
        $cmd = "ffmpeg -i " . escapeshellarg($target_storage_path) . " -ss 00:00:01 -vframes 1 -s 720x480 " . escapeshellarg($target_preview_path) . " 2>&1";
        shell_exec($cmd);
    }

} elseif ($file_type === 'doc') {
    // Zip documents where applicable
    if (pathinfo($original_name, PATHINFO_EXTENSION) !== 'zip') {
        $zip_name = pathinfo($original_name, PATHINFO_FILENAME) . '_' . uniqid() . '.zip';
        $relative_storage_path = 'uploads/' . $sub_dir . '/' . $device_uuid . '/' . $zip_name;
        $target_storage_path = __DIR__ . '/../' . $relative_storage_path;
        
        $zip = new ZipArchive();
        if ($zip->open($target_storage_path, ZipArchive::CREATE) === TRUE) {
            $zip->addFile($tmp_file, $original_name);
            $zip->close();
        } else {
            move_uploaded_file($tmp_file, $target_storage_path);
        }
    } else {
        move_uploaded_file($tmp_file, $target_storage_path);
    }
}

// 6. Record metadata statistics
$compressed_size = file_exists($target_storage_path) ? filesize($target_storage_path) : $original_size;
$compression_ratio = round($compressed_size / max($original_size, 1), 2);

try {
    $stmt = $db->prepare("INSERT INTO files_metadata (device_uuid, file_name, file_type, original_size, compressed_size, compression_ratio, storage_path, thumbnail_path, preview_path, file_hash) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
    $stmt->execute([
        $device_uuid,
        $original_name,
        $file_type,
        $original_size,
        $compressed_size,
        $compression_ratio,
        $relative_storage_path,
        $relative_thumb_path,
        $relative_preview_path,
        $file_hash
    ]);

    // 7. Cleanup Job: If total storage directory size > 80% (20 GB)
    runCleanupIfNeeded($db);

    echo json_encode([
        "status" => "success",
        "message" => "Upload processed successfully",
        "file_id" => $db->lastInsertId(),
        "original_size" => $original_size,
        "compressed_size" => $compressed_size,
        "compression_ratio" => $compression_ratio
    ]);
} catch (Exception $e) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Storage indexing error: " . $e->getMessage()]);
}

// Automatic Cleanup Algorithm function
function runCleanupIfNeeded($db) {
    $uploads_dir = __DIR__ . '/../uploads';
    $total_bytes = getDirectorySize($uploads_dir);
    $limit_bytes = 25 * 1024 * 1024 * 1024;
    $threshold = 0.8; // 80%

    if ($total_bytes > ($limit_bytes * $threshold)) {
        // Trigger automated file cleanup
        // Wipes thumbnails and previews older than 30 days
        $thirty_days_ago = date('Y-m-d H:i:s', strtotime('-30 days'));
        
        $stmt = $db->prepare("SELECT id, storage_path, thumbnail_path, preview_path FROM files_metadata WHERE created_at < ?");
        $stmt->execute([$thirty_days_ago]);
        $old_files = $stmt->fetchAll();

        foreach ($old_files as $file) {
            // Remove preview
            if ($file['preview_path'] && file_exists(__DIR__ . '/../' . $file['preview_path'])) {
                unlink(__DIR__ . '/../' . $file['preview_path']);
            }
            // Remove thumbnail
            if ($file['thumbnail_path'] && file_exists(__DIR__ . '/../' . $file['thumbnail_path'])) {
                unlink(__DIR__ . '/../' . $file['thumbnail_path']);
            }
            
            // Delete metadata pointer reference or the original files
            // For severe space constraints, we delete original logs/files older than 30 days
            if ($file['storage_path'] && file_exists(__DIR__ . '/../' . $file['storage_path'])) {
                unlink(__DIR__ . '/../' . $file['storage_path']);
            }
            $db->prepare("DELETE FROM files_metadata WHERE id = ?")->execute([$file['id']]);
        }
    }
}

// Helper to calculate total directory bytes size
function getDirectorySize($path) {
    $bytelength = 0;
    $path = realpath($path);
    if ($path !== false && file_exists($path)) {
        foreach (new RecursiveIteratorIterator(new RecursiveDirectoryIterator($path, FilesystemIterator::SKIP_DOTS)) as $object) {
            $bytelength += $object->getSize();
        }
    }
    return $bytelength;
}
