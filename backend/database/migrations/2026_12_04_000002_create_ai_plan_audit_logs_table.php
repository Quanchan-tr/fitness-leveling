<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('ai_plan_audit_logs', function (Blueprint $table) {
            $table->uuid('id')->primary();
            $table->uuid('request_id')->index();
            $table->uuid('user_id')->nullable()->index();
            $table->uuid('ai_recommendation_id')->nullable()->index();
            $table->timestamp('logged_at')->index();
            $table->string('user_level', 20)->index();
            $table->string('assessment_confidence', 30);
            $table->string('goal_mode', 20)->index();
            $table->string('prompt_version', 50);
            $table->string('baseline_version', 50);
            $table->unsignedTinyInteger('attempt_number');
            $table->string('safety_status', 20)->index();
            $table->string('data_integrity_status', 20)->index();
            $table->decimal('program_quality_score', 5, 2)->nullable();
            $table->jsonb('score_breakdown')->nullable();
            $table->string('action_taken', 40)->index();
            $table->jsonb('failed_reasons')->nullable();
            $table->jsonb('recovery_warnings')->nullable();
            $table->jsonb('hallucinated_exercises')->nullable();
            $table->jsonb('auto_substituted')->nullable();
            $table->jsonb('needs_review')->nullable();
            $table->timestamps();

            $table->foreign('user_id')->references('id')->on('users')->nullOnDelete();
            $table->foreign('ai_recommendation_id')->references('id')->on('ai_recommendations')->nullOnDelete();
            $table->index(['request_id', 'attempt_number']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('ai_plan_audit_logs');
    }
};
