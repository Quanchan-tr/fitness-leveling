<?php

declare(strict_types=1);

namespace App\Services\Ai;

use App\Models\Exercise;
use App\Models\User;

class WorkoutPlanRuleEngine
{
    private const DAY_NORMALIZE = [
        'monday' => 'Thứ 2', 't2' => 'Thứ 2', 'thứ 2' => 'Thứ 2',
        'tuesday' => 'Thứ 3', 't3' => 'Thứ 3', 'thứ 3' => 'Thứ 3',
        'wednesday' => 'Thứ 4', 't4' => 'Thứ 4', 'thứ 4' => 'Thứ 4',
        'thursday' => 'Thứ 5', 't5' => 'Thứ 5', 'thứ 5' => 'Thứ 5',
        'friday' => 'Thứ 6', 't6' => 'Thứ 6', 'thứ 6' => 'Thứ 6',
        'saturday' => 'Thứ 7', 't7' => 'Thứ 7', 'thứ 7' => 'Thứ 7',
        'sunday' => 'Chủ nhật', 'cn' => 'Chủ nhật', 'chủ nhật' => 'Chủ nhật',
    ];

    /**
     * Generate a 7-day science-based workout plan using rules and database exercises.
     */
    public function generatePlan(User $user, array $options = []): array
    {
        $goal = $options['goal'] ?? $user->goal ?? 'gain_muscle';
        $experience = $options['experience'] ?? 'intermediate';
        $daysCount = (int) ($options['days_per_week'] ?? 4);
        $daysCount = max(2, min(6, $daysCount));

        $requestedSplit = $options['split_type'] ?? 'auto';
        $equipment = strtolower(trim((string) ($options['equipment'] ?? 'all')));
        $duration = (int) ($options['duration_minutes'] ?? 60);
        $injuries = array_map(
            fn ($v) => strtolower(trim((string) $v)),
            is_array($options['injuries'] ?? null) ? $options['injuries'] : []
        );
        $targetDays = is_array($options['target_days'] ?? null) ? $options['target_days'] : null;

        // 1. Determine optimal split
        $split = $requestedSplit === 'auto'
            ? $this->recommendSplit($experience, $daysCount, $goal)
            : $requestedSplit;

        $splitMetadata = $this->getSplitMetadata($split);

        // 2. Map day schedule (7 days from Monday to Sunday)
        $weekDays = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ nhật'];
        $dayAllocations = $this->allocateSplitDays($split, $daysCount, $targetDays);
        $dbExercises = $this->loadExerciseIndex();

        // 3. Populate exercises for each day
        $sessions = [];
        foreach ($weekDays as $dayName) {
            $allocation = $dayAllocations[$dayName] ?? null;

            if (!$allocation || $allocation['is_rest']) {
                $sessions[] = [
                    'day_of_week' => $dayName,
                    'is_rest' => true,
                    'session_title' => 'Nghỉ ngơi & Phục hồi',
                    'focus_area' => 'Rest & Active Recovery',
                    'estimated_duration_min' => 0,
                    'exercises' => [],
                ];
                continue;
            }

            $exercises = $this->selectExercisesForFocus(
                $allocation['focus_key'],
                $goal,
                $equipment,
                $duration,
                $injuries,
                $dbExercises
            );

            $sessions[] = [
                'day_of_week' => $dayName,
                'is_rest' => false,
                'session_title' => $allocation['title'],
                'focus_area' => $allocation['focus_area'],
                'estimated_duration_min' => $duration,
                'exercises' => $exercises,
            ];
        }

        return [
            'plan_id' => 'ai-plan-' . time(),
            'plan_name' => "Kế hoạch {$splitMetadata['name']} ({$daysCount} buổi/tuần)",
            'split_type' => $split,
            'split_label' => $splitMetadata['name'],
            'rationale' => $splitMetadata['rationale'],
            'duration_weeks' => 4,
            'days_per_week' => $daysCount,
            'sessions' => $sessions,
        ];
    }

    /**
     * Load active exercises once for fast name grounding (returns [] safely if DB unavailable).
     */
    private function loadExerciseIndex(): array
    {
        try {
            return Exercise::query()
                ->where('status', 'active')
                ->select(['id', 'name', 'target_muscle', 'muscle_group', 'equipment', 'gif_url', 'has_pose_check', 'has_ai_check'])
                ->get()
                ->keyBy(fn (Exercise $ex) => mb_strtolower(trim($ex->name), 'UTF-8'))
                ->all();
        } catch (\Throwable) {
            return [];
        }
    }

    public function recommendSplit(string $experience, int $daysCount, string $goal): string
    {
        if ($daysCount <= 3) {
            return 'full_body';
        }
        if ($daysCount === 4) {
            return 'upper_lower';
        }
        if ($daysCount >= 5) {
            return $goal === 'gain_muscle' ? 'ppl' : ($experience === 'advanced' ? 'bro_split' : 'ppl');
        }
        return 'upper_lower';
    }

    private function getSplitMetadata(string $split): array
    {
        return match ($split) {
            'full_body' => [
                'name' => 'Full Body (Toàn thân)',
                'rationale' => 'Kích thích tất cả các nhóm cơ chính trong mỗi buổi tập, tối ưu tần suất phục hồi cho người tập 2-3 buổi/tuần.',
            ],
            'upper_lower' => [
                'name' => 'Upper / Lower (Thân trên / Thân dưới)',
                'rationale' => 'Tách biệt thân trên và thân dưới, cho phép đẩy mức tạ cao và tối ưu hóa tổng khối lượng vận động 4 buổi/tuần.',
            ],
            'ppl' => [
                'name' => 'Push / Pull / Legs (Đẩy / Kéo / Chân)',
                'rationale' => 'Phân chia nhóm cơ theo chuỗi động học phối hợp, tối đa hóa kích thích phì đại cơ bắp (Hypertrophy) 3-6 buổi/tuần.',
            ],
            'bro_split' => [
                'name' => 'Bro Split (1 Nhóm cơ mỗi ngày)',
                'rationale' => 'Tập trung triệt để vào 1 nhóm cơ lớn trong ngày, mang lại cảm giác pump cơ tối đa cho người có kinh nghiệm.',
            ],
            'strength' => [
                'name' => 'Strength & Powerlifting (Sức mạnh nền tảng)',
                'rationale' => 'Xoay quanh bộ 3 bài tập lớn (Squat, Bench Press, Deadlift) để xây dựng sức mạnh thô và mật độ xương khớp.',
            ],
            default => [
                'name' => 'Cân bằng chức năng',
                'rationale' => 'Lịch tập tối ưu hóa thể lực, tính linh hoạt và duy trì vóc dáng cân đối.',
            ],
        };
    }

    private function allocateSplitDays(string $split, int $daysCount, ?array $targetDays = null): array
    {
        $allocations = [];

        if ($split === 'full_body') {
            if ($daysCount === 2) {
                $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Full Body A', 'focus_area' => 'Ngực, Chân, Lưng xô', 'focus_key' => 'full_body_a'];
                $allocations['Thứ 5'] = ['is_rest' => false, 'title' => 'Full Body B', 'focus_area' => 'Vai, Đùi sau, Tay & Bụng', 'focus_key' => 'full_body_b'];
            } else {
                $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Full Body A', 'focus_area' => 'Ngực, Đùi trước, Lưng xô', 'focus_key' => 'full_body_a'];
                $allocations['Thứ 4'] = ['is_rest' => false, 'title' => 'Full Body B', 'focus_area' => 'Vai, Đùi sau, Tay', 'focus_key' => 'full_body_b'];
                $allocations['Thứ 6'] = ['is_rest' => false, 'title' => 'Full Body C', 'focus_area' => 'Toàn thân bùng nổ & Bụng', 'focus_key' => 'full_body_c'];
            }
        } elseif ($split === 'upper_lower') {
            $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Upper A (Thân trên)', 'focus_area' => 'Ngực, Lưng xô, Vai trước', 'focus_key' => 'upper_a'];
            $allocations['Thứ 3'] = ['is_rest' => false, 'title' => 'Lower A (Thân dưới)', 'focus_area' => 'Đùi trước, Bắp chân, Bụng', 'focus_key' => 'lower_a'];
            $allocations['Thứ 5'] = ['is_rest' => false, 'title' => 'Upper B (Thân trên)', 'focus_area' => 'Lưng, Vai sau, Tay trước & Tay sau', 'focus_key' => 'upper_b'];
            if ($daysCount >= 4) {
                $allocations['Thứ 6'] = ['is_rest' => false, 'title' => 'Lower B (Thân dưới)', 'focus_area' => 'Đùi sau, Mông, Core', 'focus_key' => 'lower_b'];
            }
        } elseif ($split === 'ppl') {
            $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Push (Đẩy)', 'focus_area' => 'Ngực, Vai trước, Tay sau', 'focus_key' => 'push'];
            $allocations['Thứ 3'] = ['is_rest' => false, 'title' => 'Pull (Kéo)', 'focus_area' => 'Lưng xô, Vai sau, Tay trước', 'focus_key' => 'pull'];
            $allocations['Thứ 4'] = ['is_rest' => false, 'title' => 'Legs (Chân & Mông)', 'focus_area' => 'Đùi trước, Đùi sau, Bắp chân, Bụng', 'focus_key' => 'legs'];
            if ($daysCount >= 4) {
                $allocations['Thứ 5'] = ['is_rest' => false, 'title' => 'Push Focus (Đẩy nâng cao)', 'focus_area' => 'Ngực trên, Vai & Tay sau', 'focus_key' => 'push'];
            }
            if ($daysCount >= 5) {
                $allocations['Thứ 6'] = ['is_rest' => false, 'title' => 'Pull Focus (Kéo nâng cao)', 'focus_area' => 'Lưng dày & Tay trước', 'focus_key' => 'pull'];
            }
            if ($daysCount >= 6) {
                $allocations['Thứ 7'] = ['is_rest' => false, 'title' => 'Legs Focus (Chân nâng cao)', 'focus_area' => 'Đùi sau, Mông & Core', 'focus_key' => 'legs'];
            }
        } elseif ($split === 'bro_split') {
            $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Chest Day (Ngực)', 'focus_area' => 'Cơ ngực toàn diện', 'focus_key' => 'chest'];
            $allocations['Thứ 3'] = ['is_rest' => false, 'title' => 'Back Day (Lưng xô)', 'focus_area' => 'Độ rộng và dày lưng', 'focus_key' => 'back'];
            $allocations['Thứ 5'] = ['is_rest' => false, 'title' => 'Shoulders Day (Vai)', 'focus_area' => 'Vai trước, vai giữa, vai sau', 'focus_key' => 'shoulders'];
            $allocations['Thứ 6'] = ['is_rest' => false, 'title' => 'Arms Day (Tay)', 'focus_area' => 'Tay trước & Tay sau siêu cấp', 'focus_key' => 'arms'];
            if ($daysCount >= 5) {
                $allocations['Thứ 7'] = ['is_rest' => false, 'title' => 'Legs Day (Chân)', 'focus_area' => 'Đùi trước, đùi sau, bắp chân', 'focus_key' => 'legs'];
            }
        } else { // strength
            $allocations['Thứ 2'] = ['is_rest' => false, 'title' => 'Squat Focus', 'focus_area' => 'Squat nặng & Bench phụ trợ', 'focus_key' => 'lower_a'];
            $allocations['Thứ 4'] = ['is_rest' => false, 'title' => 'Bench Press Focus', 'focus_area' => 'Bench Press nặng & Thân trên phụ trợ', 'focus_key' => 'upper_a'];
            $allocations['Thứ 6'] = ['is_rest' => false, 'title' => 'Deadlift Focus', 'focus_area' => 'Deadlift nặng & Sức mạnh thân dưới', 'focus_key' => 'lower_b'];
        }

        if ($targetDays !== null && $targetDays !== []) {
            $normalizedDays = [];
            foreach ($targetDays as $rawDay) {
                $key = mb_strtolower(trim((string) $rawDay), 'UTF-8');
                if (isset(self::DAY_NORMALIZE[$key])) {
                    $normalizedDays[] = self::DAY_NORMALIZE[$key];
                }
            }
            $normalizedDays = array_values(array_unique($normalizedDays));
            if ($normalizedDays !== []) {
                $orderedTemplates = array_values($allocations);
                $remapped = [];
                foreach ($normalizedDays as $idx => $dayVi) {
                    $remapped[$dayVi] = $orderedTemplates[$idx % count($orderedTemplates)];
                }
                return $remapped;
            }
        }

        return $allocations;
    }

    private function selectExercisesForFocus(
        string $focusKey,
        string $goal,
        string $equipment,
        int $duration,
        array $injuries = [],
        array $dbExercises = []
    ): array {
        $sets = $duration >= 60 ? 4 : 3;

        $exerciseTemplates = [
            'chest' => [
                ['name' => 'Barbell Bench Press', 'target_muscle' => 'chest', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Incline Dumbbell Press', 'target_muscle' => 'chest', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Cable Fly', 'target_muscle' => 'chest', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8.5, 'rest' => 45],
                ['name' => 'Push-up', 'target_muscle' => 'chest', 'equipment' => 'Bodyweight', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 60],
            ],
            'back' => [
                ['name' => 'Lat Pulldown', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Bent Over Dumbbell Row', 'target_muscle' => 'back', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Seated Cable Row', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Superman Hold', 'target_muscle' => 'back', 'equipment' => 'Bodyweight', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'shoulders' => [
                ['name' => 'Dumbbell Shoulder Press', 'target_muscle' => 'shoulders', 'equipment' => 'Dumbbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 75],
                ['name' => 'Dumbbell Lateral Raise', 'target_muscle' => 'shoulders', 'equipment' => 'Dumbbell', 'reps' => '12-15 reps', 'rpe' => 8.5, 'rest' => 45],
                ['name' => 'Face Pull', 'target_muscle' => 'shoulders', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
                ['name' => 'Plank', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '45-60s', 'rpe' => 8, 'rest' => 45],
            ],
            'arms' => [
                ['name' => 'Dumbbell Bicep Curl', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8.5, 'rest' => 60],
                ['name' => 'Overhead Triceps Extension', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Incline Hammer Curl', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8.5, 'rest' => 45],
                ['name' => 'Triceps Pushdown', 'target_muscle' => 'upper arms', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'push' => [
                ['name' => 'Barbell Bench Press', 'target_muscle' => 'chest', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Incline Dumbbell Press', 'target_muscle' => 'chest', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Dumbbell Lateral Raise', 'target_muscle' => 'shoulders', 'equipment' => 'Dumbbell', 'reps' => '12-15 reps', 'rpe' => 8.5, 'rest' => 45],
                ['name' => 'Overhead Triceps Extension', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
            ],
            'pull' => [
                ['name' => 'Lat Pulldown', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Bent Over Dumbbell Row', 'target_muscle' => 'back', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Face Pull', 'target_muscle' => 'shoulders', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
                ['name' => 'Dumbbell Bicep Curl', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8.5, 'rest' => 60],
            ],
            'legs' => [
                ['name' => 'Barbell Squat', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Romanian Deadlift', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 75],
                ['name' => 'Walking Lunges', 'target_muscle' => 'upper legs', 'equipment' => 'Bodyweight', 'reps' => '12-14 bước', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Plank', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '45-60s', 'rpe' => 8, 'rest' => 45],
            ],
            'upper_a' => [
                ['name' => 'Barbell Bench Press', 'target_muscle' => 'chest', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Seated Cable Row', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Dumbbell Shoulder Press', 'target_muscle' => 'shoulders', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Triceps Pushdown', 'target_muscle' => 'upper arms', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'lower_a' => [
                ['name' => 'Barbell Squat', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Leg Extension', 'target_muscle' => 'upper legs', 'equipment' => 'Machine', 'reps' => '12-15 reps', 'rpe' => 8.5, 'rest' => 60],
                ['name' => 'Standing Calf Raise', 'target_muscle' => 'lower legs', 'equipment' => 'Bodyweight', 'reps' => '15 reps', 'rpe' => 8, 'rest' => 45],
                ['name' => 'Hanging Leg Raise', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'upper_b' => [
                ['name' => 'Lat Pulldown', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Incline Dumbbell Press', 'target_muscle' => 'chest', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Cable Lateral Raise', 'target_muscle' => 'shoulders', 'equipment' => 'Cable', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
                ['name' => 'Incline Hammer Curl', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8.5, 'rest' => 60],
            ],
            'lower_b' => [
                ['name' => 'Romanian Deadlift', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Bulgarian Split Squat', 'target_muscle' => 'upper legs', 'equipment' => 'Dumbbell', 'reps' => '10 reps/bên', 'rpe' => 8.5, 'rest' => 60],
                ['name' => 'Seated Leg Curl', 'target_muscle' => 'upper legs', 'equipment' => 'Machine', 'reps' => '12-15 reps', 'rpe' => 8, 'rest' => 45],
                ['name' => 'Ab Wheel Rollout', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'full_body_a' => [
                ['name' => 'Barbell Squat', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Barbell Bench Press', 'target_muscle' => 'chest', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Bent Over Row', 'target_muscle' => 'back', 'equipment' => 'Barbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Plank', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '45s', 'rpe' => 8, 'rest' => 45],
            ],
            'full_body_b' => [
                ['name' => 'Romanian Deadlift', 'target_muscle' => 'upper legs', 'equipment' => 'Barbell', 'reps' => '8-10 reps', 'rpe' => 8, 'rest' => 90],
                ['name' => 'Dumbbell Shoulder Press', 'target_muscle' => 'shoulders', 'equipment' => 'Dumbbell', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Lat Pulldown', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Dumbbell Bicep Curl', 'target_muscle' => 'upper arms', 'equipment' => 'Dumbbell', 'reps' => '12 reps', 'rpe' => 8, 'rest' => 45],
            ],
            'full_body_c' => [
                ['name' => 'Leg Press', 'target_muscle' => 'upper legs', 'equipment' => 'Machine', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 75],
                ['name' => 'Push-up', 'target_muscle' => 'chest', 'equipment' => 'Bodyweight', 'reps' => '15 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Seated Cable Row', 'target_muscle' => 'back', 'equipment' => 'Cable', 'reps' => '10-12 reps', 'rpe' => 8, 'rest' => 60],
                ['name' => 'Hanging Leg Raise', 'target_muscle' => 'waist', 'equipment' => 'Bodyweight', 'reps' => '12 reps', 'rpe' => 8, 'rest' => 45],
            ],
        ];

        $bodyweightSwaps = [
            'chest' => ['name' => 'Push-up', 'equipment' => 'Bodyweight'],
            'back' => ['name' => 'Inverted Row', 'equipment' => 'Bodyweight'],
            'shoulders' => ['name' => 'Pike Push-up', 'equipment' => 'Bodyweight'],
            'upper arms' => ['name' => 'Diamond Push-up', 'equipment' => 'Bodyweight'],
            'upper legs' => ['name' => 'Bodyweight Squat', 'equipment' => 'Bodyweight'],
            'lower legs' => ['name' => 'Standing Calf Raise', 'equipment' => 'Bodyweight'],
            'waist' => ['name' => 'Plank', 'equipment' => 'Bodyweight'],
        ];
        $dumbbellSwaps = [
            'chest' => ['name' => 'Dumbbell Bench Press', 'equipment' => 'Dumbbell'],
            'back' => ['name' => 'Bent Over Dumbbell Row', 'equipment' => 'Dumbbell'],
            'shoulders' => ['name' => 'Dumbbell Shoulder Press', 'equipment' => 'Dumbbell'],
            'upper arms' => ['name' => 'Dumbbell Bicep Curl', 'equipment' => 'Dumbbell'],
            'upper legs' => ['name' => 'Goblet Squat', 'equipment' => 'Dumbbell'],
            'lower legs' => ['name' => 'Dumbbell Calf Raise', 'equipment' => 'Dumbbell'],
            'waist' => ['name' => 'Plank', 'equipment' => 'Bodyweight'],
        ];

        $template = $exerciseTemplates[$focusKey] ?? $exerciseTemplates['full_body_a'];
        $injuryConflicts = [];
        foreach ($injuries as $inj) {
            if ($inj === 'knee') {
                array_push($injuryConflicts, 'squat', 'lunge', 'leg extension', 'leg press');
            } elseif ($inj === 'shoulder') {
                array_push($injuryConflicts, 'shoulder press', 'lateral raise', 'dip', 'overhead');
            } elseif ($inj === 'lower_back' || $inj === 'back') {
                array_push($injuryConflicts, 'deadlift', 'bent over', 'good morning');
            }
        }

        $result = [];
        $usedNames = [];
        foreach ($template as $item) {
            $name = $item['name'];
            $itemEquipment = $item['equipment'];

            if ($equipment === 'bodyweight' && $itemEquipment !== 'Bodyweight') {
                $swap = $bodyweightSwaps[$item['target_muscle']] ?? ['name' => 'Burpee', 'equipment' => 'Bodyweight'];
                $name = $swap['name'];
                $itemEquipment = $swap['equipment'];
            } elseif ($equipment === 'dumbbell' && !in_array($itemEquipment, ['Dumbbell', 'Bodyweight'], true)) {
                $swap = $dumbbellSwaps[$item['target_muscle']] ?? ['name' => 'Dumbbell Thruster', 'equipment' => 'Dumbbell'];
                $name = $swap['name'];
                $itemEquipment = $swap['equipment'];
            }

            // Skip/replace exercises conflicting with reported injuries
            $lowerName = mb_strtolower($name, 'UTF-8');
            $hasConflict = false;
            foreach ($injuryConflicts as $kw) {
                if (str_contains($lowerName, $kw)) {
                    $hasConflict = true;
                    break;
                }
            }
            if ($hasConflict) {
                $safeFallback = match ($item['target_muscle']) {
                    'upper legs' => ['name' => 'Glute Bridge', 'equipment' => 'Bodyweight'],
                    'back' => ['name' => 'Seated Cable Row', 'equipment' => $equipment === 'bodyweight' ? 'Bodyweight' : 'Dumbbell'],
                    'shoulders' => ['name' => 'Plank', 'equipment' => 'Bodyweight'],
                    default => ['name' => 'Push-up', 'equipment' => 'Bodyweight'],
                };
                $name = $safeFallback['name'];
                $itemEquipment = $safeFallback['equipment'];
                $lowerName = mb_strtolower($name, 'UTF-8');
            }

            if (isset($usedNames[$lowerName])) {
                continue;
            }
            $usedNames[$lowerName] = true;

            $reps = $item['reps'];
            $rest = $item['rest'];
            if ($goal === 'strength' && str_contains($reps, 'reps')) {
                $reps = '5-6 reps';
                $rest = max(90, $rest);
            } elseif ($goal === 'lose_fat' && str_contains($reps, 'reps')) {
                $reps = '12-15 reps';
                $rest = min(60, $rest);
            }

            /** @var Exercise|null $matched */
            $matched = $dbExercises[$lowerName] ?? null;
            $hasAi = (bool) ($matched?->has_pose_check ?? $matched?->has_ai_check ?? false);

            $result[] = [
                'exercise_name' => $matched?->name ?? $name,
                'exercise_id' => $matched?->id,
                'target_muscle' => $matched?->target_muscle ?? $item['target_muscle'],
                'equipment' => $matched?->equipment ?? $itemEquipment,
                'gif_url' => $matched?->gif_url,
                'has_pose_check' => $hasAi,
                'has_ai_check' => $hasAi,
                'sets' => $sets,
                'reps' => $reps,
                'rpe' => $item['rpe'],
                'rest_seconds' => $rest,
            ];
        }

        return $result;
    }
}

