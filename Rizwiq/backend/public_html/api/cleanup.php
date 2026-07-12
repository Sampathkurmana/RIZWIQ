<?php
// GET, POST, PUT /api/cleanup.php
// Handles data retention configurations, status statistics, and manual/scheduled cleanup execution.

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, PUT, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Authorization');
header('Content-Type: application/json');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    exit(0);
}

require_once __DIR__ . '/../../config/db.php';
require_once __DIR__ . '/auth.php';

$method = $_SERVER['REQUEST_METHOD'];
$db = Database::getConnection();

// --- 1. Authenticate Request ---
$is_cron = false;
$cron_secret = 'RizwiqCronSecretKey2026';

if (isset($_GET['cron_key']) && $_GET['cron_key'] === $cron_secret) {
    $is_cron = true;
}

$device_uuid = null;

if (!$is_cron) {
    $token = JWT::getBearerToken();
    if (!$token) {
        http_response_code(401);
        echo json_encode(["status" => "error", "message" => "Authorization Bearer token required"]);
        exit();
    }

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
}

// Helper to get system setting
function getSetting($db, $key, $default = '') {
    try {
        $stmt = $db->prepare("SELECT setting_value FROM system_settings WHERE setting_key = ?");
        $stmt->execute([$key]);
        $row = $stmt->fetch();
        return $row ? $row['setting_value'] : $default;
    } catch (Exception $e) {
        return $default;
    }
}

// Helper to save system setting
function saveSetting($db, $key, $value) {
    $stmt = $db->prepare("INSERT INTO system_settings (setting_key, setting_value) VALUES (?, ?) ON DUPLICATE KEY UPDATE setting_value = ?");
    $stmt->execute([$key, $value, $value]);
}

// Helper to calculate total directory size in bytes
function getDirSize($path) {
    $size = 0;
    $path = realpath($path);
    if ($path !== false && file_exists($path)) {
        foreach (new RecursiveIteratorIterator(new RecursiveDirectoryIterator($path, FilesystemIterator::SKIP_DOTS)) as $object) {
            try {
                $size += $object->getSize();
            } catch (Exception $e) {
                // Ignore errors reading files
            }
        }
    }
    return $size;
}

// Helper to convert bytes to human readable string
function formatBytes($bytes, $precision = 2) {
    $units = array('B', 'KB', 'MB', 'GB', 'TB');
    $bytes = max($bytes, 0);
    $pow = floor(($bytes ? log($bytes) : 0) / log(1024));
    $pow = min($pow, count($units) - 1);
    $bytes /= pow(1024, $pow);
    return round($bytes, $precision) . ' ' . $units[$pow];
}

// --- 2. Route Request Methods ---

if ($method === 'GET') {
    // Return statistics and configurations
    try {
        $retention_period = getSetting($db, 'data_retention_period', '3');
        $last_cleanup = intval(getSetting($db, 'last_cleanup_time', '0'));
        $next_cleanup = $last_cleanup > 0 ? $last_cleanup + 86400 : time();

        // Calculate storage used
        $uploads_dir = __DIR__ . '/../uploads';
        $storage_bytes = getDirSize($uploads_dir);
        $storage_human = formatBytes($storage_bytes);

        // Count expired records
        $expired_count = 0;
        $expired_watch_count = 0;
        $expired_report_count = 0;

        if ($retention_period !== 'never') {
            $retention_days = intval($retention_period);
            $cutoff_time = date('Y-m-d H:i:s', time() - ($retention_days * 86400));
            $cutoff_date = date('Y-m-d', time() - ($retention_days * 86400));

            // files
            $stmt = $db->prepare("SELECT COUNT(*) as cnt FROM files_metadata WHERE created_at < ?");
            $stmt->execute([$cutoff_time]);
            $expired_count = intval($stmt->fetch()['cnt']);

            // watch history
            $stmt = $db->prepare("SELECT COUNT(*) as cnt FROM watch_history WHERE watched_at < ?");
            $stmt->execute([$cutoff_time]);
            $expired_watch_count = intval($stmt->fetch()['cnt']);

            // screen time reports
            $stmt = $db->prepare("SELECT COUNT(*) as cnt FROM screen_time_reports WHERE report_date < ?");
            $stmt->execute([$cutoff_date]);
            $expired_report_count = intval($stmt->fetch()['cnt']);
        }

        echo json_encode([
            "status" => "success",
            "retention_period" => $retention_period,
            "last_cleanup_time" => $last_cleanup,
            "next_cleanup_time" => $next_cleanup,
            "storage_used_bytes" => $storage_bytes,
            "storage_used_human" => $storage_human,
            "expired_records_count" => $expired_count + $expired_watch_count + $expired_report_count,
            "expired_detail" => [
                "files" => $expired_count,
                "watch_history" => $expired_watch_count,
                "reports" => $expired_report_count
            ]
        ]);
    } catch (Exception $e) {
        http_response_code(500);
        echo json_encode(["status" => "error", "message" => "Statistics error: " . $e->getMessage()]);
    }
    exit();

} elseif ($method === 'PUT') {
    // Update data retention configuration
    try {
        $input = json_decode(file_get_contents('php://input'), true);
        if (!isset($input['retention_period'])) {
            http_response_code(400);
            echo json_encode(["status" => "error", "message" => "Missing required body field: retention_period"]);
            exit();
        }

        $period = trim(strval($input['retention_period']));
        $valid_periods = ['1', '3', '7', '15', '30', 'never'];

        if (!in_array($period, $valid_periods)) {
            http_response_code(400);
            echo json_encode(["status" => "error", "message" => "Invalid retention period value. Allowed: 1, 3, 7, 15, 30, never"]);
            exit();
        }

        saveSetting($db, 'data_retention_period', $period);

        echo json_encode([
            "status" => "success",
            "message" => "Retention settings updated successfully",
            "retention_period" => $period
        ]);
    } catch (Exception $e) {
        http_response_code(500);
        echo json_encode(["status" => "error", "message" => "Settings update error: " . $e->getMessage()]);
    }
    exit();

} elseif ($method === 'POST') {
    // Run cleanup
    $start_time = microtime(true);
    $logs = [];
    $logs[] = "Started cleanup at " . date('Y-m-d H:i:s');

    try {
        $retention_period = getSetting($db, 'data_retention_period', '3');
        $logs[] = "Current retention period setting: " . $retention_period . ($retention_period === 'never' ? "" : " days");

        $records_deleted = 0;
        $files_deleted = 0;
        $space_reclaimed_bytes = 0;

        if ($retention_period === 'never') {
            $logs[] = "Retention period is set to Never. Cleanup skipped.";
        } else {
            $retention_days = intval($retention_period);
            $cutoff_time = date('Y-m-d H:i:s', time() - ($retention_days * 86400));
            $cutoff_date = date('Y-m-d', time() - ($retention_days * 86400));
            $logs[] = "Cutoff timestamp (older than): " . $cutoff_time;

            // 1. Fetch expired files metadata
            $stmt = $db->prepare("SELECT id, file_name, file_type, storage_path, thumbnail_path, preview_path, file_hash, compressed_size FROM files_metadata WHERE created_at < ?");
            $stmt->execute([$cutoff_time]);
            $expired_files = $stmt->fetchAll();
            $expired_count = count($expired_files);
            $logs[] = "Found " . $expired_count . " expired file records in files_metadata.";

            foreach ($expired_files as $file) {
                $file_id = $file['id'];
                $file_name = $file['file_name'];
                $file_hash = $file['file_hash'];
                $storage_path = $file['storage_path'];
                $thumb_path = $file['thumbnail_path'];
                $preview_path = $file['preview_path'];
                $size = intval($file['compressed_size']);

                // Delete metadata row
                $del_stmt = $db->prepare("DELETE FROM files_metadata WHERE id = ?");
                $del_stmt->execute([$file_id]);
                $records_deleted++;

                // Check if other records still point to the same hash (SHA-256 Deduplication check)
                $ref_stmt = $db->prepare("SELECT COUNT(*) as refs FROM files_metadata WHERE file_hash = ?");
                $ref_stmt->execute([$file_hash]);
                $refs = intval($ref_stmt->fetch()['refs']);

                if ($refs === 0) {
                    $logs[] = "Deindexing file [ID: $file_id] '$file_name' (No other references exist)";
                    
                    // Unlink original
                    $orig_full = __DIR__ . '/../' . $storage_path;
                    if ($storage_path && file_exists($orig_full)) {
                        $fsize = filesize($orig_full);
                        if (unlink($orig_full)) {
                            $files_deleted++;
                            $space_reclaimed_bytes += $fsize;
                        } else {
                            $logs[] = "WARNING: Failed to delete physical file: $storage_path";
                        }
                    }

                    // Unlink preview
                    $prev_full = __DIR__ . '/../' . $preview_path;
                    if ($preview_path && file_exists($prev_full)) {
                        $psize = filesize($prev_full);
                        if (unlink($prev_full)) {
                            $files_deleted++;
                            $space_reclaimed_bytes += $psize;
                        }
                    }

                    // Unlink thumbnail
                    $thumb_full = __DIR__ . '/../' . $thumb_path;
                    if ($thumb_path && file_exists($thumb_full)) {
                        $tsize = filesize($thumb_full);
                        if (unlink($thumb_full)) {
                            $files_deleted++;
                            $space_reclaimed_bytes += $tsize;
                        }
                    }
                } else {
                    $logs[] = "Deindexed record [ID: $file_id] for '$file_name'. File retained due to $refs other reference(s).";
                }
            }

            // 2. Prune watch history
            $stmt = $db->prepare("DELETE FROM watch_history WHERE watched_at < ?");
            $stmt->execute([$cutoff_time]);
            $watch_deleted = $stmt->rowCount();
            $records_deleted += $watch_deleted;
            if ($watch_deleted > 0) {
                $logs[] = "Pruned $watch_deleted watch history (activity logs) records.";
            }

            // 3. Prune screen time reports (aggregated analytics summaries)
            $stmt = $db->prepare("DELETE FROM screen_time_reports WHERE report_date < ?");
            $stmt->execute([$cutoff_date]);
            $reports_deleted = $stmt->rowCount();
            $records_deleted += $reports_deleted;
            if ($reports_deleted > 0) {
                $logs[] = "Pruned $reports_deleted screen time report (analytics) records.";
            }

            // 4. Prune empty device upload folders (Temporary/Orphan folders)
            $uploads_dir = __DIR__ . '/../uploads';
            if (file_exists($uploads_dir)) {
                $subdirs = ['images', 'audios', 'videos', 'docs'];
                foreach ($subdirs as $sdir) {
                    $target = $uploads_dir . '/' . $sdir;
                    if (file_exists($target)) {
                        $devices = glob($target . '/*', GLOB_ONLYDIR);
                        if ($devices) {
                            foreach ($devices as $dev) {
                                // Check if empty
                                $files = glob($dev . '/*');
                                if (empty($files)) {
                                    @rmdir($dev);
                                    $logs[] = "Cleaned up empty directory: uploads/$sdir/" . basename($dev);
                                }
                            }
                        }
                    }
                }
            }
        }

        // Save last cleanup time
        saveSetting($db, 'last_cleanup_time', strval(time()));
        $logs[] = "Updated last_cleanup_time to current time.";

        $duration = round(microtime(true) - $start_time, 4);
        $logs[] = "Cleanup completed successfully in " . $duration . " seconds.";

        echo json_encode([
            "status" => "success",
            "message" => "Cleanup executed successfully",
            "records_deleted" => $records_deleted,
            "files_deleted" => $files_deleted,
            "space_reclaimed_bytes" => $space_reclaimed_bytes,
            "space_reclaimed_human" => formatBytes($space_reclaimed_bytes),
            "duration_seconds" => $duration,
            "logs" => $logs
        ]);

    } catch (Exception $e) {
        $duration = round(microtime(true) - $start_time, 4);
        $logs[] = "ERROR during execution: " . $e->getMessage();
        http_response_code(500);
        echo json_encode([
            "status" => "error",
            "message" => "Cleanup error: " . $e->getMessage(),
            "duration_seconds" => $duration,
            "logs" => $logs
        ]);
    }
    exit();
}

http_response_code(405);
echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
exit();
