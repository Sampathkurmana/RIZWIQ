-- MySQL Schema Setup for Hostinger XShield Server
-- Target Database: u522170591_xshield

CREATE TABLE IF NOT EXISTS `devices` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `device_uuid` VARCHAR(100) NOT NULL UNIQUE,
    `device_name` VARCHAR(100) NOT NULL,
    `os_version` VARCHAR(50) DEFAULT NULL,
    `registered_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `jwt_secret` VARCHAR(64) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `files_metadata` (
    `id` INT AUTO_INCREMENT PRIMARY KEY,
    `device_uuid` VARCHAR(100) NOT NULL,
    `file_name` VARCHAR(255) NOT NULL,
    `file_type` ENUM('image', 'screenshot', 'audio', 'video', 'doc') NOT NULL,
    `mime_type` VARCHAR(255) DEFAULT 'application/octet-stream',
    `original_size` BIGINT NOT NULL,
    `compressed_size` BIGINT NOT NULL,
    `compression_ratio` DECIMAL(5,2) NOT NULL,
    `storage_path` VARCHAR(512) NOT NULL,
    `thumbnail_path` VARCHAR(512) DEFAULT NULL,
    `preview_path` VARCHAR(512) DEFAULT NULL,
    `file_hash` VARCHAR(64) NOT NULL, -- SHA256 of original file for deduplication
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (`device_uuid`) REFERENCES `devices`(`device_uuid`) ON DELETE CASCADE,
    INDEX `idx_hash` (`file_hash`),
    INDEX `idx_device_type` (`device_uuid`, `file_type`),
    INDEX `idx_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
