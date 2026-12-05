<?php

declare(strict_types=1);

use Database\Seeders\ExerciseDatasetSeeder;
use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    private const NEW_RULE_KEYS = [
        'lunge',
        'glute_bridge',
        'jumping_jack',
        'mountain_climber',
        'wall_sit',
        'bicep_curl',
        'shoulder_press',
        'deadlift',
        'situp',
        'lateral_raise',
    ];

    public function up(): void
    {
        if (! Schema::hasTable('exercises')) {
            return;
        }

        DB::table('exercises')
            ->select(['id', 'name', 'pose_rules_key', 'has_pose_check', 'has_ai_check'])
            ->orderBy('id')
            ->chunkById(200, function ($rows): void {
                foreach ($rows as $row) {
                    $resolved = ExerciseDatasetSeeder::resolvePoseRulesKey((string) $row->name);
                    if ($resolved === null) {
                        continue;
                    }

                    if (
                        $row->pose_rules_key !== $resolved
                        || ! (bool) $row->has_pose_check
                        || ! (bool) $row->has_ai_check
                    ) {
                        DB::table('exercises')
                            ->where('id', $row->id)
                            ->update([
                                'pose_rules_key' => $resolved,
                                'has_pose_check' => true,
                                'has_ai_check' => true,
                            ]);
                    }
                }
            });
    }

    public function down(): void
    {
        if (! Schema::hasTable('exercises')) {
            return;
        }

        DB::table('exercises')
            ->whereIn('pose_rules_key', self::NEW_RULE_KEYS)
            ->update([
                'pose_rules_key' => null,
                'has_pose_check' => false,
                'has_ai_check' => false,
            ]);
    }
};
