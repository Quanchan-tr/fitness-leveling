<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1\Admin;

use App\Models\AiPlanAuditLog;
use App\Models\AiRecommendation;
use App\Models\Exercise;
use App\Models\PoseCheckSession;
use App\Models\User;
use App\Services\Ai\Baseline\BaselineConfigLoader;
use Carbon\Carbon;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;

class AdminAiController extends Controller
{
    public function stats(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'range' => 'nullable|in:7d,30d,90d',
            'user_id' => 'nullable|uuid|exists:users,id',
            'exercise_id' => 'nullable|uuid|exists:exercises,id',
        ]);

        $range = (string) ($validated['range'] ?? '30d');
        $days = match ($range) {
            '7d' => 7,
            '90d' => 90,
            default => 30,
        };
        $userId = $validated['user_id'] ?? null;
        $exerciseId = $validated['exercise_id'] ?? null;
        $since = now()->subDays($days - 1)->startOfDay();

        // Shared KPI summaries
        $aiExercisePlan = AdminStatsController::buildAiExercisePlanSummary($since, $userId);
        $aiPose = AdminStatsController::buildAiPoseSummary($since, $userId);

        // P5: Request latency p50 / p95 + tokens per request + judge stats
        $recRange = AiRecommendation::where('type', 'exercise_plan')
            ->whereNotIn('status', ['processing', 'failed'])
            ->where('created_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId));

        $percentiles = $this->computeLatencyPercentiles($since, $userId);
        $totalRequests = (int) (clone $recRange)->count();
        $totalTokens = (int) ($aiExercisePlan['total_tokens'] ?? 0);

        $judgeRange = AiPlanAuditLog::where('logged_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->whereNotNull('judge_latency_ms');
        $avgJudgeLatency = (clone $judgeRange)->avg('judge_latency_ms');

        $aiExercisePlan['p50_latency_ms'] = $percentiles['p50'];
        $aiExercisePlan['p95_latency_ms'] = $percentiles['p95'];
        $aiExercisePlan['avg_tokens_per_request'] = $totalRequests > 0 ? (int) round($totalTokens / $totalRequests) : 0;
        $aiExercisePlan['judge_calls_count'] = (int) (clone $judgeRange)->count();
        $aiExercisePlan['avg_judge_latency_ms'] = $avgJudgeLatency !== null ? (int) round((float) $avgJudgeLatency) : 0;

        // P2: Failed attempts grouped by stage_failed + error_code
        $plannerFailures = AiPlanAuditLog::where('logged_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->whereNotNull('stage_failed')
            ->select(
                'stage_failed',
                DB::raw("COALESCE(error_code, 'UNKNOWN') as error_code"),
                DB::raw('COUNT(*) as count')
            )
            ->groupBy('stage_failed', DB::raw("COALESCE(error_code, 'UNKNOWN')"))
            ->orderByDesc('count')
            ->get()
            ->map(fn ($row) => [
                'stage_failed' => $row->stage_failed,
                'error_code' => $row->error_code,
                'count' => (int) $row->count,
            ])
            ->values()
            ->all();

        // P4: Average judge score across 3 criteria + weighted total vs threshold
        $scoredLogs = AiPlanAuditLog::where('logged_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->whereNotNull('program_quality_score')
            ->whereNotNull('judge_model')
            ->get(['program_quality_score', 'score_breakdown']);

        $threshold = (new BaselineConfigLoader())->calibratedAcceptThreshold() ?? 90.0;
        $plannerJudgeScores = $this->summarizeJudgeScores($scoredLogs, $threshold);

        // S1 & S2: Pose completed sessions in range
        $completedPoseQuery = PoseCheckSession::query()
            ->with('exercise:id,name')
            ->where('created_at', '>=', $since)
            ->where('status', 'completed')
            ->when($userId, fn ($q) => $q->where('user_id', $userId));

        $completedSessions = (clone $completedPoseQuery)
            ->get(['id', 'exercise_id', 'feedback_json']);

        $poseTopIssues = $this->aggregateTopPoseIssues($completedSessions, $exerciseId);
        $poseRepBreakdown = $this->aggregateRepBreakdownByExercise($completedSessions);

        // Exercises filter options for S1 dropdown
        $poseExercises = Exercise::query()
            ->where(function ($q) {
                $q->where('has_pose_check', true)
                    ->orWhereIn('id', PoseCheckSession::select('exercise_id')->distinct());
            })
            ->whereNull('deleted_at')
            ->orderBy('name')
            ->get(['id', 'name'])
            ->map(fn (Exercise $ex) => ['id' => $ex->id, 'name' => $ex->name])
            ->values()
            ->all();

        // S4: Video processing latency p95 by video_duration_sec bucket
        $poseProcessingLatency = $this->computePoseProcessingLatencyByDuration($since, $userId);

        return response()->json([
            'data' => [
                'range' => $range,
                'user_id' => $userId,
                'ai_exercise_plan' => $aiExercisePlan,
                'ai_pose' => $aiPose,
                'planner_failure_reasons' => $plannerFailures,
                'planner_judge_scores' => $plannerJudgeScores,
                'pose_top_issues' => $poseTopIssues,
                'pose_exercises' => $poseExercises,
                'pose_rep_breakdown_by_exercise' => $poseRepBreakdown,
                'pose_processing_latency_by_duration' => $poseProcessingLatency,
            ],
        ]);
    }

    public function plannerLogs(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'range' => 'nullable|in:7d,30d,90d',
            'user_id' => 'nullable|uuid|exists:users,id',
            'result' => 'nullable|in:LLM_OK,FALLBACK,REJECT',
            'page' => 'nullable|integer|min:1',
        ]);

        $range = (string) ($validated['range'] ?? '30d');
        $days = match ($range) {
            '7d' => 7,
            '90d' => 90,
            default => 30,
        };
        $since = now()->subDays($days - 1)->startOfDay();
        $userId = $validated['user_id'] ?? null;
        $resultFilter = $validated['result'] ?? null;
        $perPage = 20;
        $page = (int) ($validated['page'] ?? 1);

        $baseQuery = DB::table('ai_plan_audit_logs as logs')
            ->leftJoin('ai_recommendations as recs', 'logs.ai_recommendation_id', '=', 'recs.id')
            ->where('logs.logged_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('logs.user_id', $userId))
            ->select(
                'logs.request_id',
                DB::raw('MAX(logs.user_id::text) as user_id'),
                DB::raw('MAX(logs.ai_recommendation_id::text) as ai_recommendation_id'),
                DB::raw('MAX(logs.logged_at) as last_logged_at'),
                DB::raw('MAX(logs.user_level) as user_level'),
                DB::raw('MAX(logs.goal_mode) as goal_mode'),
                DB::raw('COUNT(*) as attempts_count'),
                DB::raw("MAX(CASE WHEN logs.action_taken = 'REJECT' THEN 1 ELSE 0 END) as has_reject"),
                DB::raw('MAX(recs.status) as rec_status'),
                DB::raw('MAX(recs.latency_ms) as total_latency_ms'),
                DB::raw('MAX(COALESCE(recs.prompt_tokens, 0) + COALESCE(recs.completion_tokens, 0)) as total_tokens'),
                DB::raw('MAX(logs.program_quality_score) as final_score')
            )
            ->groupBy('logs.request_id');

        if ($resultFilter === 'LLM_OK') {
            $baseQuery->havingRaw("MAX(recs.status) = 'success'");
        } elseif ($resultFilter === 'REJECT') {
            $baseQuery->havingRaw("MAX(CASE WHEN logs.action_taken = 'REJECT' THEN 1 ELSE 0 END) = 1 AND COALESCE(MAX(recs.status), '') != 'success'");
        } elseif ($resultFilter === 'FALLBACK') {
            $baseQuery->havingRaw("COALESCE(MAX(recs.status), '') != 'success' AND MAX(CASE WHEN logs.action_taken = 'REJECT' THEN 1 ELSE 0 END) = 0");
        }

        // PostgreSQL cannot cast uuid with MAX(uuid) directly without ::text; on sqlite ::text fails.
        // Use a driver-safe approach by fetching grouped rows cleanly.
        if (DB::getDriverName() !== 'pgsql') {
            return $this->plannerLogsPortable($since, $userId, $resultFilter, $page, $perPage);
        }

        $total = DB::query()->fromSub(clone $baseQuery, 'sub')->count();
        $rows = (clone $baseQuery)
            ->orderByDesc('last_logged_at')
            ->forPage($page, $perPage)
            ->get();

        $userIds = $rows->pluck('user_id')->filter()->unique()->values()->all();
        $usersById = User::whereIn('id', $userIds)->get(['id', 'name', 'email'])->keyBy('id');

        $requestIds = $rows->pluck('request_id')->all();
        $finalAttempts = AiPlanAuditLog::whereIn('request_id', $requestIds)
            ->orderByDesc('attempt_number')
            ->get(['request_id', 'attempt_number', 'action_taken', 'program_quality_score', 'error_code'])
            ->groupBy('request_id');

        $data = $rows->map(function ($row) use ($usersById, $finalAttempts) {
            $u = $row->user_id ? $usersById->get($row->user_id) : null;
            $attemptsForReq = $finalAttempts->get($row->request_id, collect());
            $lastAttempt = $attemptsForReq->first();
            $recStatus = $row->rec_status;

            $result = 'FALLBACK';
            if ($recStatus === 'success') {
                $result = 'LLM_OK';
            } elseif ($lastAttempt && $lastAttempt->action_taken === 'REJECT') {
                $result = 'REJECT';
            }

            $judgeScore = $attemptsForReq
                ->first(fn ($a) => $a->program_quality_score !== null)
                ?->program_quality_score;

            return [
                'request_id' => $row->request_id,
                'logged_at' => $row->last_logged_at ? Carbon::parse($row->last_logged_at)->toIso8601String() : null,
                'user' => $u ? ['id' => $u->id, 'name' => $u->name, 'email' => $u->email] : null,
                'user_level' => $row->user_level,
                'goal_mode' => $row->goal_mode,
                'result' => $result,
                'attempts_count' => (int) $row->attempts_count,
                'final_score' => $judgeScore !== null ? (float) $judgeScore : null,
                'latency_ms' => $row->total_latency_ms !== null ? (int) $row->total_latency_ms : null,
                'total_tokens' => (int) $row->total_tokens,
                'last_error_code' => $lastAttempt?->error_code,
            ];
        })->values()->all();

        return response()->json([
            'data' => $data,
            'meta' => [
                'page' => $page,
                'per_page' => $perPage,
                'total' => $total,
                'last_page' => max(1, (int) ceil($total / $perPage)),
            ],
        ]);
    }

    public function plannerLogDetail(string $requestId): JsonResponse
    {
        if (!preg_match('/^[0-9a-fA-F-]{36}$/', $requestId)) {
            return response()->json(['message' => 'Invalid request_id'], 422);
        }

        $attempts = AiPlanAuditLog::with(['user:id,name,email', 'recommendation'])
            ->where('request_id', $requestId)
            ->orderBy('attempt_number')
            ->orderBy('logged_at')
            ->get();

        if ($attempts->isEmpty()) {
            return response()->json(['message' => 'Planner log not found'], 404);
        }

        $first = $attempts->first();
        $last = $attempts->last();
        $recommendation = $attempts->first(fn ($a) => $a->recommendation !== null)?->recommendation;
        $user = $first->user;

        $result = 'FALLBACK';
        if ($recommendation?->status === 'success') {
            $result = 'LLM_OK';
        } elseif ($last->action_taken === 'REJECT') {
            $result = 'REJECT';
        }

        return response()->json([
            'data' => [
                'request_id' => $requestId,
                'logged_at' => $last->logged_at?->toIso8601String(),
                'user' => $user ? ['id' => $user->id, 'name' => $user->name, 'email' => $user->email] : null,
                'user_level' => $first->user_level,
                'assessment_confidence' => $first->assessment_confidence,
                'goal_mode' => $first->goal_mode,
                'prompt_version' => $first->prompt_version,
                'baseline_version' => $first->baseline_version,
                'result' => $result,
                'recommendation' => $recommendation ? [
                    'id' => $recommendation->id,
                    'status' => $recommendation->status,
                    'model_used' => $recommendation->model_used,
                    'fallback_reason' => $recommendation->fallback_reason,
                    'latency_ms' => $recommendation->latency_ms,
                    'prompt_tokens' => $recommendation->prompt_tokens,
                    'completion_tokens' => $recommendation->completion_tokens,
                    'input_context_json' => $recommendation->input_context_json,
                    'output_json' => $recommendation->output_json,
                    'created_at' => $recommendation->created_at?->toIso8601String(),
                ] : null,
                'attempts' => $attempts->map(fn (AiPlanAuditLog $a) => [
                    'id' => $a->id,
                    'attempt_number' => $a->attempt_number,
                    'logged_at' => $a->logged_at?->toIso8601String(),
                    'action_taken' => $a->action_taken,
                    'stage_failed' => $a->stage_failed,
                    'error_code' => $a->error_code,
                    'safety_status' => $a->safety_status,
                    'data_integrity_status' => $a->data_integrity_status,
                    'program_quality_score' => $a->program_quality_score,
                    'score_breakdown' => $a->score_breakdown,
                    'llm_latency_ms' => $a->llm_latency_ms,
                    'judge_latency_ms' => $a->judge_latency_ms,
                    'prompt_tokens' => $a->prompt_tokens,
                    'completion_tokens' => $a->completion_tokens,
                    'judge_model' => $a->judge_model,
                    'judge_score_json' => $a->judge_score_json,
                    'judge_rationale' => $a->judge_rationale,
                    'failed_reasons' => $a->failed_reasons ?? [],
                    'recovery_warnings' => $a->recovery_warnings ?? [],
                    'hallucinated_exercises' => $a->hallucinated_exercises ?? [],
                    'auto_substituted' => $a->auto_substituted ?? [],
                    'needs_review' => $a->needs_review ?? [],
                    'raw_response_excerpt' => $a->raw_response_excerpt,
                ])->values()->all(),
            ],
        ]);
    }

    public function poseLogs(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'range' => 'nullable|in:7d,30d,90d',
            'user_id' => 'nullable|uuid|exists:users,id',
            'status' => 'nullable|in:pending,processing,completed,failed',
            'mode' => 'nullable|in:upload,realtime',
            'page' => 'nullable|integer|min:1',
        ]);

        $range = (string) ($validated['range'] ?? '30d');
        $days = match ($range) {
            '7d' => 7,
            '90d' => 90,
            default => 30,
        };
        $since = now()->subDays($days - 1)->startOfDay();
        $perPage = 20;

        $query = PoseCheckSession::query()
            ->with(['user:id,name,email', 'exercise:id,name,muscle_group'])
            ->select([
                'id',
                'user_id',
                'exercise_id',
                'mode',
                'status',
                'rep_count',
                'score',
                'feedback_json',
                'video_duration_sec',
                'worker_version',
                'error_code',
                'error_message',
                'processing_started_at',
                'completed_at',
                'created_at',
            ])
            ->where('created_at', '>=', $since)
            ->when($validated['user_id'] ?? null, fn ($q, $uid) => $q->where('user_id', $uid))
            ->when($validated['status'] ?? null, fn ($q, $st) => $q->where('status', $st))
            ->when($validated['mode'] ?? null, fn ($q, $m) => $q->where('mode', $m))
            ->orderByDesc('created_at');

        $paginated = $query->paginate($perPage);

        $data = collect($paginated->items())->map(function (PoseCheckSession $s) {
            $issuesCount = 0;
            $reps = $s->feedback_json['rep_feedback'] ?? [];
            if (is_array($reps)) {
                foreach ($reps as $rep) {
                    $issuesCount += is_array($rep['issues'] ?? null) ? count($rep['issues']) : 0;
                }
            }

            return [
                'id' => $s->id,
                'created_at' => $s->created_at?->toIso8601String(),
                'user' => $s->user ? ['id' => $s->user->id, 'name' => $s->user->name, 'email' => $s->user->email] : null,
                'exercise' => $s->exercise ? ['id' => $s->exercise->id, 'name' => $s->exercise->name] : null,
                'mode' => $s->mode,
                'status' => $s->status,
                'rep_count' => $s->rep_count,
                'score' => $s->score,
                'issues_count' => $issuesCount,
                'error_code' => $s->error_code,
            ];
        })->values()->all();

        return response()->json([
            'data' => $data,
            'meta' => [
                'page' => $paginated->currentPage(),
                'per_page' => $paginated->perPage(),
                'total' => $paginated->total(),
                'last_page' => $paginated->lastPage(),
            ],
        ]);
    }

    public function poseLogDetail(string $id): JsonResponse
    {
        if (!preg_match('/^[0-9a-fA-F-]{36}$/', $id)) {
            return response()->json(['message' => 'Invalid session id'], 422);
        }

        // Explicitly omit video_path and hash for user privacy/security.
        $session = PoseCheckSession::query()
            ->with(['user:id,name,email', 'exercise:id,name,muscle_group'])
            ->select([
                'id',
                'user_id',
                'exercise_id',
                'mode',
                'mime',
                'size',
                'video_duration_sec',
                'status',
                'rep_count',
                'score',
                'feedback_json',
                'worker_version',
                'error_code',
                'error_message',
                'processing_started_at',
                'completed_at',
                'created_at',
            ])
            ->find($id);

        if (!$session) {
            return response()->json(['message' => 'Pose check session not found'], 404);
        }

        $processingSec = null;
        if ($session->processing_started_at && $session->completed_at) {
            $processingSec = round($session->processing_started_at->diffInMilliseconds($session->completed_at) / 1000, 2);
        }

        return response()->json([
            'data' => [
                'id' => $session->id,
                'created_at' => $session->created_at?->toIso8601String(),
                'user' => $session->user ? [
                    'id' => $session->user->id,
                    'name' => $session->user->name,
                    'email' => $session->user->email,
                ] : null,
                'exercise' => $session->exercise ? [
                    'id' => $session->exercise->id,
                    'name' => $session->exercise->name,
                    'muscle_group' => $session->exercise->muscle_group,
                ] : null,
                'mode' => $session->mode,
                'status' => $session->status,
                'video_duration_sec' => $session->video_duration_sec,
                'worker_version' => $session->worker_version,
                'processing_duration_sec' => $processingSec,
                'rep_count' => $session->rep_count,
                'score' => $session->score,
                'feedback_json' => $session->feedback_json,
                'error_code' => $session->error_code,
                'error_message' => $session->error_message,
            ],
        ]);
    }

    /**
     * @return array{p50: int, p95: int}
     */
    private function computeLatencyPercentiles(Carbon $since, ?string $userId): array
    {
        if (DB::getDriverName() === 'pgsql') {
            $row = DB::table('ai_recommendations')
                ->where('type', 'exercise_plan')
                ->where('created_at', '>=', $since)
                ->when($userId, fn ($q) => $q->where('user_id', $userId))
                ->selectRaw('percentile_cont(0.5) within group (order by latency_ms) as p50, percentile_cont(0.95) within group (order by latency_ms) as p95')
                ->first();

            return [
                'p50' => $row && $row->p50 !== null ? (int) round((float) $row->p50) : 0,
                'p95' => $row && $row->p95 !== null ? (int) round((float) $row->p95) : 0,
            ];
        }

        // ponytail: SQLite/non-pgsql percentile fallback using in-memory sort; upgrade by running on PostgreSQL percentile_cont
        $latencies = AiRecommendation::where('type', 'exercise_plan')
            ->where('created_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->orderBy('latency_ms')
            ->pluck('latency_ms')
            ->map(fn ($v) => (float) $v)
            ->all();

        return [
            'p50' => (int) round($this->phpPercentile($latencies, 0.50)),
            'p95' => (int) round($this->phpPercentile($latencies, 0.95)),
        ];
    }

    /**
     * @param Collection<int, AiPlanAuditLog> $logs
     * @return array<string, mixed>
     */
    private function summarizeJudgeScores(Collection $logs, float $threshold): array
    {
        $criteria = [
            'volume_and_track_alignment',
            'structure_and_sub_muscle_coverage',
            'recovery_and_time',
        ];
        $sums = array_fill_keys($criteria, 0.0);
        $counts = array_fill_keys($criteria, 0);
        $totalSum = 0.0;
        $totalCount = 0;

        foreach ($logs as $log) {
            if ($log->program_quality_score !== null) {
                $totalSum += (float) $log->program_quality_score;
                $totalCount++;
            }
            $bd = is_array($log->score_breakdown) ? $log->score_breakdown : [];
            foreach ($criteria as $key) {
                if (isset($bd[$key]) && is_numeric($bd[$key])) {
                    $sums[$key] += (float) $bd[$key];
                    $counts[$key]++;
                }
            }
        }

        $averages = [];
        foreach ($criteria as $key) {
            $averages[$key] = $counts[$key] > 0 ? round($sums[$key] / $counts[$key], 1) : 0.0;
        }

        return [
            'sample_count' => $totalCount,
            'threshold' => $threshold,
            'avg_total_score' => $totalCount > 0 ? round($totalSum / $totalCount, 1) : 0.0,
            'criteria' => $averages,
        ];
    }

    /**
     * @param Collection<int, PoseCheckSession> $sessions
     * @return list<array{issue_code: string, count: int}>
     */
    private function aggregateTopPoseIssues(Collection $sessions, ?string $exerciseId): array
    {
        // ponytail: Aggregating feedback_json issues in PHP over filtered completed sessions (O(N) in range); upgrade to PostgreSQL jsonb_array_elements if sessions in range exceed ~10k
        $counts = [];
        foreach ($sessions as $s) {
            if ($exerciseId !== null && $s->exercise_id !== $exerciseId) {
                continue;
            }
            $reps = $s->feedback_json['rep_feedback'] ?? [];
            if (!is_array($reps)) {
                continue;
            }
            foreach ($reps as $rep) {
                $issues = $rep['issues'] ?? [];
                if (!is_array($issues)) {
                    continue;
                }
                foreach ($issues as $issue) {
                    $code = $issue['issue_code'] ?? null;
                    if (is_string($code) && $code !== '') {
                        $counts[$code] = ($counts[$code] ?? 0) + 1;
                    }
                }
            }
        }

        arsort($counts);

        return collect(array_slice($counts, 0, 10, true))
            ->map(fn (int $count, string $code) => ['issue_code' => $code, 'count' => $count])
            ->values()
            ->all();
    }

    /**
     * @param Collection<int, PoseCheckSession> $sessions
     * @return list<array<string, mixed>>
     */
    private function aggregateRepBreakdownByExercise(Collection $sessions): array
    {
        $byExercise = [];
        foreach ($sessions as $s) {
            $exId = (string) $s->exercise_id;
            $exName = $s->exercise?->name ?? 'Unknown';
            if (!isset($byExercise[$exId])) {
                $byExercise[$exId] = [
                    'exercise_id' => $exId,
                    'exercise_name' => $exName,
                    'good_reps' => 0,
                    'bad_form_reps' => 0,
                    'no_reps' => 0,
                    'total_reps' => 0,
                ];
            }
            $reps = $s->feedback_json['rep_feedback'] ?? [];
            if (!is_array($reps)) {
                continue;
            }
            foreach ($reps as $rep) {
                $status = strtoupper((string) ($rep['status'] ?? ''));
                if ($status === 'GOOD_REP') {
                    $byExercise[$exId]['good_reps']++;
                    $byExercise[$exId]['total_reps']++;
                } elseif ($status === 'BAD_FORM') {
                    $byExercise[$exId]['bad_form_reps']++;
                    $byExercise[$exId]['total_reps']++;
                } elseif ($status === 'NO_REP') {
                    $byExercise[$exId]['no_reps']++;
                    $byExercise[$exId]['total_reps']++;
                }
            }
        }

        return collect($byExercise)
            ->filter(fn (array $row) => $row['total_reps'] > 0)
            ->sortByDesc('total_reps')
            ->values()
            ->all();
    }

    /**
     * @return list<array{bucket: string, count: int, p95_sec: float}>
     */
    private function computePoseProcessingLatencyByDuration(Carbon $since, ?string $userId): array
    {
        $buckets = ['<15s', '15-30s', '30-60s', '>60s'];

        if (DB::getDriverName() === 'pgsql') {
            $bucketSql = "CASE
                WHEN video_duration_sec < 15 THEN '<15s'
                WHEN video_duration_sec <= 30 THEN '15-30s'
                WHEN video_duration_sec <= 60 THEN '30-60s'
                ELSE '>60s'
            END";
            $rows = DB::table('pose_check_sessions')
                ->where('created_at', '>=', $since)
                ->where('mode', 'upload')
                ->where('status', 'completed')
                ->whereNotNull('processing_started_at')
                ->whereNotNull('completed_at')
                ->whereNotNull('video_duration_sec')
                ->when($userId, fn ($q) => $q->where('user_id', $userId))
                ->selectRaw("{$bucketSql} as bucket, COUNT(*) as count, percentile_cont(0.95) within group (order by EXTRACT(EPOCH FROM (completed_at - processing_started_at))) as p95_sec")
                ->groupByRaw($bucketSql)
                ->get()
                ->keyBy('bucket');

            return array_map(fn (string $b) => [
                'bucket' => $b,
                'count' => isset($rows[$b]) ? (int) $rows[$b]->count : 0,
                'p95_sec' => isset($rows[$b]) && $rows[$b]->p95_sec !== null ? round((float) $rows[$b]->p95_sec, 2) : 0.0,
            ], $buckets);
        }

        // ponytail: SQLite/non-pgsql percentile fallback for S4 chart
        $sessions = PoseCheckSession::query()
            ->where('created_at', '>=', $since)
            ->where('mode', 'upload')
            ->where('status', 'completed')
            ->whereNotNull('processing_started_at')
            ->whereNotNull('completed_at')
            ->whereNotNull('video_duration_sec')
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->get(['video_duration_sec', 'processing_started_at', 'completed_at']);

        $grouped = array_fill_keys($buckets, []);
        foreach ($sessions as $s) {
            $dur = (float) $s->video_duration_sec;
            $b = $dur < 15 ? '<15s' : ($dur <= 30 ? '15-30s' : ($dur <= 60 ? '30-60s' : '>60s'));
            $procSec = max(0.0, $s->processing_started_at->diffInMilliseconds($s->completed_at) / 1000.0);
            $grouped[$b][] = $procSec;
        }

        return array_map(function (string $b) use ($grouped) {
            $vals = $grouped[$b];
            sort($vals);
            return [
                'bucket' => $b,
                'count' => count($vals),
                'p95_sec' => round($this->phpPercentile($vals, 0.95), 2),
            ];
        }, $buckets);
    }

    /**
     * @param list<float> $sortedAsc
     */
    private function phpPercentile(array $sortedAsc, float $p): float
    {
        $n = count($sortedAsc);
        if ($n === 0) {
            return 0.0;
        }
        $idx = (int) ceil($p * $n) - 1;
        $idx = max(0, min($n - 1, $idx));

        return (float) $sortedAsc[$idx];
    }

    private function plannerLogsPortable(
        Carbon $since,
        ?string $userId,
        ?string $resultFilter,
        int $page,
        int $perPage
    ): JsonResponse {
        // ponytail: Portable PHP grouping fallback when not running on PostgreSQL
        $all = AiPlanAuditLog::with(['user:id,name,email', 'recommendation:id,status,latency_ms,prompt_tokens,completion_tokens'])
            ->where('logged_at', '>=', $since)
            ->when($userId, fn ($q) => $q->where('user_id', $userId))
            ->orderBy('attempt_number')
            ->orderBy('logged_at')
            ->get();

        $grouped = $all->groupBy('request_id')->map(function (Collection $logs, string $reqId) {
            $first = $logs->first();
            $last = $logs->last();
            $rec = $logs->first(fn ($a) => $a->recommendation !== null)?->recommendation;
            $u = $first->user;

            $result = 'FALLBACK';
            if ($rec?->status === 'success') {
                $result = 'LLM_OK';
            } elseif ($last->action_taken === 'REJECT') {
                $result = 'REJECT';
            }

            $judgeScore = $logs->reverse()->first(fn ($a) => $a->program_quality_score !== null)?->program_quality_score;

            return [
                'request_id' => $reqId,
                'logged_at' => $last->logged_at?->toIso8601String(),
                'user' => $u ? ['id' => $u->id, 'name' => $u->name, 'email' => $u->email] : null,
                'user_level' => $first->user_level,
                'goal_mode' => $first->goal_mode,
                'result' => $result,
                'attempts_count' => $logs->count(),
                'final_score' => $judgeScore !== null ? (float) $judgeScore : null,
                'latency_ms' => $rec?->latency_ms,
                'total_tokens' => ($rec?->prompt_tokens ?? 0) + ($rec?->completion_tokens ?? 0),
                'last_error_code' => $last->error_code,
            ];
        })->when($resultFilter, fn (Collection $c, string $res) => $c->where('result', $res))
            ->sortByDesc('logged_at')
            ->values();

        $total = $grouped->count();
        $slice = $grouped->forPage($page, $perPage)->values()->all();

        return response()->json([
            'data' => $slice,
            'meta' => [
                'page' => $page,
                'per_page' => $perPage,
                'total' => $total,
                'last_page' => max(1, (int) ceil($total / $perPage)),
            ],
        ]);
    }
}
