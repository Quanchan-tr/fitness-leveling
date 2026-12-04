<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Concerns\HasUuids;
use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;
use Illuminate\Database\Eloquent\Relations\HasMany;
use Illuminate\Database\Eloquent\SoftDeletes;

class Exercise extends Model
{
    use HasFactory, HasUuids, SoftDeletes;

    protected $fillable = [
        'created_by',
        'external_id',
        'name',
        'aliases',
        'description',
        'muscle_group',
        'category',
        'movement_pattern',
        'body_part',
        'target_muscle',
        'primary_muscles',
        'secondary_muscles',
        'sub_muscle_targets',
        'equipment',
        'equipment_slug',
        'difficulty',
        'injury_exclusion_tags',
        'rep_range_guidance',
        'source_ids',
        'enrichment_meta',
        'video_url',
        'thumbnail_url',
        'gif_url',
        'instructions',
        'has_pose_check',
        'has_ai_check',
        'pose_rules_key',
        'verified',
        'taxonomy_verified',
        'avg_rating',
        'rating_count',
        'status',
    ];

    protected $casts = [
        'aliases' => 'array',
        'primary_muscles' => 'array',
        'secondary_muscles' => 'array',
        'sub_muscle_targets' => 'array',
        'injury_exclusion_tags' => 'array',
        'rep_range_guidance' => 'array',
        'source_ids' => 'array',
        'enrichment_meta' => 'array',
        'instructions' => 'array',
        'has_pose_check' => 'boolean',
        'has_ai_check' => 'boolean',
        'verified' => 'boolean',
        'taxonomy_verified' => 'boolean',
        'avg_rating' => 'float',
        'rating_count' => 'integer',
    ];

    /**
     * Format the exercise record into the Baseline v2.0.1 canonical catalog structure.
     *
     * @return array<string, mixed>
     */
    public function toBaselineCatalogItem(): array
    {
        return [
            'exercise_id' => (string) ($this->external_id ?: $this->id),
            'uuid' => (string) $this->id,
            'canonical_name' => (string) $this->name,
            'aliases' => array_values((array) ($this->aliases ?? [])),
            'equipment' => (string) ($this->equipment_slug ?: $this->equipment ?: 'body_weight'),
            'movement_pattern' => (string) ($this->movement_pattern ?? 'compound'),
            'difficulty' => (string) ($this->difficulty ?? 'beginner'),
            'primary_muscles' => array_values((array) ($this->primary_muscles ?? [])),
            'secondary_muscles' => array_values((array) ($this->secondary_muscles ?? [])),
            'sub_muscle_targets' => array_values((array) ($this->sub_muscle_targets ?? [])),
            'injury_exclusion_tags' => array_values((array) ($this->injury_exclusion_tags ?? [])),
            'rep_range_guidance' => $this->rep_range_guidance,
            'source_ids' => array_values((array) ($this->source_ids ?? [])),
            'verified' => (bool) $this->taxonomy_verified,
        ];
    }

    public function creator(): BelongsTo
    {
        return $this->belongsTo(User::class, 'created_by');
    }

    public function reports(): HasMany
    {
        return $this->hasMany(ExerciseReport::class);
    }
}
