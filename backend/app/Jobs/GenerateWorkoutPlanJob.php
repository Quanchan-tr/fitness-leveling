<?php

declare(strict_types=1);

namespace App\Jobs;

use App\Models\AiRecommendation;
use App\Models\User;
use App\Services\Ai\AiOrchestrationService;
use Illuminate\Bus\Queueable;
use Illuminate\Contracts\Queue\ShouldQueue;
use Illuminate\Foundation\Bus\Dispatchable;
use Illuminate\Queue\InteractsWithQueue;
use Illuminate\Queue\SerializesModels;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Str;
use Throwable;

class GenerateWorkoutPlanJob implements ShouldQueue
{
    use Dispatchable, InteractsWithQueue, Queueable, SerializesModels;

    public int $tries = 1;
    public int $timeout = 150;

    /**
     * @param array<string, mixed> $options
     */
    public function __construct(
        public readonly string $recommendationId,
        public readonly string $userId,
        public readonly array $options,
        public readonly ?string $idempotencyKey = null
    ) {}

    public function handle(AiOrchestrationService $aiService): void
    {
        $user = User::find($this->userId);
        if (!$user) {
            AiRecommendation::where('id', $this->recommendationId)
                ->where('status', 'processing')
                ->update([
                    'status' => 'failed',
                    'fallback_reason' => 'User account not found.',
                ]);
            return;
        }

        $aiService->generateWorkoutPlan(
            user: $user,
            options: $this->options,
            idempotencyKey: $this->idempotencyKey,
            existingRecommendationId: $this->recommendationId
        );
    }

    public function failed(Throwable $e): void
    {
        Log::error('GenerateWorkoutPlanJob failed', [
            'recommendation_id' => $this->recommendationId,
            'user_id' => $this->userId,
            'error' => $e->getMessage(),
        ]);

        AiRecommendation::where('id', $this->recommendationId)
            ->where('status', 'processing')
            ->update([
                'status' => 'failed',
                'fallback_reason' => Str::limit(trim($e->getMessage()) ?: 'Background job failed.', 200),
            ]);
    }
}
