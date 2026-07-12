<?php

namespace App\Http\Controllers;

use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Validator;
use Illuminate\Http\JsonResponse;

class VideoController extends Controller
{
    /**
     * Get list of video disguise resources.
     * Accessible by children app.
     *
     * GET /api/videos
     */
    public function index(Request $request): JsonResponse
    {
        $category = $request->query('category');
        $search = $request->query('search');

        $query = DB::table('videos')
            ->join('categories', 'videos.category_id', '=', 'categories.id')
            ->select(
                'videos.id',
                'videos.yt_video_id',
                'videos.title',
                'videos.duration',
                'videos.channel_name',
                'videos.views',
                'videos.time_ago',
                'categories.name as category_name',
                'categories.slug as category_slug'
            );

        if ($category) {
            $query->where('categories.slug', '=', $category);
        }

        if ($search) {
            $query->where('videos.title', 'like', '%' . $search . '%');
        }

        $videos = $query->orderBy('videos.created_at', 'desc')->paginate(10);

        return response()->json([
            'status' => 'success',
            'data' => $videos->items(),
            'meta' => [
                'current_page' => $videos->currentPage(),
                'last_page' => $videos->lastPage(),
                'total' => $videos->total()
            ]
        ]);
    }

    /**
     * Get single video details with matching recommendations.
     *
     * GET /api/videos/{id}
     */
    public function show(int $id): JsonResponse
    {
        $video = DB::table('videos')
            ->join('categories', 'videos.category_id', '=', 'categories.id')
            ->select(
                'videos.*',
                'categories.name as category_name',
                'categories.slug as category_slug'
            )
            ->where('videos.id', '=', $id)
            ->first();

        if (!$video) {
            return response()->json([
                'status' => 'error',
                'message' => 'Video not found'
            ], 404);
        }

        // Fetch 3 recommended videos in same category (excluding current)
        $recommendations = DB::table('videos')
            ->where('category_id', '=', $video->category_id)
            ->where('id', '!=', $video->id)
            ->inRandomOrder()
            ->take(3)
            ->get();

        return response()->json([
            'status' => 'success',
            'data' => [
                'video' => $video,
                'recommendations' => $recommendations
            ]
        ]);
    }

    /**
     * Log watch history of child agent.
     *
     * POST /api/videos/watch-history
     */
    public function logWatchHistory(Request $request): JsonResponse
    {
        $validator = Validator::make($request->all(), [
            'child_id' => 'required|integer|exists:users,id',
            'video_id' => 'required|integer|exists:videos,id',
            'watched_duration_seconds' => 'required|integer|min:0',
            'is_completed' => 'required|boolean'
        ]);

        if ($validator->fails()) {
            return response()->json([
                'status' => 'error',
                'errors' => $validator->errors()
            ], 422);
        }

        // Check active daily limit constraints
        $now = now();
        $currentTime = $now->format('H:i:s');
        $currentDate = $now->format('Y-m-d');

        // Verify time range window allows watching
        $limitConfig = DB::table('screen_time_limits')
            ->where('child_id', $request->child_id)
            ->where('is_active', 1)
            ->first();

        if ($limitConfig) {
            if ($currentTime < $limitConfig->allowed_start_time || $currentTime > $limitConfig->allowed_end_time) {
                return response()->json([
                    'status' => 'blocked',
                    'reason' => 'Allowed watch time window has expired or is not active yet.'
                ], 403);
            }

            // Verify total daily screen time limit has not been exceeded
            $dailyReport = DB::table('screen_time_reports')
                ->where('child_id', $request->child_id)
                ->where('report_date', $currentDate)
                ->first();

            if ($dailyReport && $dailyReport->total_active_minutes >= $limitConfig->daily_limit_minutes) {
                return response()->json([
                    'status' => 'blocked',
                    'reason' => 'Daily screen time limit reached.'
                ], 403);
            }
        }

        // Insert new watch log
        DB::table('watch_history')->insert([
            'child_id' => $request->child_id,
            'video_id' => $request->video_id,
            'watched_duration_seconds' => $request->watched_duration_seconds,
            'is_completed' => $request->is_completed ? 1 : 0,
            'watched_at' => $now,
            'created_at' => $now,
            'updated_at' => $now
        ]);

        // Update daily screen time minutes report
        $minutesWatched = (int) ceil($request->watched_duration_seconds / 60);
        if ($minutesWatched > 0) {
            $existingReport = DB::table('screen_time_reports')
                ->where('child_id', $request->child_id)
                ->where('report_date', $currentDate)
                ->first();

            if ($existingReport) {
                DB::table('screen_time_reports')
                    ->where('id', $existingReport->id)
                    ->update([
                        'total_active_minutes' => $existingReport->total_active_minutes + $minutesWatched,
                        'updated_at' => $now
                    ]);
            } else {
                DB::table('screen_time_reports')->insert([
                    'child_id' => $request->child_id,
                    'report_date' => $currentDate,
                    'total_active_minutes' => $minutesWatched,
                    'created_at' => $now,
                    'updated_at' => $now
                ]);
            }
        }

        return response()->json([
            'status' => 'success',
            'message' => 'Watch history logged successfully.'
        ]);
    }

    /**
     * Toggle favorite state of video.
     *
     * POST /api/videos/favorite
     */
    public function toggleFavorite(Request $request): JsonResponse
    {
        $validator = Validator::make($request->all(), [
            'child_id' => 'required|integer|exists:users,id',
            'video_id' => 'required|integer|exists:videos,id'
        ]);

        if ($validator->fails()) {
            return response()->json([
                'status' => 'error',
                'errors' => $validator->errors()
            ], 422);
        }

        $existing = DB::table('favorites')
            ->where('child_id', $request->child_id)
            ->where('video_id', $request->video_id)
            ->first();

        if ($existing) {
            DB::table('favorites')->where('id', $existing->id)->delete();
            $action = 'removed';
        } else {
            DB::table('favorites')->insert([
                'child_id' => $request->child_id,
                'video_id' => $request->video_id,
                'created_at' => now(),
                'updated_at' => now()
            ]);
            $action = 'added';
        }

        return response()->json([
            'status' => 'success',
            'action' => $action,
            'message' => "Video successfully $action favorites."
        ]);
    }
}
