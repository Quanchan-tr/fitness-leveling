<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('workout_logs', function (Blueprint $table) {
            $table->foreignUuid('routine_id')
                ->nullable()
                ->after('user_id')
                ->constrained('workout_routines')
                ->nullOnDelete();
            $table->unsignedInteger('duration_sec')->nullable()->after('notes');
            $table->timestamp('completed_at')->nullable()->after('duration_sec');

            $table->index(['user_id', 'completed_at']);
        });
    }

    public function down(): void
    {
        Schema::table('workout_logs', function (Blueprint $table) {
            $table->dropIndex(['user_id', 'completed_at']);
            $table->dropForeign(['routine_id']);
            $table->dropColumn(['routine_id', 'duration_sec', 'completed_at']);
        });
    }
};
