<?php
ini_set('display_errors', 0);
error_reporting(E_ALL);
// JWT HS256 Token Helper Class for Hostinger Shared Server

class JWT {
    public static function base64UrlEncode($data) {
        return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
    }

    public static function base64UrlDecode($data) {
        return base64_decode(str_pad(strtr($data, '-_', '+/'), strlen($data) % 4, '=', STR_PAD_RIGHT));
    }

    // Generate JWT Token
    public static function encode($payload, $secret) {
        $header = json_encode(['alg' => 'HS256', 'typ' => 'JWT']);
        $base64UrlHeader = self::base64UrlEncode($header);
        $base64UrlPayload = self::base64UrlEncode(json_encode($payload));
        $signature = hash_hmac('sha256', $base64UrlHeader . "." . $base64UrlPayload, $secret, true);
        $base64UrlSignature = self::base64UrlEncode($signature);
        return $base64UrlHeader . "." . $base64UrlPayload . "." . $base64UrlSignature;
    }

    // Verify and Decode JWT Token
    public static function decode($token, $secret) {
        $parts = explode('.', $token);
        if (count($parts) !== 3) {
            return false;
        }
        list($headerB64, $payloadB64, $signatureB64) = $parts;
        $sig = self::base64UrlDecode($signatureB64);
        $expectedSig = hash_hmac('sha256', $headerB64 . "." . $payloadB64, $secret, true);
        if (!hash_equals($sig, $expectedSig)) {
            return false;
        }
        return json_decode(self::base64UrlDecode($payloadB64), true);
    }

    // Extract Bearer token from authorization headers
    public static function getBearerToken() {
        $authorizationHeader = null;
        if (isset($_SERVER['Authorization'])) {
            $authorizationHeader = $_SERVER['Authorization'];
        } elseif (isset($_SERVER['HTTP_AUTHORIZATION'])) {
            $authorizationHeader = $_SERVER['HTTP_AUTHORIZATION'];
        } elseif (function_exists('getallheaders')) {
            $headers = getallheaders();
            if (isset($headers['Authorization'])) {
                $authorizationHeader = $headers['Authorization'];
            }
        }
        if ($authorizationHeader && preg_match('/Bearer\s(\S+)/i', $authorizationHeader, $matches)) {
            return $matches[1];
        } elseif ($authorizationHeader) {
            return trim($authorizationHeader);
        }

        // Fallback 1: Custom X-Authorization header
        if (isset($_SERVER['HTTP_X_AUTHORIZATION'])) {
            $authorizationHeader = $_SERVER['HTTP_X_AUTHORIZATION'];
        } elseif (function_exists('getallheaders')) {
            $headers = getallheaders();
            if (isset($headers['X-Authorization'])) {
                $authorizationHeader = $headers['X-Authorization'];
            }
        }
        if ($authorizationHeader && preg_match('/Bearer\s(\S+)/i', $authorizationHeader, $matches)) {
            return $matches[1];
        } elseif ($authorizationHeader) {
            return trim($authorizationHeader);
        }

        // Fallback 2: POST parameter
        if (isset($_POST['token'])) {
            return trim($_POST['token']);
        }

        // Fallback 3: GET parameter
        if (isset($_GET['token'])) {
            return trim($_GET['token']);
        }

        return null;
    }
}
