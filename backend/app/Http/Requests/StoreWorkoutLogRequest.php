<?php

declare(strict_types=1);

namespace App\Http\Requests;

use Illuminate\Foundation\Http\FormRequest;
use Illuminate\Validation\Rule;

class StoreWorkoutLogRequest extends FormRequest
{
    public function authorize(): bool
    {
        return true;
    }

    public function rules(): array
    {
        return [
            // `tomorrow` tolerates client/server timezone drift.
            'log_date' => 'required|date|before_or_equal:tomorrow',
            'notes' => 'nullable|string|max:1000',
            'routine_id' => [
                'nullable',
                'uuid',
                Rule::exists('workout_routines', 'id')
                    ->where('user_id', $this->user()?->id)
                    ->whereNull('deleted_at'),
            ],
            'duration_sec' => 'nullable|integer|min:0|max:86400',
        ];
    }
}
