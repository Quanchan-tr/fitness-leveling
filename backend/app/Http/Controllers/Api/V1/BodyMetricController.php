<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Http\Requests\StoreBodyMetricRequest;
use App\Models\BodyMetric;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Validation\ValidationException;

class BodyMetricController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        $perPage = min((int) $request->query('per_page', 20), 100);
        $metrics = BodyMetric::where('user_id', $request->user()->id)
            ->orderBy('log_date', 'desc')
            ->paginate($perPage);

        return response()->json([
            'data' => $metrics->items(),
            'meta' => [
                'page' => $metrics->currentPage(),
                'per_page' => $metrics->perPage(),
                'total' => $metrics->total(),
                'last_page' => $metrics->lastPage(),
            ],
        ]);
    }

    public function store(StoreBodyMetricRequest $request): JsonResponse
    {
        $validated = $request->validated();
        $user = $request->user();

        $existing = BodyMetric::where('user_id', $user->id)
            ->whereDate('log_date', $validated['log_date'])
            ->first();

        $weightKg = array_key_exists('weight_kg', $validated) && $validated['weight_kg'] !== null
            ? $validated['weight_kg']
            : ($existing?->weight_kg ?? $user->weight_kg);

        if ($weightKg === null) {
            throw ValidationException::withMessages([
                'weight_kg' => ['Vui lòng nhập cân nặng.'],
            ]);
        }

        $payload = ['weight_kg' => $weightKg];

        foreach (['body_fat_pct', 'height_cm', 'chest_cm', 'waist_cm', 'arm_cm', 'thigh_cm', 'hip_cm'] as $field) {
            if ($request->exists($field)) {
                $payload[$field] = $validated[$field] ?? null;
            } elseif ($existing) {
                $payload[$field] = $existing->{$field};
            } elseif ($field === 'height_cm') {
                $payload[$field] = $user->height_cm;
            }
        }

        $metric = BodyMetric::updateOrCreate(
            [
                'user_id' => $user->id,
                'log_date' => $validated['log_date'],
            ],
            $payload
        );

        // Sync latest profile weight only when weight was explicitly submitted
        if (array_key_exists('weight_kg', $validated) && $validated['weight_kg'] !== null) {
            $user->update(['weight_kg' => $validated['weight_kg']]);
        }

        return response()->json([
            'data' => $metric->fresh(),
        ], 201);
    }

    public function destroy(Request $request, string $id): JsonResponse
    {
        $user = $request->user();
        $metric = BodyMetric::where('user_id', $user->id)->findOrFail($id);
        $metric->delete();

        $latest = BodyMetric::where('user_id', $user->id)
            ->orderBy('log_date', 'desc')
            ->first();
        if ($latest && $latest->weight_kg !== null) {
            $user->update(['weight_kg' => $latest->weight_kg]);
        }

        return response()->json([
            'data' => [
                'message' => 'Body metric deleted.',
            ],
        ]);
    }
}
