<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Concerns\HasUuids;
use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;
use Illuminate\Database\Eloquent\Relations\HasMany;
use Illuminate\Database\Eloquent\SoftDeletes;

class WorkoutLog extends Model
{
    use HasFactory, HasUuids, SoftDeletes;

    protected $fillable = [
        'user_id',
        'routine_id',
        'log_date',
        'notes',
        'duration_sec',
        'completed_at',
        'idempotency_key',
    ];

    protected $casts = [
        'log_date' => 'date',
        'duration_sec' => 'integer',
        'completed_at' => 'datetime',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public function routine(): BelongsTo
    {
        return $this->belongsTo(WorkoutRoutine::class, 'routine_id');
    }

    public function sets(): HasMany
    {
        return $this->hasMany(WorkoutLogSet::class);
    }
}
