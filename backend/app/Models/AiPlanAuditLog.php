<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Concerns\HasUuids;
use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

class AiPlanAuditLog extends Model
{
    use HasFactory, HasUuids;

    protected $fillable = [
        'request_id',
        'user_id',
        'ai_recommendation_id',
        'logged_at',
        'user_level',
        'assessment_confidence',
        'goal_mode',
        'prompt_version',
        'baseline_version',
        'attempt_number',
        'safety_status',
        'data_integrity_status',
        'program_quality_score',
        'score_breakdown',
        'action_taken',
        'failed_reasons',
        'recovery_warnings',
        'hallucinated_exercises',
        'auto_substituted',
        'needs_review',
    ];

    protected $casts = [
        'logged_at' => 'datetime',
        'attempt_number' => 'integer',
        'program_quality_score' => 'float',
        'score_breakdown' => 'array',
        'failed_reasons' => 'array',
        'recovery_warnings' => 'array',
        'hallucinated_exercises' => 'array',
        'auto_substituted' => 'array',
        'needs_review' => 'array',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public function recommendation(): BelongsTo
    {
        return $this->belongsTo(AiRecommendation::class, 'ai_recommendation_id');
    }

    /**
     * Persist an audit record directly from WorkoutPlanValidator::validate() output.
     *
     * @param array<string, mixed> $result
     */
    public static function fromValidationResult(
        array $result,
        ?string $userId = null,
        ?string $recommendationId = null
    ): self {
        return self::create([
            'request_id' => (string) $result['request_id'],
            'user_id' => $userId,
            'ai_recommendation_id' => $recommendationId,
            'logged_at' => $result['timestamp'] ?? now(),
            'user_level' => (string) ($result['user_level'] ?? 'intermediate'),
            'assessment_confidence' => (string) ($result['assessment_confidence'] ?? 'low_self_reported'),
            'goal_mode' => (string) ($result['goal_mode'] ?? 'hybrid'),
            'prompt_version' => (string) ($result['prompt_version'] ?? 'v2.0.1'),
            'baseline_version' => (string) ($result['baseline_version'] ?? '2.0.1-ready-for-testing'),
            'attempt_number' => (int) ($result['attempt_number'] ?? 1),
            'safety_status' => (string) $result['safety_status'],
            'data_integrity_status' => (string) $result['data_integrity_status'],
            'program_quality_score' => $result['program_quality_score'] ?? null,
            'score_breakdown' => $result['score_breakdown'] ?? null,
            'action_taken' => (string) $result['action_taken'],
            'failed_reasons' => $result['failed_reasons'] ?? [],
            'recovery_warnings' => $result['recovery_warnings'] ?? [],
            'hallucinated_exercises' => $result['hallucinated_exercises'] ?? [],
            'auto_substituted' => $result['auto_substituted'] ?? [],
            'needs_review' => $result['needs_review'] ?? [],
        ]);
    }
}
