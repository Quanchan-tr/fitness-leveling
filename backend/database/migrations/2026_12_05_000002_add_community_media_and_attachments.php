<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('community_posts', function (Blueprint $table) {
            $table->json('media_items')->nullable()->after('media_type');
            $table->json('workout_snapshot')->nullable()->after('workout_log_id');
            $table->json('meal_snapshot')->nullable()->after('workout_snapshot');
        });
    }

    public function down(): void
    {
        Schema::table('community_posts', function (Blueprint $table) {
            $table->dropColumn(['media_items', 'workout_snapshot', 'meal_snapshot']);
        });
    }
};
