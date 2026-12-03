<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Models\CommunityPost;
use App\Models\PostComment;
use App\Models\PostLike;
use App\Models\User;
use App\Models\UserFollow;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\Rule;

class CommunityController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        $perPage = min((int) $request->query('per_page', 20), 50);
        $userId = $request->user()->id;

        $posts = CommunityPost::with([
            'user:id,name,avatar_url,level',
            'workoutLog.sets.exercise:id,name,muscle_group,target_muscle,thumbnail_url',
            'poseCheckSession:id,exercise_id,mode,rep_count,score,status',
        ])
            ->orderBy('created_at', 'desc')
            ->paginate($perPage);

        // Map is_liked status for the authenticated user
        $postIds = $posts->pluck('id')->toArray();
        $userLikes = PostLike::query()
            ->where('user_id', $userId)
            ->whereIn('post_id', $postIds)
            ->pluck('post_id')
            ->flip()
            ->toArray();

        $items = collect($posts->items())->map(function ($post) use ($userLikes) {
            $data = $post->toArray();
            $data['is_liked'] = isset($userLikes[$post->id]);
            return $data;
        });

        return response()->json([
            'data' => $items,
            'meta' => [
                'page' => $posts->currentPage(),
                'per_page' => $posts->perPage(),
                'total' => $posts->total(),
                'last_page' => $posts->lastPage(),
            ],
        ]);
    }

    public function store(Request $request): JsonResponse
    {
        $userId = $request->user()->id;

        $validated = $request->validate([
            'content' => 'required|string|max:2000',
            'workout_log_id' => [
                'nullable',
                'uuid',
                Rule::exists('workout_logs', 'id')
                    ->where('user_id', $userId)
                    ->whereNull('deleted_at'),
            ],
            'pose_check_session_id' => [
                'nullable',
                'uuid',
                Rule::exists('pose_check_sessions', 'id')
                    ->where('user_id', $userId),
            ],
        ]);

        $post = CommunityPost::create([
            'user_id' => $userId,
            'content' => $validated['content'],
            'workout_log_id' => $validated['workout_log_id'] ?? null,
            'pose_check_session_id' => $validated['pose_check_session_id'] ?? null,
            'likes_count' => 0,
            'comments_count' => 0,
        ]);

        $post->load([
            'user:id,name,avatar_url,level',
            'workoutLog.sets.exercise',
            'poseCheckSession',
        ]);

        return response()->json([
            'data' => [
                ...$post->toArray(),
                'is_liked' => false,
            ],
        ], 201);
    }

    public function toggleLike(Request $request, string $id): JsonResponse
    {
        $userId = $request->user()->id;

        $result = DB::transaction(function () use ($userId, $id): array {
            $post = CommunityPost::where('id', $id)->lockForUpdate()->firstOrFail();

            $deleted = PostLike::where('user_id', $userId)->where('post_id', $id)->delete();

            if ($deleted > 0) {
                $newCount = max(0, (int) $post->likes_count - 1);
                $post->update(['likes_count' => $newCount]);
                $liked = false;
            } else {
                PostLike::firstOrCreate([
                    'user_id' => $userId,
                    'post_id' => $id,
                ]);
                $newCount = (int) $post->likes_count + 1;
                $post->update(['likes_count' => $newCount]);
                $liked = true;
            }

            return [
                'post_id' => $id,
                'liked' => $liked,
                'likes_count' => $newCount,
            ];
        });

        return response()->json([
            'data' => $result,
        ]);
    }

    public function comments(string $id): JsonResponse
    {
        $post = CommunityPost::findOrFail($id);

        $comments = PostComment::with('user:id,name,avatar_url,level')
            ->where('post_id', $post->id)
            ->orderBy('created_at', 'asc')
            ->get();

        return response()->json([
            'data' => $comments,
        ]);
    }

    public function addComment(Request $request, string $id): JsonResponse
    {
        $validated = $request->validate([
            'content' => 'required|string|max:1000',
        ]);

        $post = CommunityPost::findOrFail($id);

        $comment = PostComment::create([
            'user_id' => $request->user()->id,
            'post_id' => $post->id,
            'content' => $validated['content'],
        ]);

        $post->increment('comments_count');
        $comment->load('user:id,name,avatar_url,level');

        return response()->json([
            'data' => $comment,
        ], 201);
    }

    public function destroy(Request $request, string $id): JsonResponse
    {
        $post = CommunityPost::where('user_id', $request->user()->id)->findOrFail($id);
        $post->delete();

        return response()->json([
            'data' => [
                'message' => 'Post deleted successfully.',
            ],
        ]);
    }

    public function suggestedAthletes(Request $request): JsonResponse
    {
        $authUser = $request->user();
        $limit = min(max((int) $request->query('limit', 8), 1), 20);

        $athletes = User::query()
            ->where('id', '!=', $authUser->id)
            ->whereNull('banned_at')
            ->withCount('followers')
            ->orderByDesc('level')
            ->orderByDesc('xp')
            ->limit($limit)
            ->get(['id', 'name', 'avatar_url', 'level', 'current_streak', 'goal']);

        $followingIds = UserFollow::query()
            ->where('follower_id', $authUser->id)
            ->whereIn('following_id', $athletes->pluck('id'))
            ->pluck('following_id')
            ->flip()
            ->toArray();

        $goalLabels = [
            'lose_weight' => 'Giảm mỡ',
            'fat_loss' => 'Giảm mỡ',
            'gain_muscle' => 'Tăng cơ',
            'muscle_gain' => 'Tăng cơ',
            'maintain' => 'Duy trì',
            'endurance' => 'Sức bền',
        ];

        $data = $athletes->map(function (User $athlete) use ($followingIds, $goalLabels) {
            $goalLabel = $goalLabels[$athlete->goal] ?? 'Vận động viên';
            $badge = $athlete->current_streak > 0
                ? "Chuỗi {$athlete->current_streak} ngày"
                : $goalLabel;

            return [
                'id' => $athlete->id,
                'name' => $athlete->name,
                'avatar_url' => $athlete->avatar_url,
                'level' => (int) ($athlete->level ?? 1),
                'current_streak' => (int) ($athlete->current_streak ?? 0),
                'goal' => $athlete->goal,
                'badge' => $badge,
                'followers_count' => (int) ($athlete->followers_count ?? 0),
                'is_following' => isset($followingIds[$athlete->id]),
            ];
        });

        return response()->json([
            'data' => $data,
        ]);
    }

    public function toggleFollow(Request $request, string $id): JsonResponse
    {
        $authUser = $request->user();

        if ($authUser->id === $id) {
            return response()->json([
                'error' => [
                    'code' => 'CANNOT_FOLLOW_SELF',
                    'message' => 'Không thể tự theo dõi chính mình.',
                ],
            ], 422);
        }

        $targetUser = User::whereNull('banned_at')->findOrFail($id);

        $deleted = UserFollow::where('follower_id', $authUser->id)
            ->where('following_id', $targetUser->id)
            ->delete();

        if ($deleted) {
            $following = false;
        } else {
            UserFollow::create([
                'follower_id' => $authUser->id,
                'following_id' => $targetUser->id,
            ]);
            $following = true;
        }

        $followersCount = UserFollow::where('following_id', $targetUser->id)->count();

        return response()->json([
            'data' => [
                'user_id' => $targetUser->id,
                'following' => $following,
                'followers_count' => $followersCount,
            ],
        ]);
    }
}
