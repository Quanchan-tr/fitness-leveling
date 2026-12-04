<?php

declare(strict_types=1);

namespace App\Services\Ai\Baseline;

use InvalidArgumentException;
use RuntimeException;

class BaselineConfigLoader
{
    private array $config;

    public function __construct(?string $configPath = null)
    {
        $path = $configPath ?? dirname(__DIR__, 4) . '/resources/baseline/baseline_knowledge_v2.json';
        if (!is_file($path)) {
            throw new RuntimeException("Baseline config file not found: {$path}");
        }

        $raw = file_get_contents($path);
        if ($raw === false) {
            throw new RuntimeException("Unable to read baseline config file: {$path}");
        }

        $decoded = json_decode($raw, true);
        if (!is_array($decoded)) {
            throw new InvalidArgumentException("Invalid JSON in baseline config file: {$path}");
        }

        $this->config = $decoded;
    }

    public static function fromArray(array $config): self
    {
        $instance = (new \ReflectionClass(self::class))->newInstanceWithoutConstructor();
        $instance->config = $config;

        return $instance;
    }

    public function all(): array
    {
        return $this->config;
    }

    public function get(string $dotPath, mixed $default = null): mixed
    {
        $segments = explode('.', $dotPath);
        $cursor = $this->config;

        foreach ($segments as $segment) {
            if (!is_array($cursor) || !array_key_exists($segment, $cursor)) {
                return $default;
            }
            $cursor = $cursor[$segment];
        }

        return $cursor;
    }

    public function version(): string
    {
        return (string) $this->get('metadata.version', '2.0.1-ready-for-testing');
    }

    public function volumeLandmarksForLevel(string $level): array
    {
        $levelRanges = $this->get("volume_landmarks.level_starting_ranges_h1.{$level}");
        if (is_array($levelRanges) && $levelRanges !== []) {
            return $levelRanges;
        }

        $fallback = $this->get('volume_landmarks.landmarks', []);

        return is_array($fallback) ? $fallback : [];
    }

    public function levelProfile(string $level): array
    {
        $profile = $this->get("level_profiles.{$level}");
        if (is_array($profile)) {
            return $profile;
        }

        $fallback = $this->get('level_profiles.intermediate', []);

        return is_array($fallback) ? $fallback : [];
    }

    public function trainingTrack(string $track): array
    {
        $data = $this->get("training_tracks.{$track}", []);

        return is_array($data) ? $data : [];
    }

    public function estimatedTimeDefaults(): array
    {
        $defaults = $this->get('estimated_time.default_parameters_h1', []);

        return is_array($defaults) ? $defaults : [];
    }

    public function warningLandmarks(): array
    {
        $landmarks = $this->get('volume_accounting.accumulated_load_warning.warning_landmarks_h1', []);

        return is_array($landmarks) ? $landmarks : [];
    }

    public function inputDomains(): array
    {
        $domains = $this->get('input_validation_domains', []);

        return is_array($domains) ? $domains : [];
    }

    public function canonicalMuscleTaxonomy(): array
    {
        $taxonomy = $this->get('canonical_muscle_taxonomy', []);

        return is_array($taxonomy) ? $taxonomy : [];
    }

    /**
     * @return list<string>
     */
    public function validMuscleIds(): array
    {
        $primary = $this->get('canonical_muscle_taxonomy.primary_muscle_groups', []);
        $aux = $this->get('canonical_muscle_taxonomy.auxiliary_muscles', []);

        return array_values(array_unique(array_merge(
            is_array($primary) ? $primary : [],
            is_array($aux) ? $aux : []
        )));
    }

    public function qualityWeights(): array
    {
        $weights = $this->get('validation_engine.layers.program_quality.weights', []);

        return is_array($weights) ? $weights : [
            'volume_and_track_alignment' => 0.4,
            'structure_and_sub_muscle_coverage' => 0.3,
            'recovery_and_time' => 0.3,
        ];
    }

    public function qualityRubric(): array
    {
        $rubric = $this->get('validation_engine.layers.program_quality.rubric_h1', []);

        return is_array($rubric) ? $rubric : [];
    }

    public function calibratedAcceptThreshold(): ?float
    {
        $status = $this->get('validation_engine.layers.program_quality.threshold_status');
        if ($status === 'not_set_until_calibration') {
            return null;
        }

        $threshold = $this->get('validation_engine.layers.program_quality.accept_threshold');

        return is_numeric($threshold) ? (float) $threshold : null;
    }
}
