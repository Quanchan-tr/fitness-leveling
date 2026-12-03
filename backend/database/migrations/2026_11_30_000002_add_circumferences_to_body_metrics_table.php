<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('body_metrics', function (Blueprint $table) {
            $table->decimal('chest_cm', 5, 2)->nullable()->after('height_cm');
            $table->decimal('waist_cm', 5, 2)->nullable()->after('chest_cm');
            $table->decimal('arm_cm', 5, 2)->nullable()->after('waist_cm');
            $table->decimal('thigh_cm', 5, 2)->nullable()->after('arm_cm');
            $table->decimal('hip_cm', 5, 2)->nullable()->after('thigh_cm');
        });
    }

    public function down(): void
    {
        Schema::table('body_metrics', function (Blueprint $table) {
            $table->dropColumn(['chest_cm', 'waist_cm', 'arm_cm', 'thigh_cm', 'hip_cm']);
        });
    }
};
