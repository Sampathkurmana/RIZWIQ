<?php
ini_set('display_errors', 0);
error_reporting(E_ALL);
/*
 * REQUEST: POST /send_alert.php
 * Headers: Authorization: Bearer <device JWT>   (same token the apps already use)
 * Body (JSON): { "token": "<parent FCM token>", "title": "...", "body": "...", "type": "..." }
 *
 * Sends a Firebase Cloud Messaging (FCM HTTP v1) push to the given parent device token.
 *
 * ── SETUP (one-time) ───────────────────────────────────────────────────────────────────────
 * 1. Firebase Console → Project settings → Service accounts → "Generate new private key".
 * 2. Upload that JSON next to this file as:  firebase-service-account.json
 *    (Make sure it is NOT publicly downloadable — e.g. add a .htaccess deny, or place it one
 *     directory above public_html and adjust $SERVICE_ACCOUNT_PATH below.)
 * 3. The service account's project MUST be the project whose google-services.json the apps use
 *    for the DEFAULT app (xsheild-3973c) — that's where the parent's FCM token is valid.
 * Requires the PHP openssl + curl extensions (standard on Hostinger).
 */

header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');

require_once __DIR__ . '/db.php';
require_once __DIR__ . '/auth.php';

$SERVICE_ACCOUNT_PATH = __DIR__ . '/firebase-service-account.json';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    http_response_code(405);
    echo json_encode(["status" => "error", "message" => "Method Not Allowed"]);
    exit();
}

// ── 1. Authenticate the caller (device JWT), same scheme as download.php ──
$token = JWT::getBearerToken();
if (!$token) {
    http_response_code(401);
    echo json_encode(["status" => "error", "message" => "Authorization Bearer token required"]);
    exit();
}
$db = Database::getConnection();
try {
    $parts = explode('.', $token);
    if (count($parts) !== 3) throw new Exception("Invalid token structure");
    $payload = json_decode(JWT::base64UrlDecode($parts[1]), true);
    if (!isset($payload['device_uuid'])) throw new Exception("Device UUID not present");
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
    echo json_encode(["status" => "error", "message" => "Unauthorized: " . $e->getMessage()]);
    exit();
}

// ── 2. Read the payload ──
$input = json_decode(file_get_contents('php://input'), true);
$fcm_token = isset($input['token']) ? trim($input['token']) : '';
$title     = isset($input['title']) ? $input['title'] : 'XShield Alert';
$body      = isset($input['body'])  ? $input['body']  : '';
$type      = isset($input['type'])  ? $input['type']  : 'info';

if ($fcm_token === '') {
    http_response_code(400);
    echo json_encode(["status" => "error", "message" => "Missing parent FCM token"]);
    exit();
}

// ── 3. Load the service account ──
if (!file_exists($SERVICE_ACCOUNT_PATH)) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Service account JSON not found on server"]);
    exit();
}
$sa = json_decode(file_get_contents($SERVICE_ACCOUNT_PATH), true);
if (!$sa || !isset($sa['client_email'], $sa['private_key'], $sa['project_id'])) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Invalid service account JSON"]);
    exit();
}

// ── 4. Get a Google OAuth2 access token (cached ~55 min) ──
function b64url($data) { return rtrim(strtr(base64_encode($data), '+/', '-_'), '='); }

function getAccessToken($sa) {
    $cacheFile = sys_get_temp_dir() . '/xshield_fcm_token_' . md5($sa['client_email']) . '.json';
    if (file_exists($cacheFile)) {
        $c = json_decode(file_get_contents($cacheFile), true);
        if ($c && isset($c['access_token'], $c['exp']) && $c['exp'] > time() + 60) {
            return $c['access_token'];
        }
    }
    $now = time();
    $header = b64url(json_encode(['alg' => 'RS256', 'typ' => 'JWT']));
    $claim  = b64url(json_encode([
        'iss'   => $sa['client_email'],
        'scope' => 'https://www.googleapis.com/auth/firebase.messaging',
        'aud'   => isset($sa['token_uri']) ? $sa['token_uri'] : 'https://oauth2.googleapis.com/token',
        'iat'   => $now,
        'exp'   => $now + 3600,
    ]));
    $signingInput = $header . '.' . $claim;
    $signature = '';
    if (!openssl_sign($signingInput, $signature, $sa['private_key'], 'sha256')) {
        return null;
    }
    $jwt = $signingInput . '.' . b64url($signature);

    $ch = curl_init(isset($sa['token_uri']) ? $sa['token_uri'] : 'https://oauth2.googleapis.com/token');
    curl_setopt_array($ch, [
        CURLOPT_POST => true,
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_POSTFIELDS => http_build_query([
            'grant_type' => 'urn:ietf:params:oauth:grant-type:jwt-bearer',
            'assertion'  => $jwt,
        ]),
        CURLOPT_TIMEOUT => 15,
    ]);
    $resp = curl_exec($ch);
    curl_close($ch);
    $data = json_decode($resp, true);
    if (!isset($data['access_token'])) return null;

    @file_put_contents($cacheFile, json_encode([
        'access_token' => $data['access_token'],
        'exp' => $now + 3300,
    ]));
    return $data['access_token'];
}

$accessToken = getAccessToken($sa);
if (!$accessToken) {
    http_response_code(500);
    echo json_encode(["status" => "error", "message" => "Failed to mint FCM access token"]);
    exit();
}

// ── 5. Send the FCM v1 message ──
$message = [
    'message' => [
        'token' => $fcm_token,
        'notification' => ['title' => $title, 'body' => $body],
        'data' => ['title' => (string)$title, 'body' => (string)$body, 'type' => (string)$type],
        'android' => ['priority' => 'high'],
    ],
];

$url = 'https://fcm.googleapis.com/v1/projects/' . $sa['project_id'] . '/messages:send';
$ch = curl_init($url);
curl_setopt_array($ch, [
    CURLOPT_POST => true,
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_HTTPHEADER => [
        'Authorization: Bearer ' . $accessToken,
        'Content-Type: application/json',
    ],
    CURLOPT_POSTFIELDS => json_encode($message),
    CURLOPT_TIMEOUT => 15,
]);
$resp = curl_exec($ch);
$code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
curl_close($ch);

if ($code >= 200 && $code < 300) {
    echo json_encode(["status" => "success", "message" => "Push sent"]);
} else {
    http_response_code(502);
    echo json_encode(["status" => "error", "message" => "FCM rejected", "fcm_response" => $resp]);
}
