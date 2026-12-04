<?php

declare(strict_types=1);

namespace App\Services\Ai\Baseline;

use App\Models\User;
use App\Models\WorkoutLog;

class TrainingLevelAssessor
{
    /**
     * Assess user training level and confidence without relying on training_months alone.
     *
     * @param array<string, mixed> $options
     * @return array{
     *     user_level: string,
     *     assessment_confidence: string,
     *     inputs: array<string, mixed>
     * }
     */
    public function assess(User $user, array $options = []): array
    {
        $prefs = is_array($user->workout_preferences) ? $user->workout_preferences : [];
        $stored = is_array($prefs['training_level_assessment'] ?? null)
            ? $prefs['training_level_assessment']
            : [];
        $override = is_array($options['training_level_assessment'] ?? null)
            ? $options['training_level_assessment']
            : [];

        $assessment = array_merge($stored, $override);
        $confidence = $this->resolveAssessmentConfidence($user);

        $scoreParts = [];

        if (isset($assessment['training_months']) && is_numeric($assessment['training_months'])) {
            $months = (int) $assessment['training_months'];
            $scoreParts[] = $months < 6 ? 0.0 : ($months < 24 ? 1.0 : 2.0);
        }

        if (isset($assessment['weekly_consistency']) && is_numeric($assessment['weekly_consistency'])) {
            $days = (int) $assessment['weekly_consistency'];
            $scoreParts[] = $days < 2 ? 0.0 : ($days < 4 ? 1.0 : 2.0);
        }

        if (isset($assessment['movement_competency'])) {
            $scoreParts[] = match (strtolower(trim((string) $assessment['movement_competency']))) {
                'high', 'advanced' => 2.0,
                'moderate', 'intermediate' => 1.0,
                default => 0.0,
            };
        }

        if (isset($assessment['progression_history'])) {
            $scoreParts[] = match (strtolower(trim((string) $assessment['progression_history']))) {
                'intermediate', 'advanced', 'double_progression', 'periodized' => 2.0,
                'linear', 'some' => 1.0,
                default => 0.0,
            };
        }

        if (isset($assessment['rir_familiarity'])) {
            $scoreParts[] = match (strtolower(trim((string) $assessment['rir_familiarity']))) {
                'high', 'accurate' => 2.0,
                'moderate', 'familiar' => 1.0,
                default => 0.0,
            };
        }

        if ($scoreParts !== []) {
            $avg = array_sum($scoreParts) / count($scoreParts);
            $userLevel = $avg < 0.75 ? 'beginner' : ($avg < 1.5 ? 'intermediate' : 'advanced');
        } else {
            $legacyExp = strtolower(trim((string) ($options['experience'] ?? $prefs['experience'] ?? 'intermediate')));
            $userLevel = match ($legacyExp) {
                'beginner', 'some_experience' => 'beginner',
                'advanced' => 'advanced',
                default => 'intermediate',
            };
        }

        return [
            'user_level' => $userLevel,
            'assessment_confidence' => $confidence,
            'inputs' => $assessment,
        ];
    }

    private function resolveAssessmentConfidence(User $user): string
    {
        try {
            if (!$user->exists || empty($user->id)) {
                return 'low_self_reported';
            }

            $completedRecent = WorkoutLog::query()
                ->where('user_id', $user->id)
                ->whereNotNull('completed_at')
                ->where('completed_at', '>=', now()->subDays(90))
                ->count();

            if ($completedRecent >= 12) {
                return 'high_verified_history';
            }
            if ($completedRecent >= 3) {
                return 'medium_partial_history';
            }
        } catch (\Throwable) {
            return 'low_self_reported';
        }

        return 'low_self_reported';
    }
}
