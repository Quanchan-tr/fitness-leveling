<?php

declare(strict_types=1);

namespace App\Services\Ai\Baseline;

class VolumeAndTimeCalculator
{
    public function __construct(
        private readonly BaselineConfigLoader $config
    ) {}

    /**
     * Calculate estimated session duration in seconds using per-exercise H1 defaults.
     *
     * @param list<array<string, mixed>> $sessionExercises
     * @param array<string, array<string, mixed>> $resolvedCatalogMap keyed by exercise_id
     * @return array{total_seconds: int, total_minutes: float, per_exercise_seconds: list<array<string, mixed>>}
     */
    public function calculateSessionTime(array $sessionExercises, array $resolvedCatalogMap): array
    {
        if ($sessionExercises === []) {
            return [
                'total_seconds' => 0,
                'total_minutes' => 0.0,
                'per_exercise_seconds' => [],
            ];
        }

        $defaults = $this->config->estimatedTimeDefaults();
        $warmupSeconds = (int) ($defaults['warmup_seconds'] ?? 600);
        $setDuration = (int) ($defaults['working_set_duration_seconds'] ?? 45);
        $transitionSeconds = (int) ($defaults['transition_seconds_per_exercise'] ?? 90);
        $restDefaults = (array) ($defaults['default_rest_seconds_by_type'] ?? [
            'heavy_compound_strength' => 180,
            'moderate_compound_hypertrophy' => 120,
            'isolation' => 60,
        ]);

        $workAndRestTotal = 0;
        $perExercise = [];

        foreach ($sessionExercises as $idx => $item) {
            $sets = (int) ($item['sets'] ?? 0);
            $exId = (string) ($item['resolved_exercise_id'] ?? $item['exercise_id'] ?? '');
            $catalogItem = $exId !== '' ? ($resolvedCatalogMap[$exId] ?? null) : null;

            $restSeconds = isset($item['rest_seconds']) && is_numeric($item['rest_seconds'])
                ? (int) $item['rest_seconds']
                : $this->resolveDefaultRestSeconds($item, $catalogItem, $restDefaults);

            $duration = $sets * ($setDuration + $restSeconds);
            $workAndRestTotal += $duration;

            $perExercise[] = [
                'index' => $idx,
                'exercise_id' => $exId !== '' ? $exId : null,
                'sets' => $sets,
                'rest_seconds' => $restSeconds,
                'duration_seconds' => $duration,
            ];
        }

        $totalSeconds = $warmupSeconds + $workAndRestTotal + (count($sessionExercises) * $transitionSeconds);

        return [
            'total_seconds' => $totalSeconds,
            'total_minutes' => round($totalSeconds / 60.0, 2),
            'per_exercise_seconds' => $perExercise,
        ];
    }

    /**
     * Aggregate direct and indirect weekly sets without conversion multipliers.
     *
     * @param list<array<string, mixed>> $sessions
     * @param array<string, array<string, mixed>> $resolvedCatalogMap
     * @return array<string, mixed>
     */
    public function calculateWeeklyVolume(array $sessions, array $resolvedCatalogMap): array
    {
        $directSets = [];
        $indirectSets = [];
        $perSessionDirect = [];
        $sessionDays = [];
        $subMusclesByPrimary = [];

        $aliases = (array) ($this->config->canonicalMuscleTaxonomy()['muscle_aliases'] ?? []);

        foreach ($sessions as $sIdx => $session) {
            $dayNumber = (int) ($session['day'] ?? ($sIdx + 1));
            $sessionDirect = [];
            $sessionDayStats = [];

            foreach ((array) ($session['exercises'] ?? []) as $item) {
                $sets = (int) ($item['sets'] ?? 0);
                $rir = isset($item['target_rir']) && is_numeric($item['target_rir'])
                    ? (float) $item['target_rir']
                    : 2.0;

                $exId = (string) ($item['resolved_exercise_id'] ?? $item['exercise_id'] ?? '');
                $catalogItem = $exId !== '' ? ($resolvedCatalogMap[$exId] ?? null) : null;

                if (isset($item['muscle_contribution_override']) && is_array($item['muscle_contribution_override'])) {
                    foreach ($item['muscle_contribution_override'] as $entry) {
                        $muscle = $this->canonicalizeMuscle((string) ($entry['muscle'] ?? ''), $aliases);
                        $type = strtolower(trim((string) ($entry['contribution_type'] ?? '')));
                        $entrySets = (int) ($entry['sets'] ?? $sets);

                        if ($muscle === '') {
                            continue;
                        }

                        if ($type === 'direct') {
                            $directSets[$muscle] = ($directSets[$muscle] ?? 0) + $entrySets;
                            $sessionDirect[$muscle] = ($sessionDirect[$muscle] ?? 0) + $entrySets;
                            $this->recordDayMuscleStats($sessionDayStats, $muscle, $entrySets, $rir);
                        } elseif ($type === 'indirect') {
                            $indirectSets[$muscle] = ($indirectSets[$muscle] ?? 0) + $entrySets;
                        }
                    }
                    continue;
                }

                if ($catalogItem === null) {
                    continue;
                }

                $primaries = array_map(
                    fn ($m) => $this->canonicalizeMuscle((string) $m, $aliases),
                    (array) ($catalogItem['primary_muscles'] ?? [])
                );
                $secondaries = array_map(
                    fn ($m) => $this->canonicalizeMuscle((string) $m, $aliases),
                    (array) ($catalogItem['secondary_muscles'] ?? [])
                );

                foreach ($primaries as $muscle) {
                    if ($muscle === '') {
                        continue;
                    }
                    $directSets[$muscle] = ($directSets[$muscle] ?? 0) + $sets;
                    $sessionDirect[$muscle] = ($sessionDirect[$muscle] ?? 0) + $sets;
                    $this->recordDayMuscleStats($sessionDayStats, $muscle, $sets, $rir);

                    foreach ((array) ($catalogItem['sub_muscle_targets'] ?? []) as $sub) {
                        $subStr = trim((string) $sub);
                        if ($subStr !== '') {
                            $subMusclesByPrimary[$muscle][$subStr] = true;
                        }
                    }
                }

                foreach ($secondaries as $muscle) {
                    if ($muscle === '') {
                        continue;
                    }
                    $indirectSets[$muscle] = ($indirectSets[$muscle] ?? 0) + $sets;
                }
            }

            $perSessionDirect[$sIdx] = $sessionDirect;
            $sessionDays[] = [
                'day' => $dayNumber,
                'muscles' => $sessionDayStats,
            ];
        }

        $subMuscleList = [];
        foreach ($subMusclesByPrimary as $muscle => $setMap) {
            $subMuscleList[$muscle] = array_keys($setMap);
        }

        $warningConfig = $this->config->get('volume_accounting.accumulated_load_warning', []);
        $warningGroups = (array) ($warningConfig['apply_to_muscle_groups'] ?? ['front_delts', 'biceps', 'triceps']);
        $warningLandmarks = $this->config->warningLandmarks();
        $accumulatedWarnings = [];

        foreach ($warningGroups as $muscle) {
            $landmark = $warningLandmarks[$muscle] ?? null;
            if (!is_numeric($landmark)) {
                continue;
            }
            $landmarkInt = (int) $landmark;
            $direct = $directSets[$muscle] ?? 0;
            $indirect = $indirectSets[$muscle] ?? 0;
            $total = $direct + $indirect;

            if ($total > $landmarkInt) {
                $accumulatedWarnings[] = [
                    'muscle' => $muscle,
                    'direct' => $direct,
                    'indirect' => $indirect,
                    'total' => $total,
                    'landmark' => $landmarkInt,
                    'message' => "RECOVERY_WARNING: {$muscle} direct ({$direct}) + indirect ({$indirect}) = {$total} exceeds warning landmark ({$landmarkInt})",
                ];
            }
        }

        return [
            'direct_sets' => $directSets,
            'indirect_sets' => $indirectSets,
            'per_session_direct_sets' => $perSessionDirect,
            'session_muscles_by_day' => $sessionDays,
            'sub_muscles_by_primary' => $subMuscleList,
            'accumulated_load_warnings' => $accumulatedWarnings,
        ];
    }

    public function canonicalizeMuscle(string $raw, array $aliases): string
    {
        $clean = strtolower(trim($raw));
        if ($clean === '') {
            return '';
        }

        return (string) ($aliases[$clean] ?? $clean);
    }

    private function resolveDefaultRestSeconds(array $item, ?array $catalogItem, array $restDefaults): int
    {
        $pattern = strtolower(trim((string) ($catalogItem['movement_pattern'] ?? 'compound')));
        $track = strtolower(trim((string) ($item['goal_track'] ?? 'hypertrophy')));

        if ($pattern === 'isolation') {
            return (int) ($restDefaults['isolation'] ?? 60);
        }

        if ($pattern === 'compound' && $track === 'strength') {
            return (int) ($restDefaults['heavy_compound_strength'] ?? 180);
        }

        return (int) ($restDefaults['moderate_compound_hypertrophy'] ?? 120);
    }

    private function recordDayMuscleStats(array &$stats, string $muscle, int $sets, float $rir): void
    {
        if (!isset($stats[$muscle])) {
            $stats[$muscle] = ['sets' => 0, 'min_rir' => $rir];
        }
        $stats[$muscle]['sets'] += $sets;
        $stats[$muscle]['min_rir'] = min($stats[$muscle]['min_rir'], $rir);
    }
}
