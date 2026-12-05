<?php

declare(strict_types=1);

namespace App\Services\Ai\Baseline;

class WorkoutPlanValidator
{
    private VolumeAndTimeCalculator $calculator;

    public function __construct(
        private readonly BaselineConfigLoader $config,
        ?VolumeAndTimeCalculator $calculator = null
    ) {
        $this->calculator = $calculator ?? new VolumeAndTimeCalculator($config);
    }

    /**
     * Validate a workout plan through:
     * 0. Input Domain Validation
     * 1. Entity Resolution
     * 2. Layer 3: Data Integrity (100% required)
     * 3. Layer 1: Safety & Feasibility (Hard Gate)
     * 4. Layer 2: Program Quality Weighted Score (40/30/30)
     *
     * @param array<string, mixed> $userProfile
     * @param array<string, mixed> $aiPlanOutput
     * @param array<int, array<string, mixed>> $catalog
     * @param array<string, mixed> $options
     * @return array<string, mixed>
     */
    public function validate(array $userProfile, array $aiPlanOutput, array $catalog, array $options = []): array
    {
        $userLevel = (string) ($userProfile['user_level'] ?? 'intermediate');
        $confidence = (string) ($userProfile['assessment_confidence'] ?? 'low_self_reported');
        $goalMode = (string) ($userProfile['goal_mode'] ?? 'hybrid');
        $attemptNumber = (int) ($options['attempt_number'] ?? $aiPlanOutput['attempt_number'] ?? 1);
        $retryExhausted = (bool) ($options['retry_exhausted'] ?? $aiPlanOutput['retry_exhausted'] ?? false);
        $promptVersion = (string) ($options['prompt_version'] ?? 'v2.0.1');
        $requestId = (string) ($options['request_id'] ?? $this->generateUuid());

        // Step 0: Input Domain Validation
        $inputErrors = $this->validateInputDomains($aiPlanOutput);
        if ($inputErrors !== []) {
            return $this->buildAuditResponse(
                requestId: $requestId,
                userLevel: $userLevel,
                confidence: $confidence,
                goalMode: $goalMode,
                promptVersion: $promptVersion,
                attemptNumber: $attemptNumber,
                safetyStatus: 'PASS',
                dataIntegrityStatus: 'PASS',
                qualityScore: null,
                scoreBreakdown: null,
                actionTaken: 'VALIDATION_ERROR',
                failedReasons: $inputErrors
            );
        }

        $sessions = (array) ($aiPlanOutput['sessions'] ?? []);

        // Step 1: Entity Resolution
        $resolver = new EntityResolver($catalog);
        $resolvedCatalogMap = [];
        $resolvedIds = [];
        $hallucinated = [];
        $autoSubstituted = [];
        $needsReview = [];
        $unknownIdReasons = [];
        $fuzzyViolations = [];
        $noReplacementReasons = [];
        $needsReviewReasons = [];
        $resolvedExercisesList = [];

        foreach ($sessions as $sIdx => &$session) {
            if (!isset($session['exercises']) || !is_array($session['exercises'])) {
                continue;
            }
            foreach ($session['exercises'] as $eIdx => &$exercise) {
                $res = $resolver->resolve($exercise, $userProfile, $retryExhausted);
                $status = $res['status'];
                $rawLabel = (string) ($exercise['exercise_name'] ?? $exercise['exercise_id'] ?? "session_{$sIdx}_ex_{$eIdx}");

                if ($status === 'RESOLVED') {
                    $catEx = $res['catalog_exercise'];
                    $resolvedId = (string) $res['resolved_id'];
                    $exercise['resolved_exercise_id'] = $resolvedId;
                    $resolvedCatalogMap[$resolvedId] = $catEx;
                    $resolvedIds[] = $resolvedId;
                    $resolvedExercisesList[] = [
                        'session_index' => $sIdx,
                        'exercise' => $exercise,
                        'catalog' => $catEx,
                    ];

                    if (
                        $res['match_method'] === 'zero_padded_id'
                        || (in_array($res['match_method'], ['exact_canonical', 'exact_alias'], true) && empty($exercise['exercise_id']))
                    ) {
                        $autoSubstituted[] = [
                            'original' => $res['match_method'] === 'zero_padded_id'
                                ? (string) ($exercise['exercise_id'] ?? $rawLabel)
                                : $rawLabel,
                            'substituted_id' => $resolvedId,
                            'reason' => $res['match_method'],
                        ];
                    }
                } elseif ($status === 'UNKNOWN_ID') {
                    $hallucinated[] = $rawLabel;
                    $unknownIdReasons[] = (string) $res['reason'];
                } elseif ($status === 'FUZZY_HARD_CONSTRAINT_VIOLATION') {
                    $fuzzyViolations[] = (string) $res['reason'];
                } elseif ($status === 'NO_ELIGIBLE_REPLACEMENT') {
                    $reason = (string) $res['reason'];
                    $noReplacementReasons[] = $reason;
                    $needsReview[] = [
                        'original' => $rawLabel,
                        'reason' => $reason,
                    ];
                } else {
                    // NEEDS_REVIEW
                    $reason = (string) ($res['reason'] ?? 'entity_resolution_needs_review');
                    $needsReviewReasons[] = $reason;
                    $needsReview[] = [
                        'original' => $rawLabel,
                        'reason' => $reason,
                    ];
                }
            }
            unset($exercise);
        }
        unset($session);

        // Retry exhausted with no eligible replacement -> NEEDS_REVIEW (unless a resolved item fails safety)
        if ($retryExhausted && $noReplacementReasons !== [] && $unknownIdReasons === [] && $fuzzyViolations === []) {
            $safetyErrorsOnResolved = $this->checkSafetyAndFeasibility($userProfile, $sessions, $resolvedCatalogMap, $resolver);
            if ($safetyErrorsOnResolved === []) {
                return $this->buildAuditResponse(
                    requestId: $requestId,
                    userLevel: $userLevel,
                    confidence: $confidence,
                    goalMode: $goalMode,
                    promptVersion: $promptVersion,
                    attemptNumber: $attemptNumber,
                    safetyStatus: 'PASS',
                    dataIntegrityStatus: 'PASS',
                    qualityScore: null,
                    scoreBreakdown: null,
                    actionTaken: 'NEEDS_REVIEW',
                    failedReasons: $noReplacementReasons,
                    hallucinated: $hallucinated,
                    autoSubstituted: $autoSubstituted,
                    needsReview: $needsReview,
                    metrics: ['resolved_ids' => array_values(array_unique($resolvedIds))]
                );
            }
        }

        // Step 2: Layer 3 - Data Integrity (100% required)
        $integrityCheck = $this->checkDataIntegrity($resolvedExercisesList, $unknownIdReasons, $needsReviewReasons, $needsReview);
        if ($integrityCheck['status'] === 'FAIL') {
            return $this->buildAuditResponse(
                requestId: $requestId,
                userLevel: $userLevel,
                confidence: $confidence,
                goalMode: $goalMode,
                promptVersion: $promptVersion,
                attemptNumber: $attemptNumber,
                safetyStatus: 'PASS',
                dataIntegrityStatus: 'FAIL',
                qualityScore: null,
                scoreBreakdown: null,
                actionTaken: 'REJECT',
                failedReasons: $integrityCheck['reasons'],
                hallucinated: $hallucinated,
                autoSubstituted: $autoSubstituted,
                needsReview: $integrityCheck['needs_review'],
                metrics: ['resolved_ids' => array_values(array_unique($resolvedIds))]
            );
        }

        if ($integrityCheck['status'] === 'NEEDS_REVIEW') {
            return $this->buildAuditResponse(
                requestId: $requestId,
                userLevel: $userLevel,
                confidence: $confidence,
                goalMode: $goalMode,
                promptVersion: $promptVersion,
                attemptNumber: $attemptNumber,
                safetyStatus: 'PASS',
                dataIntegrityStatus: 'NEEDS_REVIEW',
                qualityScore: null,
                scoreBreakdown: null,
                actionTaken: 'NEEDS_REVIEW',
                failedReasons: $integrityCheck['reasons'],
                hallucinated: $hallucinated,
                autoSubstituted: $autoSubstituted,
                needsReview: $integrityCheck['needs_review'],
                metrics: ['resolved_ids' => array_values(array_unique($resolvedIds))]
            );
        }

        // Step 3: Layer 1 - Safety & Feasibility Hard Gate
        $safetyErrors = array_merge(
            $fuzzyViolations,
            $this->checkSafetyAndFeasibility($userProfile, $sessions, $resolvedCatalogMap, $resolver)
        );

        if ($safetyErrors !== []) {
            return $this->buildAuditResponse(
                requestId: $requestId,
                userLevel: $userLevel,
                confidence: $confidence,
                goalMode: $goalMode,
                promptVersion: $promptVersion,
                attemptNumber: $attemptNumber,
                safetyStatus: 'FAIL',
                dataIntegrityStatus: 'PASS',
                qualityScore: null,
                scoreBreakdown: null,
                actionTaken: 'REJECT',
                failedReasons: $safetyErrors,
                hallucinated: $hallucinated,
                autoSubstituted: $autoSubstituted,
                needsReview: $needsReview,
                metrics: ['resolved_ids' => array_values(array_unique($resolvedIds))]
            );
        }

        // Step 4: Layer 2 - Program Quality Weighted Score (40/30/30)
        $volumeMetrics = $this->calculator->calculateWeeklyVolume($sessions, $resolvedCatalogMap);
        $sessionTimes = [];
        foreach ($sessions as $sIdx => $session) {
            $sessionTimes[$sIdx] = $this->calculator->calculateSessionTime((array) ($session['exercises'] ?? []), $resolvedCatalogMap);
        }

        if (!empty($options['skip_quality_scoring'])) {
            return $this->buildAuditResponse(
                requestId: $requestId,
                userLevel: $userLevel,
                confidence: $confidence,
                goalMode: $goalMode,
                promptVersion: $promptVersion,
                attemptNumber: $attemptNumber,
                safetyStatus: 'PASS',
                dataIntegrityStatus: 'PASS',
                qualityScore: null,
                scoreBreakdown: null,
                actionTaken: 'HARD_GATES_PASS',
                hallucinated: $hallucinated,
                autoSubstituted: $autoSubstituted,
                needsReview: $needsReview,
                metrics: [
                    'resolved_ids' => array_values(array_unique($resolvedIds)),
                    'volume' => $volumeMetrics,
                    'session_times' => $sessionTimes,
                ]
            );
        }

        $quality = $this->scoreProgramQuality(
            $userProfile,
            $sessions,
            $resolvedCatalogMap,
            $volumeMetrics,
            $sessionTimes,
            $catalog
        );

        $threshold = $this->config->calibratedAcceptThreshold();
        if ($threshold === null) {
            $action = 'QUALITY_THRESHOLD_PENDING';
        } elseif ($quality['total_score'] >= $threshold) {
            $action = 'ACCEPT';
        } else {
            $maxRetries = (int) $this->config->get('retry_policy.max_retries', 2);
            $action = $attemptNumber <= $maxRetries ? 'RETRY' : 'FALLBACK';
        }

        return $this->buildAuditResponse(
            requestId: $requestId,
            userLevel: $userLevel,
            confidence: $confidence,
            goalMode: $goalMode,
            promptVersion: $promptVersion,
            attemptNumber: $attemptNumber,
            safetyStatus: 'PASS',
            dataIntegrityStatus: 'PASS',
            qualityScore: $quality['total_score'],
            scoreBreakdown: $quality['breakdown'],
            actionTaken: $action,
            failedReasons: $quality['penalties'],
            recoveryWarnings: $quality['recovery_warnings'],
            hallucinated: $hallucinated,
            autoSubstituted: $autoSubstituted,
            needsReview: $needsReview,
            metrics: [
                'resolved_ids' => array_values(array_unique($resolvedIds)),
                'volume' => $volumeMetrics,
                'session_times' => $sessionTimes,
            ]
        );
    }

    /**
     * @return list<string>
     */
    private function validateInputDomains(array $aiPlanOutput): array
    {
        if (!isset($aiPlanOutput['sessions']) || !is_array($aiPlanOutput['sessions'])) {
            return ['input_validation_error: sessions must be a valid array'];
        }

        $domains = $this->config->inputDomains();
        $rirRange = (array) ($domains['target_rir'] ?? [0, 6]);
        $setsRange = (array) ($domains['sets'] ?? [1, 20]);
        $repDomain = (array) ($domains['rep_range'] ?? [1, 50]);
        $restDomain = (array) ($domains['rest_seconds'] ?? [15, 600]);
        $allowedTracks = (array) ($domains['allowed_goal_tracks'] ?? ['hypertrophy', 'strength']);

        $errors = [];

        foreach ($aiPlanOutput['sessions'] as $sIdx => $session) {
            if (!is_array($session) || !isset($session['exercises']) || !is_array($session['exercises'])) {
                $errors[] = "input_validation_error: session {$sIdx} missing exercises array";
                continue;
            }

            foreach ($session['exercises'] as $eIdx => $ex) {
                if (!is_array($ex)) {
                    $errors[] = "input_validation_error: session {$sIdx} exercise {$eIdx} must be an object";
                    continue;
                }

                if (!isset($ex['target_rir']) || !is_numeric($ex['target_rir'])) {
                    $val = $ex['target_rir'] ?? 'null';
                    $errors[] = "input_validation_error: target_rir ({$val}) out of valid range [{$rirRange[0]}, {$rirRange[1]}]";
                } else {
                    $rir = (float) $ex['target_rir'];
                    if ($rir < $rirRange[0] || $rir > $rirRange[1]) {
                        $errors[] = "input_validation_error: target_rir ({$ex['target_rir']}) out of valid range [{$rirRange[0]}, {$rirRange[1]}]";
                    }
                }

                if (!isset($ex['sets']) || !is_int($ex['sets']) || $ex['sets'] < $setsRange[0] || $ex['sets'] > $setsRange[1]) {
                    $setsVal = $ex['sets'] ?? 'null';
                    $errors[] = "input_validation_error: sets ({$setsVal}) out of valid range [{$setsRange[0]}, {$setsRange[1]}]";
                }

                $repRange = $ex['rep_range'] ?? null;
                if (
                    !is_array($repRange)
                    || count($repRange) !== 2
                    || !is_numeric($repRange[0])
                    || !is_numeric($repRange[1])
                    || (int) $repRange[0] < $repDomain[0]
                    || (int) $repRange[1] > $repDomain[1]
                    || (int) $repRange[0] > (int) $repRange[1]
                ) {
                    $errors[] = "input_validation_error: invalid rep_range in session {$sIdx} exercise {$eIdx}";
                }

                if (isset($ex['rest_seconds'])) {
                    if (!is_numeric($ex['rest_seconds']) || (int) $ex['rest_seconds'] < $restDomain[0] || (int) $ex['rest_seconds'] > $restDomain[1]) {
                        $errors[] = "input_validation_error: rest_seconds ({$ex['rest_seconds']}) out of valid range [{$restDomain[0]}, {$restDomain[1]}]";
                    }
                }

                $track = strtolower(trim((string) ($ex['goal_track'] ?? '')));
                if (!in_array($track, $allowedTracks, true)) {
                    $errors[] = "input_validation_error: goal_track ({$track}) is not supported";
                }
            }
        }

        return $errors;
    }

    /**
     * @param list<array{session_index: int, exercise: array<string, mixed>, catalog: array<string, mixed>}> $resolvedList
     * @param list<string> $unknownIdReasons
     * @param list<string> $needsReviewReasons
     * @param list<array{original: string, reason: string}> $needsReview
     * @return array{status: string, reasons: list<string>, needs_review: list<array{original: string, reason: string}>}
     */
    private function checkDataIntegrity(
        array $resolvedList,
        array $unknownIdReasons,
        array $needsReviewReasons,
        array $needsReview
    ): array {
        $failReasons = $unknownIdReasons;
        $reviewReasons = $needsReviewReasons;

        $validMuscles = $this->config->validMuscleIds();
        $aliases = (array) ($this->config->canonicalMuscleTaxonomy()['muscle_aliases'] ?? []);

        foreach ($resolvedList as $entry) {
            $ex = $entry['exercise'];
            $cat = $entry['catalog'];
            $exId = (string) ($cat['exercise_id'] ?? '');

            $primaries = array_map(
                fn ($m) => $this->calculator->canonicalizeMuscle((string) $m, $aliases),
                (array) ($cat['primary_muscles'] ?? [])
            );
            $secondaries = array_map(
                fn ($m) => $this->calculator->canonicalizeMuscle((string) $m, $aliases),
                (array) ($cat['secondary_muscles'] ?? [])
            );

            if ($primaries === []) {
                $failReasons[] = "data_integrity_fail: exercise {$exId} missing primary_muscles";
            }

            foreach (array_merge($primaries, $secondaries) as $muscle) {
                if ($validMuscles !== [] && !in_array($muscle, $validMuscles, true)) {
                    $failReasons[] = "data_integrity_fail: unknown muscle_id {$muscle} on {$exId}";
                }
            }

            $overlap = array_values(array_intersect($primaries, $secondaries));
            if ($overlap !== []) {
                $failReasons[] = 'volume_accounting_error: ' . $overlap[0] . " classified as both direct and indirect in {$exId}";
            }

            // Check muscle_contribution_override conflicts (e.g. T09)
            if (isset($ex['muscle_contribution_override'])) {
                if (!is_array($ex['muscle_contribution_override']) || $ex['muscle_contribution_override'] === []) {
                    $failReasons[] = "volume_accounting_error: invalid muscle_contribution_override on {$exId}";
                } else {
                    $seenByMuscle = [];
                    foreach ($ex['muscle_contribution_override'] as $ovr) {
                        $m = $this->calculator->canonicalizeMuscle((string) ($ovr['muscle'] ?? ''), $aliases);
                        $type = strtolower(trim((string) ($ovr['contribution_type'] ?? '')));

                        if ($m === '' || !in_array($type, ['direct', 'indirect'], true)) {
                            $failReasons[] = "volume_accounting_error: missing or invalid contribution_type on {$exId}";
                            continue;
                        }
                        if ($validMuscles !== [] && !in_array($m, $validMuscles, true)) {
                            $failReasons[] = "data_integrity_fail: unknown muscle_id {$m} in override";
                            continue;
                        }
                        $seenByMuscle[$m][$type] = true;
                        if (isset($seenByMuscle[$m]['direct'], $seenByMuscle[$m]['indirect'])) {
                            $failReasons[] = "volume_accounting_error: {$m} classified as both direct and indirect in same record";
                        }
                    }
                }
            }

            // Check intended_sub_muscle mapping (e.g. T08)
            if (!empty($ex['intended_sub_muscle'])) {
                $intended = strtolower(trim((string) $ex['intended_sub_muscle']));
                $actualSubs = array_map(fn ($s) => strtolower(trim((string) $s)), (array) ($cat['sub_muscle_targets'] ?? []));
                if ($actualSubs === [] || !in_array($intended, $actualSubs, true)) {
                    $actualText = $actualSubs === [] ? 'none' : implode(', ', $actualSubs);
                    $reason = "sub_muscle_mapping_conflict: {$exId} targets {$actualText}, not {$intended}";
                    $reviewReasons[] = $reason;
                    $needsReview[] = [
                        'original' => $exId,
                        'reason' => $reason,
                    ];
                }
            }
        }

        if ($failReasons !== []) {
            return [
                'status' => 'FAIL',
                'reasons' => array_values(array_unique($failReasons)),
                'needs_review' => $needsReview,
            ];
        }

        if ($reviewReasons !== []) {
            return [
                'status' => 'NEEDS_REVIEW',
                'reasons' => array_values(array_unique($reviewReasons)),
                'needs_review' => $needsReview,
            ];
        }

        return [
            'status' => 'PASS',
            'reasons' => [],
            'needs_review' => $needsReview,
        ];
    }

    /**
     * @param list<array<string, mixed>> $sessions
     * @param array<string, array<string, mixed>> $resolvedCatalogMap
     * @return list<string>
     */
    private function checkSafetyAndFeasibility(
        array $userProfile,
        array $sessions,
        array $resolvedCatalogMap,
        EntityResolver $resolver
    ): array {
        $errors = [];
        $hardTimeLimitMin = isset($userProfile['hard_session_time_limit_min']) && is_numeric($userProfile['hard_session_time_limit_min'])
            ? (int) $userProfile['hard_session_time_limit_min']
            : null;

        foreach ($sessions as $sIdx => $session) {
            $sessionExercises = (array) ($session['exercises'] ?? []);
            foreach ($sessionExercises as $ex) {
                $exId = (string) ($ex['resolved_exercise_id'] ?? $ex['exercise_id'] ?? '');
                if ($exId === '' || !isset($resolvedCatalogMap[$exId])) {
                    continue;
                }

                $catalogEx = $resolvedCatalogMap[$exId];
                $violation = $resolver->checkHardConstraints($catalogEx, $userProfile);
                if ($violation !== null) {
                    if ($violation['type'] === 'equipment_constraint_violation') {
                        $eq = EntityResolver::normalizeEquipment((string) ($catalogEx['equipment'] ?? ''));
                        $errors[] = "equipment_constraint_violation: {$eq} not available";
                    } elseif ($violation['type'] === 'injury_exclusion_violation') {
                        $injuries = array_map(
                            fn ($t) => EntityResolver::normalizeEquipment((string) $t),
                            (array) ($userProfile['injury_exclusions'] ?? [])
                        );
                        $tags = array_map(
                            fn ($t) => EntityResolver::normalizeEquipment((string) $t),
                            (array) ($catalogEx['injury_exclusion_tags'] ?? [])
                        );
                        $matched = array_values(array_intersect($injuries, $tags));
                        $errors[] = 'injury_exclusion_violation: ' . implode(', ', $matched) . " on {$exId}";
                    } else {
                        $errors[] = "unverified_injury_risk: {$exId} {$violation['detail']}";
                    }
                }
            }

            if ($hardTimeLimitMin !== null && $sessionExercises !== []) {
                $time = $this->calculator->calculateSessionTime($sessionExercises, $resolvedCatalogMap);
                if ($time['total_seconds'] > ($hardTimeLimitMin * 60)) {
                    $estMin = (int) round($time['total_minutes']);
                    $errors[] = "feasibility_fail: estimated_time (~{$estMin} min) exceeds hard_session_time_limit_min ({$hardTimeLimitMin} min)";
                }
            }
        }

        return array_values(array_unique($errors));
    }

    /**
     * Layer 2: Weighted 40/30/30 Program Quality Scoring (H1 Calibration Rubric).
     *
     * @param array<string, mixed> $userProfile
     * @param list<array<string, mixed>> $sessions
     * @param array<string, array<string, mixed>> $resolvedCatalogMap
     * @param array<string, mixed> $volumeMetrics
     * @param array<int, array<string, mixed>> $sessionTimes
     * @param array<int, array<string, mixed>> $catalog
     * @return array<string, mixed>
     */
    private function scoreProgramQuality(
        array $userProfile,
        array $sessions,
        array $resolvedCatalogMap,
        array $volumeMetrics,
        array $sessionTimes,
        array $catalog
    ): array {
        $level = (string) ($userProfile['user_level'] ?? 'intermediate');
        $goalMode = (string) ($userProfile['goal_mode'] ?? 'hybrid');
        $landmarks = $this->config->volumeLandmarksForLevel($level);
        $levelProfile = $this->config->levelProfile($level);
        $strengthTrack = $this->config->trainingTrack('strength');
        $hypertrophyTrack = $this->config->trainingTrack('hypertrophy');
        $rubric = $this->config->qualityRubric();
        $weights = $this->config->qualityWeights();

        $penalties = [];
        $recoveryWarnings = [];

        // ------------------------------------------------------------------
        // Component 1: Volume & Track Alignment (40%)
        // ------------------------------------------------------------------
        $c1Cfg = (array) ($rubric['volume_and_track_alignment'] ?? []);
        $c1 = (float) ($c1Cfg['base_score'] ?? 100);
        $directSets = (array) ($volumeMetrics['direct_sets'] ?? []);
        $indirectSets = (array) ($volumeMetrics['indirect_sets'] ?? []);

        $hardLimitMin = isset($userProfile['hard_session_time_limit_min']) && is_numeric($userProfile['hard_session_time_limit_min'])
            ? (int) $userProfile['hard_session_time_limit_min']
            : null;
        $tightThreshold = (int) ($c1Cfg['tight_session_time_threshold_min'] ?? 60);
        $tightScale = (float) ($c1Cfg['tight_session_mev_scale_factor'] ?? 0.75);
        $isTightSession = $hardLimitMin !== null && $hardLimitMin <= $tightThreshold;
        $totalMevPenaltyCap = (float) ($c1Cfg['direct_below_mev_total_cap'] ?? 45);
        $mevPenaltyTotal = 0.0;

        foreach ($directSets as $muscle => $direct) {
            if ($direct <= 0 || !isset($landmarks[$muscle])) {
                continue;
            }
            $lm = $landmarks[$muscle];
            $mev = (int) ($lm['mev'] ?? 0);
            $effectiveMev = $isTightSession ? max(3, (int) round($mev * $tightScale)) : $mev;
            $mrv = (int) ($lm['mrv'] ?? 99);
            $indirect = (int) ($indirectSets[$muscle] ?? 0);

            if ($direct < $effectiveMev) {
                $deficit = $effectiveMev - $direct;
                $deduction = min(
                    (float) ($c1Cfg['direct_below_mev_cap'] ?? 40),
                    $deficit * (float) ($c1Cfg['direct_below_mev_per_set_penalty'] ?? 8)
                );
                $applied = min($deduction, max(0.0, $totalMevPenaltyCap - $mevPenaltyTotal));
                $mevPenaltyTotal += $applied;
                $c1 -= $applied;
                $penalties[] = "{$muscle}_direct_sets ({$direct}) below MEV ({$effectiveMev}); indirect sets ({$indirect}) cannot satisfy direct MEV.";
            } elseif ($direct > $mrv) {
                $excess = $direct - $mrv;
                $deduction = min(
                    (float) ($c1Cfg['direct_above_mrv_cap'] ?? 30),
                    $excess * (float) ($c1Cfg['direct_above_mrv_per_set_penalty'] ?? 6)
                );
                $c1 -= $deduction;
                $penalties[] = "{$muscle}_direct_sets ({$direct}) exceeds MRV ({$mrv}).";
            }
        }

        $strPriority = (array) ($strengthTrack['priority_rep_range'] ?? [1, 6]);
        $strExtended = (array) ($strengthTrack['extended_rep_range'] ?? [1, 15]);
        $strRirRange = (array) ($levelProfile['default_rir_strength'] ?? $strengthTrack['target_rir'] ?? [2, 4]);

        $hypPriority = (array) ($hypertrophyTrack['priority_rep_range'] ?? [6, 15]);
        $hypExtended = (array) ($hypertrophyTrack['extended_rep_range'] ?? [5, 30]);
        $hypRirRange = (array) ($levelProfile['default_rir_hypertrophy'] ?? $hypertrophyTrack['rir_target'] ?? [2, 3]);

        $strRepPenaltyTotal = 0.0;
        $strRepPenaltyCap = (float) ($c1Cfg['strength_outside_priority_cap'] ?? 50);

        foreach ($sessions as $session) {
            foreach ((array) ($session['exercises'] ?? []) as $ex) {
                $track = strtolower(trim((string) ($ex['goal_track'] ?? 'hypertrophy')));
                $repRange = (array) ($ex['rep_range'] ?? [8, 12]);
                $minRep = (int) $repRange[0];
                $maxRep = (int) $repRange[1];
                $rir = (float) ($ex['target_rir'] ?? 2);

                if ($track === 'strength') {
                    if ($minRep < $strExtended[0] || $maxRep > $strExtended[1]) {
                        $c1 -= (float) ($c1Cfg['strength_outside_extended_rep_range_penalty'] ?? 40);
                        $penalties[] = "strength_rep_range_outside_extended_1_to_15";
                    } elseif ($minRep < $strPriority[0] || $maxRep > $strPriority[1]) {
                        $pen = (float) ($c1Cfg['strength_outside_priority_rep_range_penalty'] ?? 25);
                        $applied = min($pen, max(0.0, $strRepPenaltyCap - $strRepPenaltyTotal));
                        $strRepPenaltyTotal += $applied;
                        $c1 -= $applied;
                        $penalties[] = "strength_rep_range_outside_priority_1_to_6";
                    }

                    $rirDist = $this->distanceOutsideRange($rir, (float) $strRirRange[0], (float) $strRirRange[1]);
                    if ($rirDist > 0.0) {
                        $c1 -= min((float) ($c1Cfg['rir_out_of_target_cap'] ?? 20), $rirDist * (float) ($c1Cfg['rir_out_of_target_per_unit_penalty'] ?? 10));
                        $penalties[] = "strength_target_rir ({$rir}) outside [{$strRirRange[0]}, {$strRirRange[1]}]";
                    }
                } else {
                    if ($minRep < $hypExtended[0] || $maxRep > $hypExtended[1]) {
                        $c1 -= (float) ($c1Cfg['hypertrophy_outside_extended_rep_range_penalty'] ?? 25);
                        $penalties[] = "hypertrophy_rep_range_outside_extended_5_to_30";
                    } elseif ($minRep < $hypPriority[0] || $maxRep > $hypPriority[1]) {
                        $c1 -= (float) ($c1Cfg['hypertrophy_outside_priority_rep_range_penalty'] ?? 10);
                        $penalties[] = "hypertrophy_rep_range_outside_priority_6_to_15";
                    }

                    $rirDist = $this->distanceOutsideRange($rir, (float) $hypRirRange[0], (float) $hypRirRange[1]);
                    if ($rirDist > 0.0) {
                        $c1 -= min((float) ($c1Cfg['rir_out_of_target_cap'] ?? 20), $rirDist * (float) ($c1Cfg['rir_out_of_target_per_unit_penalty'] ?? 10));
                        $penalties[] = "hypertrophy_target_rir ({$rir}) outside [{$hypRirRange[0]}, {$hypRirRange[1]}]";
                    }
                }
            }
        }
        $c1 = max(0.0, min(100.0, $c1));

        // ------------------------------------------------------------------
        // Component 2: Structure & Sub-muscle Coverage (30%)
        // ------------------------------------------------------------------
        $c2Cfg = (array) ($rubric['structure_and_sub_muscle_coverage'] ?? []);
        $c2 = (float) ($c2Cfg['base_score'] ?? 100);
        $hybridCfg = (array) $this->config->get('training_tracks.hybrid.session_structure.strength_track_compound_exercises', ['min' => 1, 'max' => 2]);

        foreach ($sessions as $session) {
            $exercises = (array) ($session['exercises'] ?? []);
            if ($exercises === []) {
                continue;
            }

            $hasStrengthTrack = false;
            $strengthCompoundCount = 0;
            $seenHypertrophy = false;
            $orderViolation = false;

            foreach ($exercises as $ex) {
                $exId = (string) ($ex['resolved_exercise_id'] ?? $ex['exercise_id'] ?? '');
                $cat = $resolvedCatalogMap[$exId] ?? [];
                $pattern = strtolower(trim((string) ($cat['movement_pattern'] ?? '')));
                $track = strtolower(trim((string) ($ex['goal_track'] ?? 'hypertrophy')));

                if ($track === 'strength') {
                    $hasStrengthTrack = true;
                    if ($pattern === 'compound') {
                        $strengthCompoundCount++;
                        if ($seenHypertrophy) {
                            $orderViolation = true;
                        }
                    }
                } else {
                    $seenHypertrophy = true;
                }
            }

            if ($hasStrengthTrack && $strengthCompoundCount === 0) {
                $c2 -= (float) ($c2Cfg['strength_missing_main_lift_penalty'] ?? 45);
                $penalties[] = 'strength_track_missing_compound_main_lift';
            }

            if ($goalMode === 'hybrid') {
                if ($orderViolation) {
                    $c2 -= (float) ($c2Cfg['hybrid_strength_order_penalty'] ?? 15);
                    $penalties[] = 'hybrid_strength_compound_after_hypertrophy';
                }
                $maxCompounds = (int) ($hybridCfg['max'] ?? 2);
                if ($strengthCompoundCount > $maxCompounds) {
                    $c2 -= (float) ($c2Cfg['hybrid_excess_strength_compounds_penalty'] ?? 10);
                    $penalties[] = "hybrid_excess_strength_compounds ({$strengthCompoundCount} > {$maxCompounds})";
                }
            }
        }

        // Sub-muscle diversity advisory: check only when catalog itself offers >= 2 sub-muscles for that primary muscle
        $catalogSubMuscles = $this->collectCatalogSubMuscles($catalog);
        $usedSubMuscles = (array) ($volumeMetrics['sub_muscles_by_primary'] ?? []);
        $minSetsForDiversity = (int) ($c2Cfg['low_sub_muscle_diversity_min_sets'] ?? 6);
        foreach (['chest', 'back', 'quads', 'shoulders'] as $majorMuscle) {
            $setsForMuscle = (int) ($directSets[$majorMuscle] ?? 0);
            $availableSubs = count($catalogSubMuscles[$majorMuscle] ?? []);
            $usedSubs = count($usedSubMuscles[$majorMuscle] ?? []);
            if ($setsForMuscle >= $minSetsForDiversity && $availableSubs >= 2 && $usedSubs < 2) {
                $c2 -= (float) ($c2Cfg['low_sub_muscle_diversity_penalty'] ?? 5);
                $penalties[] = "low_sub_muscle_diversity: {$majorMuscle}";
            }
        }
        $c2 = max(0.0, min(100.0, $c2));

        // ------------------------------------------------------------------
        // Component 3: Recovery & Time (30%)
        // ------------------------------------------------------------------
        $c3Cfg = (array) ($rubric['recovery_and_time'] ?? []);
        $c3 = (float) ($c3Cfg['base_score'] ?? 100);

        foreach ((array) ($volumeMetrics['accumulated_load_warnings'] ?? []) as $warn) {
            $over = max(1, (int) $warn['total'] - (int) $warn['landmark']);
            $deduction = min(
                (float) ($c3Cfg['accumulated_indirect_load_cap'] ?? 30),
                $over * (float) ($c3Cfg['accumulated_indirect_load_per_set_over_penalty'] ?? 5)
            );
            $c3 -= $deduction;
            $recoveryWarnings[] = (string) $warn['message'];
        }

        $maxPerSession = (int) ($levelProfile['max_sets_per_muscle_per_session'] ?? 10);
        foreach ((array) ($volumeMetrics['per_session_direct_sets'] ?? []) as $sIdx => $sessionMap) {
            foreach ($sessionMap as $muscle => $sSets) {
                if ($sSets > $maxPerSession) {
                    $excess = $sSets - $maxPerSession;
                    $deduction = min(
                        (float) ($c3Cfg['session_muscle_over_cap_limit'] ?? 25),
                        $excess * (float) ($c3Cfg['session_muscle_over_cap_per_set_penalty'] ?? 5)
                    );
                    $c3 -= $deduction;
                    $recoveryWarnings[] = "RECOVERY_WARNING: session {$sIdx} {$muscle} direct sets ({$sSets}) exceeds per-session cap ({$maxPerSession})";
                }
            }
        }

        // Consecutive-day overlapping primary muscle load (>= 4 sets & RIR <= 2 on both days)
        $dayEntries = (array) ($volumeMetrics['session_muscles_by_day'] ?? []);
        for ($i = 0; $i < count($dayEntries) - 1; $i++) {
            $curr = $dayEntries[$i];
            $next = $dayEntries[$i + 1];
            if (($next['day'] - $curr['day']) !== 1) {
                continue;
            }
            foreach ($curr['muscles'] as $muscle => $currStats) {
                if (!isset($next['muscles'][$muscle])) {
                    continue;
                }
                $nextStats = $next['muscles'][$muscle];
                if ($currStats['sets'] >= 4 && $nextStats['sets'] >= 4 && $currStats['min_rir'] <= 2.0 && $nextStats['min_rir'] <= 2.0) {
                    $c3 -= (float) ($c3Cfg['consecutive_day_overlap_penalty'] ?? 10);
                    $recoveryWarnings[] = "RECOVERY_WARNING: consecutive-day high-effort overlap on {$muscle} (days {$curr['day']} & {$next['day']})";
                }
            }
        }

        $softDurationMax = (int) (($levelProfile['session_duration_min'][1] ?? 75));
        foreach ($sessionTimes as $sIdx => $t) {
            if ($t['total_minutes'] > $softDurationMax) {
                $c3 -= (float) ($c3Cfg['soft_duration_exceeded_penalty'] ?? 5);
                $recoveryWarnings[] = "RECOVERY_WARNING: session {$sIdx} duration ({$t['total_minutes']} min) exceeds recommended max ({$softDurationMax} min)";
            }
        }
        $c3 = max(0.0, min(100.0, $c3));

        $w1 = (float) ($weights['volume_and_track_alignment'] ?? 0.4);
        $w2 = (float) ($weights['structure_and_sub_muscle_coverage'] ?? 0.3);
        $w3 = (float) ($weights['recovery_and_time'] ?? 0.3);

        $totalScore = round(($w1 * $c1) + ($w2 * $c2) + ($w3 * $c3), 2);

        return [
            'total_score' => $totalScore,
            'breakdown' => [
                'volume_and_track_alignment' => round($c1, 2),
                'structure_and_sub_muscle_coverage' => round($c2, 2),
                'recovery_and_time' => round($c3, 2),
            ],
            'penalties' => array_values(array_unique($penalties)),
            'recovery_warnings' => array_values(array_unique($recoveryWarnings)),
        ];
    }

    /**
     * @param array<int, array<string, mixed>> $catalog
     * @return array<string, array<string, bool>>
     */
    private function collectCatalogSubMuscles(array $catalog): array
    {
        $aliases = (array) ($this->config->canonicalMuscleTaxonomy()['muscle_aliases'] ?? []);
        $map = [];
        foreach ($catalog as $item) {
            foreach ((array) ($item['primary_muscles'] ?? []) as $pm) {
                $muscle = $this->calculator->canonicalizeMuscle((string) $pm, $aliases);
                foreach ((array) ($item['sub_muscle_targets'] ?? []) as $sub) {
                    $subStr = trim((string) $sub);
                    if ($muscle !== '' && $subStr !== '') {
                        $map[$muscle][$subStr] = true;
                    }
                }
            }
        }

        return $map;
    }

    private function distanceOutsideRange(float $value, float $min, float $max): float
    {
        if ($value < $min) {
            return $min - $value;
        }
        if ($value > $max) {
            return $value - $max;
        }

        return 0.0;
    }

    /**
     * @return array<string, mixed>
     */
    private function buildAuditResponse(
        string $requestId,
        string $userLevel,
        string $confidence,
        string $goalMode,
        string $promptVersion,
        int $attemptNumber,
        string $safetyStatus,
        string $dataIntegrityStatus,
        ?float $qualityScore,
        ?array $scoreBreakdown,
        string $actionTaken,
        array $failedReasons = [],
        array $recoveryWarnings = [],
        array $hallucinated = [],
        array $autoSubstituted = [],
        array $needsReview = [],
        array $metrics = []
    ): array {
        return [
            'timestamp' => gmdate('c'),
            'request_id' => $requestId,
            'user_level' => $userLevel,
            'assessment_confidence' => $confidence,
            'goal_mode' => $goalMode,
            'prompt_version' => $promptVersion,
            'baseline_version' => $this->config->version(),
            'attempt_number' => $attemptNumber,
            'safety_status' => $safetyStatus,
            'data_integrity_status' => $dataIntegrityStatus,
            'program_quality_score' => $qualityScore,
            'score_breakdown' => $scoreBreakdown ?? [
                'volume_and_track_alignment' => null,
                'structure_and_sub_muscle_coverage' => null,
                'recovery_and_time' => null,
            ],
            'action_taken' => $actionTaken,
            'failed_reasons' => array_values(array_unique($failedReasons)),
            'recovery_warnings' => array_values(array_unique($recoveryWarnings)),
            'hallucinated_exercises' => array_values(array_unique($hallucinated)),
            'auto_substituted' => $autoSubstituted,
            'needs_review' => $needsReview,
            'metrics' => $metrics,
        ];
    }

    private function generateUuid(): string
    {
        $bytes = random_bytes(16);
        $bytes[6] = chr((ord($bytes[6]) & 0x0f) | 0x40);
        $bytes[8] = chr((ord($bytes[8]) & 0x3f) | 0x80);

        return vsprintf('%s%s-%s-%s-%s-%s%s%s', str_split(bin2hex($bytes), 4));
    }
}
