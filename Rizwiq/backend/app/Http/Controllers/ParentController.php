<?php

namespace App\Http\Controllers;

use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Validator;
use Illuminate\Http\JsonResponse;

class ParentController extends Controller
{
    /**
     * Get children accounts linked to the authenticated parent user.
     *
     * GET /api/parent/children
     */
    public function getChildren(Request $request): JsonResponse
    {
        // For demonstration, assume parent ID is passed via request/auth token.
        // In JWT system, this would be auth()->id().
        $parentId = $request->input('parent_id') ?? 1;

        $children = DB::table('parent_child_links')
            ->join('users', 'parent_child_links.child_id', '=', 'users.id')
            ->leftJoin('screen_time_limits', 'users.id', '=', 'screen_time_limits.child_id')
            ->select(
                'users.id',
                'users.name',
                'users.device_id',
                'users.created_at as joined_at',
                'screen_time_limits.daily_limit_minutes',
                'screen_time_limits.allowed_start_time',
                'screen_time_limits.allowed_end_time',
                'screen_time_limits.is_active as limit_active'
            )
            ->where('parent_child_links.parent_id', '=', $parentId)
            ->where('parent_child_links.is_active', '=', 1)
            ->get();

        return response()->json([
            'status' => 'success',
            'data' => $children
        ]);
    }

    /**
     * Link child account to parent using the unique 6-digit pairing code.
     *
     * POST /api/parent/link-child
     */
    public function linkChild(Request $request): JsonResponse
    {
        $validator = Validator::make($request->all(), [
            'parent_id' => 'required|integer|exists:users,id',
            'pairing_code' => 'required|string|size:6'
        ]);

        if ($validator->fails()) {
            return response()->json([
                'status' => 'error',
                'errors' => $validator->errors()
            ], 422);
        }

        // Locate pairing code registry in links
        $link = DB::table('parent_child_links')
            ->where('pairing_code', $request->pairing_code)
            ->first();

        if (!$link) {
            return response()->json([
                'status' => 'error',
                'message' => 'Invalid or expired pairing code.'
            ], 404);
        }

        if ($link->parent_id != 0 && $link->parent_id != $request->parent_id) {
            return response()->json([
                'status' => 'error',
                'message' => 'Pairing code has already been claimed.'
            ], 400);
        }

        // Link child to this parent and activate
        DB::table('parent_child_links')
            ->where('id', $link->id)
            ->update([
                'parent_id' => $request->parent_id,
                'is_active' => 1,
                'updated_at' => now()
            ]);

        // Auto-create default screen time configurations
        $limitExists = DB::table('screen_time_limits')
            ->where('child_id', $link->child_id)
            ->exists();

        if (!$limitExists) {
            DB::table('screen_time_limits')->insert([
                'child_id' => $link->child_id,
                'daily_limit_minutes' => 60,
                'allowed_start_time' => '08:00:00',
                'allowed_end_time' => '20:00:00',
                'is_active' => 1,
                'created_at' => now(),
                'updated_at' => now()
            ]);
        }

        $childName = DB::table('users')->where('id', $link->child_id)->value('name');

        return response()->json([
            'status' => 'success',
            'message' => "Successfully paired with child device: $childName",
            'data' => [
                'child_id' => $link->child_id,
                'child_name' => $childName
            ]
        ]);
    }

    /**
     * Get watch logs of child.
     *
     * GET /api/parent/children/{childId}/watch-logs
     */
    public function getWatchLogs(Request $request, int $childId): JsonResponse
    {
        $parentId = $request->input('parent_id') ?? 1;

        // Verify parent has permission to view child
        $isLinked = DB::table('parent_child_links')
            ->where('parent_id', $parentId)
            ->where('child_id', $childId)
            ->exists();

        if (!$isLinked) {
            return response()->json([
                'status' => 'error',
                'message' => 'Access denied. Child is not linked to this account.'
            ], 403);
        }

        $logs = DB::table('watch_history')
            ->join('videos', 'watch_history.video_id', '=', 'videos.id')
            ->select(
                'watch_history.id',
                'watch_history.watched_duration_seconds',
                'watch_history.is_completed',
                'watch_history.watched_at',
                'videos.title',
                'videos.yt_video_id',
                'videos.duration',
                'videos.channel_name'
            )
            ->where('watch_history.child_id', '=', $childId)
            ->orderBy('watch_history.watched_at', 'desc')
            ->get();

        return response()->json([
            'status' => 'success',
            'data' => $logs
        ]);
    }

    /**
     * Get screen time daily statistics for charts.
     *
     * GET /api/parent/children/{childId}/screen-time-stats
     */
    public function getScreenTimeStats(Request $request, int $childId): JsonResponse
    {
        $parentId = $request->input('parent_id') ?? 1;

        // Verify parent linkage
        $isLinked = DB::table('parent_child_links')
            ->where('parent_id', $parentId)
            ->where('child_id', $childId)
            ->exists();

        if (!$isLinked) {
            return response()->json([
                'status' => 'error',
                'message' => 'Access denied.'
            ], 403);
        }

        // Get last 7 days of logs
        $stats = DB::table('screen_time_reports')
            ->where('child_id', '=', $childId)
            ->where('report_date', '>=', now()->subDays(7)->format('Y-m-d'))
            ->orderBy('report_date', 'asc')
            ->get();

        return response()->json([
            'status' => 'success',
            'data' => $stats
        ]);
    }

    /**
     * Set/update child screen time limits.
     *
     * POST /api/parent/children/{childId}/limits
     */
    public function updateLimits(Request $request, int $childId): JsonResponse
    {
        $parentId = $request->input('parent_id') ?? 1;

        // Verify parent linkage
        $isLinked = DB::table('parent_child_links')
            ->where('parent_id', $parentId)
            ->where('child_id', $childId)
            ->exists();

        if (!$isLinked) {
            return response()->json([
                'status' => 'error',
                'message' => 'Access denied.'
            ], 403);
        }

        $validator = Validator::make($request->all(), [
            'daily_limit_minutes' => 'required|integer|min:5|max:1440',
            'allowed_start_time' => 'required|date_format:H:i:s',
            'allowed_end_time' => 'required|date_format:H:i:s',
            'is_active' => 'required|boolean'
        ]);

        if ($validator->fails()) {
            return response()->json([
                'status' => 'error',
                'errors' => $validator->errors()
            ], 422);
        }

        $now = now();
        $limit = DB::table('screen_time_limits')
            ->where('child_id', $childId)
            ->first();

        if ($limit) {
            DB::table('screen_time_limits')
                ->where('child_id', $childId)
                ->update([
                    'daily_limit_minutes' => $request->daily_limit_minutes,
                    'allowed_start_time' => $request->allowed_start_time,
                    'allowed_end_time' => $request->allowed_end_time,
                    'is_active' => $request->is_active ? 1 : 0,
                    'updated_at' => $now
                ]);
        } else {
            DB::table('screen_time_limits')->insert([
                'child_id' => $childId,
                'daily_limit_minutes' => $request->daily_limit_minutes,
                'allowed_start_time' => $request->allowed_start_time,
                'allowed_end_time' => $request->allowed_end_time,
                'is_active' => $request->is_active ? 1 : 0,
                'created_at' => $now,
                'updated_at' => $now
            ]);
        }

        return response()->json([
            'status' => 'success',
            'message' => 'Screen time limits configuration saved successfully.'
        ]);
    }
}
