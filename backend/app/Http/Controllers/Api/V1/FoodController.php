<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Models\Food;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\File;

class FoodController extends Controller
{
    /**
     * Get list of foods and raw ingredients with search & category filters.
     */
    public function index(Request $request): JsonResponse
    {
        $q = trim((string) $request->query('q', ''));
        $category = trim((string) $request->query('category', ''));
        $itemType = strtoupper(trim((string) $request->query('item_type', '')));
        $page = max(1, (int) $request->query('page', 1));
        $perPage = min(max((int) $request->query('per_page', 24), 1), 500);

        // Prefer PostgreSQL table when seeded; fall back to static JSON only on unseeded dev DB.
        if (Food::withTrashed()->exists()) {
            $query = Food::query();

            if ($itemType !== '' && $itemType !== 'ALL') {
                $query->where('item_type', $itemType);
            }

            if ($category !== '' && $category !== 'Tất cả') {
                $query->where('category', $category);
            }

            if ($q !== '') {
                $normalizedQ = Food::normalizeVietnamese($q);
                $rawLower = mb_strtolower($q, 'UTF-8');
                $tokens = array_values(array_filter(preg_split('/\s+/', $normalizedQ) ?: []));
                foreach ($tokens as $token) {
                    $query->where('search_text', 'like', '%' . $token . '%');
                }

                $query->orderByRaw(
                    "CASE
                        WHEN LOWER(name) = ? THEN 0
                        WHEN LOWER(name) LIKE ? THEN 1
                        WHEN LOWER(name) LIKE ? THEN 2
                        WHEN LOWER(name) LIKE ? THEN 3
                        WHEN search_text LIKE ? THEN 4
                        WHEN search_text LIKE ? THEN 5
                        ELSE 6
                    END ASC, LENGTH(name) ASC, name ASC",
                    [
                        $rawLower,
                        $rawLower . '%',
                        '% ' . $rawLower . '%',
                        '%' . $rawLower . '%',
                        $normalizedQ . '%',
                        '% ' . $normalizedQ . '%',
                    ]
                );
            } else {
                $query->orderBy('name');
            }

            $paginator = $query->paginate($perPage, ['*'], 'page', $page);
            $items = collect($paginator->items())->map(fn (Food $food) => $food->toApiArray())->values()->all();

            return response()->json([
                'data' => $items,
                'current_page' => $paginator->currentPage(),
                'last_page' => $paginator->lastPage(),
                'total' => $paginator->total(),
                'per_page' => $paginator->perPage(),
                'meta' => [
                    'page' => $paginator->currentPage(),
                    'per_page' => $paginator->perPage(),
                    'total' => $paginator->total(),
                    'last_page' => $paginator->lastPage(),
                ],
            ]);
        }

        $dataset = $this->loadDataset();
        $qLower = strtolower($q);
        $tokens = $qLower !== ''
            ? array_values(array_filter(preg_split('/\s+/', Food::normalizeVietnamese($qLower)) ?: []))
            : [];
        $filtered = array_filter($dataset, function ($item) use ($tokens, $category, $itemType) {
            if ($itemType !== '' && $itemType !== 'ALL' && ($item['item_type'] ?? '') !== $itemType) {
                return false;
            }
            if ($category !== '' && $category !== 'Tất cả' && ($item['category'] ?? '') !== $category) {
                return false;
            }
            if ($tokens !== []) {
                $name = mb_strtolower($item['name'] ?? '', 'UTF-8');
                $nameEn = mb_strtolower($item['name_en'] ?? '', 'UTF-8');
                $desc = mb_strtolower($item['description'] ?? '', 'UTF-8');
                $tags = mb_strtolower(implode(' ', $item['tags'] ?? []), 'UTF-8');
                $haystack = Food::normalizeVietnamese($name . ' ' . $nameEn . ' ' . $desc . ' ' . $tags);

                foreach ($tokens as $token) {
                    if (!str_contains($haystack, $token)) {
                        return false;
                    }
                }
            }

            return true;
        });

        $filtered = array_values($filtered);
        $rawLower = $q !== '' ? mb_strtolower($q, 'UTF-8') : '';
        $normalizedQ = $q !== '' ? Food::normalizeVietnamese($q) : '';
        usort($filtered, function (array $a, array $b) use ($rawLower, $normalizedQ) {
            $nameA = (string) ($a['name'] ?? '');
            $nameB = (string) ($b['name'] ?? '');
            if ($normalizedQ !== '') {
                $scoreA = $this->matchRankScore($nameA, $rawLower, $normalizedQ);
                $scoreB = $this->matchRankScore($nameB, $rawLower, $normalizedQ);
                if ($scoreA !== $scoreB) {
                    return $scoreA <=> $scoreB;
                }
                $lenCmp = mb_strlen($nameA, 'UTF-8') <=> mb_strlen($nameB, 'UTF-8');
                if ($lenCmp !== 0) {
                    return $lenCmp;
                }
            }
            return strcmp($nameA, $nameB);
        });
        $total = count($filtered);
        $lastPage = max(1, (int) ceil($total / $perPage));
        $offset = ($page - 1) * $perPage;
        $items = array_slice($filtered, $offset, $perPage);

        return response()->json([
            'data' => $items,
            'current_page' => $page,
            'last_page' => $lastPage,
            'total' => $total,
            'per_page' => $perPage,
            'meta' => [
                'page' => $page,
                'per_page' => $perPage,
                'total' => $total,
                'last_page' => $lastPage,
            ],
        ]);
    }

    /**
     * Get single food item by ID.
     */
    public function show(string $id): JsonResponse
    {
        if (Food::withTrashed()->exists()) {
            $food = Food::find($id);
            if ($food) {
                return response()->json(['data' => $food->toApiArray()]);
            }

            return response()->json(['message' => 'Food item not found.'], 404);
        }

        foreach ($this->loadDataset() as $item) {
            if (($item['id'] ?? '') === $id) {
                return response()->json(['data' => $item]);
            }
        }

        return response()->json([
            'message' => 'Food item not found.',
        ], 404);
    }

    private function matchRankScore(string $name, string $rawLower, string $normalizedQuery): int
    {
        $nameLower = mb_strtolower($name, 'UTF-8');
        if ($nameLower === $rawLower) {
            return 0;
        }
        if (str_starts_with($nameLower, $rawLower)) {
            return 1;
        }
        if (str_contains($nameLower, ' ' . $rawLower)) {
            return 2;
        }
        if (str_contains($nameLower, $rawLower)) {
            return 3;
        }
        $normName = Food::normalizeVietnamese($name);
        if ($normName === $normalizedQuery) {
            return 4;
        }
        if (str_starts_with($normName, $normalizedQuery)) {
            return 5;
        }
        if (str_contains($normName, ' ' . $normalizedQuery)) {
            return 6;
        }
        if (str_contains($normName, $normalizedQuery)) {
            return 7;
        }
        return 8;
    }

    private function loadDataset(): array
    {
        return Cache::rememberForever('nutrition_dataset_cache', function () {
            $path = database_path('data/nutrition_dataset.json');
            if (!File::exists($path)) {
                return [];
            }

            $data = json_decode(File::get($path), true);

            return is_array($data) ? $data : [];
        });
    }
}
