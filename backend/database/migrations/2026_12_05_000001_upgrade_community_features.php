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
            $table->string('media_url', 500)->nullable()->after('content');
            $table->string('media_type', 20)->nullable()->after('media_url');
        });

        Schema::table('post_comments', function (Blueprint $table) {
            $table->foreignUuid('parent_id')
                ->nullable()
                ->after('post_id')
                ->constrained('post_comments')
                ->cascadeOnDelete();
            $table->unsignedInteger('likes_count')->default(0)->after('content');

            $table->index('parent_id');
        });

        Schema::create('post_comment_likes', function (Blueprint $table) {
            $table->foreignUuid('user_id')->constrained('users')->cascadeOnDelete();
            $table->foreignUuid('comment_id')->constrained('post_comments')->cascadeOnDelete();
            $table->timestamps();

            $table->primary(['user_id', 'comment_id']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('post_comment_likes');

        Schema::table('post_comments', function (Blueprint $table) {
            $table->dropForeign(['parent_id']);
            $table->dropIndex(['parent_id']);
            $table->dropColumn(['parent_id', 'likes_count']);
        });

        Schema::table('community_posts', function (Blueprint $table) {
            $table->dropColumn(['media_url', 'media_type']);
        });
    }
};
