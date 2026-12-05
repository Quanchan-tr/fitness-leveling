<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('ai_plan_audit_logs', function (Blueprint $table) {
            $table->string('stage_failed', 20)->nullable()->index()->after('action_taken');
            $table->string('error_code', 60)->nullable()->index()->after('stage_failed');
            $table->unsignedInteger('llm_latency_ms')->nullable()->after('error_code');
            $table->unsignedInteger('judge_latency_ms')->nullable()->after('llm_latency_ms');
            $table->unsignedInteger('prompt_tokens')->nullable()->after('judge_latency_ms');
            $table->unsignedInteger('completion_tokens')->nullable()->after('prompt_tokens');
            $table->string('judge_model', 100)->nullable()->after('completion_tokens');
            $table->jsonb('judge_score_json')->nullable()->after('judge_model');
            $table->text('judge_rationale')->nullable()->after('judge_score_json');
            $table->text('raw_response_excerpt')->nullable()->after('judge_rationale');
        });
    }

    public function down(): void
    {
        Schema::table('ai_plan_audit_logs', function (Blueprint $table) {
            $table->dropIndex(['stage_failed']);
            $table->dropIndex(['error_code']);
            $table->dropColumn([
                'stage_failed',
                'error_code',
                'llm_latency_ms',
                'judge_latency_ms',
                'prompt_tokens',
                'completion_tokens',
                'judge_model',
                'judge_score_json',
                'judge_rationale',
                'raw_response_excerpt',
            ]);
        });
    }
};
