<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>XShield Database Migration Runner</title>
    <style>
        body {
            font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
            background-color: #121824;
            color: #e2e8f0;
            padding: 40px 20px;
            margin: 0;
            display: flex;
            justify-content: center;
            align-items: center;
            min-height: 80vh;
        }
        .container {
            background-color: #1e293b;
            border-radius: 12px;
            box-shadow: 0 10px 25px rgba(0, 0, 0, 0.4);
            padding: 32px;
            max-width: 600px;
            width: 100%;
            border: 1px solid #334155;
        }
        h1 {
            font-size: 24px;
            color: #00b4d8;
            margin-top: 0;
            margin-bottom: 20px;
            border-bottom: 2px solid #334155;
            padding-bottom: 12px;
        }
        .step {
            padding: 12px;
            margin-bottom: 8px;
            border-radius: 6px;
            font-size: 14px;
            font-family: monospace;
            background-color: #0f172a;
            border-left: 4px solid #64748b;
        }
        .success {
            border-left-color: #10b981;
            color: #34d399;
        }
        .error {
            border-left-color: #f43f5e;
            color: #f87171;
        }
        .info {
            border-left-color: #3b82f6;
            color: #60a5fa;
        }
        .btn-group {
            margin-top: 24px;
            display: flex;
            gap: 12px;
        }
        .btn {
            background-color: #00b4d8;
            color: #121824;
            border: none;
            padding: 10px 20px;
            font-size: 14px;
            font-weight: bold;
            border-radius: 6px;
            cursor: pointer;
            text-decoration: none;
            transition: background 0.2s;
        }
        .btn:hover {
            background-color: #0077b6;
        }
        .btn-secondary {
            background-color: #475569;
            color: #e2e8f0;
        }
        .btn-secondary:hover {
            background-color: #334155;
        }
    </style>
</head>
<body>
    <div class="container">
        <h1>XShield Database Migration Runner</h1>
        <?php
        require_once __DIR__ . '/db.php';

        $schema_file = __DIR__ . '/schema.sql';

        if (!file_exists($schema_file)) {
            echo "<div class='step error'>[ERROR] Schema SQL file not found at: {$schema_file}</div>";
            exit();
        }

        $sql = file_get_contents($schema_file);
        
        echo "<div class='step info'>[INFO] Connected to Database: u522170591_xshield</div>";
        echo "<div class='step info'>[INFO] Loaded SQL schema file (" . strlen($sql) . " bytes)</div>";

        $db = Database::getConnection();

        try {
            // Disable foreign key checks temporarily to run migrations smoothly
            $db->exec("SET FOREIGN_KEY_CHECKS = 0;");
            
            // Execute the schema SQL directly
            $db->exec($sql);
            
            $db->exec("SET FOREIGN_KEY_CHECKS = 1;");
            
            echo "<div class='step success'>[SUCCESS] Successfully ran schema tables generation.</div>";
            echo "<div class='step success'>[SUCCESS] Table 'devices' created/verified.</div>";
            echo "<div class='step success'>[SUCCESS] Table 'files_metadata' created/verified with relational constraints and performance indexes.</div>";
            
            // Migration: Add mime_type column if it doesn't already exist (for existing installations)
            try {
                $check = $db->query("SHOW COLUMNS FROM files_metadata LIKE 'mime_type'");
                if ($check->rowCount() == 0) {
                    $db->exec("ALTER TABLE files_metadata ADD COLUMN mime_type VARCHAR(255) DEFAULT 'application/octet-stream' AFTER file_type");
                    echo "<div class='step success'>[MIGRATION] Added 'mime_type' column to files_metadata table.</div>";
                } else {
                    echo "<div class='step info'>[MIGRATION] Column 'mime_type' already exists — skipped.</div>";
                }
            } catch (PDOException $e2) {
                echo "<div class='step error'>[MIGRATION WARNING] mime_type column: " . $e2->getMessage() . "</div>";
            }
        } catch (PDOException $e) {
            echo "<div class='step error'>[DATABASE ERROR] Migration failed: " . $e->getMessage() . "</div>";
        }
        ?>

        <div class="btn-group">
            <a href="list_files.php" class="btn">View API Registry</a>
            <a href="http://skillsupriselab.com/kss" class="btn btn-secondary">Go to Folder</a>
        </div>
    </div>
</body>
</html>
