<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Models\CommunityPost;
use App\Models\PostComment;
use App\Models\PostCommentLike;
use App\Models\PostLike;
use App\Models\User;
use App\Models\UserFollow;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Storage;
use Illuminate\Support\Str;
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

        // Map is_liked status & up to 2 latest root preview comments for the authenticated user
        $postIds = $posts->pluck('id')->toArray();
        $userLikes = PostLike::query()
            ->where('user_id', $userId)
            ->whereIn('post_id', $postIds)
            ->pluck('post_id')
            ->flip()
            ->toArray();

        $previewCommentsByPost = empty($postIds)
            ? collect()
            : PostComment::with('user:id,name,avatar_url,level')
                ->whereIn('post_id', $postIds)
                ->whereNull('parent_id')
                ->orderByDesc('created_at')
                ->get()
                ->groupBy('post_id');

        $items = collect($posts->items())->map(function ($post) use ($userLikes, $previewCommentsByPost) {
            $data = $post->toArray();
            $data['is_liked'] = isset($userLikes[$post->id]);
            $previews = $previewCommentsByPost->get($post->id, collect())
                ->take(2)
                ->reverse()
                ->values()
                ->toArray();
            $data['preview_comments'] = $previews;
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
            'content' => 'required_without:media_url|nullable|string|max:2000',
            'media_url' => 'nullable|url|max:500',
            'media_type' => 'nullable|in:image,video',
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
            'content' => (string) ($validated['content'] ?? ''),
            'media_url' => $validated['media_url'] ?? null,
            'media_type' => $validated['media_type'] ?? null,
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
                'preview_comments' => [],
            ],
        ], 201);
    }

    public function uploadMedia(Request $request): JsonResponse
    {
        $request->validate([
            'file' => 'required|file|mimes:jpg,jpeg,png,webp,gif,mp4,mov,webm|max:25600',
        ]);

        $file = $request->file('file');
        $ext = strtolower($file->getClientOriginalExtension() ?: $file->extension() ?: 'jpg');
        $mediaType = in_array($ext, ['mp4', 'mov', 'webm'], true) ? 'video' : 'image';
        $filename = Str::uuid()->toString() . '.' . $ext;
        $path = $file->storeAs('uploads/community', $filename, 'public');

        return response()->json([
            'data' => [
                'url' => url("/api/v1/media/community/{$filename}"),
                'path' => $path,
                'media_type' => $mediaType,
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

    public function likes(Request $request, string $id): JsonResponse
    {
        CommunityPost::findOrFail($id);
        $authUserId = $request->user()->id;
        $q = trim((string) $request->query('q', ''));

        $likesQuery = PostLike::with('user:id,name,avatar_url,level')
            ->where('post_id', $id)
            ->orderByDesc('created_at');

        if ($q !== '') {
            $term = '%' . mb_strtolower($q) . '%';
            $likesQuery->whereHas('user', function ($u) use ($term) {
                $u->whereRaw('LOWER(name) LIKE ?', [$term])
                    ->orWhereRaw('LOWER(email) LIKE ?', [$term]);
            });
        }

        $likes = $likesQuery->get();
        $userIds = $likes->pluck('user_id')->unique()->values()->all();

        $followingIds = empty($userIds)
            ? []
            : UserFollow::query()
                ->where('follower_id', $authUserId)
                ->whereIn('following_id', $userIds)
                ->pluck('following_id')
                ->flip()
                ->toArray();

        $data = $likes->map(function (PostLike $like) use ($followingIds, $authUserId) {
            $u = $like->user;
            if (!$u) {
                return null;
            }
            return [
                'id' => $u->id,
                'name' => $u->name,
                'avatar_url' => $u->avatar_url,
                'level' => (int) ($u->level ?? 1),
                'is_following' => isset($followingIds[$u->id]),
                'is_self' => $u->id === $authUserId,
            ];
        })->filter()->values();

        return response()->json([
            'data' => $data,
        ]);
    }

    public function comments(Request $request, string $id): JsonResponse
    {
        $post = CommunityPost::findOrFail($id);
        $userId = $request->user()->id;

        $comments = PostComment::with('user:id,name,avatar_url,level')
            ->where('post_id', $post->id)
            ->orderBy('created_at', 'asc')
            ->get();

        $commentIds = $comments->pluck('id')->all();
        $likedCommentIds = empty($commentIds)
            ? []
            : PostCommentLike::query()
                ->where('user_id', $userId)
                ->whereIn('comment_id', $commentIds)
                ->pluck('comment_id')
                ->flip()
                ->toArray();

        $data = $comments->map(function (PostComment $comment) use ($likedCommentIds) {
            $arr = $comment->toArray();
            $arr['is_liked'] = isset($likedCommentIds[$comment->id]);
            return $arr;
        });

        return response()->json([
            'data' => $data,
        ]);
    }

    public function addComment(Request $request, string $id): JsonResponse
    {
        $post = CommunityPost::findOrFail($id);

        $validated = $request->validate([
            'content' => 'required|string|max:1000',
            'parent_id' => [
                'nullable',
                'uuid',
                Rule::exists('post_comments', 'id')
                    ->where('post_id', $post->id)
                    ->whereNull('deleted_at'),
            ],
        ]);

        $comment = PostComment::create([
            'user_id' => $request->user()->id,
            'post_id' => $post->id,
            'parent_id' => $validated['parent_id'] ?? null,
            'content' => $validated['content'],
            'likes_count' => 0,
        ]);

        $post->increment('comments_count');
        $comment->load('user:id,name,avatar_url,level');

        return response()->json([
            'data' => [
                ...$comment->toArray(),
                'is_liked' => false,
            ],
        ], 201);
    }

    public function toggleCommentLike(Request $request, string $id): JsonResponse
    {
        $userId = $request->user()->id;

        $result = DB::transaction(function () use ($userId, $id): array {
            $comment = PostComment::where('id', $id)->lockForUpdate()->firstOrFail();

            $deleted = PostCommentLike::where('user_id', $userId)
                ->where('comment_id', $id)
                ->delete();

            if ($deleted > 0) {
                $newCount = max(0, (int) $comment->likes_count - 1);
                $comment->update(['likes_count' => $newCount]);
                $liked = false;
            } else {
                PostCommentLike::firstOrCreate([
                    'user_id' => $userId,
                    'comment_id' => $id,
                ]);
                $newCount = (int) $comment->likes_count + 1;
                $comment->update(['likes_count' => $newCount]);
                $liked = true;
            }

            return [
                'comment_id' => $id,
                'liked' => $liked,
                'likes_count' => $newCount,
            ];
        });

        return response()->json([
            'data' => $result,
        ]);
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
