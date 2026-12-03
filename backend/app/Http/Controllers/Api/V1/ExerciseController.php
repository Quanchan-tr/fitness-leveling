<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Http\Requests\StoreExerciseRequest;
use App\Models\Exercise;
use App\Models\ExerciseReport;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;

class ExerciseController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        $perPage = min(max((int) $request->query('per_page', 24), 1), 2000);
        $query = Exercise::where('status', 'active');

        $muscles = $this->parseMultiParam($request, ['muscle_groups', 'muscle_group', 'category', 'body_part']);
        if ($muscles !== []) {
            $query->where(function ($outer) use ($muscles) {
                $outer->whereIn(\Illuminate\Support\Facades\DB::raw('LOWER(category)'), $muscles)
                    ->orWhereIn(\Illuminate\Support\Facades\DB::raw('LOWER(body_part)'), $muscles)
                    ->orWhereIn(\Illuminate\Support\Facades\DB::raw('LOWER(muscle_group)'), $muscles)
                    ->orWhereIn(\Illuminate\Support\Facades\DB::raw('LOWER(target_muscle)'), $muscles);

                foreach ($muscles as $muscle) {
                    $outer->orWhereRaw('LOWER(CAST(secondary_muscles AS TEXT)) LIKE ?', ['%"' . $muscle . '"%']);
                }
            });
        }

        $equipments = $this->parseMultiParam($request, ['equipment', 'equipments']);
        if ($equipments !== []) {
            $query->whereIn(\Illuminate\Support\Facades\DB::raw('LOWER(equipment)'), $equipments);
        }

        if ($request->boolean('has_ai') || $request->boolean('has_pose_check')) {
            $query->where(function ($q) {
                $q->where('has_ai_check', true)->orWhere('has_pose_check', true);
            });
        }

        if ($request->filled('q')) {
            $tokens = array_values(array_filter(preg_split('/\s+/', strtolower(trim((string) $request->query('q')))) ?: []));
            foreach ($tokens as $token) {
                $like = '%' . $token . '%';
                $query->where(function ($inner) use ($like) {
                    $inner->whereRaw('LOWER(name) LIKE ?', [$like])
                        ->orWhereRaw('LOWER(equipment) LIKE ?', [$like])
                        ->orWhereRaw('LOWER(muscle_group) LIKE ?', [$like])
                        ->orWhereRaw('LOWER(target_muscle) LIKE ?', [$like])
                        ->orWhereRaw('LOWER(body_part) LIKE ?', [$like])
                        ->orWhereRaw('LOWER(CAST(secondary_muscles AS TEXT)) LIKE ?', [$like]);
                });
            }
        }

        $exercises = $query->orderBy('name', 'asc')->paginate($perPage);

        return response()->json([
            'data' => $exercises->items(),
            'current_page' => $exercises->currentPage(),
            'last_page' => $exercises->lastPage(),
            'total' => $exercises->total(),
            'per_page' => $exercises->perPage(),
            'meta' => [
                'page' => $exercises->currentPage(),
                'per_page' => $exercises->perPage(),
                'total' => $exercises->total(),
                'last_page' => $exercises->lastPage(),
            ],
        ]);
    }

    /**
     * Parse comma-separated or array query parameters into unique lowercase tokens.
     *
     * @return list<string>
     */
    private function parseMultiParam(Request $request, array $keys): array
    {
        $rawValues = [];
        foreach ($keys as $key) {
            $val = $request->query($key);
            if (is_array($val)) {
                foreach ($val as $entry) {
                    $rawValues[] = (string) $entry;
                }
            } elseif (is_string($val) && trim($val) !== '') {
                $rawValues = array_merge($rawValues, explode(',', $val));
            }
        }

        $normalized = [];
        foreach ($rawValues as $item) {
            $clean = strtolower(trim($item));
            if ($clean !== '' && $clean !== 'all' && !in_array($clean, $normalized, true)) {
                $normalized[] = $clean;
            }
        }

        return $normalized;
    }

    public function show(string $id): JsonResponse
    {
        $exercise = Exercise::findOrFail($id);

        return response()->json([
            'data' => $exercise,
        ]);
    }

    public function store(StoreExerciseRequest $request): JsonResponse
    {
        $exercise = Exercise::create([
            ...$request->validated(),
            'created_by' => $request->user()->id,
            'status' => 'under_review',
            'verified' => false,
        ]);

        return response()->json([
            'data' => $exercise,
        ], 201);
    }

    public function report(Request $request, string $id): JsonResponse
    {
        $exercise = Exercise::findOrFail($id);

        $validated = $request->validate([
            'reason' => 'required|string|in:incorrect_form,misleading_tags,inappropriate,spam,other',
            'detail' => 'nullable|string|max:1000',
        ]);

        $report = ExerciseReport::create([
            'exercise_id' => $exercise->id,
            'reporter_id' => $request->user()->id,
            'reason' => $validated['reason'],
            'detail' => $validated['detail'] ?? null,
            'status' => 'pending',
        ]);

        return response()->json([
            'data' => $report,
        ], 201);
    }
}
