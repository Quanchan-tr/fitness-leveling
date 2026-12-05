'use strict';
'use client';

import React, { useState, useRef } from 'react';
import { useFitness, DEFAULT_AVATAR } from '@/contexts/FitnessContext';
import { apiRequest } from '@/lib/api';
import {
  CommunityMediaItem,
  CommunityWorkoutSnapshot,
  CommunityMealSnapshot,
  RoutineItem,
} from '@/types/fittrack.types';
import {
  Image as ImageIcon,
  Video,
  Dumbbell,
  Utensils,
  Send,
  X,
  Sparkles,
  UploadCloud,
  FileVideo,
  Paperclip,
  Check,
} from 'lucide-react';

interface PendingImage {
  file?: File;
  previewUrl: string;
}

interface NutritionLogApiItem {
  id: string;
  meal_type: string;
  food_name: string;
  calories: number;
  protein_g: number;
  carbs_g: number;
  fat_g: number;
  log_date?: string;
}

export const CommunityPostComposer: React.FC = () => {
  const { profile, routines, createPost, uploadCommunityMedia } = useFitness();

  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [attachedWorkout, setAttachedWorkout] = useState<CommunityWorkoutSnapshot | null>(null);
  const [attachedMeal, setAttachedMeal] = useState<CommunityMealSnapshot | null>(null);

  const [pendingImages, setPendingImages] = useState<PendingImage[]>([]);
  const [imageInputUrl, setImageInputUrl] = useState('');
  const [showUrlImageInput, setShowUrlImageInput] = useState(false);

  const [videoFile, setVideoFile] = useState<File | null>(null);
  const [videoUrl, setVideoUrl] = useState('');
  const [videoFileName, setVideoFileName] = useState('');
  const [isAddingVideo, setIsAddingVideo] = useState(false);
  const [hasPoseCheck, setHasPoseCheck] = useState(false);
  const [isDraggingFile, setIsDraggingFile] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [uploadStatus, setUploadStatus] = useState<string | null>(null);
  const [composerError, setComposerError] = useState<string | null>(null);

  // Center Dialog Pickers
  const [isWorkoutModalOpen, setIsWorkoutModalOpen] = useState(false);

  const [isMealModalOpen, setIsMealModalOpen] = useState(false);
  const [mealLogs, setMealLogs] = useState<NutritionLogApiItem[]>([]);
  const [selectedMealIndices, setSelectedMealIndices] = useState<Set<number>>(new Set());
  const [isLoadingMeals, setIsLoadingMeals] = useState(false);

  const fileInputImageRef = useRef<HTMLInputElement>(null);
  const fileInputVideoRef = useRef<HTMLInputElement>(null);

  const addImageFiles = (files: FileList | File[]) => {
    setComposerError(null);
    const arr = Array.from(files).filter((f) => f.type.startsWith('image/'));
    if (arr.length === 0) return;

    if (videoUrl || videoFile) {
      setComposerError('Chỉ hỗ trợ tối đa 6 ảnh hoặc 1 video mỗi bài viết.');
      return;
    }

    setPendingImages((prev) => {
      const remaining = 6 - prev.length;
      if (remaining <= 0) {
        setComposerError('Tối đa 6 ảnh cho mỗi bài viết.');
        return prev;
      }
      const nextItems = arr.slice(0, remaining).map((file) => ({
        file,
        previewUrl: URL.createObjectURL(file),
      }));
      return [...prev, ...nextItems];
    });
  };

  const handleImageFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files.length > 0) {
      addImageFiles(e.target.files);
    }
    e.target.value = '';
  };

  const handleVideoFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !file.type.startsWith('video/')) return;
    setComposerError(null);
    setPendingImages([]);
    setVideoFile(file);
    setVideoUrl(URL.createObjectURL(file));
    setVideoFileName(file.name);
    setHasPoseCheck(true);
    setIsAddingVideo(true);
    e.target.value = '';
  };

  const handleDragOver = (e: React.DragEvent) => {
    e.preventDefault();
    if (!isDraggingFile) setIsDraggingFile(true);
  };

  const handleDragLeave = (e: React.DragEvent) => {
    if (e.currentTarget.contains(e.relatedTarget as Node)) return;
    setIsDraggingFile(false);
  };

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    setIsDraggingFile(false);
    const files = e.dataTransfer.files;
    if (!files || files.length === 0) return;
    const vid = Array.from(files).find((f) => f.type.startsWith('video/'));
    if (vid) {
      setPendingImages([]);
      setVideoFile(vid);
      setVideoUrl(URL.createObjectURL(vid));
      setVideoFileName(vid.name);
      setHasPoseCheck(true);
      setIsAddingVideo(true);
      return;
    }
    addImageFiles(files);
  };

  const handleAddImageUrl = (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const url = imageInputUrl.trim();
    if (!url) return;
    if (pendingImages.length >= 6) {
      setComposerError('Tối đa 6 ảnh cho mỗi bài viết.');
      return;
    }
    setVideoFile(null);
    setVideoUrl('');
    setIsAddingVideo(false);
    setPendingImages((prev) => [...prev, { previewUrl: url }]);
    setImageInputUrl('');
    setShowUrlImageInput(false);
  };

  const handleRemoveImage = (idx: number) => {
    setPendingImages((prev) => prev.filter((_, i) => i !== idx));
  };

  const openWorkoutModal = () => {
    setIsWorkoutModalOpen(true);
  };

  const selectRoutineForAttachment = (routine: RoutineItem) => {
    let totalVol = 0;
    const exercises = routine.exercises.map((ex) => {
      const sets = ex.sets.map((s, idx) => {
        if (s.weightKg && s.reps) totalVol += s.weightKg * s.reps;
        return {
          set_number: s.setNumber || idx + 1,
          weight_kg: s.weightKg,
          reps: s.reps,
          duration_sec: s.durationSeconds,
        };
      });
      return {
        exercise_id: ex.exercise.id,
        name: ex.exercise.name,
        target_muscle: ex.exercise.targetMuscles?.[0] || ex.exercise.target_muscle,
        equipment: ex.exercise.equipment,
        sets,
      };
    });
    setAttachedWorkout({
      source: 'routine',
      id: routine.id,
      title: routine.title,
      duration_min: 45,
      total_volume_kg: totalVol > 0 ? totalVol : undefined,
      exercises,
    });
    setIsWorkoutModalOpen(false);
  };

  const openMealModal = async () => {
    setIsMealModalOpen(true);
    setSelectedMealIndices(new Set());
    setIsLoadingMeals(true);
    try {
      const res = await apiRequest<{ data: NutritionLogApiItem[] }>('/nutrition-logs?per_page=50');
      if (Array.isArray(res?.data) && res.data.length > 0) {
        setMealLogs(res.data);
        setIsLoadingMeals(false);
        return;
      }
    } catch {
      // Fallback to localStorage log
    }
    try {
      const raw = localStorage.getItem('fittrack_food_log_v1');
      if (raw) {
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) {
          setMealLogs(
            parsed.map((item: any, idx: number) => ({
              id: item.id || `local-${idx}`,
              meal_type: item.meal || 'lunch',
              food_name: item.name || 'Món ăn',
              calories: Number(item.calories || 0),
              protein_g: Number(item.macros?.protein || 0),
              carbs_g: Number(item.macros?.carbs || 0),
              fat_g: Number(item.macros?.fat || 0),
              log_date: item.date || new Date().toISOString().slice(0, 10),
            }))
          );
        }
      }
    } catch {
      // ignore
    } finally {
      setIsLoadingMeals(false);
    }
  };

  const toggleMealIndex = (idx: number) => {
    setSelectedMealIndices((prev) => {
      const next = new Set(prev);
      if (next.has(idx)) next.delete(idx);
      else next.add(idx);
      return next;
    });
  };

  const confirmSelectedMeals = (indices: number[]) => {
    const chosen = indices.map((i) => mealLogs[i]).filter(Boolean);
    if (chosen.length === 0) return;
    const totalCal = chosen.reduce((s, m) => s + (m.calories || 0), 0);
    const totalP = chosen.reduce((s, m) => s + Number(m.protein_g || 0), 0);
    const totalC = chosen.reduce((s, m) => s + Number(m.carbs_g || 0), 0);
    const totalF = chosen.reduce((s, m) => s + Number(m.fat_g || 0), 0);
    setAttachedMeal({
      title: chosen.length === 1 ? `Bữa ăn: ${chosen[0].food_name}` : `Bữa ăn (${chosen.length} món)`,
      total_calories: Math.round(totalCal),
      total_protein: Number(totalP.toFixed(1)),
      total_carbs: Number(totalC.toFixed(1)),
      total_fat: Number(totalF.toFixed(1)),
      items: chosen.map((m) => ({
        id: m.id,
        food_name: m.food_name,
        meal_type: m.meal_type,
        log_date: m.log_date?.slice(0, 10),
        calories: m.calories,
        protein_grams: Number(m.protein_g || 0),
        carbs_grams: Number(m.carbs_g || 0),
        fat_grams: Number(m.fat_g || 0),
      })),
    });
    setIsMealModalOpen(false);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if ((!title.trim() && !content.trim() && !attachedWorkout && !attachedMeal && pendingImages.length === 0 && !videoUrl) || isSubmitting) {
      return;
    }

    setComposerError(null);
    setIsSubmitting(true);

    try {
      const uploadedItems: CommunityMediaItem[] = [];
      if (videoFile) {
        setUploadStatus('Đang tải video lên máy chủ...');
        const res = await uploadCommunityMedia(videoFile);
        uploadedItems.push({ url: res.url, type: res.media_type });
      } else if (videoUrl.trim() && /^https?:\/\//i.test(videoUrl.trim())) {
        uploadedItems.push({ url: videoUrl.trim(), type: 'video' });
      } else if (pendingImages.length > 0) {
        for (let i = 0; i < pendingImages.length; i++) {
          const img = pendingImages[i];
          if (img.file) {
            setUploadStatus(`Đang tải ảnh ${i + 1}/${pendingImages.length}...`);
            const res = await uploadCommunityMedia(img.file);
            uploadedItems.push({ url: res.url, type: res.media_type });
          } else if (img.previewUrl) {
            uploadedItems.push({ url: img.previewUrl, type: 'image' });
          }
        }
      }

      setUploadStatus('Đang đăng bài viết...');
      createPost({
        title: title.trim(),
        content: content.trim(),
        routineId: attachedWorkout?.source === 'routine' ? attachedWorkout.id : undefined,
        mediaItems: uploadedItems.length > 0 ? uploadedItems : undefined,
        images: uploadedItems.filter((m) => m.type !== 'video').map((m) => m.url),
        videoUrl: uploadedItems.find((m) => m.type === 'video')?.url || videoUrl.trim() || undefined,
        workoutSnapshot: attachedWorkout || undefined,
        mealSnapshot: attachedMeal || undefined,
        hasPoseCheck,
        tags: ['CỘNG ĐỒNG', attachedWorkout ? 'ROUTINE' : 'FITTRACK'],
      });

      setTitle('');
      setContent('');
      setAttachedWorkout(null);
      setAttachedMeal(null);
      setPendingImages([]);
      setVideoFile(null);
      setVideoUrl('');
      setVideoFileName('');
      setHasPoseCheck(false);
      setIsAddingVideo(false);
      setShowUrlImageInput(false);
    } catch (err) {
      setComposerError((err as Error)?.message || 'Không thể tải tệp lên máy chủ.');
    } finally {
      setIsSubmitting(false);
      setUploadStatus(null);
    }
  };

  const canSubmit =
    Boolean(title.trim() || content.trim() || attachedWorkout || attachedMeal || pendingImages.length > 0 || videoUrl) &&
    !isSubmitting;

  return (
    <div
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      className={`bg-white rounded-2xl border transition-all shadow-sm p-4 sm:p-5 space-y-4 ${
        isDraggingFile ? 'border-[#FF5722] bg-orange-50/40 ring-2 ring-orange-200' : 'border-slate-200/90'
      }`}
    >
      <input
        ref={fileInputImageRef}
        type="file"
        accept="image/*"
        multiple
        className="hidden"
        onChange={handleImageFileChange}
      />
      <input
        ref={fileInputVideoRef}
        type="file"
        accept="video/*"
        className="hidden"
        onChange={handleVideoFileChange}
      />

      <div className="flex items-center gap-3">
        <img
          src={profile.avatar || DEFAULT_AVATAR}
          alt={profile.name}
          onError={(e) => {
            (e.target as HTMLImageElement).src = DEFAULT_AVATAR;
          }}
          className="w-10 h-10 rounded-full object-cover border border-slate-200 bg-slate-100"
        />
        <div>
          <span className="font-extrabold text-sm text-slate-900 block leading-tight">
            {profile.name}
          </span>
          <span className="text-[11px] text-slate-400">
            Chia sẻ trải nghiệm buổi tập, bữa ăn &amp; tối đa 6 ảnh với cộng đồng
          </span>
        </div>
      </div>

      <form onSubmit={handleSubmit} className="space-y-3 text-xs">
        <input
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Tiêu đề bài viết (không bắt buộc)..."
          className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 font-bold text-sm text-slate-900 outline-none focus:border-[#FF5722] bg-slate-50/50"
        />

        <textarea
          rows={3}
          value={content}
          onChange={(e) => setContent(e.target.value)}
          placeholder="Cảm nhận bài tập hôm nay, bữa ăn eat-clean hoặc câu hỏi trao đổi (kéo thả tối đa 6 ảnh)..."
          className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-xs sm:text-sm text-slate-800 outline-none focus:border-[#FF5722] bg-slate-50/50"
        />

        {isDraggingFile && (
          <div className="p-3 bg-orange-100/80 border border-dashed border-[#FF5722] rounded-xl text-center text-xs font-bold text-[#FF5722] flex items-center justify-center gap-2 animate-pulse">
            <UploadCloud className="w-4 h-4" />
            <span>Thả tối đa 6 ảnh hoặc 1 video vào đây</span>
          </div>
        )}

        {composerError && (
          <div className="p-2.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs font-semibold flex items-center justify-between">
            <span>{composerError}</span>
            <button type="button" onClick={() => setComposerError(null)} className="p-0.5 cursor-pointer">
              <X className="w-3.5 h-3.5" />
            </button>
          </div>
        )}

        {/* Attached Workout & Meal Previews (Both can be attached simultaneously) */}
        {(attachedWorkout || attachedMeal) && (
          <div className="space-y-2">
            {attachedWorkout && (
              <div className="bg-orange-50/70 border border-orange-200/80 rounded-xl p-3 flex items-center justify-between gap-3">
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="w-8 h-8 rounded-lg bg-[#FF5722] text-white flex items-center justify-center shrink-0">
                    <Dumbbell className="w-4 h-4" />
                  </div>
                  <div className="min-w-0">
                    <span className="font-bold text-slate-900 block truncate">
                      Buổi tập: {attachedWorkout.title}
                    </span>
                    <span className="text-[11px] text-slate-500 font-medium">
                      {attachedWorkout.exercises.length} bài tập
                      {attachedWorkout.total_volume_kg ? ` • ${attachedWorkout.total_volume_kg.toLocaleString('vi-VN')} kg` : ''}
                      {attachedWorkout.duration_min ? ` • ${attachedWorkout.duration_min} phút` : ''}
                    </span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setAttachedWorkout(null)}
                  className="text-slate-400 hover:text-rose-600 p-1 cursor-pointer"
                  title="Gỡ buổi tập"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            )}

            {attachedMeal && (
              <div className="bg-emerald-50/70 border border-emerald-200/80 rounded-xl p-3 flex items-center justify-between gap-3">
                <div className="flex items-center gap-2.5 min-w-0">
                  <div className="w-8 h-8 rounded-lg bg-emerald-600 text-white flex items-center justify-center shrink-0">
                    <Utensils className="w-4 h-4" />
                  </div>
                  <div className="min-w-0">
                    <span className="font-bold text-slate-900 block truncate">
                      {attachedMeal.title || `Bữa ăn (${attachedMeal.items.length} món)`}
                    </span>
                    <span className="text-[11px] text-slate-600 font-medium">
                      {attachedMeal.total_calories} kcal • P: {attachedMeal.total_protein}g • C: {attachedMeal.total_carbs}g • F: {attachedMeal.total_fat}g
                    </span>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setAttachedMeal(null)}
                  className="text-slate-400 hover:text-rose-600 p-1 cursor-pointer"
                  title="Gỡ bữa ăn"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            )}
          </div>
        )}

        {/* Images List Preview */}
        {pendingImages.length > 0 && (
          <div className="flex flex-wrap gap-2 pt-1">
            {pendingImages.map((img, idx) => (
              <div key={`img-thumb-${idx}`} className="relative group w-20 h-20 rounded-xl overflow-hidden border border-slate-200 shadow-2xs">
                <img src={img.previewUrl} alt="Thumb" className="w-full h-full object-cover" />
                <button
                  type="button"
                  onClick={() => handleRemoveImage(idx)}
                  className="absolute top-1 right-1 p-1 rounded-full bg-black/70 text-white hover:bg-rose-600 transition-colors cursor-pointer"
                >
                  <X className="w-3 h-3" />
                </button>
              </div>
            ))}
            {pendingImages.length < 6 && (
              <button
                type="button"
                onClick={() => fileInputImageRef.current?.click()}
                className="w-20 h-20 rounded-xl border border-dashed border-slate-300 hover:border-sky-500 text-slate-400 hover:text-sky-600 flex flex-col items-center justify-center gap-1 transition-colors text-[10px] font-bold cursor-pointer"
              >
                <ImageIcon className="w-4 h-4" />
                <span>+ Thêm ({pendingImages.length}/6)</span>
              </button>
            )}
          </div>
        )}

        {/* Optional URL Image input */}
        {showUrlImageInput && (
          <div className="p-3 bg-slate-50 border border-slate-200 rounded-xl flex items-center gap-2">
            <input
              type="url"
              autoFocus
              value={imageInputUrl}
              onChange={(e) => setImageInputUrl(e.target.value)}
              placeholder="Dán link ảnh từ web..."
              className="flex-1 px-3 py-1.5 rounded-lg border border-slate-300 text-xs outline-none bg-white"
            />
            <button
              type="button"
              onClick={() => handleAddImageUrl()}
              className="px-3 py-1.5 rounded-lg bg-slate-900 text-white font-bold cursor-pointer"
            >
              Thêm
            </button>
            <button
              type="button"
              onClick={() => setShowUrlImageInput(false)}
              className="p-1.5 text-slate-400 hover:text-slate-600 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}

        {/* Video / AI Pose Check Panel */}
        {isAddingVideo && (
          <div className="p-4 bg-purple-50/60 border border-purple-200 rounded-2xl space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <div className="w-7 h-7 rounded-lg bg-purple-600 text-white flex items-center justify-center">
                  <Video className="w-4 h-4" />
                </div>
                <div>
                  <h4 className="font-bold text-xs text-slate-900">Video bài tập &amp; AI Pose Check</h4>
                  <p className="text-[11px] text-slate-500">
                    {videoFileName ? `Tệp đã chọn: ${videoFileName}` : 'Chọn video từ máy hoặc dán link online'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => {
                  setIsAddingVideo(false);
                  setVideoFile(null);
                  setVideoUrl('');
                  setVideoFileName('');
                }}
                className="p-1 text-slate-400 hover:text-slate-600 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="flex items-center gap-2 flex-wrap">
              <button
                type="button"
                onClick={() => fileInputVideoRef.current?.click()}
                className="px-3 py-2 rounded-xl bg-purple-600 hover:bg-purple-700 text-white font-bold text-xs flex items-center gap-1.5 transition-colors cursor-pointer shadow-2xs"
              >
                <UploadCloud className="w-3.5 h-3.5" />
                <span>Chọn video từ máy</span>
              </button>

              <input
                type="url"
                value={videoUrl.startsWith('blob:') ? '' : videoUrl}
                onChange={(e) => {
                  setVideoFile(null);
                  setVideoUrl(e.target.value);
                  setVideoFileName('');
                }}
                placeholder="Hoặc dán URL video (MP4, WebM)..."
                className="flex-1 min-w-[200px] px-3 py-2 rounded-xl border border-slate-300 text-xs outline-none bg-white focus:border-purple-500"
              />
            </div>

            <div className="pt-2 border-t border-purple-100 flex items-center justify-between">
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={hasPoseCheck}
                  onChange={(e) => setHasPoseCheck(e.target.checked)}
                  className="w-4 h-4 rounded text-purple-600 accent-purple-600 cursor-pointer"
                />
                <span className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5 text-purple-600" />
                  Bật huy hiệu AI Pose Check
                </span>
              </label>
            </div>

            {videoUrl && (
              <div className="mt-2 rounded-xl overflow-hidden border border-purple-200 bg-black aspect-video max-h-48 relative shadow-sm">
                <video src={videoUrl} controls preload="metadata" className="w-full h-full object-contain" />
                <div className="absolute top-2 left-2 bg-slate-900/80 text-white text-[10px] font-bold px-2 py-1 rounded-md flex items-center gap-1">
                  <FileVideo className="w-3 h-3 text-purple-400" />
                  <span>{videoFileName || 'Xem trước video'}</span>
                </div>
              </div>
            )}
          </div>
        )}

        {/* Action Toolbar */}
        <div className="flex flex-wrap items-center justify-between gap-2.5 pt-3 border-t border-slate-100">
          <div className="flex items-center gap-2 flex-wrap">
            <button
              type="button"
              onClick={openWorkoutModal}
              className={`px-3 py-1.5 rounded-xl border text-xs font-bold transition-colors flex items-center gap-1.5 cursor-pointer ${
                attachedWorkout
                  ? 'bg-orange-50 border-orange-300 text-[#FF5722]'
                  : 'border-slate-200 hover:bg-orange-50 text-slate-700'
              }`}
            >
              <Dumbbell className="w-3.5 h-3.5 text-[#FF5722]" />
              <span>{attachedWorkout ? 'Đổi buổi tập' : 'Buổi tập'}</span>
            </button>

            <button
              type="button"
              onClick={openMealModal}
              className={`px-3 py-1.5 rounded-xl border text-xs font-bold transition-colors flex items-center gap-1.5 cursor-pointer ${
                attachedMeal
                  ? 'bg-emerald-50 border-emerald-300 text-emerald-700'
                  : 'border-slate-200 hover:bg-emerald-50 text-slate-700'
              }`}
            >
              <Utensils className="w-3.5 h-3.5 text-emerald-600" />
              <span>{attachedMeal ? 'Đổi bữa ăn' : 'Bữa ăn'}</span>
            </button>

            <button
              type="button"
              onClick={() => fileInputImageRef.current?.click()}
              className="px-3 py-1.5 rounded-xl border border-slate-200 hover:bg-sky-50 hover:border-sky-300 text-slate-700 font-bold text-xs transition-colors flex items-center gap-1.5 cursor-pointer"
            >
              <ImageIcon className="w-3.5 h-3.5 text-sky-600" />
              <span>Ảnh ({pendingImages.length}/6)</span>
            </button>

            <button
              type="button"
              onClick={() => setShowUrlImageInput(!showUrlImageInput)}
              className="px-2 py-1.5 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500 font-bold text-xs transition-colors cursor-pointer"
              title="Dán link ảnh online"
            >
              <Paperclip className="w-3.5 h-3.5" />
            </button>

            <button
              type="button"
              onClick={() => {
                const next = !isAddingVideo;
                setIsAddingVideo(next);
                if (next && !hasPoseCheck) setHasPoseCheck(true);
              }}
              className={`px-3 py-1.5 rounded-xl border text-xs font-bold transition-colors flex items-center gap-1.5 cursor-pointer ${
                isAddingVideo || videoUrl
                  ? 'bg-purple-50 border-purple-300 text-purple-700'
                  : 'border-slate-200 hover:bg-slate-50 text-slate-700'
              }`}
            >
              <Video className="w-3.5 h-3.5 text-purple-600" />
              <span>{videoUrl ? 'Đã có video' : 'Video'}</span>
            </button>
          </div>

          <button
            type="submit"
            disabled={!canSubmit}
            className="px-5 py-2 rounded-xl bg-[#FF5722] hover:bg-[#E64A19] disabled:opacity-40 text-white font-bold text-xs sm:text-sm transition-colors cursor-pointer flex items-center gap-1.5 shadow-sm"
          >
            <Send className="w-3.5 h-3.5" />
            <span>{uploadStatus || 'Đăng bài'}</span>
          </button>
        </div>
      </form>

      {/* Center Dialog: Workout Picker (Saved Routines Only) */}
      {isWorkoutModalOpen && (
        <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-5 shadow-2xl border border-slate-200 space-y-3">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h4 className="font-extrabold text-base text-slate-900">Chọn buổi tập đính kèm</h4>
                <p className="text-xs text-slate-500 mt-0.5">Lịch tập đã lưu của bạn</p>
              </div>
              <button
                type="button"
                onClick={() => setIsWorkoutModalOpen(false)}
                className="p-1 text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="border-t border-slate-200 pt-2 max-h-80 overflow-y-auto divide-y divide-slate-100">
              {routines.length === 0 ? (
                <p className="text-center py-6 text-xs text-slate-400">Bạn chưa có lịch tập nào.</p>
              ) : (
                routines.map((r) => {
                  const setsCount = r.exercises.reduce((sum, ex) => sum + ex.sets.length, 0);
                  return (
                    <button
                      key={r.id}
                      type="button"
                      onClick={() => selectRoutineForAttachment(r)}
                      className="w-full text-left py-3 px-2 hover:bg-orange-50/50 rounded-lg transition-colors cursor-pointer"
                    >
                      <div className="font-bold text-sm text-slate-900 truncate">{r.title}</div>
                      <div className="text-xs text-slate-500 mt-0.5">
                        {r.exercises.length} bài tập • {setsCount} hiệp • ~45 phút
                      </div>
                    </button>
                  );
                })
              )}
            </div>

            <div className="flex justify-end pt-2 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setIsWorkoutModalOpen(false)}
                className="px-4 py-2 rounded-xl border border-slate-300 text-xs font-bold text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                Đóng
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Center Dialog: Meal Picker (Multi-select checkboxes + Divider + 2-Line Items) */}
      {isMealModalOpen && (
        <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl max-w-md w-full p-5 shadow-2xl border border-slate-200 space-y-3">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h4 className="font-extrabold text-base text-slate-900">Chọn bữa ăn đã ghi nhận</h4>
                <p className="text-xs text-slate-500 mt-0.5">
                  Chọn 1 hoặc nhiều món để chia sẻ cùng lúc
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsMealModalOpen(false)}
                className="p-1 text-slate-400 hover:text-slate-700 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="border-t border-slate-200 pt-2 max-h-80 overflow-y-auto divide-y divide-slate-100">
              {isLoadingMeals ? (
                <p className="text-center py-6 text-xs text-slate-400">Đang tải nhật ký dinh dưỡng...</p>
              ) : mealLogs.length === 0 ? (
                <p className="text-center py-6 text-xs text-slate-400">Bạn chưa ghi nhận món ăn nào.</p>
              ) : (
                mealLogs.slice(0, 30).map((log, idx) => {
                  const checked = selectedMealIndices.has(idx);
                  const mealLabel =
                    log.meal_type === 'breakfast'
                      ? 'Sáng'
                      : log.meal_type === 'lunch'
                      ? 'Trưa'
                      : log.meal_type === 'dinner'
                      ? 'Tối'
                      : 'Phụ';
                  return (
                    <div
                      key={`${log.id}-${idx}`}
                      onClick={() => toggleMealIndex(idx)}
                      className={`py-3 px-2.5 flex items-center justify-between gap-3 cursor-pointer rounded-lg transition-colors ${
                        checked ? 'bg-orange-50/70' : 'hover:bg-slate-50'
                      }`}
                    >
                      <div className="min-w-0 flex-1">
                        <div className={`font-bold text-sm truncate ${checked ? 'text-[#FF5722]' : 'text-slate-900'}`}>
                          {log.food_name}
                        </div>
                        <div className="text-xs text-slate-500 mt-0.5">
                          {log.calories} kcal • P: {Math.round(log.protein_g || 0)}g • C: {Math.round(log.carbs_g || 0)}g • F: {Math.round(log.fat_g || 0)}g • {mealLabel}
                          {log.log_date ? ` (${log.log_date.slice(0, 10)})` : ''}
                        </div>
                      </div>
                      <div
                        className={`w-5 h-5 rounded-md border flex items-center justify-center shrink-0 ${
                          checked ? 'bg-[#FF5722] border-[#FF5722] text-white' : 'border-slate-300 bg-white'
                        }`}
                      >
                        {checked && <Check className="w-3.5 h-3.5" />}
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setIsMealModalOpen(false)}
                className="px-4 py-2 rounded-xl border border-slate-300 text-xs font-bold text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                Hủy
              </button>
              <button
                type="button"
                disabled={selectedMealIndices.size === 0}
                onClick={() => confirmSelectedMeals(Array.from(selectedMealIndices))}
                className="px-4 py-2 rounded-xl bg-[#FF5722] hover:bg-[#E64A19] disabled:opacity-40 text-white text-xs font-bold cursor-pointer"
              >
                Xác nhận ({selectedMealIndices.size} món)
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
