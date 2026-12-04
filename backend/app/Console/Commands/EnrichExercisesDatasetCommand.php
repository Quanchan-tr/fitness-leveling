<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Services\Ai\Baseline\BaselineConfigLoader;
use App\Services\Ai\Baseline\EntityResolver;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\File;

class EnrichExercisesDatasetCommand extends Command
{
    protected $signature = 'exercises:enrich
        {--input= : Source exercises.json path}
        {--output= : Destination master_exercises_enriched.json path}
        {--audit-report= : Destination curated core audit Markdown path}';

    protected $description = 'Enrich raw exercises.json with Baseline v2.0.1 taxonomy, safety tags, and a curated core pool (150-180 exercises).';

    /** @var array<string, int> */
    private const CURATED_QUOTAS = [
        'chest' => 18,
        'back' => 22,
        'quads' => 18,
        'hamstrings' => 14,
        'glutes' => 14,
        'shoulders' => 20,
        'biceps' => 15,
        'triceps' => 15,
        'calves' => 10,
        'core' => 18,
    ];

    /** @var array<string, array<string, mixed>> */
    private const MOCK_CATALOG_OVERRIDES = [
        '0025' => [
            'canonical_name' => 'Barbell Bench Press',
            'aliases' => ['bench press', 'flat barbell bench press', 'bb bench press'],
            'equipment_slug' => 'barbell',
            'movement_pattern' => 'compound',
            'difficulty' => 'intermediate',
            'primary_muscles' => ['chest'],
            'secondary_muscles' => ['front_delts', 'triceps'],
            'sub_muscle_targets' => ['mid_chest'],
            'injury_exclusion_tags' => ['shoulder_impingement', 'acute_pec_strain'],
        ],
        '0314' => [
            'canonical_name' => 'Incline Dumbbell Press',
            'aliases' => ['incline db press', 'dumbbell incline bench press'],
            'equipment_slug' => 'dumbbell',
            'movement_pattern' => 'compound',
            'difficulty' => 'beginner',
            'primary_muscles' => ['chest'],
            'secondary_muscles' => ['front_delts', 'triceps'],
            'sub_muscle_targets' => ['upper_chest'],
            'injury_exclusion_tags' => ['shoulder_impingement'],
        ],
        '0334' => [
            'canonical_name' => 'Dumbbell Lateral Raise',
            'aliases' => ['db lateral raise', 'side lateral raise'],
            'equipment_slug' => 'dumbbell',
            'movement_pattern' => 'isolation',
            'difficulty' => 'beginner',
            'primary_muscles' => ['shoulders'],
            'secondary_muscles' => [],
            'sub_muscle_targets' => ['side_delt'],
            'injury_exclusion_tags' => ['shoulder_impingement'],
        ],
        '0200' => [
            'canonical_name' => 'Cable Triceps Pushdown',
            'aliases' => ['triceps pushdown', 'cable pushdown', 'cable pushdown (with rope attachment)'],
            'equipment_slug' => 'cable',
            'movement_pattern' => 'isolation',
            'difficulty' => 'beginner',
            'primary_muscles' => ['triceps'],
            'secondary_muscles' => [],
            'sub_muscle_targets' => ['triceps_lateral_head'],
            'injury_exclusion_tags' => ['elbow_tendinitis'],
        ],
        '0043' => [
            'canonical_name' => 'Barbell Back Squat',
            'aliases' => ['back squat', 'bb squat', 'barbell full squat'],
            'equipment_slug' => 'barbell',
            'movement_pattern' => 'compound',
            'difficulty' => 'intermediate',
            'primary_muscles' => ['quads'],
            'secondary_muscles' => ['glutes', 'erectors'],
            'sub_muscle_targets' => ['knee_extension_compound'],
            'injury_exclusion_tags' => ['lower_back_pain', 'knee_pain'],
        ],
        '0585' => [
            'canonical_name' => 'Leg Extension',
            'aliases' => ['machine leg extension', 'lever leg extension'],
            'equipment_slug' => 'leverage_machine',
            'movement_pattern' => 'isolation',
            'difficulty' => 'beginner',
            'primary_muscles' => ['quads'],
            'secondary_muscles' => [],
            'sub_muscle_targets' => ['knee_extension_isolation'],
            'injury_exclusion_tags' => ['knee_pain'],
        ],
        '0027' => [
            'canonical_name' => 'Barbell Bent Over Row',
            'aliases' => ['barbell row', 'bb row'],
            'equipment_slug' => 'barbell',
            'movement_pattern' => 'compound',
            'difficulty' => 'intermediate',
            'primary_muscles' => ['back'],
            'secondary_muscles' => ['biceps', 'rear_delts'],
            'sub_muscle_targets' => ['upper_back_row'],
            'injury_exclusion_tags' => ['lower_back_pain'],
        ],
        '0294' => [
            'canonical_name' => 'Dumbbell Biceps Curl',
            'aliases' => ['db curl', 'bicep curl'],
            'equipment_slug' => 'dumbbell',
            'movement_pattern' => 'isolation',
            'difficulty' => 'beginner',
            'primary_muscles' => ['biceps'],
            'secondary_muscles' => [],
            'sub_muscle_targets' => ['biceps_isolation'],
            'injury_exclusion_tags' => ['elbow_tendinitis'],
        ],
    ];

    public function handle(): int
    {
        $inputPath = (string) ($this->option('input') ?: database_path('data/exercises.json'));
        $outputPath = (string) ($this->option('output') ?: database_path('data/master_exercises_enriched.json'));
        $auditPath = (string) ($this->option('audit-report') ?: dirname(base_path()) . '/docs/baseline_v2/curated_core_audit.md');

        if (!File::exists($inputPath)) {
            $this->error("Source dataset not found: {$inputPath}");

            return self::FAILURE;
        }

        $raw = json_decode((string) File::get($inputPath), true);
        if (!is_array($raw)) {
            $this->error("Invalid JSON in source dataset: {$inputPath}");

            return self::FAILURE;
        }

        $config = new BaselineConfigLoader();
        $validMuscles = $config->validMuscleIds();

        // Step 1: Enrich all rows deterministically (initially taxonomy_verified = false)
        $enriched = [];
        foreach ($raw as $item) {
            if (!is_array($item)) {
                continue;
            }
            $enriched[] = $this->enrichSingle($item, $validMuscles);
        }

        // Step 2: Select Curated Core (150-180 exercises) and mark taxonomy_verified = true
        $curatedIds = $this->selectCuratedCoreIds($enriched);

        $curatedRows = [];
        foreach ($enriched as &$row) {
            $id = (string) $row['id'];
            $isCurated = isset($curatedIds[$id]);

            if (isset(self::MOCK_CATALOG_OVERRIDES[$id])) {
                $ovr = self::MOCK_CATALOG_OVERRIDES[$id];
                $row['canonical_name'] = $ovr['canonical_name'];
                $row['aliases'] = $ovr['aliases'];
                $row['equipment_slug'] = $ovr['equipment_slug'];
                $row['movement_pattern'] = $ovr['movement_pattern'];
                $row['difficulty'] = $ovr['difficulty'];
                $row['primary_muscles'] = $ovr['primary_muscles'];
                $row['secondary_muscles'] = $ovr['secondary_muscles'];
                $row['sub_muscle_targets'] = $ovr['sub_muscle_targets'];
                $row['injury_exclusion_tags'] = $ovr['injury_exclusion_tags'];
            }

            $source = $isCurated ? 'curated_core_v2.0.1' : 'keyword_rule';
            $row['taxonomy_verified'] = $isCurated;
            $row['source_ids'] = $isCurated ? ['SRC-ACSM-2026', 'SRC-HELMS-PYRAMID'] : [];
            $row['enrichment_meta'] = $this->buildEnrichmentMeta($row, $source, $isCurated);

            if ($isCurated) {
                $curatedRows[] = $row;
            }
        }
        unset($row);

        File::ensureDirectoryExists(dirname($outputPath));
        File::put($outputPath, json_encode($enriched, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) . "\n");

        File::ensureDirectoryExists(dirname($auditPath));
        File::put($auditPath, $this->renderAuditMarkdown($enriched, $curatedRows));

        $this->info(sprintf(
            'Enriched %d exercises (%d curated taxonomy_verified=true). Output: %s | Audit: %s',
            count($enriched),
            count($curatedRows),
            $outputPath,
            $auditPath
        ));

        return self::SUCCESS;
    }

    /**
     * @param array<string, mixed> $item
     * @param list<string> $validMuscles
     * @return array<string, mixed>
     */
    private function enrichSingle(array $item, array $validMuscles): array
    {
        $id = (string) ($item['id'] ?? '');
        $name = trim((string) ($item['name'] ?? 'Unknown Exercise'));
        $lower = strtolower($name);
        $rawTarget = strtolower(trim((string) ($item['target'] ?? '')));
        $rawBodyPart = strtolower(trim((string) ($item['body_part'] ?? $item['bodyPart'] ?? '')));
        $rawEquipment = strtolower(trim((string) ($item['equipment'] ?? 'body weight')));

        $equipmentSlug = $this->normalizeEquipmentSlug($rawEquipment);
        $movementPattern = $this->inferMovementPattern($lower, $rawBodyPart, $rawTarget);

        [$primaryMuscles, $secondaryMuscles] = $this->inferMuscles(
            $lower,
            $rawTarget,
            $rawBodyPart,
            (array) ($item['secondary_muscles'] ?? $item['secondaryMuscles'] ?? []),
            $movementPattern,
            $validMuscles
        );

        $subMuscles = $this->inferSubMuscleTargets($lower, $primaryMuscles, $movementPattern);
        $injuryTags = $this->inferInjuryExclusionTags($lower, $rawTarget, $rawBodyPart, $movementPattern);
        $difficulty = $this->inferDifficulty($lower, $equipmentSlug, $movementPattern);
        $aliases = $this->generateAliases($name);
        $repGuidance = $this->inferRepRangeGuidance($movementPattern);

        return array_merge($item, [
            'id' => $id,
            'canonical_name' => $name,
            'aliases' => $aliases,
            'equipment_slug' => $equipmentSlug,
            'movement_pattern' => $movementPattern,
            'difficulty' => $difficulty,
            'primary_muscles' => $primaryMuscles,
            'secondary_muscles' => $secondaryMuscles,
            'sub_muscle_targets' => $subMuscles,
            'injury_exclusion_tags' => $injuryTags,
            'rep_range_guidance' => $repGuidance,
            'source_ids' => [],
            'taxonomy_verified' => false,
        ]);
    }

    private function normalizeEquipmentSlug(string $raw): string
    {
        $slug = EntityResolver::normalizeEquipment($raw);

        return match ($slug) {
            'olympic_barbell' => 'barbell',
            'resistance_band' => 'band',
            '' => 'body_weight',
            default => $slug,
        };
    }

    private function inferMovementPattern(string $lower, string $bodyPart, string $target): string
    {
        if ($bodyPart === 'cardio' || $target === 'cardiovascular system') {
            return 'cardio';
        }
        if (str_contains($lower, 'stretch') || str_contains($lower, 'yoga') || str_contains($lower, 'foam roll')) {
            return 'mobility';
        }

        $compoundKeywords = [
            'bench press', 'chest press', 'incline press', 'decline press', 'floor press', 'shoulder press',
            'overhead press', 'military press', 'arnold press', 'bradford', 'push press', 'push-up', 'push up',
            'pushup', 'dip', 'row', 'pull-up', 'pull up', 'pullup', 'chin-up', 'chin up', 'pulldown',
            'squat', 'lunge', 'leg press', 'hack squat', 'step-up', 'step up', 'deadlift', 'good morning',
            'clean', 'snatch', 'thruster', 'hip thrust', 'glute bridge', 'glute-ham raise', 'inverted row',
            'muscle up', 'burpee',
        ];
        foreach ($compoundKeywords as $kw) {
            if (str_contains($lower, $kw)) {
                return 'compound';
            }
        }

        return 'isolation';
    }

    /**
     * @param list<string> $rawSecondary
     * @param list<string> $validMuscles
     * @return array{0: list<string>, 1: list<string>}
     */
    private function inferMuscles(
        string $lower,
        string $rawTarget,
        string $rawBodyPart,
        array $rawSecondary,
        string $pattern,
        array $validMuscles
    ): array {
        $primary = $this->mapRawMuscle($rawTarget);

        // Biomechanical corrections for common ExerciseDB target quirks
        if (str_contains($lower, 'squat') || str_contains($lower, 'lunge') || str_contains($lower, 'leg press') || str_contains($lower, 'step-up') || str_contains($lower, 'step up')) {
            if (!str_contains($lower, 'hip thrust') && !str_contains($lower, 'glute')) {
                $primary = 'quads';
                $rawSecondary[] = 'glutes';
            }
        } elseif (str_contains($lower, 'romanian deadlift') || str_contains($lower, 'stiff leg deadlift') || str_contains($lower, 'straight leg deadlift') || str_contains($lower, 'good morning')) {
            $primary = 'hamstrings';
            $rawSecondary[] = 'glutes';
            $rawSecondary[] = 'erectors';
        } elseif (str_contains($lower, 'deadlift')) {
            $primary = 'glutes';
            $rawSecondary[] = 'hamstrings';
            $rawSecondary[] = 'erectors';
        }

        if ($primary === null) {
            $primary = match ($rawBodyPart) {
                'chest' => 'chest',
                'back' => 'back',
                'shoulders' => 'shoulders',
                'upper legs' => 'quads',
                'lower legs' => 'calves',
                'upper arms' => 'biceps',
                'lower arms' => 'forearms',
                'waist' => 'core',
                'cardio' => str_contains($lower, 'mountain climber') ? 'core' : (str_contains($lower, 'jump rope') ? 'calves' : 'quads'),
                default => 'core',
            };
        }

        $isPushUp = str_contains($lower, 'push-up') || str_contains($lower, 'push up') || str_contains($lower, 'pushup');
        if ($isPushUp) {
            if ($primary === 'glutes' || !in_array($primary, ['chest', 'triceps', 'shoulders'], true)) {
                $primary = 'chest';
                $rawSecondary[] = 'triceps';
                $rawSecondary[] = 'shoulders';
            }
            $rawSecondary = array_values(array_filter(
                $rawSecondary,
                fn ($s) => $this->mapRawMuscle(strtolower(trim((string) $s))) !== 'glutes'
            ));
        }

        $isPush = str_contains($lower, 'press') || str_contains($lower, 'dip') || $isPushUp;
        $isPull = str_contains($lower, 'row') || str_contains($lower, 'pull') || str_contains($lower, 'chin') || str_contains($lower, 'face pull');

        $secondaries = [];
        foreach ($rawSecondary as $secRaw) {
            $mapped = $this->mapRawMuscle(strtolower(trim((string) $secRaw)));
            if ($mapped === null) {
                continue;
            }
            if ($mapped === 'shoulders') {
                if ($isPush && $primary !== 'shoulders') {
                    $mapped = 'front_delts';
                } elseif ($isPull && $primary !== 'shoulders') {
                    $mapped = 'rear_delts';
                }
            }
            if ($mapped !== $primary && in_array($mapped, $validMuscles, true)) {
                $secondaries[] = $mapped;
            }
        }

        if (!in_array($primary, $validMuscles, true)) {
            $primary = 'core';
        }

        $secondaries = array_values(array_unique(array_filter(
            $secondaries,
            fn (string $m) => $m !== $primary
        )));

        return [[$primary], $secondaries];
    }

    private function mapRawMuscle(string $raw): ?string
    {
        return match (trim($raw)) {
            'pectorals', 'chest' => 'chest',
            'lats', 'upper back', 'back', 'rhomboids', 'serratus anterior' => 'back',
            'quadriceps', 'quads' => 'quads',
            'hamstrings' => 'hamstrings',
            'glutes' => 'glutes',
            'delts', 'deltoids', 'shoulders', 'rotator cuff' => 'shoulders',
            'biceps', 'brachialis' => 'biceps',
            'triceps' => 'triceps',
            'calves', 'soleus', 'gastrocnemius' => 'calves',
            'abs', 'abdominals', 'core' => 'core',
            'obliques' => 'obliques',
            'spine', 'lower back', 'erectors' => 'erectors',
            'forearms', 'wrist flexors', 'wrist extensors', 'grip' => 'forearms',
            'traps', 'trapezius', 'levator scapulae' => 'traps',
            'adductors' => 'adductors',
            'abductors' => 'abductors',
            default => null,
        };
    }

    /**
     * @param list<string> $primaryMuscles
     * @return list<string>
     */
    private function inferSubMuscleTargets(string $lower, array $primaryMuscles, string $pattern): array
    {
        if ($pattern === 'cardio') {
            return ['cardio_conditioning'];
        }
        if ($pattern === 'mobility') {
            return ['mobility_stretch'];
        }

        $primary = $primaryMuscles[0] ?? 'core';

        return match ($primary) {
            'chest' => str_contains($lower, 'incline')
                ? ['upper_chest']
                : (str_contains($lower, 'decline') || str_contains($lower, 'dip') ? ['lower_chest'] : ['mid_chest']),
            'back' => (str_contains($lower, 'pulldown') || str_contains($lower, 'pull-up') || str_contains($lower, 'pull up') || str_contains($lower, 'chin'))
                ? ['lats_vertical_pull']
                : (str_contains($lower, 'pullover') ? ['lats_isolation'] : ['upper_back_row']),
            'erectors' => ['lower_back_erectors'],
            'shoulders' => (str_contains($lower, 'rear') || str_contains($lower, 'reverse fly') || str_contains($lower, 'face pull'))
                ? ['rear_delt']
                : (str_contains($lower, 'lateral') || str_contains($lower, 'side raise') || str_contains($lower, 'upright') ? ['side_delt'] : ['front_delt']),
            'quads' => $pattern === 'compound' ? ['knee_extension_compound'] : ['knee_extension_isolation'],
            'hamstrings' => str_contains($lower, 'curl') ? ['knee_flexion_hamstring'] : ['hip_hinge_hamstring'],
            'glutes' => (str_contains($lower, 'abduct') || str_contains($lower, 'side')) ? ['hip_abduction_glute'] : ['hip_extension_glute'],
            'biceps' => str_contains($lower, 'incline')
                ? ['biceps_long_head']
                : (str_contains($lower, 'preacher') || str_contains($lower, 'concentration') ? ['biceps_short_head'] : ['biceps_isolation']),
            'triceps' => $pattern === 'compound'
                ? ['triceps_compound']
                : (str_contains($lower, 'overhead') || str_contains($lower, 'skull') || str_contains($lower, 'lying') ? ['triceps_long_head'] : ['triceps_lateral_head']),
            'calves' => str_contains($lower, 'seated') ? ['soleus'] : ['gastrocnemius'],
            'core', 'obliques' => str_contains($lower, 'plank') || str_contains($lower, 'rollout')
                ? ['anti_extension_core']
                : (str_contains($lower, 'twist') || str_contains($lower, 'side') || $primary === 'obliques' ? ['obliques_rotation'] : ['anterior_core_flexion']),
            'traps' => ['upper_traps'],
            'forearms' => ['forearms_grip'],
            'adductors' => ['hip_adduction'],
            'abductors' => ['hip_abduction_glute'],
            default => ['general_resistance'],
        };
    }

    /**
     * @return list<string>
     */
    private function inferInjuryExclusionTags(string $lower, string $rawTarget, string $rawBodyPart, string $pattern): array
    {
        if ($pattern === 'mobility') {
            return [];
        }

        $tags = [];

        if (
            str_contains($lower, 'squat') || str_contains($lower, 'lunge') || str_contains($lower, 'leg extension')
            || str_contains($lower, 'leg press') || str_contains($lower, 'step-up') || str_contains($lower, 'jump')
        ) {
            $tags[] = 'knee_pain';
        }

        if (
            str_contains($lower, 'deadlift') || str_contains($lower, 'squat') || str_contains($lower, 'bent over')
            || str_contains($lower, 'good morning') || str_contains($lower, 'hyperextension') || str_contains($lower, 'back extension')
            || str_contains($lower, 't-bar') || str_contains($lower, 'pendlay')
        ) {
            $tags[] = 'lower_back_pain';
        }

        if (
            str_contains($lower, 'bench press') || str_contains($lower, 'overhead') || str_contains($lower, 'shoulder press')
            || str_contains($lower, 'military press') || str_contains($lower, 'lateral raise') || str_contains($lower, 'upright row')
            || str_contains($lower, 'dip') || str_contains($lower, 'behind head') || str_contains($lower, 'behind neck')
            || str_contains($lower, 'fly') || str_contains($lower, 'arnold press')
        ) {
            $tags[] = 'shoulder_impingement';
        }

        if ($rawTarget === 'pectorals' && (str_contains($lower, 'bench') || str_contains($lower, 'dip') || str_contains($lower, 'fly'))) {
            $tags[] = 'acute_pec_strain';
        }

        if (
            str_contains($lower, 'curl') || str_contains($lower, 'pushdown') || str_contains($lower, 'skull')
            || str_contains($lower, 'triceps extension') || str_contains($lower, 'tricep extension') || str_contains($lower, 'dip')
        ) {
            $tags[] = 'elbow_tendinitis';
        }

        if (str_contains($lower, 'wrist') || str_contains($lower, 'push-up') || str_contains($lower, 'push up') || str_contains($lower, 'front squat')) {
            $tags[] = 'wrist_pain';
        }

        return array_values(array_unique($tags));
    }

    private function inferDifficulty(string $lower, string $equipmentSlug, string $pattern): string
    {
        if (str_contains($lower, 'snatch') || str_contains($lower, 'clean') || str_contains($lower, 'muscle up') || str_contains($lower, 'pistol') || str_contains($lower, 'one arm') || str_contains($lower, 'dragon flag')) {
            return 'advanced';
        }
        if ($pattern === 'compound' && in_array($equipmentSlug, ['barbell', 'kettlebell'], true)) {
            return 'intermediate';
        }

        return 'beginner';
    }

    /**
     * @return list<string>
     */
    private function generateAliases(string $name): array
    {
        $lower = strtolower(trim($name));
        $aliases = [];

        if (str_contains($lower, 'barbell ')) {
            $aliases[] = str_replace('barbell ', 'bb ', $lower);
        }
        if (str_contains($lower, 'dumbbell ')) {
            $aliases[] = str_replace('dumbbell ', 'db ', $lower);
        }
        if (str_contains($lower, 'romanian deadlift')) {
            $aliases[] = 'rdl';
        }
        if (str_contains($lower, 'overhead press') || str_contains($lower, 'military press')) {
            $aliases[] = 'ohp';
        }

        return array_values(array_unique(array_filter($aliases, fn (string $a) => $a !== $lower)));
    }

    /**
     * @return array<string, list<int>>
     */
    private function inferRepRangeGuidance(string $pattern): array
    {
        return match ($pattern) {
            'compound' => ['strength' => [1, 6], 'hypertrophy' => [6, 12]],
            'isolation' => ['hypertrophy' => [8, 20]],
            default => ['hypertrophy' => [10, 20]],
        };
    }

    /**
     * Select 150-180 clean, canonical resistance exercises evenly covering all 10 primary muscle groups.
     *
     * @param list<array<string, mixed>> $enriched
     * @return array<string, bool>
     */
    private function selectCuratedCoreIds(array $enriched): array
    {
        $selected = [];

        // Always include the 8 mock catalog exercises first
        foreach (array_keys(self::MOCK_CATALOG_OVERRIDES) as $mockId) {
            $selected[$mockId] = true;
        }

        $allowedEquipment = [
            'barbell' => 100,
            'dumbbell' => 98,
            'cable' => 94,
            'leverage_machine' => 92,
            'body_weight' => 90,
            'ez_barbell' => 82,
            'smith_machine' => 78,
            'kettlebell' => 74,
            'weighted' => 70,
            'assisted' => 66,
        ];

        $byMuscle = [];
        $seenNames = [];
        foreach ($enriched as $row) {
            $id = (string) $row['id'];
            $primary = (string) ($row['primary_muscles'][0] ?? '');
            if (!isset(self::CURATED_QUOTAS[$primary])) {
                continue;
            }
            if (!in_array($row['movement_pattern'], ['compound', 'isolation'], true)) {
                continue;
            }
            $eq = (string) $row['equipment_slug'];
            if (!isset($allowedEquipment[$eq])) {
                continue;
            }

            $lower = strtolower((string) $row['canonical_name']);
            if ($this->isNoisyVariantName($lower) && !isset(self::MOCK_CATALOG_OVERRIDES[$id])) {
                continue;
            }
            if (isset($seenNames[$lower]) && !isset(self::MOCK_CATALOG_OVERRIDES[$id])) {
                continue;
            }
            $seenNames[$lower] = true;

            $score = $allowedEquipment[$eq];
            if ($row['movement_pattern'] === 'compound') {
                $score += 12;
            }
            if (!str_contains($lower, '(') && !str_contains($lower, 'v.')) {
                $score += 8;
            }
            if (strlen($lower) <= 30) {
                $score += 5;
            }

            $byMuscle[$primary][] = [
                'id' => $id,
                'score' => $score,
                'name' => $lower,
                'eq' => $eq,
                'sub' => (string) ($row['sub_muscle_targets'][0] ?? ''),
            ];
        }

        foreach (self::CURATED_QUOTAS as $muscle => $quota) {
            $pool = $byMuscle[$muscle] ?? [];
            usort($pool, fn (array $a, array $b) => [$b['score'], $a['id']] <=> [$a['score'], $b['id']]);

            $count = 0;
            $seenSubs = [];
            $seenEq = [];
            foreach ($pool as $entry) {
                if (isset($selected[$entry['id']])) {
                    $count++;
                    $seenSubs[$entry['sub']] = true;
                    $seenEq[$entry['eq']] = ($seenEq[$entry['eq']] ?? 0) + 1;
                }
            }

            // Pass 1: maximize sub-muscle diversity
            foreach ($pool as $entry) {
                if ($count >= $quota) {
                    break;
                }
                if (!isset($selected[$entry['id']]) && !isset($seenSubs[$entry['sub']])) {
                    $selected[$entry['id']] = true;
                    $seenSubs[$entry['sub']] = true;
                    $seenEq[$entry['eq']] = ($seenEq[$entry['eq']] ?? 0) + 1;
                    $count++;
                }
            }

            // Pass 2: ensure equipment diversity (at least 1 each of dumbbell, body_weight, cable, leverage_machine, barbell if available)
            foreach (['body_weight', 'dumbbell', 'cable', 'leverage_machine', 'barbell'] as $targetEq) {
                if ($count >= $quota) {
                    break;
                }
                if (($seenEq[$targetEq] ?? 0) >= 2) {
                    continue;
                }
                foreach ($pool as $entry) {
                    if ($count >= $quota || ($seenEq[$targetEq] ?? 0) >= 2) {
                        break;
                    }
                    if (!isset($selected[$entry['id']]) && $entry['eq'] === $targetEq) {
                        $selected[$entry['id']] = true;
                        $seenEq[$targetEq] = ($seenEq[$targetEq] ?? 0) + 1;
                        $count++;
                    }
                }
            }

            // Pass 3: fill remaining quota with per-equipment cap so barbell doesn't monopolize
            foreach ($pool as $entry) {
                if ($count >= $quota) {
                    break;
                }
                if (!isset($selected[$entry['id']]) && ($seenEq[$entry['eq']] ?? 0) < 5) {
                    $selected[$entry['id']] = true;
                    $seenEq[$entry['eq']] = ($seenEq[$entry['eq']] ?? 0) + 1;
                    $count++;
                }
            }

            // Pass 4: top off if still under quota
            foreach ($pool as $entry) {
                if ($count >= $quota) {
                    break;
                }
                if (!isset($selected[$entry['id']])) {
                    $selected[$entry['id']] = true;
                    $count++;
                }
            }
        }

        return $selected;
    }

    private function isNoisyVariantName(string $lower): bool
    {
        $noisePatterns = [
            '(male)', '(female)', '(back pov)', '(side pov)', 'v. 2', 'v. 3',
            'with towel', 'on knees', 'behind head', 'behind neck', 'guillotine',
            'sissy', 'balance board', 'ankle circles', 'rocking', 'throw down',
            'exercise ball', 'with arm blaster', 'to shoulder press', 'to press',
            'from bench', 'clean and press', 'overhead squat', 'snatch', 'power clean',
            'leg kick', 'clock push', 'push-up to', 'push up to', 'inside leg', 'outside leg',
        ];
        foreach ($noisePatterns as $pattern) {
            if (str_contains($lower, $pattern)) {
                return true;
            }
        }

        return false;
    }

    /**
     * @param array<string, mixed> $row
     * @return array<string, array{value: mixed, source: string, verified: bool}>
     */
    private function buildEnrichmentMeta(array $row, string $source, bool $verified): array
    {
        return [
            'equipment_slug' => ['value' => $row['equipment_slug'], 'source' => $source, 'verified' => $verified],
            'movement_pattern' => ['value' => $row['movement_pattern'], 'source' => $source, 'verified' => $verified],
            'primary_muscles' => ['value' => $row['primary_muscles'], 'source' => $source, 'verified' => $verified],
            'secondary_muscles' => ['value' => $row['secondary_muscles'], 'source' => $source, 'verified' => $verified],
            'sub_muscle_targets' => ['value' => $row['sub_muscle_targets'], 'source' => $source, 'verified' => $verified],
            'injury_exclusion_tags' => ['value' => $row['injury_exclusion_tags'], 'source' => $source, 'verified' => $verified],
        ];
    }

    /**
     * @param list<array<string, mixed>> $all
     * @param list<array<string, mixed>> $curated
     */
    private function renderAuditMarkdown(array $all, array $curated): string
    {
        $byMuscle = [];
        $byEquip = [];
        foreach ($curated as $row) {
            $pm = (string) ($row['primary_muscles'][0] ?? 'other');
            $eq = (string) ($row['equipment_slug'] ?? 'unknown');
            $byMuscle[$pm] = ($byMuscle[$pm] ?? 0) + 1;
            $byEquip[$eq] = ($byEquip[$eq] ?? 0) + 1;
        }
        ksort($byMuscle);
        arsort($byEquip);

        $lines = [
            '# Curated Core Exercise Pool — Audit Report (Baseline v2.0.1)',
            '',
            sprintf('- **Total dataset exercises enriched:** %d (`taxonomy_verified = false` by default)', count($all)),
            sprintf('- **Curated Core Pool (`taxonomy_verified = true`):** %d exercises', count($curated)),
            '- **Sources:** `SRC-ACSM-2026`, `SRC-HELMS-PYRAMID`, `curated_core_v2.0.1`',
            '',
            '## Distribution by Primary Muscle Group',
            '',
            '| Muscle Group | Curated Count |',
            '| :--- | :---: |',
        ];
        foreach ($byMuscle as $m => $c) {
            $lines[] = "| `{$m}` | {$c} |";
        }

        $lines[] = '';
        $lines[] = '## Distribution by Equipment Slug';
        $lines[] = '';
        $lines[] = '| Equipment | Curated Count |';
        $lines[] = '| :--- | :---: |';
        foreach ($byEquip as $eq => $c) {
            $lines[] = "| `{$eq}` | {$c} |";
        }

        $lines[] = '';
        $lines[] = '## Full Curated Core List (Ready for Quick Audit)';
        $lines[] = '';
        $lines[] = '| ID | Canonical Name | Equipment | Pattern | Primary | Secondary | Sub-Muscles | Injury Exclusions |';
        $lines[] = '| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |';

        usort($curated, fn (array $a, array $b) => [$a['primary_muscles'][0] ?? '', $a['id']] <=> [$b['primary_muscles'][0] ?? '', $b['id']]);
        foreach ($curated as $row) {
            $lines[] = sprintf(
                '| `%s` | %s | `%s` | `%s` | `%s` | %s | `%s` | %s |',
                $row['id'],
                str_replace('|', '/', (string) $row['canonical_name']),
                $row['equipment_slug'],
                $row['movement_pattern'],
                implode(', ', (array) $row['primary_muscles']),
                $row['secondary_muscles'] !== [] ? '`' . implode(', ', (array) $row['secondary_muscles']) . '`' : '—',
                implode(', ', (array) $row['sub_muscle_targets']),
                $row['injury_exclusion_tags'] !== [] ? '`' . implode(', ', (array) $row['injury_exclusion_tags']) . '`' : '—'
            );
        }

        return implode("\n", $lines) . "\n";
    }
}
