<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('exercises', function (Blueprint $table) {
            $table->string('equipment_slug', 50)->nullable()->index()->after('equipment');
            $table->jsonb('aliases')->nullable()->after('name');
            $table->jsonb('primary_muscles')->nullable()->after('target_muscle');
            $table->jsonb('sub_muscle_targets')->nullable()->after('secondary_muscles');
            $table->string('movement_pattern', 30)->nullable()->index()->after('category');
            $table->jsonb('injury_exclusion_tags')->nullable()->after('difficulty');
            $table->jsonb('rep_range_guidance')->nullable()->after('injury_exclusion_tags');
            $table->jsonb('source_ids')->nullable()->after('rep_range_guidance');
            $table->jsonb('enrichment_meta')->nullable()->after('source_ids');
            $table->boolean('taxonomy_verified')->default(false)->index()->after('verified');
        });
    }

    public function down(): void
    {
        Schema::table('exercises', function (Blueprint $table) {
            $table->dropColumn([
                'equipment_slug',
                'aliases',
                'primary_muscles',
                'sub_muscle_targets',
                'movement_pattern',
                'injury_exclusion_tags',
                'rep_range_guidance',
                'source_ids',
                'enrichment_meta',
                'taxonomy_verified',
            ]);
        });
    }
};
