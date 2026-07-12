<?php
// Hostinger MySQL Connection Setup
// Credentials are resolved at runtime from (in order):
//   1. Environment variables (DB_HOST / DB_NAME / DB_USER / DB_PASS)
//   2. A local, untracked db.secrets.php returning an associative array
// They are intentionally NOT hardcoded in this file.

class Database {
    private static $conn = null;

    public static function getConnection() {
        if (self::$conn === null) {
            $secrets = [];
            $secretsFile = __DIR__ . '/db.secrets.php';
            if (is_readable($secretsFile)) {
                $loaded = include $secretsFile;
                if (is_array($loaded)) {
                    $secrets = $loaded;
                }
            }

            $host     = getenv('DB_HOST') ?: ($secrets['host']     ?? 'localhost');
            $db_name  = getenv('DB_NAME') ?: ($secrets['db_name']  ?? '');
            $username = getenv('DB_USER') ?: ($secrets['username'] ?? '');
            $password = getenv('DB_PASS') ?: ($secrets['password'] ?? '');

            try {
                self::$conn = new PDO(
                    "mysql:host=" . $host . ";dbname=" . $db_name . ";charset=utf8mb4",
                    $username,
                    $password,
                    [
                        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
                        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
                        PDO::ATTR_EMULATE_PREPARES => false
                    ]
                );
            } catch (PDOException $exception) {
                // Log the detail server-side; never reveal it to the client.
                error_log('DB connection failure: ' . $exception->getMessage());
                header('Content-Type: application/json');
                http_response_code(500);
                echo json_encode([
                    "status" => "error",
                    "message" => "Database connection failure"
                ]);
                exit();
            }
        }
        return self::$conn;
    }
}
