-- MySQL Migration and Schema Setup for XShield Backend (Laravel 12 + MySQL)
-- Target Database Schema

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS `screen_time_reports`;
DROP TABLE IF EXISTS `screen_time_limits`;
DROP TABLE IF EXISTS `favorites`;
DROP TABLE IF EXISTS `watch_history`;
DROP TABLE IF EXISTS `videos`;
DROP TABLE IF EXISTS `categories`;
DROP TABLE IF EXISTS `parent_child_links`;
DROP TABLE IF EXISTS `users`;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. Users Table (Handles both Parent and Child accounts)
CREATE TABLE `users` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `name` VARCHAR(255) NOT NULL,
    `email` VARCHAR(255) UNIQUE NOT NULL,
    `email_verified_at` TIMESTAMP NULL DEFAULT NULL,
    `password` VARCHAR(255) NOT NULL,
    `role` ENUM('parent', 'child', 'admin') NOT NULL DEFAULT 'parent',
    `device_id` VARCHAR(255) NULL DEFAULT NULL UNIQUE,
    `remember_token` VARCHAR(100) NULL DEFAULT NULL,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    INDEX `idx_users_email` (`email`),
    INDEX `idx_users_role` (`role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Parent-Child Relationship Links
CREATE TABLE `parent_child_links` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `parent_id` BIGINT UNSIGNED NOT NULL,
    `child_id` BIGINT UNSIGNED NOT NULL,
    `pairing_code` VARCHAR(6) NULL DEFAULT NULL UNIQUE,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`parent_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    FOREIGN KEY (`child_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    INDEX `idx_parent_child_link` (`parent_id`, `child_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Video Categories
CREATE TABLE `categories` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `name` VARCHAR(100) NOT NULL UNIQUE,
    `slug` VARCHAR(100) NOT NULL UNIQUE,
    `description` TEXT NULL,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Video Disguise Items Catalog (YouTube Premium feeds sync metadata)
CREATE TABLE `videos` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `yt_video_id` VARCHAR(50) NOT NULL UNIQUE,
    `title` VARCHAR(255) NOT NULL,
    `duration` VARCHAR(20) NOT NULL DEFAULT '0:00',
    `channel_name` VARCHAR(100) NOT NULL,
    `views` VARCHAR(50) NOT NULL DEFAULT '0 views',
    `time_ago` VARCHAR(50) NOT NULL DEFAULT '1 day ago',
    `category_id` BIGINT UNSIGNED NOT NULL,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`) ON DELETE RESTRICT,
    INDEX `idx_videos_category` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Child Watch History Log (Sent from Child APK during video events)
CREATE TABLE `watch_history` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `child_id` BIGINT UNSIGNED NOT NULL,
    `video_id` BIGINT UNSIGNED NOT NULL,
    `watched_duration_seconds` INT UNSIGNED NOT NULL DEFAULT 0,
    `is_completed` TINYINT(1) NOT NULL DEFAULT 0,
    `watched_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`child_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    FOREIGN KEY (`video_id`) REFERENCES `videos` (`id`) ON DELETE CASCADE,
    INDEX `idx_watch_history_child` (`child_id`),
    INDEX `idx_watch_history_watched_at` (`watched_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Child Favorites / Bookmarks
CREATE TABLE `favorites` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `child_id` BIGINT UNSIGNED NOT NULL,
    `video_id` BIGINT UNSIGNED NOT NULL,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`child_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    FOREIGN KEY (`video_id`) REFERENCES `videos` (`id`) ON DELETE CASCADE,
    UNIQUE KEY `unique_child_video_fav` (`child_id`, `video_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Screen Time Configuration & Limits (Set by Parents)
CREATE TABLE `screen_time_limits` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `child_id` BIGINT UNSIGNED NOT NULL,
    `daily_limit_minutes` INT UNSIGNED NOT NULL DEFAULT 60,
    `allowed_start_time` TIME NOT NULL DEFAULT '08:00:00',
    `allowed_end_time` TIME NOT NULL DEFAULT '20:00:00',
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`child_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    INDEX `idx_limits_child` (`child_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Screen Time Reports / Daily Summary Stats (Aggregated for dashboard charts)
CREATE TABLE `screen_time_reports` (
    `id` BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    `child_id` BIGINT UNSIGNED NOT NULL,
    `report_date` DATE NOT NULL,
    `total_active_minutes` INT UNSIGNED NOT NULL DEFAULT 0,
    `created_at` TIMESTAMP NULL DEFAULT NULL,
    `updated_at` TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (`child_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
    UNIQUE KEY `unique_child_report_date` (`child_id`, `report_date`),
    INDEX `idx_reports_date` (`report_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;


-- ==========================================
-- SEED DATA FOR DEMO / TESTING
-- ==========================================

INSERT INTO `categories` (`id`, `name`, `slug`, `description`, `created_at`, `updated_at`) VALUES
(1, 'Science', 'science', 'Science and experimental videos for kids', NOW(), NOW()),
(2, 'Animation', 'animation', 'Cartoons and explainer educational animation', NOW(), NOW()),
(3, 'Coding', 'coding', 'Programming tutorials for youngsters', NOW(), NOW()),
(4, 'Music', 'music', 'Nursery rhymes and sing-alongs', NOW(), NOW()),
(5, 'Technology', 'technology', 'Tech updates and reviews suited for children', NOW(), NOW());

INSERT INTO `videos` (`yt_video_id`, `title`, `duration`, `channel_name`, `views`, `time_ago`, `category_id`, `created_at`, `updated_at`) VALUES
-- Science (category_id = 1)
('My4RA5I0FKs', 'Liquid Sand Hot Tub- Fluidized Air Bed', '7:21', 'Mark Rober', '35M views', '5 years ago', 1, NOW(), NOW()),
('hFZFjoX2cGg', 'Backyard Squirrel Maze 1.0', '14:24', 'Mark Rober', '85M views', '3 years ago', 1, NOW(), NOW()),
('2Vv-BfVoq4g', 'Glitter Bomb 5.0 vs. Phone Scammers', '22:15', 'Mark Rober', '48M views', '1 year ago', 1, NOW(), NOW()),
('AP8n1hL-X4A', 'What is the universe expanding into?', '5:20', 'TED-Ed', '2.1M views', '1 year ago', 1, NOW(), NOW()),
('VUTX_K3eJ9g', 'How does anesthesia work?', '5:02', 'TED-Ed', '3.4M views', '2 years ago', 1, NOW(), NOW()),
('y9C10jP1zV4', 'The paradox of value - Akshita Agarwal', '4:55', 'TED-Ed', '4.2M views', '3 years ago', 1, NOW(), NOW()),
('Uj3_KjqodQI', 'The Infinite Hotel Paradox - Jeff Dekofsky', '6:12', 'Veritasium', '18M views', '9 years ago', 1, NOW(), NOW()),
('1Hqm0dYyvU4', 'World\'s Roundest Object!', '10:45', 'Veritasium', '24M views', '5 years ago', 1, NOW(), NOW()),
('xrGAQCq9rxU', 'Curiosity Rover Landing Animation', '3:10', 'NASA', '9M views', '10 years ago', 1, NOW(), NOW()),
('O91DYqZ_2E0', 'NASA Spacewalk Footage in HD', '6:40', 'NASA', '1.2M views', '4 years ago', 1, NOW(), NOW()),
('8N1H_0m6E4M', 'Volcanoes 101 | National Geographic', '4:48', 'National Geographic', '5.6M views', '6 years ago', 1, NOW(), NOW()),
('Vv3Mle7sN2g', 'What happens in a Black Hole?', '8:30', 'Veritasium', '12M views', '2 years ago', 1, NOW(), NOW()),

-- Technology (category_id = 5)
('Y_S0O636KVE', 'The Ultimate Smartphone Durability Test!', '11:02', 'Marques Brownlee', '4.2M views', '3 days ago', 5, NOW(), NOW()),
('UvkgmyfQ33U', 'Apple Vision Pro Review: Tomorrow\'s Tech Today', '29:10', 'Marques Brownlee', '15M views', '2 months ago', 5, NOW(), NOW()),
('d_qC4N8_Vv8', 'Humane AI Pin Review: A Product with Problems', '21:05', 'Marques Brownlee', '8.9M views', '1 month ago', 5, NOW(), NOW()),
('PXaLc9AYIcg', 'How to Build a PC - The Ultimate Step-by-Step Guide', '1:42:15', 'Linus Tech Tips', '11M views', '2 years ago', 5, NOW(), NOW()),
('1sIWez9HAbA', 'Inside a Cleanroom Microchip Factory', '15:40', 'Linus Tech Tips', '3.1M views', '1 year ago', 5, NOW(), NOW()),
('27K2_JdE8v4', 'The Ultimate Folding Smartphone Setup!', '8:12', 'Unbox Therapy', '2.2M views', '6 months ago', 5, NOW(), NOW()),
('U9yW6WvM14A', 'How do Microchips actually work?', '6:15', 'Techquickie', '1.8M views', '3 years ago', 5, NOW(), NOW()),
('8s68dE8wB2E', 'What is 5G and does it matter?', '5:50', 'Techquickie', '2.4M views', '4 years ago', 5, NOW(), NOW()),
('N1H-N5E2J4A', 'The Artificial Intelligence Revolution is Here', '18:22', 'ColdFusion', '1.5M views', '8 months ago', 5, NOW(), NOW()),
('w7v10O_U2q0', 'Do You Love Me? | Boston Dynamics Robots', '2:54', 'Boston Dynamics', '45M views', '3 years ago', 5, NOW(), NOW()),
('tF4D5_E2v8g', 'Google Pixel Fold Review: The Real Deal?', '16:45', 'Marques Brownlee', '5.1M views', '11 months ago', 5, NOW(), NOW()),
('H6v6N2e2oW8', 'Tesla Model S Plaid: 0-60 in 1.9s!', '18:10', 'Marques Brownlee', '9.2M views', '2 years ago', 5, NOW(), NOW()),

-- Animation (category_id = 2)
('JyECrGp-F5U', 'What Happens If We Detonate All Nuclear Bombs at Once?', '8:04', 'Kurzgesagt – In a Nutshell', '31M views', '4 years ago', 2, NOW(), NOW()),
('h6fcK_fRYaI', 'The Egg - A Short Story', '8:01', 'Kurzgesagt – In a Nutshell', '28M views', '3 years ago', 2, NOW(), NOW()),
('MBRqu0YOH14', 'Optimistic Nihilism', '6:11', 'Kurzgesagt – In a Nutshell', '19M views', '6 years ago', 2, NOW(), NOW()),
('JXeJANDKwDc', 'The Tail End', '9:05', 'Kurzgesagt – In a Nutshell', '9.5M views', '2 years ago', 2, NOW(), NOW()),
('rvskMHn0cqk', 'How Small is an Atom? (Size Comparison)', '10:12', 'Kurzgesagt – In a Nutshell', '14M views', '1 year ago', 2, NOW(), NOW()),
('lXfEK8G8CUI', 'What is Life? Is Death Real?', '9:45', 'Kurzgesagt – In a Nutshell', '16M views', '5 years ago', 2, NOW(), NOW()),
('F3QpgXBtDeo', 'What if Earth was made of Gold?', '8:15', 'Kurzgesagt – In a Nutshell', '11M views', '11 months ago', 2, NOW(), NOW()),
('4_aOIA2gh_o', 'Why Blue Whales Don\'t Get Cancer', '9:24', 'Kurzgesagt – In a Nutshell', '18M views', '3 years ago', 2, NOW(), NOW()),
('1AElONvi9n8', 'Time: The History & Future of Everything', '8:34', 'Kurzgesagt – In a Nutshell', '25M views', '7 years ago', 2, NOW(), NOW()),
('y881t8ilMyc', 'Detonating a Nuke in Marianas Trench', '9:50', 'Kurzgesagt – In a Nutshell', '22M views', '4 years ago', 2, NOW(), NOW()),
('pa4S1cZ2nIE', 'Pixar Presto Short Film', '5:15', 'Pixar', '5.4M views', '5 years ago', 2, NOW(), NOW()),
('38y_1EWIE9I', 'For the Birds - Pixar Classic Short', '3:25', 'Pixar', '8.2M views', '7 years ago', 2, NOW(), NOW()),

-- Music (category_id = 4)
('yW8U_2F4W8g', 'Wheels on the Bus | CoComelon Nursery Rhymes', '3:10', 'CoComelon', '5.1B views', '6 years ago', 4, NOW(), NOW()),
('WRVsOCh907o', 'Bath Song | CoComelon Nursery Rhymes', '2:46', 'CoComelon', '6.5B views', '5 years ago', 4, NOW(), NOW()),
('F4tHL8reBtA', 'Johny Johny Yes Papa 👶 Nursery Rhymes', '1:40', 'LooLoo Kids', '6.8B views', '7 years ago', 4, NOW(), NOW()),
('XqZsoesa55w', 'Baby Shark Dance | Pinkfong Songs', '2:16', 'Pinkfong', '14B views', '7 years ago', 4, NOW(), NOW()),
('L0MK7qz13bU', 'Let It Go - Frozen Soundtrack', '3:44', 'Disney', '3.2B views', '10 years ago', 4, NOW(), NOW()),
('dQw4w9WgXcQ', 'Never Gonna Give You Up', '3:32', 'Rick Astley', '1.5B views', '14 years ago', 4, NOW(), NOW()),
('a9jO45x9Ea4', 'Baby Shark Remix - Electro Version', '2:05', 'Pinkfong', '45M views', '3 years ago', 4, NOW(), NOW()),
('742N252s4sE', 'Yes Yes Vegetables Song | CoComelon', '3:25', 'CoComelon', '800M views', '4 years ago', 4, NOW(), NOW()),
('020g-0hh5go', 'Twinkle Twinkle Little Star | Nursery Rhymes', '3:02', 'Super Simple Songs', '1.2B views', '9 years ago', 4, NOW(), NOW()),
('yCjJyiqpAuU', 'If You\'re Happy and You Know It', '2:45', 'Super Simple Songs', '980M views', '8 years ago', 4, NOW(), NOW()),
('v1a2B6026u8', 'Rain Rain Go Away | LooLoo Kids Rhymes', '2:18', 'LooLoo Kids', '450M views', '5 years ago', 4, NOW(), NOW()),
('bvWRMAU6V-c', 'We Don\'t Talk About Bruno - Encanto', '3:45', 'Disney Music', '600M views', '2 years ago', 4, NOW(), NOW()),

-- Coding (category_id = 3)
('bWPMSSsVdPk', 'Learn HTML in 12 Minutes', '12:15', 'Travis Media', '800K views', '2 years ago', 3, NOW(), NOW()),
('17WoOqgXSxk', 'Coding Challenge #1: Starfield in Processing', '16:40', 'The Coding Train', '1.4M views', '7 years ago', 3, NOW(), NOW()),
('F9UC9DY-vIU', 'Kotlin Course for Beginners and Kotlin Basics', '2:38:15', 'freeCodeCamp.org', '1.2M views', '3 years ago', 3, NOW(), NOW()),
('rfscVS0vtbw', 'Python for Beginners - Full Crash Course', '4:26:52', 'freeCodeCamp.org', '45M views', '4 years ago', 3, NOW(), NOW()),
('PkZNo7MFNFg', 'JavaScript Programming Tutorial for Beginners', '3:26:15', 'freeCodeCamp.org', '12M views', '3 years ago', 3, NOW(), NOW()),
('vLnPwxZdW4Y', 'C++ Programming Course - Beginner to Advanced', '4:00:20', 'freeCodeCamp.org', '8.5M views', '2 years ago', 3, NOW(), NOW()),
('7S_tz1z_5bA', 'MySQL Database Tutorial for Beginners', '3:02:12', 'Programming with Mosh', '5.1M views', '3 years ago', 3, NOW(), NOW()),
('hwVvGZ_55Es', 'Git Tutorial for Beginners: Version Control basics', '1:08:44', 'Programming with Mosh', '3.4M views', '2 years ago', 3, NOW(), NOW()),
('Ke90Tje7VS0', 'Python Tutorial for Beginners [Full Course]', '6:00:15', 'Programming with Mosh', '28M views', '4 years ago', 3, NOW(), NOW()),
('qz0aGYMCtG8', 'Web Development 101 - HTML, CSS & JS', '11:30:10', 'freeCodeCamp.org', '2.1M views', '1 year ago', 3, NOW(), NOW()),
('8pTEm1CXkh4', 'Coding Challenge #3: Snake Game in JavaScript', '24:12', 'The Coding Train', '1.9M views', '7 years ago', 3, NOW(), NOW()),
('urSL8F0V_M0', 'Coding Challenge #4: Purple Rain in Java', '18:40', 'The Coding Train', '1.2M views', '6 years ago', 3, NOW(), NOW());
