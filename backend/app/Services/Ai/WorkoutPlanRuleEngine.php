<?php

declare(strict_types=1);

namespace App\Services\Ai;

use App\Models\User;
use App\Services\Ai\Baseline\BaselineConfigLoader;
use App\Services\Ai\Baseline\VerifiedFallbackTemplateProvider;
use App\Services\Ai\Baseline\VolumeAndTimeCalculator;

class WorkoutPlanRuleEngine
{
    private VerifiedFallbackTemplateProvider $provider;

    public function __construct(?VerifiedFallbackTemplateProvider $provider = null)
    {
        if ($provider !== null) {
            $this->provider = $provider;
        } else {
            $config = new BaselineConfigLoader();
            $this->provider = new VerifiedFallbackTemplateProvider($config, new VolumeAndTimeCalculator($config));
        }
    }

    /**
     * Generate a verified 7-day fallback workout plan respecting Baseline v2 safety constraints.
     */
    public function generatePlan(User $user, array $options = []): array
    {
        $equipmentOpt = $options['equipment'] ?? 'all';
        $availableEquipment = is_array($options['available_equipment'] ?? null)
            ? $options['available_equipment']
            : self::expandEquipment($equipmentOpt);

        $rawInjuries = $options['injury_exclusions'] ?? $options['injuries'] ?? [];
        $injuryExclusions = self::normalizeInjuries((array) $rawInjuries);

        $context = [
            'goal' => $options['goal'] ?? $user->goal ?? 'gain_muscle',
            'goal_mode' => $options['goal_mode'] ?? 'hybrid',
            'user_level' => $options['experience'] ?? 'intermediate',
            'days_per_week' => (int) ($options['days_per_week'] ?? 4),
            'split_type' => $options['split_type'] ?? 'auto',
            'duration_minutes' => (int) ($options['duration_minutes'] ?? 60),
            'hard_session_time_limit_min' => (int) ($options['hard_session_time_limit_min'] ?? $options['duration_minutes'] ?? 60),
            'available_equipment' => $availableEquipment,
            'injury_exclusions' => $injuryExclusions,
            'target_days' => $options['target_days'] ?? null,
        ];

        return $this->provider->generate($user, $context);
    }

    public function recommendSplit(string $experience, int $daysCount, string $goal): string
    {
        return $this->provider->recommendSplit($experience, $daysCount, $goal);
    }

    /**
     * @return list<string>
     */
    public static function expandEquipment(mixed $equipment): array
    {
        if (is_array($equipment)) {
            return array_values($equipment);
        }

        $eq = strtolower(trim((string) $equipment));

        return match ($eq) {
            'bodyweight', 'body_weight' => ['body_weight'],
            'dumbbell' => ['dumbbell', 'body_weight'],
            default => ['all'],
        };
    }

    /**
     * @param list<mixed> $injuries
     * @return list<string>
     */
    public static function normalizeInjuries(array $injuries): array
    {
        $mapped = [];
        foreach ($injuries as $raw) {
            $key = strtolower(trim((string) $raw));
            $tag = match ($key) {
                'knee' => 'knee_pain',
                'lower_back', 'back' => 'lower_back_pain',
                'shoulder' => 'shoulder_impingement',
                'elbow' => 'elbow_tendinitis',
                'wrist' => 'wrist_pain',
                default => $key,
            };
            if ($tag !== '') {
                $mapped[] = $tag;
            }
        }

        return array_values(array_unique($mapped));
    }
}
