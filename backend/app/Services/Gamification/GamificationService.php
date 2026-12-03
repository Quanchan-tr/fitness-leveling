<?php

declare(strict_types=1);

namespace App\Services\Gamification;

use App\Models\NutritionLog;
use App\Models\PoseCheckSession;
use App\Models\User;
use App\Models\WorkoutLog;
use Carbon\Carbon;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

class GamificationService
{
    public const BASE_WORKOUT_XP = 100;
    public const SET_BONUS_XP = 5;
    public const WORKOUT_QUEST_XP = 100;
    public const NUTRITION_QUEST_XP = 50;
    public const POSE_CHECK_QUEST_XP = 75;

    /**
     * Calculate level from total XP.
     * Level 1: 0 - 99 XP
     * Level 2: 100 - 399 XP
     * Level 3: 400 - 899 XP
     * Formula: level = floor(sqrt(XP / 100)) + 1
     */
    public function calculateLevel(int $xp): int
    {
        if ($xp <= 0) {
            return 1;
        }

        return (int) floor(sqrt($xp / 100)) + 1;
    }

    /**
     * Calculate XP required for next level.
     */
    public function getNextLevelXp(int $level): int
    {
        return ($level * $level) * 100;
    }

    /**
     * Calculate current level base XP.
     */
    public function getCurrentLevelBaseXp(int $level): int
    {
        if ($level <= 1) {
            return 0;
        }

        $prev = $level - 1;
        return ($prev * $prev) * 100;
    }

    /**
     * Add XP to user atomically, update level if leveled up, and persist.
     */
    public function addXp(User $user, int $amount): array
    {
        $delta = max(0, $amount);

        return DB::transaction(function () use ($user, $delta): array {
            $lockedUser = User::where('id', $user->id)->lockForUpdate()->firstOrFail();

            $oldXp = (int) ($lockedUser->xp ?? 0);
            $oldLevel = (int) ($lockedUser->level ?? 1);

            $newXp = $oldXp + $delta;
            $newLevel = $this->calculateLevel($newXp);
            $leveledUp = $newLevel > $oldLevel;

            if ($delta > 0 || $newLevel !== $oldLevel) {
                $lockedUser->update([
                    'xp' => $newXp,
                    'level' => $newLevel,
                ]);
            }

            $user->forceFill([
                'xp' => $newXp,
                'level' => $newLevel,
            ]);

            return [
                'xp_earned' => $delta,
                'already_awarded' => false,
                'total_xp' => $newXp,
                'level' => $newLevel,
                'leveled_up' => $leveledUp,
                'next_level_xp' => $this->getNextLevelXp($newLevel),
                'current_level_base_xp' => $this->getCurrentLevelBaseXp($newLevel),
            ];
        });
    }

    /**
     * Grant XP at most once per (user_id, event_key) using the append-only xp_events ledger.
     */
    public function grantXpOnce(
        User $user,
        string $eventKey,
        int $amount,
        string $sourceType,
        ?string $sourceId = null
    ): array {
        $delta = max(0, $amount);

        return DB::transaction(function () use ($user, $eventKey, $delta, $sourceType, $sourceId): array {
            if ($delta <= 0) {
                $fresh = $user->fresh() ?? $user;
                $level = (int) ($fresh->level ?? 1);
                return [
                    'xp_earned' => 0,
                    'already_awarded' => false,
                    'total_xp' => (int) ($fresh->xp ?? 0),
                    'level' => $level,
                    'leveled_up' => false,
                    'next_level_xp' => $this->getNextLevelXp($level),
                    'current_level_base_xp' => $this->getCurrentLevelBaseXp($level),
                ];
            }

            $inserted = DB::table('xp_events')->insertOrIgnore([
                'id' => (string) Str::uuid(),
                'user_id' => $user->id,
                'event_key' => $eventKey,
                'source_type' => $sourceType,
                'source_id' => $sourceId,
                'xp_delta' => $delta,
                'created_at' => now(),
            ]);

            $lockedUser = User::where('id', $user->id)->lockForUpdate()->firstOrFail();

            if ($inserted === 0) {
                $xp = (int) ($lockedUser->xp ?? 0);
                $level = (int) ($lockedUser->level ?? 1);
                $user->forceFill(['xp' => $xp, 'level' => $level]);

                return [
                    'xp_earned' => 0,
                    'already_awarded' => true,
                    'total_xp' => $xp,
                    'level' => $level,
                    'leveled_up' => false,
                    'next_level_xp' => $this->getNextLevelXp($level),
                    'current_level_base_xp' => $this->getCurrentLevelBaseXp($level),
                ];
            }

            $oldXp = (int) ($lockedUser->xp ?? 0);
            $oldLevel = (int) ($lockedUser->level ?? 1);
            $newXp = $oldXp + $delta;
            $newLevel = $this->calculateLevel($newXp);
            $leveledUp = $newLevel > $oldLevel;

            $lockedUser->update([
                'xp' => $newXp,
                'level' => $newLevel,
            ]);

            $user->forceFill(['xp' => $newXp, 'level' => $newLevel]);

            return [
                'xp_earned' => $delta,
                'already_awarded' => false,
                'total_xp' => $newXp,
                'level' => $newLevel,
                'leveled_up' => $leveledUp,
                'next_level_xp' => $this->getNextLevelXp($newLevel),
                'current_level_base_xp' => $this->getCurrentLevelBaseXp($newLevel),
            ];
        });
    }

    /**
     * Award Daily Nutrition Quest XP once per day when logging a meal for today.
     */
    public function recordNutritionQuest(User $user, string $nutritionLogId, ?string $logDate = null): array
    {
        $today = Carbon::today()->toDateString();
        $targetDate = $logDate !== null && $logDate !== ''
            ? Carbon::parse($logDate)->toDateString()
            : $today;

        if ($targetDate !== $today) {
            return $this->grantXpOnce($user, "quest:nutrition:skip:{$nutritionLogId}", 0, 'quest_nutrition', $nutritionLogId);
        }

        return $this->grantXpOnce(
            $user,
            "quest:nutrition:{$today}",
            self::NUTRITION_QUEST_XP,
            'quest_nutrition',
            $nutritionLogId
        );
    }

    /**
     * Award Daily Pose Check Quest XP once per day when completing a pose session.
     */
    public function recordPoseCheckQuest(User $user, string $sessionId, ?Carbon $date = null): array
    {
        $dateStr = ($date ?? Carbon::today())->toDateString();

        return $this->grantXpOnce(
            $user,
            "quest:pose_check:{$dateStr}",
            self::POSE_CHECK_QUEST_XP,
            'quest_pose_check',
            $sessionId
        );
    }

    /**
     * Record workout completion: update streak and award XP idempotently.
     */
    public function recordWorkout(User $user, WorkoutLog $log): array
    {
        $today = Carbon::today();
        $setsCount = $log->sets()->count();
        $xpEarned = self::BASE_WORKOUT_XP + ($setsCount * self::SET_BONUS_XP);

        // Update streak
        $lastActive = $user->last_active_date ? Carbon::parse($user->last_active_date) : null;
        $currentStreak = $user->current_streak ?? 0;

        if ($lastActive === null) {
            $currentStreak = 1;
        } elseif ($lastActive->isToday()) {
            // Already active today, streak doesn't change
        } elseif ($lastActive->isYesterday()) {
            $currentStreak += 1;
        } else {
            // Broken streak, reset to 1
            $currentStreak = 1;
        }

        $user->current_streak = $currentStreak;
        $user->last_active_date = $today->toDateString();
        $user->save();

        // Award XP idempotently per workout log
        $xpResult = $this->grantXpOnce($user, "workout_log:{$log->id}", $xpEarned, 'workout_log', $log->id);

        return [
            ...$xpResult,
            'streak' => $currentStreak,
        ];
    }

    /**
     * Record daily login / active app entry.
     * Increases streak if logged in consecutive days, resets to 1 if a day was skipped.
     */
    public function recordDailyLogin(User $user): int
    {
        $today = Carbon::today();
        $lastActive = $user->last_active_date ? Carbon::parse($user->last_active_date)->startOfDay() : null;
        $currentStreak = $user->current_streak ?? 0;

        if ($lastActive === null) {
            $currentStreak = 1;
            $user->current_streak = $currentStreak;
            $user->last_active_date = $today->toDateString();
            $user->save();
        } elseif ($lastActive->isToday()) {
            // Already active today, streak remains unchanged
            if ($currentStreak <= 0) {
                $currentStreak = 1;
                $user->current_streak = 1;
                $user->save();
            }
        } elseif ($lastActive->copy()->addDay()->isToday()) {
            // Consecutive day login (yesterday was last active)
            $currentStreak += 1;
            $user->current_streak = $currentStreak;
            $user->last_active_date = $today->toDateString();
            $user->save();
        } else {
            // Broken streak (more than 1 day missed), reset to 1
            $currentStreak = 1;
            $user->current_streak = $currentStreak;
            $user->last_active_date = $today->toDateString();
            $user->save();
        }

        return $currentStreak;
    }

    /**
     * Compute dynamic daily quests for today.
     * No separate database table or midnight cronjob needed.
     */
    public function getDailyQuests(User $user, ?Carbon $date = null): array
    {
        $targetDate = $date ?? Carbon::today();
        $dateStr = $targetDate->toDateString();

        $workoutCount = WorkoutLog::query()
            ->where('user_id', $user->id)
            ->whereDate('log_date', $dateStr)
            ->count();

        $nutritionCount = NutritionLog::query()
            ->where('user_id', $user->id)
            ->whereDate('log_date', $dateStr)
            ->count();

        $poseCount = PoseCheckSession::query()
            ->where('user_id', $user->id)
            ->whereDate('created_at', $dateStr)
            ->count();

        return [
            [
                'id' => 'quest_workout',
                'title' => 'Hoàn thành 1 buổi tập',
                'description' => 'Ghi nhận và hoàn thành ít nhất 1 buổi tập trong ngày.',
                'target' => 1,
                'current' => min(1, $workoutCount),
                'completed' => $workoutCount >= 1,
                'xp_reward' => 100,
            ],
            [
                'id' => 'quest_nutrition',
                'title' => 'Ghi nhận dinh dưỡng',
                'description' => 'Ghi lại ít nhất 1 bữa ăn để theo dõi calo và macro.',
                'target' => 1,
                'current' => min(1, $nutritionCount),
                'completed' => $nutritionCount >= 1,
                'xp_reward' => 50,
            ],
            [
                'id' => 'quest_pose_check',
                'title' => 'Kiểm tra kỹ thuật với AI Pose',
                'description' => 'Thực hiện 1 lượt kiểm tra tư thế chuyển động cùng AI Coach.',
                'target' => 1,
                'current' => min(1, $poseCount),
                'completed' => $poseCount >= 1,
                'xp_reward' => 75,
            ],
        ];
    }

    /**
     * Get full RPG profile summary for the user.
     */
    public function getGamificationSummary(User $user): array
    {
        $level = $user->level ?? 1;
        $xp = $user->xp ?? 0;
        $baseXp = $this->getCurrentLevelBaseXp($level);
        $nextXp = $this->getNextLevelXp($level);
        $progressPct = $nextXp > $baseXp 
            ? round((($xp - $baseXp) / ($nextXp - $baseXp)) * 100, 1)
            : 100.0;

        return [
            'level' => $level,
            'xp' => $xp,
            'current_streak' => $user->current_streak ?? 0,
            'last_active_date' => $user->last_active_date ? (string) $user->last_active_date : null,
            'current_level_base_xp' => $baseXp,
            'next_level_xp' => $nextXp,
            'level_progress_percent' => min(100.0, max(0.0, $progressPct)),
            'daily_quests' => $this->getDailyQuests($user),
        ];
    }
}

