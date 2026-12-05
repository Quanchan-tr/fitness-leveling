'use strict';
'use client';

import React, { useState } from 'react';
import {
  CommunityMediaItem,
  CommunityPost,
  CommunityWorkoutSnapshot,
  RoutineItem,
} from '@/types/fittrack.types';
import { useFitness, DEFAULT_AVATAR } from '@/contexts/FitnessContext';
import {
  Heart,
  MessageCircle,
  Share2,
  BookmarkPlus,
  ChevronLeft,
  ChevronRight,
  Clock,
  Dumbbell,
  Utensils,
  Check,
  Flame,
  Award,
  Video,
  Send,
  Folder,
  X,
  Plus,
} from 'lucide-react';

interface FeedPostCardProps {
  post: CommunityPost;
}

function snapshotToRoutineItem(snapshot: CommunityWorkoutSnapshot): RoutineItem {
  return {
    id: snapshot.id || `shared-${Date.now()}`,
    title: snapshot.title,
    restTimerSeconds: 60,
    exercises: snapshot.exercises.map((ex, idx) => ({
      exercise: {
        id: ex.exercise_id || `shared-ex-${idx}`,
        name: ex.name,
        targetMuscles: ex.target_muscle ? [ex.target_muscle] : ['Toàn thân'],
        equipment: ex.equipment || 'bodyweight',
        type: 'weight_reps',
      },
      sets:
        ex.sets.length > 0
          ? ex.sets.map((s, sIdx) => ({
              setNumber: s.set_number || sIdx + 1,
              weightKg: s.weight_kg,
              reps: s.reps,
              durationSeconds: s.duration_sec,
            }))
          : [{ setNumber: 1, weightKg: 20, reps: 10 }],
    })),
    createdBy: {
      userId: 'community',
      username: 'FitTrack Community',
      avatarUrl: DEFAULT_AVATAR,
    },
  };
}

export const FeedPostCard: React.FC<FeedPostCardProps> = ({ post }) => {
  const { toggleLikePost, addComment, fetchPostComments, cloneRoutine, folders, createFolder } = useFitness();

  const [lightboxIndex, setLightboxIndex] = useState<number | null>(null);
  const [isWorkoutDetailOpen, setIsWorkoutDetailOpen] = useState(false);
  const [isMealDetailOpen, setIsMealDetailOpen] = useState(false);
  const [isCommentsOpen, setIsCommentsOpen] = useState(false);
  const [isLoadingComments, setIsLoadingComments] = useState(false);
  const [hasLoadedComments, setHasLoadedComments] = useState(false);
  const [commentInput, setCommentInput] = useState('');
  const [clonedSuccess, setClonedSuccess] = useState(false);
  const [copiedLink, setCopiedLink] = useState(false);

  const [isSaveModalOpen, setIsSaveModalOpen] = useState(false);
  const [selectedFolderId, setSelectedFolderId] = useState<string>('');
  const [isCreatingFolder, setIsCreatingFolder] = useState(false);
  const [newFolderName, setNewFolderName] = useState('');

  const mediaItems: CommunityMediaItem[] =
    post.mediaItems && post.mediaItems.length > 0
      ? post.mediaItems
      : [
          ...(post.videoUrl ? [{ url: post.videoUrl, type: 'video' as const }] : []),
          ...(post.images || []).map((url) => ({ url, type: 'image' as const })),
        ];
  const imageItems = mediaItems.filter((m) => m.type !== 'video');
  const videoItem = mediaItems.find((m) => m.type === 'video');

  const workoutSnapshot: CommunityWorkoutSnapshot | undefined =
    post.workoutSnapshot ||
    (post.attachedRoutine
      ? {
          source: 'routine',
          id: post.attachedRoutine.id,
          title: post.attachedRoutine.title,
          exercises: post.attachedRoutine.exercises.map((ex) => ({
            exercise_id: ex.exercise.id,
            name: ex.exercise.name,
            target_muscle: ex.exercise.targetMuscles?.[0],
            equipment: ex.exercise.equipment,
            sets: ex.sets.map((s, idx) => ({
              set_number: s.setNumber || idx + 1,
              weight_kg: s.weightKg,
              reps: s.reps,
              duration_sec: s.durationSeconds,
            })),
          })),
        }
      : undefined);

  const mealSnapshot = post.mealSnapshot;

  const handleConfirmSaveRoutine = () => {
    const targetRoutine =
      post.attachedRoutine || (workoutSnapshot ? snapshotToRoutineItem(workoutSnapshot) : null);
    if (targetRoutine) {
      cloneRoutine(targetRoutine, selectedFolderId ? selectedFolderId : undefined);
      setClonedSuccess(true);
      setIsSaveModalOpen(false);
      setIsWorkoutDetailOpen(false);
      setTimeout(() => setClonedSuccess(false), 3000);
    }
  };

  const handleInlineCreateFolder = (e: React.FormEvent) => {
    e.preventDefault();
    if (newFolderName.trim()) {
      createFolder(newFolderName.trim());
      setNewFolderName('');
      setIsCreatingFolder(false);
    }
  };

  const handleShare = () => {
    if (typeof window !== 'undefined') {
      navigator.clipboard.writeText(`${window.location.origin}/community#${post.id}`).catch(() => {});
      setCopiedLink(true);
      setTimeout(() => setCopiedLink(false), 2500);
    }
  };

  const handleCommentSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (commentInput.trim()) {
      addComment(post.id, commentInput.trim());
      setCommentInput('');
    }
  };

  const handleToggleComments = async () => {
    const nextOpen = !isCommentsOpen;
    setIsCommentsOpen(nextOpen);
    if (nextOpen && !hasLoadedComments) {
      setIsLoadingComments(true);
      try {
        await fetchPostComments(post.id);
      } finally {
        setHasLoadedComments(true);
        setIsLoadingComments(false);
      }
    }
  };

  return (
    <article id={post.id} className="bg-white rounded-2xl border border-slate-200/90 shadow-sm overflow-hidden select-none space-y-4 p-5">
      {/* 1. Header */}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-3">
          <img
            src={post.author.avatar || DEFAULT_AVATAR}
            alt={post.author.name}
            onError={(e) => {
              (e.target as HTMLImageElement).src = DEFAULT_AVATAR;
            }}
            className="w-11 h-11 rounded-full object-cover border border-slate-200 bg-slate-100"
          />
          <div>
            <div className="flex items-center gap-2">
              <span className="font-extrabold text-sm sm:text-base text-slate-900">
                {post.author.name}
              </span>
              <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-slate-900 text-white tabular-nums">
                Lv. {post.author.level}
              </span>
              {post.author.badge && (
                <span className="text-[10px] font-semibold text-orange-700 bg-orange-50 px-1.5 py-0.2 rounded border border-orange-200">
                  {post.author.badge}
                </span>
              )}
            </div>
            <span className="text-[11px] text-slate-400 font-medium">{post.createdAt}</span>
          </div>
        </div>

        {post.hasPoseCheck && (
          <span className="text-[10px] font-bold text-sky-700 bg-sky-50 border border-sky-200 px-2 py-1 rounded-lg flex items-center gap-1">
            <Video className="w-3 h-3 text-sky-600" />
            <span>AI Pose Check</span>
          </span>
        )}
      </div>

      {/* 2. Post Content */}
      {(post.title || post.content) && (
        <div className="space-y-1.5">
          {post.title && (
            <h3 className="font-black text-base sm:text-lg text-slate-900 tracking-tight">
              {post.title}
            </h3>
          )}
          {post.content && (
            <p className="text-xs sm:text-sm text-slate-600 leading-relaxed whitespace-pre-line">
              {post.content}
            </p>
          )}
        </div>
      )}

      {/* 3. Workout Metrics Badges */}
      {post.metrics && (
        <div className="flex flex-wrap gap-2 pt-1 text-xs">
          {post.metrics.durationMinutes && (
            <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-50 border border-slate-200/80 font-bold text-slate-800 tabular-nums">
              <Clock className="w-3.5 h-3.5 text-[#FF5722]" />
              <span>{post.metrics.durationMinutes} phút</span>
            </div>
          )}

          {post.metrics.volumeKg && post.metrics.volumeKg > 0 && (
            <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-50 border border-slate-200/80 font-bold text-slate-800 tabular-nums">
              <Dumbbell className="w-3.5 h-3.5 text-slate-700" />
              <span>{post.metrics.volumeKg.toLocaleString('vi-VN')} kg</span>
            </div>
          )}

          {post.metrics.distanceKm && post.metrics.distanceKm > 0 && (
            <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-slate-50 border border-slate-200/80 font-bold text-slate-800 tabular-nums">
              <Flame className="w-3.5 h-3.5 text-amber-500" />
              <span>{post.metrics.distanceKm} km</span>
            </div>
          )}

          {post.metrics.personalRecords?.map((pr, idx) => (
            <div
              key={`pr-${idx}`}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-emerald-50 border border-emerald-200 font-bold text-emerald-800"
            >
              <Award className="w-3.5 h-3.5 text-emerald-600" />
              <span>Kỷ lục mới: {pr}</span>
            </div>
          ))}
        </div>
      )}

      {/* Video Player */}
      {videoItem && (
        <div className="relative w-full rounded-2xl overflow-hidden bg-black aspect-video max-h-96 border border-slate-200">
          <video src={videoItem.url} controls preload="metadata" className="w-full h-full object-contain" />
        </div>
      )}

      {/* 4. Facebook-style Image Collage Grid */}
      {imageItems.length > 0 && (
        <div className="rounded-2xl overflow-hidden border border-slate-200 bg-slate-100">
          {imageItems.length === 1 && (
            <button
              type="button"
              onClick={() => setLightboxIndex(0)}
              className="w-full block aspect-video max-h-96 cursor-pointer"
            >
              <img src={imageItems[0].url} alt="Post media 1" className="w-full h-full object-cover" />
            </button>
          )}

          {imageItems.length === 2 && (
            <div className="grid grid-cols-2 gap-0.5 h-64">
              {imageItems.map((img, idx) => (
                <button
                  key={`grid2-${idx}`}
                  type="button"
                  onClick={() => setLightboxIndex(idx)}
                  className="w-full h-full overflow-hidden cursor-pointer"
                >
                  <img src={img.url} alt={`Post media ${idx + 1}`} className="w-full h-full object-cover" />
                </button>
              ))}
            </div>
          )}

          {imageItems.length === 3 && (
            <div className="grid grid-cols-2 gap-0.5 h-72">
              <button
                type="button"
                onClick={() => setLightboxIndex(0)}
                className="w-full h-full overflow-hidden cursor-pointer"
              >
                <img src={imageItems[0].url} alt="Post media 1" className="w-full h-full object-cover" />
              </button>
              <div className="grid grid-rows-2 gap-0.5 h-full">
                {[1, 2].map((idx) => (
                  <button
                    key={`grid3-${idx}`}
                    type="button"
                    onClick={() => setLightboxIndex(idx)}
                    className="w-full h-full overflow-hidden cursor-pointer"
                  >
                    <img src={imageItems[idx].url} alt={`Post media ${idx + 1}`} className="w-full h-full object-cover" />
                  </button>
                ))}
              </div>
            </div>
          )}

          {imageItems.length >= 4 && (
            <div className="grid grid-cols-2 grid-rows-2 gap-0.5 h-80">
              {imageItems.slice(0, 4).map((img, idx) => {
                const extra = idx === 3 ? imageItems.length - 4 : 0;
                return (
                  <button
                    key={`grid4-${idx}`}
                    type="button"
                    onClick={() => setLightboxIndex(idx)}
                    className="relative w-full h-full overflow-hidden cursor-pointer"
                  >
                    <img src={img.url} alt={`Post media ${idx + 1}`} className="w-full h-full object-cover" />
                    {extra > 0 && (
                      <div className="absolute inset-0 bg-slate-900/60 flex items-center justify-center text-white text-2xl font-black">
                        +{extra}
                      </div>
                    )}
                  </button>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* 5. Clickable Attached Workout & Meal Summary Cards */}
      {(workoutSnapshot || mealSnapshot) && (
        <div className="space-y-2">
          {workoutSnapshot && (
            <div
              onClick={() => setIsWorkoutDetailOpen(true)}
              className="rounded-2xl border border-slate-200/90 bg-slate-50/80 hover:border-orange-300 hover:bg-orange-50/40 transition-colors p-3.5 flex items-center justify-between gap-3 cursor-pointer"
            >
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-10 h-10 rounded-xl bg-orange-100 text-[#FF5722] flex items-center justify-center shrink-0">
                  <Dumbbell className="w-4 h-4" />
                </div>
                <div className="min-w-0">
                  <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wide block">
                    Buổi tập đính kèm
                  </span>
                  <h4 className="font-extrabold text-sm text-slate-900 truncate">
                    {workoutSnapshot.title}
                  </h4>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {workoutSnapshot.exercises.length} bài tập •{' '}
                    {workoutSnapshot.exercises.reduce((s, e) => s + e.sets.length, 0)} hiệp
                    {workoutSnapshot.total_volume_kg
                      ? ` • ${workoutSnapshot.total_volume_kg.toLocaleString('vi-VN')} kg`
                      : ''}
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2 shrink-0">
                {clonedSuccess && (
                  <span className="text-xs font-bold text-emerald-600 flex items-center gap-1">
                    <Check className="w-3.5 h-3.5" /> Đã lưu
                  </span>
                )}
                <span className="text-xs font-bold text-[#FF5722] whitespace-nowrap">
                  Xem chi tiết ›
                </span>
              </div>
            </div>
          )}

          {mealSnapshot && (
            <div
              onClick={() => setIsMealDetailOpen(true)}
              className="rounded-2xl border border-slate-200/90 bg-emerald-50/40 hover:border-emerald-300 transition-colors p-3.5 flex items-center justify-between gap-3 cursor-pointer"
            >
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-10 h-10 rounded-xl bg-emerald-100 text-emerald-700 flex items-center justify-center shrink-0">
                  <Utensils className="w-4 h-4" />
                </div>
                <div className="min-w-0">
                  <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wide block">
                    Bữa ăn đính kèm
                  </span>
                  <h4 className="font-extrabold text-sm text-slate-900 truncate">
                    {mealSnapshot.title || `Bữa ăn (${mealSnapshot.items.length} món)`}
                  </h4>
                  <p className="text-xs text-slate-600 mt-0.5 tabular-nums">
                    {mealSnapshot.total_calories} kcal • P: {mealSnapshot.total_protein}g • C: {mealSnapshot.total_carbs}g • F: {mealSnapshot.total_fat}g
                  </p>
                </div>
              </div>

              <span className="text-xs font-bold text-emerald-700 whitespace-nowrap shrink-0">
                Xem chi tiết ›
              </span>
            </div>
          )}
        </div>
      )}

      {copiedLink && (
        <div className="text-xs text-emerald-700 bg-emerald-50 px-3 py-1.5 rounded-lg border border-emerald-200 flex items-center gap-1.5">
          <Check className="w-3.5 h-3.5 text-emerald-600" />
          <span>Đã sao chép liên kết bài viết!</span>
        </div>
      )}

      {/* 6. Post Interactions */}
      <div className="flex items-center justify-between pt-3 border-t border-slate-100 text-xs">
        <div className="flex items-center gap-4">
          <button
            type="button"
            onClick={() => toggleLikePost(post.id)}
            className={`flex items-center gap-1.5 font-bold transition-colors cursor-pointer ${
              post.isLiked ? 'text-rose-600' : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <Heart
              className={`w-4 h-4 ${
                post.isLiked ? 'fill-rose-600 text-rose-600' : 'text-slate-500'
              }`}
            />
            <span className="tabular-nums">{post.likesCount}</span>
          </button>

          <button
            type="button"
            onClick={handleToggleComments}
            className="flex items-center gap-1.5 text-slate-500 hover:text-slate-800 font-bold transition-colors cursor-pointer"
          >
            <MessageCircle className="w-4 h-4 text-slate-500" />
            <span className="tabular-nums">{Math.max(post.comments.length, post.commentsCount ?? 0)}</span>
            <span className="hidden sm:inline">bình luận</span>
          </button>
        </div>

        <button
          type="button"
          onClick={handleShare}
          className="flex items-center gap-1 text-slate-500 hover:text-slate-800 font-semibold transition-colors cursor-pointer"
        >
          <Share2 className="w-4 h-4" />
          <span>Chia sẻ</span>
        </button>
      </div>

      {/* 7. Comments Drawer */}
      {isCommentsOpen && (
        <div className="pt-3 border-t border-slate-100 space-y-3">
          <div className="space-y-2 max-h-56 overflow-y-auto pr-1">
            {post.comments.map((comment) => (
              <div
                key={comment.id}
                className="p-2.5 rounded-xl bg-slate-50 border border-slate-200/80 flex items-start gap-2.5 text-xs"
              >
                <img
                  src={comment.authorAvatar || DEFAULT_AVATAR}
                  alt={comment.authorName}
                  onError={(e) => {
                    (e.target as HTMLImageElement).src = DEFAULT_AVATAR;
                  }}
                  className="w-7 h-7 rounded-full object-cover shrink-0"
                />
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-slate-900">{comment.authorName}</span>
                    <span className="text-[10px] text-slate-400">{comment.createdAt}</span>
                  </div>
                  <p className="text-slate-600 mt-0.5">{comment.text}</p>
                </div>
              </div>
            ))}

            {isLoadingComments && post.comments.length === 0 && (
              <div className="text-center py-4 text-xs text-slate-400">Đang tải bình luận...</div>
            )}

            {!isLoadingComments && post.comments.length === 0 && (
              <div className="text-center py-4 text-xs text-slate-400">
                Chưa có bình luận nào. Hãy là người đầu tiên để lại ý kiến!
              </div>
            )}
          </div>

          <form onSubmit={handleCommentSubmit} className="flex items-center gap-2">
            <input
              type="text"
              value={commentInput}
              onChange={(e) => setCommentInput(e.target.value)}
              placeholder="Viết bình luận của bạn..."
              className="flex-1 px-3 py-2 rounded-xl border border-slate-200 text-xs outline-none focus:border-[#FF5722] bg-slate-50"
            />
            <button
              type="submit"
              disabled={!commentInput.trim()}
              className="px-3 py-2 rounded-xl bg-[#FF5722] hover:bg-[#E64A19] disabled:opacity-40 text-white font-bold text-xs transition-colors cursor-pointer shrink-0"
            >
              <Send className="w-3.5 h-3.5" />
            </button>
          </form>
        </div>
      )}

      {/* Fullscreen Image Lightbox */}
      {lightboxIndex !== null && imageItems[lightboxIndex] && (
        <div className="fixed inset-0 z-50 bg-black/95 flex items-center justify-center p-4">
          <button
            type="button"
            onClick={() => setLightboxIndex(null)}
            className="absolute top-4 right-4 w-10 h-10 rounded-full bg-white/15 hover:bg-white/25 text-white flex items-center justify-center cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>

          {imageItems.length > 1 && (
            <div className="absolute top-5 left-1/2 -translate-x-1/2 px-3 py-1 rounded-full bg-white/15 text-white text-xs font-bold tabular-nums">
              {lightboxIndex + 1} / {imageItems.length}
            </div>
          )}

          {imageItems.length > 1 && (
            <button
              type="button"
              onClick={() => setLightboxIndex((lightboxIndex - 1 + imageItems.length) % imageItems.length)}
              className="absolute left-4 top-1/2 -translate-y-1/2 w-10 h-10 rounded-full bg-white/15 hover:bg-white/25 text-white flex items-center justify-center cursor-pointer"
            >
              <ChevronLeft className="w-6 h-6" />
            </button>
          )}

          <img
            src={imageItems[lightboxIndex].url}
            alt="Full media"
            className="max-h-[88vh] max-w-[92vw] object-contain rounded-xl"
          />

          {imageItems.length > 1 && (
            <button
              type="button"
              onClick={() => setLightboxIndex((lightboxIndex + 1) % imageItems.length)}
              className="absolute right-4 top-1/2 -translate-y-1/2 w-10 h-10 rounded-full bg-white/15 hover:bg-white/25 text-white flex items-center justify-center cursor-pointer"
            >
              <ChevronRight className="w-6 h-6" />
            </button>
          )}
        </div>
      )}

      {/* Workout Detail Modal */}
      {isWorkoutDetailOpen && workoutSnapshot && (
        <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-lg w-full p-5 shadow-2xl border border-slate-200 space-y-4">
            <div className="flex items-start justify-between gap-2 pb-3 border-b border-slate-200">
              <div>
                <h4 className="font-extrabold text-base text-slate-900">{workoutSnapshot.title}</h4>
                <p className="text-xs text-slate-500 mt-0.5">
                  {workoutSnapshot.exercises.length} bài tập
                  {workoutSnapshot.duration_min ? ` • ${workoutSnapshot.duration_min} phút` : ''}
                  {workoutSnapshot.total_volume_kg
                    ? ` • Tổng tải ${workoutSnapshot.total_volume_kg.toLocaleString('vi-VN')} kg`
                    : ''}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsWorkoutDetailOpen(false)}
                className="p-1 text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="max-h-80 overflow-y-auto divide-y divide-slate-100 pr-1">
              {workoutSnapshot.exercises.map((ex, idx) => (
                <div key={`wd-ex-${idx}`} className="py-3 space-y-1.5">
                  <div className="font-bold text-sm text-slate-900">
                    {idx + 1}. {ex.name}
                  </div>
                  {ex.target_muscle && (
                    <div className="text-[11px] text-slate-500">{ex.target_muscle}</div>
                  )}
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-1.5 pt-1">
                    {ex.sets.map((s, sIdx) => (
                      <div
                        key={`wd-s-${sIdx}`}
                        className="px-2.5 py-1.5 rounded-lg bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700 tabular-nums"
                      >
                        Hiệp {s.set_number || sIdx + 1}:{' '}
                        {s.weight_kg ? `${s.weight_kg}kg × ` : ''}
                        {s.reps ? `${s.reps} reps` : s.duration_sec ? `${s.duration_sec}s` : 'Xong'}
                      </div>
                    ))}
                  </div>
                </div>
              ))}
            </div>

            <div className="flex items-center justify-end gap-2 pt-3 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setIsWorkoutDetailOpen(false)}
                className="px-4 py-2 rounded-xl border border-slate-300 text-xs font-bold text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                Đóng
              </button>
              <button
                type="button"
                onClick={() => {
                  setIsWorkoutDetailOpen(false);
                  setIsSaveModalOpen(true);
                }}
                className="px-4 py-2 rounded-xl bg-[#FF5722] hover:bg-[#E64A19] text-white text-xs font-bold flex items-center gap-1.5 cursor-pointer"
              >
                <BookmarkPlus className="w-3.5 h-3.5" />
                <span>Lưu buổi tập về lịch của tôi</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Meal Detail Modal */}
      {isMealDetailOpen && mealSnapshot && (
        <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-lg w-full p-5 shadow-2xl border border-slate-200 space-y-4">
            <div className="flex items-start justify-between gap-2 pb-3 border-b border-slate-200">
              <div>
                <h4 className="font-extrabold text-base text-slate-900">
                  {mealSnapshot.title || `Chi tiết bữa ăn (${mealSnapshot.items.length} món)`}
                </h4>
                <p className="text-xs font-bold text-emerald-700 mt-1 tabular-nums">
                  Tổng: {mealSnapshot.total_calories} kcal • Đạm {mealSnapshot.total_protein}g • Carb {mealSnapshot.total_carbs}g • Béo {mealSnapshot.total_fat}g
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsMealDetailOpen(false)}
                className="p-1 text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="max-h-80 overflow-y-auto divide-y divide-slate-100 pr-1">
              {mealSnapshot.items.map((item, idx) => (
                <div key={`md-item-${idx}`} className="py-3">
                  <div className="font-bold text-sm text-slate-900">
                    {idx + 1}. {item.food_name}
                  </div>
                  <div className="text-xs text-slate-500 mt-0.5 tabular-nums">
                    {item.calories} kcal • P: {item.protein_grams}g • C: {item.carbs_grams}g • F: {item.fat_grams}g
                  </div>
                </div>
              ))}
            </div>

            <div className="flex justify-end pt-3 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setIsMealDetailOpen(false)}
                className="px-4 py-2 rounded-xl border border-slate-300 text-xs font-bold text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                Đóng
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Save Routine to Folder Modal */}
      {isSaveModalOpen && workoutSnapshot && (
        <div className="fixed inset-0 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl max-w-sm w-full p-5 shadow-2xl border border-slate-200 space-y-4">
            <div className="flex items-center justify-between pb-2 border-b border-slate-100">
              <div className="flex items-center gap-2">
                <BookmarkPlus className="w-4 h-4 text-[#FF5722]" />
                <h4 className="font-extrabold text-sm sm:text-base text-slate-900">
                  Lưu bài tập vào thư mục
                </h4>
              </div>
              <button
                type="button"
                onClick={() => setIsSaveModalOpen(false)}
                className="p-1 rounded-lg text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-2.5 rounded-xl bg-slate-50 border border-slate-200/80 flex items-center gap-2.5">
              <div className="w-7 h-7 rounded-lg bg-orange-100 text-[#FF5722] flex items-center justify-center shrink-0">
                <Dumbbell className="w-3.5 h-3.5" />
              </div>
              <div className="min-w-0 flex-1">
                <div className="text-xs font-bold text-slate-900 truncate">{workoutSnapshot.title}</div>
                <div className="text-[10px] text-slate-500">
                  {workoutSnapshot.exercises.length} bài tập • {post.author.name}
                </div>
              </div>
            </div>

            <div className="space-y-2">
              <label className="text-xs font-bold text-slate-700 block">Chọn thư mục lưu trữ:</label>
              <div className="max-h-48 overflow-y-auto space-y-1.5 pr-1">
                <div
                  onClick={() => setSelectedFolderId('')}
                  className={`p-2.5 rounded-xl border flex items-center justify-between cursor-pointer transition-colors text-xs ${
                    selectedFolderId === ''
                      ? 'border-[#FF5722] bg-orange-50/50 font-bold text-slate-900'
                      : 'border-slate-200 hover:bg-slate-50 text-slate-700 font-medium'
                  }`}
                >
                  <div className="flex items-center gap-2">
                    <Folder className="w-4 h-4 text-slate-400" />
                    <span>Chưa phân loại (Thư mục gốc)</span>
                  </div>
                  {selectedFolderId === '' && <Check className="w-3.5 h-3.5 text-[#FF5722]" />}
                </div>

                {folders.map((f) => (
                  <div
                    key={f.id}
                    onClick={() => setSelectedFolderId(f.id)}
                    className={`p-2.5 rounded-xl border flex items-center justify-between cursor-pointer transition-colors text-xs ${
                      selectedFolderId === f.id
                        ? 'border-[#FF5722] bg-orange-50/50 font-bold text-slate-900'
                        : 'border-slate-200 hover:bg-slate-50 text-slate-700 font-medium'
                    }`}
                  >
                    <div className="flex items-center gap-2 truncate">
                      <Folder className="w-4 h-4 text-[#FF5722]" />
                      <span className="truncate">{f.name}</span>
                    </div>
                    {selectedFolderId === f.id && <Check className="w-3.5 h-3.5 text-[#FF5722] shrink-0" />}
                  </div>
                ))}
              </div>
            </div>

            {isCreatingFolder ? (
              <form onSubmit={handleInlineCreateFolder} className="pt-2 border-t border-slate-100 flex items-center gap-1.5">
                <input
                  type="text"
                  required
                  autoFocus
                  value={newFolderName}
                  onChange={(e) => setNewFolderName(e.target.value)}
                  placeholder="Tên thư mục mới..."
                  className="flex-1 px-2.5 py-1.5 text-xs rounded-lg border border-slate-300 font-medium outline-none focus:border-[#FF5722]"
                />
                <button
                  type="submit"
                  disabled={!newFolderName.trim()}
                  className="px-2.5 py-1.5 text-xs font-bold bg-[#FF5722] text-white rounded-lg hover:bg-[#E64A19] cursor-pointer disabled:opacity-50"
                >
                  Tạo
                </button>
                <button
                  type="button"
                  onClick={() => setIsCreatingFolder(false)}
                  className="px-2 py-1.5 text-xs font-bold text-slate-500 hover:text-slate-700 cursor-pointer"
                >
                  Hủy
                </button>
              </form>
            ) : (
              <button
                type="button"
                onClick={() => setIsCreatingFolder(true)}
                className="w-full py-1.5 text-xs font-semibold text-slate-600 hover:text-[#FF5722] flex items-center justify-center gap-1 border border-dashed border-slate-200 hover:border-orange-300 rounded-xl transition-colors cursor-pointer"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Tạo thư mục mới</span>
              </button>
            )}

            <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setIsSaveModalOpen(false)}
                className="px-3.5 py-1.5 rounded-xl border border-slate-300 text-slate-700 text-xs font-bold hover:bg-slate-50 cursor-pointer"
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={handleConfirmSaveRoutine}
                className="px-4 py-1.5 rounded-xl bg-[#FF5722] hover:bg-[#E64A19] text-white text-xs font-bold transition-colors cursor-pointer shadow-xs"
              >
                Xác nhận lưu
              </button>
            </div>
          </div>
        </div>
      )}
    </article>
  );
};
