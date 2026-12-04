<?php

declare(strict_types=1);

namespace App\Http\Requests;

use App\Enums\FitnessGoal;
use Illuminate\Foundation\Http\FormRequest;
use Illuminate\Validation\Rule;

class UpdateProfileRequest extends FormRequest
{
    public function authorize(): bool
    {
        return true;
    }

    public function rules(): array
    {
        return [
            'name' => 'sometimes|string|max:100',
            'avatar_url' => 'sometimes|nullable|string|max:500',
            'goal' => ['sometimes', Rule::enum(FitnessGoal::class)],
            'weight_kg' => 'sometimes|numeric|min:20|max:300',
            'height_cm' => 'sometimes|numeric|min:80|max:250',
            'birth_date' => 'sometimes|date|before:today',
            'gender' => 'sometimes|string|in:male,female,other',
            'activity_level' => 'sometimes|string|in:sedentary,light,moderate,active',
            'workout_preferences' => 'sometimes|nullable|array',
            'workout_preferences.experience' => 'sometimes|string|in:beginner,some_experience,intermediate,advanced',
            'workout_preferences.goal_mode' => 'sometimes|string|in:hypertrophy,strength,hybrid',
            'workout_preferences.days_per_week' => 'sometimes|integer|min:1|max:7',
            'workout_preferences.duration_minutes' => 'sometimes|integer|min:15|max:180',
            'workout_preferences.hard_session_time_limit_min' => 'sometimes|integer|min:15|max:180',
            'workout_preferences.equipment' => 'sometimes|string|max:50',
            'workout_preferences.available_equipment' => 'sometimes|array|max:15',
            'workout_preferences.available_equipment.*' => 'string|max:50',
            'workout_preferences.injury_exclusions' => 'sometimes|array|max:15',
            'workout_preferences.injury_exclusions.*' => 'string|max:50',
            'workout_preferences.focus_muscles' => 'sometimes|array|max:10',
            'workout_preferences.focus_muscles.*' => 'string|max:50',
            'workout_preferences.training_level_assessment' => 'sometimes|array',
            'workout_preferences.training_level_assessment.training_months' => 'sometimes|integer|min:0|max:600',
            'workout_preferences.training_level_assessment.weekly_consistency' => 'sometimes|integer|min:0|max:7',
            'workout_preferences.training_level_assessment.movement_competency' => 'sometimes|string|in:low,moderate,high,beginner,intermediate,advanced',
            'workout_preferences.training_level_assessment.progression_history' => 'sometimes|string|in:none,linear,some,intermediate,advanced,double_progression,periodized',
            'workout_preferences.training_level_assessment.rir_familiarity' => 'sometimes|string|in:low,moderate,high,familiar,accurate',
        ];
    }
}
