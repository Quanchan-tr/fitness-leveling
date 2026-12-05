<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Jobs\GenerateWorkoutPlanJob;
use App\Models\AiRecommendation;
use App\Services\Ai\AiOrchestrationService;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;

class AiController extends Controller
{
    public function __construct(
        private readonly AiOrchestrationService $aiService
    ) {}

    public function exercisePlan(Request $request): JsonResponse
    {
        $validated = $this->validateExercisePlanRequest($request);
        $idempotencyKey = $request->header('Idempotency-Key');
        $plan = $this->aiService->generateWorkoutPlan($request->user(), $validated, $idempotencyKey);

        return response()->json([
            'data' => $plan,
        ]);
    }

    public function startExercisePlanAsync(Request $request): JsonResponse
    {
        $validated = $this->validateExercisePlanRequest($request);
        $user = $request->user();
        $idempotencyKey = $request->header('Idempotency-Key');

        // Re-use active in-flight job created within 4 minutes to prevent duplicate generation.
        $inFlight = AiRecommendation::where('user_id', $user->id)
            ->where('type', 'exercise_plan')
            ->where('status', 'processing')
            ->where('created_at', '>=', now()->subMinutes(4))
            ->latest('created_at')
            ->first();

        if ($inFlight) {
            return response()->json([
                'data' => $this->serializePlanJob($inFlight),
            ], 202);
        }

        $rec = AiRecommendation::create([
            'user_id' => $user->id,
            'type' => 'exercise_plan',
            'input_context_json' => $validated,
            'output_json' => [],
            'model_used' => 'pending',
            'latency_ms' => 0,
            'status' => 'processing',
            'idempotency_key' => $idempotencyKey,
        ]);

        GenerateWorkoutPlanJob::dispatch($rec->id, $user->id, $validated, $idempotencyKey);

        $rec->refresh();
        $statusCode = $rec->status === 'processing' ? 202 : 200;

        return response()->json([
            'data' => $this->serializePlanJob($rec),
        ], $statusCode);
    }

    public function latestExercisePlan(Request $request): JsonResponse
    {
        $rec = AiRecommendation::where('user_id', $request->user()->id)
            ->where('type', 'exercise_plan')
            ->where('created_at', '>=', now()->subHours(24))
            ->latest('created_at')
            ->first();

        if (!$rec) {
            return response()->json(['data' => null]);
        }

        // Expire stalled background jobs after 4 minutes so UI never spins forever.
        if ($rec->status === 'processing' && $rec->created_at && $rec->created_at->lt(now()->subMinutes(4))) {
            $rec->update([
                'status' => 'failed',
                'fallback_reason' => 'Quá thời gian xử lý trên máy chủ. Vui lòng thử lại.',
            ]);
            $rec->refresh();
        }

        return response()->json([
            'data' => $this->serializePlanJob($rec),
        ]);
    }

    /**
     * @return array<string, mixed>
     */
    private function validateExercisePlanRequest(Request $request): array
    {
        return $request->validate([
            'auto_save' => 'sometimes|boolean',
            'goal' => 'sometimes|string|max:50',
            'goal_mode' => 'sometimes|string|in:hypertrophy,strength,hybrid',
            'experience' => 'sometimes|string|in:beginner,some_experience,intermediate,advanced',
            'days_per_week' => 'sometimes|integer|min:1|max:7',
            'duration_minutes' => 'sometimes|integer|min:15|max:180',
            'hard_session_time_limit_min' => 'sometimes|integer|min:15|max:180',
            'equipment' => 'sometimes|string|max:50',
            'available_equipment' => 'sometimes|nullable|array|max:15',
            'available_equipment.*' => 'string|max:50',
            'split_type' => 'sometimes|string|max:50',
            'focus_muscles' => 'sometimes|nullable|array|max:10',
            'focus_muscles.*' => 'string|max:50',
            'injuries' => 'sometimes|nullable|array|max:10',
            'injuries.*' => 'string|max:50',
            'injury_exclusions' => 'sometimes|nullable|array|max:15',
            'injury_exclusions.*' => 'string|max:50',
            'target_days' => 'sometimes|nullable|array|max:7',
            'target_days.*' => 'string|max:30',
            'training_level_assessment' => 'sometimes|nullable|array',
            'training_level_assessment.training_months' => 'sometimes|integer|min:0|max:600',
            'training_level_assessment.weekly_consistency' => 'sometimes|integer|min:0|max:7',
            'training_level_assessment.movement_competency' => 'sometimes|string|in:low,moderate,high,beginner,intermediate,advanced',
            'training_level_assessment.progression_history' => 'sometimes|string|in:none,linear,some,intermediate,advanced,double_progression,periodized',
            'training_level_assessment.rir_familiarity' => 'sometimes|string|in:low,moderate,high,familiar,accurate',
        ]);
    }

    /**
     * @return array<string, mixed>
     */
    private function serializePlanJob(AiRecommendation $rec): array
    {
        $isFinished = in_array($rec->status, ['success', 'fallback_used'], true);

        return [
            'job_id' => $rec->id,
            'status' => $rec->status,
            'plan' => $isFinished ? ($rec->output_json ?: null) : null,
            'fallback_reason' => $rec->fallback_reason,
            'created_at' => $rec->created_at?->toIso8601String(),
            'updated_at' => $rec->updated_at?->toIso8601String(),
        ];
    }
}
