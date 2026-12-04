<?php

declare(strict_types=1);

namespace App\Services\Ai\Baseline;

class EntityResolver
{
    private const FUZZY_THRESHOLD = 0.55;

    /** @var array<string, array<string, mixed>> */
    private array $byId = [];

    /** @var array<string, list<array<string, mixed>>> */
    private array $byExactName = [];

    /** @var array<int, array<string, mixed>> */
    private array $catalog = [];

    /**
     * @param array<int, array<string, mixed>> $catalog
     */
    public function __construct(array $catalog)
    {
        $this->catalog = array_values($catalog);

        foreach ($this->catalog as $item) {
            $id = (string) ($item['exercise_id'] ?? $item['external_id'] ?? $item['id'] ?? '');
            if ($id !== '') {
                $item['exercise_id'] = $id;
                $this->byId[$id] = $item;
            }

            $canonical = (string) ($item['canonical_name'] ?? $item['name'] ?? '');
            if ($canonical !== '') {
                $norm = self::normalizeText($canonical);
                if ($norm !== '') {
                    $this->byExactName[$norm][] = ['exercise' => $item, 'source' => 'exact_canonical'];
                }
            }

            foreach ((array) ($item['aliases'] ?? []) as $alias) {
                $normAlias = self::normalizeText((string) $alias);
                if ($normAlias !== '') {
                    $this->byExactName[$normAlias][] = ['exercise' => $item, 'source' => 'exact_alias'];
                }
            }
        }
    }

    public static function normalizeText(string $value): string
    {
        $lower = strtolower(trim($value));
        $cleaned = preg_replace('/[^a-z0-9]+/', ' ', $lower) ?? $lower;

        return trim(preg_replace('/\s+/', ' ', $cleaned) ?? $cleaned);
    }

    public static function normalizeEquipment(string $value): string
    {
        $lower = strtolower(trim($value));
        $snake = preg_replace('/[\s\-]+/', '_', $lower) ?? $lower;

        return trim($snake, '_');
    }

    /**
     * Resolve a single planned exercise against the canonical catalog and user hard constraints.
     *
     * @return array<string, mixed>
     */
    public function resolve(array $planExercise, array $userProfile, bool $retryExhausted = false): array
    {
        $rawId = isset($planExercise['exercise_id']) ? trim((string) $planExercise['exercise_id']) : '';
        $rawName = isset($planExercise['exercise_name']) ? trim((string) $planExercise['exercise_name']) : '';

        if ($rawId !== '') {
            if (isset($this->byId[$rawId])) {
                return $this->result('RESOLVED', $this->byId[$rawId], $rawId, 'exact_id');
            }

            if (ctype_digit($rawId) && strlen($rawId) < 4) {
                $paddedId = str_pad($rawId, 4, '0', STR_PAD_LEFT);
                if (isset($this->byId[$paddedId])) {
                    return $this->result('RESOLVED', $this->byId[$paddedId], $paddedId, 'zero_padded_id');
                }
            }

            return $this->result(
                'UNKNOWN_ID',
                null,
                null,
                'none',
                "data_integrity_fail: unknown exercise_id {$rawId}"
            );
        }

        if ($rawName === '') {
            return $this->result(
                $retryExhausted ? 'NO_ELIGIBLE_REPLACEMENT' : 'NEEDS_REVIEW',
                null,
                null,
                'none',
                $retryExhausted
                    ? 'no_eligible_replacement_after_retry: route to NEEDS_REVIEW or verified safe fallback'
                    : 'missing_exercise_identifier'
            );
        }

        $normQuery = self::normalizeText($rawName);
        if ($normQuery !== '' && isset($this->byExactName[$normQuery])) {
            $matches = $this->dedupeMatches($this->byExactName[$normQuery]);
            if (count($matches) === 1) {
                $matched = $matches[0]['exercise'];
                $method = $matches[0]['source'];

                return $this->result('RESOLVED', $matched, (string) $matched['exercise_id'], $method);
            }

            return $this->result(
                $retryExhausted ? 'NO_ELIGIBLE_REPLACEMENT' : 'NEEDS_REVIEW',
                null,
                null,
                'ambiguous_exact',
                $retryExhausted
                    ? 'no_eligible_replacement_after_retry: route to NEEDS_REVIEW or verified safe fallback'
                    : "ambiguous_alias_match: {$rawName}"
            );
        }

        $candidates = $this->findFuzzyCandidates($normQuery);
        if ($retryExhausted) {
            foreach ($candidates as $entry) {
                if ($this->checkHardConstraints($entry['exercise'], $userProfile) === null) {
                    return $this->result(
                        'NEEDS_REVIEW',
                        null,
                        null,
                        'fuzzy_requires_review',
                        "no_eligible_replacement_after_retry: route to NEEDS_REVIEW or verified safe fallback",
                        null,
                        $entry['exercise']
                    );
                }
            }

            return $this->result(
                'NO_ELIGIBLE_REPLACEMENT',
                null,
                null,
                'fuzzy',
                'no_eligible_replacement_after_retry: route to NEEDS_REVIEW or verified safe fallback'
            );
        }

        if ($candidates !== []) {
            $top = $candidates[0]['exercise'];
            $violation = $this->checkHardConstraints($top, $userProfile);

            if ($violation !== null) {
                return $this->result(
                    'FUZZY_HARD_CONSTRAINT_VIOLATION',
                    null,
                    null,
                    'fuzzy_rejected',
                    "substitution_rejected: fuzzy candidate {$top['exercise_id']} {$violation['detail']}",
                    $violation['type'],
                    $top
                );
            }

            // Per Baseline v2: fuzzy similarity can retrieve candidates but never authorize substitution silently.
            return $this->result(
                'NEEDS_REVIEW',
                null,
                null,
                'fuzzy_requires_review',
                "fuzzy_match_requires_review: candidate {$top['exercise_id']} ({$top['canonical_name']})",
                null,
                $top
            );
        }

        return $this->result(
            'NEEDS_REVIEW',
            null,
            null,
            'none',
            "unresolved_exercise: {$rawName}"
        );
    }

    /**
     * Validate hard safety constraints on a catalog exercise against user profile.
     *
     * @return array{type: string, detail: string}|null
     */
    public function checkHardConstraints(array $candidate, array $userProfile): ?array
    {
        $availableRaw = (array) ($userProfile['available_equipment'] ?? []);
        if ($availableRaw !== [] && !in_array('all', array_map('strtolower', $availableRaw), true)) {
            $available = array_map(fn ($eq) => self::normalizeEquipment((string) $eq), $availableRaw);
            $exEq = self::normalizeEquipment((string) ($candidate['equipment'] ?? ''));

            if ($exEq === '' || !in_array($exEq, $available, true)) {
                return [
                    'type' => 'equipment_constraint_violation',
                    'detail' => "requires unavailable equipment ({$exEq})",
                ];
            }
        }

        $injuries = array_values(array_filter(array_map(
            fn ($tag) => self::normalizeEquipment((string) $tag),
            (array) ($userProfile['injury_exclusions'] ?? [])
        )));

        if ($injuries !== []) {
            $isVerified = (bool) ($candidate['verified'] ?? $candidate['taxonomy_verified'] ?? false);
            if (!$isVerified) {
                return [
                    'type' => 'unverified_injury_risk',
                    'detail' => 'has unverified injury risk tags',
                ];
            }

            $exTags = array_map(
                fn ($tag) => self::normalizeEquipment((string) $tag),
                (array) ($candidate['injury_exclusion_tags'] ?? [])
            );

            $conflicts = array_values(array_intersect($injuries, $exTags));
            if ($conflicts !== []) {
                return [
                    'type' => 'injury_exclusion_violation',
                    'detail' => 'conflicts with injury exclusion (' . implode(', ', $conflicts) . ')',
                ];
            }
        }

        return null;
    }

    /**
     * @return list<array{exercise: array<string, mixed>, score: float}>
     */
    private function findFuzzyCandidates(string $normQuery): array
    {
        if ($normQuery === '') {
            return [];
        }

        $queryTokens = explode(' ', $normQuery);
        $scored = [];

        foreach ($this->catalog as $item) {
            $names = array_filter(array_merge(
                [(string) ($item['canonical_name'] ?? $item['name'] ?? '')],
                array_map('strval', (array) ($item['aliases'] ?? []))
            ));

            $bestScore = 0.0;
            foreach ($names as $candidateName) {
                $normTarget = self::normalizeText($candidateName);
                if ($normTarget === '') {
                    continue;
                }

                $targetTokens = explode(' ', $normTarget);
                $intersection = count(array_intersect($queryTokens, $targetTokens));
                $union = count(array_unique(array_merge($queryTokens, $targetTokens)));
                $jaccard = $union > 0 ? $intersection / $union : 0.0;

                similar_text($normQuery, $normTarget, $pct);
                $simRatio = $pct / 100.0;

                $score = (0.5 * $jaccard) + (0.5 * $simRatio);
                if ($score > $bestScore) {
                    $bestScore = $score;
                }
            }

            if ($bestScore >= self::FUZZY_THRESHOLD) {
                $scored[] = ['exercise' => $item, 'score' => $bestScore];
            }
        }

        usort($scored, fn (array $a, array $b) => $b['score'] <=> $a['score']);

        return $scored;
    }

    /**
     * @param list<array{exercise: array<string, mixed>, source: string}> $matches
     * @return list<array{exercise: array<string, mixed>, source: string}>
     */
    private function dedupeMatches(array $matches): array
    {
        $seen = [];
        $unique = [];
        foreach ($matches as $entry) {
            $id = (string) ($entry['exercise']['exercise_id'] ?? '');
            if ($id !== '' && !isset($seen[$id])) {
                $seen[$id] = true;
                $unique[] = $entry;
            }
        }

        return $unique;
    }

    /**
     * @return array<string, mixed>
     */
    private function result(
        string $status,
        ?array $catalogExercise,
        ?string $resolvedId,
        string $matchMethod,
        ?string $reason = null,
        ?string $violationType = null,
        ?array $fuzzyCandidate = null
    ): array {
        return [
            'status' => $status,
            'catalog_exercise' => $catalogExercise,
            'resolved_id' => $resolvedId,
            'match_method' => $matchMethod,
            'reason' => $reason,
            'violation_type' => $violationType,
            'fuzzy_candidate' => $fuzzyCandidate,
        ];
    }
}
