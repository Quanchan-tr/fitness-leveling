'use strict';
'use client';

import React, {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  useRef,
} from 'react';
import {
  Exercise,
  ExerciseSet,
  RoutineExerciseItem,
  RoutineItem,
  RoutineFolder,
  DaySchedule,
  WeekDayVi,
  ScheduleStatus,
  ActiveWorkoutSession,
  WorkoutHistoryRecord,
  CommunityPost,
  CommunityComment,
  CommunityMediaItem,
  CommunityWorkoutSnapshot,
  CommunityMealSnapshot,
  SuggestedAthlete,
} from '@/types/fittrack.types';
import exerciseDataset from '@/data/exerciseDataset.json';
import {
  starterFolders,
  starterRoutines,
  starterSchedule,
} from '@/data/starterRoutines';

const WEEKDAY_VI_BY_JS_DAY: WeekDayVi[] = [
  'Chủ nhật',
  'Thứ 2',
  'Thứ 3',
  'Thứ 4',
  'Thứ 5',
  'Thứ 6',
  'Thứ 7',
];

function getTodayDayOfWeekVi(): WeekDayVi {
  return WEEKDAY_VI_BY_JS_DAY[new Date().getDay()] || 'Thứ 2';
}

const WEEKDAY_VI_TO_EN: Record<WeekDayVi, string> = {
  'Thứ 2': 'monday',
  'Thứ 3': 'tuesday',
  'Thứ 4': 'wednesday',
  'Thứ 5': 'thursday',
  'Thứ 6': 'friday',
  'Thứ 7': 'saturday',
  'Chủ nhật': 'sunday',
};

function normalizeMobileOrAiExercise(item: any): RoutineExerciseItem | null {
  if (!item || typeof item !== 'object') return null;
  if (item.exercise && typeof item.exercise === 'object') {
    return item as RoutineExerciseItem;
  }
  const name = item.name || item.exercise_name;
  if (!name) return null;

  const setsCount = Math.max(1, Number(item.setsCount ?? (Array.isArray(item.sets) ? item.sets.length : item.sets)) || 3);
  const defaultReps = parseInt(String(item.reps ?? 10), 10) || 10;
  const defaultWeight = Number(item.weightKg ?? item.weight_kg) || 0;

  const sets: ExerciseSet[] = Array.isArray(item.sets)
    ? item.sets.map((s: any, idx: number) => ({
        setNumber: Number(s.setNumber ?? s.set_number) || idx + 1,
        weightKg: Number(s.weightKg ?? s.weight_kg ?? defaultWeight) || 0,
        reps: Number(s.reps) || defaultReps,
        isCompleted: false,
      }))
    : Array.from({ length: setsCount }, (_, idx) => ({
        setNumber: idx + 1,
        weightKg: defaultWeight,
        reps: defaultReps,
        isCompleted: false,
      }));

  return {
    exercise: {
      id: String(item.exerciseId ?? item.exercise_id ?? `ex-${name}`),
      name: String(name),
      targetMuscles: [String(item.targetMuscle ?? item.muscle_group ?? 'Toàn thân')],
      equipment: String(item.equipment ?? 'bodyweight').toLowerCase(),
      type: defaultWeight > 0 ? 'weight_reps' : 'bodyweight_reps',
      gifPlaceholderUrl: item.gifUrl ?? item.gif_url ?? undefined,
      gif_url: item.gifUrl ?? item.gif_url ?? undefined,
    },
    sets,
    restTimerSeconds: Number(item.restSeconds ?? item.rest_seconds) || 60,
    pinnedNote: item.note || undefined,
  };
}

function extractExercisesFromServerRoutine(r: any): RoutineExerciseItem[] {
  const rd = r?.routine_data;
  if (Array.isArray(rd?.exercises)) {
    return rd.exercises
      .map(normalizeMobileOrAiExercise)
      .filter((x: RoutineExerciseItem | null): x is RoutineExerciseItem => x !== null);
  }
  if (Array.isArray(rd?.sessions)) {
    const flattened: RoutineExerciseItem[] = [];
    for (const session of rd.sessions) {
      if (session?.is_rest || !Array.isArray(session?.exercises)) continue;
      for (const ex of session.exercises) {
        const mapped = normalizeMobileOrAiExercise(ex);
        if (mapped) flattened.push(mapped);
      }
    }
    return flattened;
  }
  if (Array.isArray(r?.schedule_days)) {
    return r.schedule_days.filter(
      (item: any): item is RoutineExerciseItem =>
        typeof item === 'object' && item !== null && 'exercise' in item
    );
  }
  return [];
}

const defaultDatasetExercises: Exercise[] = (exerciseDataset as any[]).map((item) => ({
  id: item.id,
  name: item.name,
  targetMuscles: Array.isArray(item.targetMuscles) && item.targetMuscles.length > 0
    ? item.targetMuscles
    : [item.target_muscle || item.body_part || item.category || 'chest'],
  equipment: (item.equipment || 'bodyweight').toLowerCase() as any,
  type: item.type || (item.category === 'cardio' ? 'duration' : 'weight_reps'),
  gifPlaceholderUrl: item.gif_url || item.thumbnail_url,
  gif_url: item.gif_url,
  thumbnail_url: item.thumbnail_url,
  description: item.description || item.instructions || item.name,
  has_ai_check: Boolean(item.has_ai_check),
  body_part: item.body_part,
  category: item.category,
  target_muscle: item.target_muscle,
}));

function calculateRealStreak(history: WorkoutHistoryRecord[]): number {
  if (!history || history.length === 0) return 0;
  const uniqueDates = Array.from(
    new Set(
      history
        .map((h) => {
          try {
            return new Date(h.completedAt).toISOString().split('T')[0];
          } catch {
            return null;
          }
        })
        .filter(Boolean) as string[]
    )
  ).sort().reverse();

  if (uniqueDates.length === 0) return 0;

  const todayStr = new Date().toISOString().split('T')[0];
  const yesterday = new Date();
  yesterday.setDate(yesterday.getDate() - 1);
  const yesterdayStr = yesterday.toISOString().split('T')[0];

  const latest = uniqueDates[0];
  if (latest !== todayStr && latest !== yesterdayStr) {
    return 0;
  }

  let streak = 0;
  let checkDate = new Date(latest);
  for (const dStr of uniqueDates) {
    const currentExpected = checkDate.toISOString().split('T')[0];
    if (dStr === currentExpected) {
      streak++;
      checkDate.setDate(checkDate.getDate() - 1);
    } else {
      break;
    }
  }
  return streak;
}

function getOrUpdateLoginStreak(currentServerStreak?: number): number {
  if (typeof window === 'undefined') return currentServerStreak ?? 1;
  try {
    const todayStr = new Date().toISOString().split('T')[0];
    const raw = localStorage.getItem('fittrack_daily_login_streak');
    if (!raw) {
      const initial = currentServerStreak && currentServerStreak > 0 ? currentServerStreak : 1;
      localStorage.setItem('fittrack_daily_login_streak', JSON.stringify({ lastDate: todayStr, streak: initial }));
      return initial;
    }
    const data = JSON.parse(raw);
    const lastDate = data.lastDate;
    if (lastDate === todayStr) {
      return currentServerStreak !== undefined && currentServerStreak > data.streak
        ? currentServerStreak
        : (data.streak || 1);
    }
    const yesterday = new Date();
    yesterday.setDate(yesterday.getDate() - 1);
    const yesterdayStr = yesterday.toISOString().split('T')[0];

    let newStreak = 1;
    if (lastDate === yesterdayStr) {
      newStreak = (data.streak || 0) + 1;
    } else {
      // Skipped a day or more: streak resets to 1 upon app access today
      newStreak = 1;
    }
    localStorage.setItem('fittrack_daily_login_streak', JSON.stringify({ lastDate: todayStr, streak: newStreak }));
    return newStreak;
  } catch {
    return currentServerStreak ?? 1;
  }
}

function calculateLevelFromWorkouts(totalWorkouts: number): { level: number; xp: number; maxXp: number } {
  const totalXp = totalWorkouts * 120;
  const maxXp = 1000;
  const level = Math.floor(totalXp / maxXp) + 1;
  const xp = totalXp % maxXp;
  return { level, xp, maxXp };
}
import { playRestTimerBeep } from '@/lib/soundUtils';
import { apiRequest, fetchExercises } from '@/lib/api';
import { useAuth } from '@/contexts/AuthContext';

export const DEFAULT_AVATAR = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='%2394A3B8'%3E%3Cpath d='M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 4c1.93 0 3.5 1.57 3.5 3.5S13.93 13 12 13s-3.5-1.57-3.5-3.5S10.07 6 12 6zm0 14c-2.03 0-4.43-.82-6.14-2.88C7.55 15.8 9.68 15 12 15s4.45.8 6.14 2.12C16.43 19.18 14.03 20 12 20z'/%3E%3C/svg%3E";

export function normalizeMediaUrl(url?: string | null): string {
  const trimmed = url?.trim();
  if (!trimmed) return '';
  if (trimmed.startsWith('http://myfittrack.io.vn/')) {
    return `https://${trimmed.slice('http://'.length)}`;
  }
  if (trimmed.startsWith('/api/') || trimmed.startsWith('/uploads/')) {
    return `https://myfittrack.io.vn${trimmed}`;
  }
  return trimmed;
}

export interface UserFitnessProfile {
  id: string;
  name: string;
  level: number;
  xp: number;
  maxXp: number;
  avatar: string;
  bio: string;
  goal: 'gain_muscle' | 'lose_fat' | 'endurance';
  streak: number;
  totalWorkouts: number;
  followersCount: number;
  followingCount: number;
}

export interface VitalsState {
  water: { current: number; target: number };
  weightHistory: { date: string; weightKg: number }[];
  sleep: { hours: number; minutes: number };
  steps: number;
  nutrition: {
    calories: { current: number; target: number };
    macros: {
      protein: { current: number; target: number };
      carbs: { current: number; target: number };
      fat: { current: number; target: number };
    };
  };
}

interface FitnessContextType {
  // Exercises Library
  exercises: Exercise[];
  addCustomExercise: (newEx: Omit<Exercise, 'id'>) => Exercise;

  // Routines & Folders
  routines: RoutineItem[];
  folders: RoutineFolder[];
  createRoutine: (routine: Omit<RoutineItem, 'id' | 'createdBy'>) => RoutineItem;
  updateRoutine: (routine: RoutineItem) => void;
  deleteRoutine: (routineId: string) => void;
  duplicateRoutine: (routineId: string) => RoutineItem | null;
  cloneRoutine: (routine: RoutineItem, targetFolderId?: string) => RoutineItem;
  createFolder: (name: string) => void;
  renameFolder: (folderId: string, newName: string) => void;
  deleteFolder: (folderId: string) => void;
  toggleFolder: (folderId: string) => void;

  // Weekly Schedule
  schedule: DaySchedule[];
  assignRoutineToDay: (dayOfWeek: WeekDayVi, routineId: string) => void;
  removeRoutineFromDay: (dayOfWeek: WeekDayVi, routineId?: string) => void;
  applyWeeklySchedule: (
    newSchedule: DaySchedule[],
    createdRoutines?: RoutineItem[],
    targetSplit?: string
  ) => Promise<{ ok: boolean; error?: string }>;
  todaySchedule: DaySchedule;

  // Live Workout Session
  activeWorkout: ActiveWorkoutSession | null;
  startWorkout: (routine: RoutineItem) => void;
  pauseWorkout: () => void;
  resumeWorkoutTimer: () => void;
  setCurrentExerciseIndex: (index: number) => void;
  completeSet: (
    exerciseIndex: number,
    setIndex: number,
    actualData?: { weightKg?: number; reps?: number; durationSeconds?: number; distanceKm?: number }
  ) => void;
  updateSet: (exerciseIndex: number, setIndex: number, data: Partial<ExerciseSet>) => void;
  adjustRestTimer: (deltaSeconds: number) => void;
  pauseRestTimer: () => void;
  resumeRestTimer: () => void;
  skipRestTimer: () => void;
  completeWorkout: () => WorkoutHistoryRecord | null;
  cancelWorkout: () => void;

  // Vitals & Quick Log
  vitals: VitalsState;
  addWater: (amountLiters: number) => void;
  updateWeight: (weightKg: number) => void;
  updateSleep: (hours: number, minutes: number) => void;
  updateNutrition: (nutrition: VitalsState['nutrition']) => void;

  // Community
  posts: CommunityPost[];
  uploadCommunityMedia: (file: File) => Promise<{ url: string; media_type: 'image' | 'video' }>;
  createPost: (postData: {
    title: string;
    content: string;
    routineId?: string;
    workoutLogId?: string;
    images?: string[];
    videoUrl?: string;
    mediaItems?: CommunityMediaItem[];
    workoutSnapshot?: CommunityWorkoutSnapshot;
    mealSnapshot?: CommunityMealSnapshot;
    hasPoseCheck?: boolean;
    tags?: string[];
  }) => void;
  toggleLikePost: (postId: string) => void;
  addComment: (postId: string, text: string) => void;
  fetchPostComments: (postId: string) => Promise<void>;
  athletes: SuggestedAthlete[];
  toggleFollowAthlete: (athleteId: string) => void;

  // Profile & History
  profile: UserFitnessProfile;
  updateProfile: (updated: Partial<UserFitnessProfile>) => void;
  uploadAvatar: (file: File) => Promise<string>;
  workoutHistory: WorkoutHistoryRecord[];
}

const FitnessContext = createContext<FitnessContextType | null>(null);

const STORAGE_KEY_WORKOUT = 'fittrack_active_workout';
const STORAGE_KEY_ROUTINES = 'fittrack_routines';
const STORAGE_KEY_FOLDERS = 'fittrack_folders';
const STORAGE_KEY_SCHEDULE = 'fittrack_schedule';
const STORAGE_KEY_HISTORY = 'fittrack_history';
const STORAGE_KEY_VITALS = 'fittrack_vitals';

function getSavedStorage(key: string, fallbackKey: string): string | null {
  if (typeof window === 'undefined') return null;
  return localStorage.getItem(key) || localStorage.getItem(fallbackKey);
}

function calculateTodayNutritionFromStorage(): VitalsState['nutrition'] {
  if (typeof window !== 'undefined') {
    try {
      const raw = localStorage.getItem('fittrack_food_log_v1');
      if (raw) {
        const items = JSON.parse(raw);
        if (Array.isArray(items)) {
          const today = new Date();
          const todayItems = items.filter((item: any) => {
            if (!item.loggedAt) return true;
            const d = new Date(item.loggedAt);
            return (
              !isNaN(d.getTime()) &&
              d.getFullYear() === today.getFullYear() &&
              d.getMonth() === today.getMonth() &&
              d.getDate() === today.getDate()
            );
          });

          return {
            calories: {
              current: todayItems.reduce((acc, cur) => acc + (cur.calories || 0), 0),
              target: 2400,
            },
            macros: {
              protein: {
                current: todayItems.reduce((acc, cur) => acc + (cur.macros?.protein || 0), 0),
                target: 150,
              },
              carbs: {
                current: todayItems.reduce((acc, cur) => acc + (cur.macros?.carbs || 0), 0),
                target: 250,
              },
              fat: {
                current: todayItems.reduce((acc, cur) => acc + (cur.macros?.fat || 0), 0),
                target: 70,
              },
            },
          };
        }
      }
    } catch (e) {
      console.error('Failed reading today nutrition from storage', e);
    }
  }

  return {
    calories: { current: 0, target: 2400 },
    macros: {
      protein: { current: 0, target: 150 },
      carbs: { current: 0, target: 250 },
      fat: { current: 0, target: 70 },
    },
  };
}

export const FitnessProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { user } = useAuth();

  // 1. Exercises (with persistent custom exercises & safe normalization)
  const [exercises, setExercises] = useState<Exercise[]>(() => {
    let customList: Exercise[] = [];
    if (typeof window !== 'undefined') {
      try {
        const saved = localStorage.getItem('fittrack_custom_exercises');
        if (saved) customList = JSON.parse(saved);
      } catch (e) {
        console.error('Failed reading custom exercises', e);
      }
    }
    return [...customList, ...defaultDatasetExercises];
  });

  // Sync exercises from backend API or local clean dataset
  useEffect(() => {
    let mounted = true;
    fetchExercises({ per_page: 2000 })
      .then((res) => {
        if (mounted && res?.data && res.data.length > 0) {
          const mapped: Exercise[] = res.data.map((item: any) => ({
            id: item.id,
            name: item.name,
            nameVi: item.nameVi || undefined,
            targetMuscles: Array.isArray(item.targetMuscles) && item.targetMuscles.length > 0
              ? item.targetMuscles
              : [item.target_muscle || item.body_part || item.category || 'chest'],
            equipment: (item.equipment || 'bodyweight').toLowerCase() as any,
            type: item.type || (item.category === 'cardio' ? 'duration' : 'weight_reps'),
            gifPlaceholderUrl: item.gif_url || item.thumbnail_url || item.gifPlaceholderUrl,
            gif_url: item.gif_url,
            thumbnail_url: item.thumbnail_url,
            description: item.description || item.instructions || item.name,
            has_ai_check: Boolean(item.has_ai_check),
            body_part: item.body_part,
            category: item.category,
            target_muscle: item.target_muscle,
            muscle_group: item.muscle_group,
          }));

          let customList: Exercise[] = [];
          if (typeof window !== 'undefined') {
            try {
              const saved = localStorage.getItem('fittrack_custom_exercises');
              if (saved) customList = JSON.parse(saved);
            } catch (e) {}
          }

          // Robust Merge by ID: never truncate dataset, merge remote & custom additions
          const exerciseMap = new Map<string, Exercise>();
          defaultDatasetExercises.forEach((ex) => exerciseMap.set(ex.id, ex));
          mapped.forEach((ex) => exerciseMap.set(ex.id, ex));
          customList.forEach((ex) => exerciseMap.set(ex.id, ex));

          setExercises(Array.from(exerciseMap.values()));
        }
      })
      .catch((err) => {
        console.warn('Could not fetch exercises from backend API, using fallback data', err);
      });
    return () => {
      mounted = false;
    };
  }, []);

  // 2. Folders & Routines
  const [folders, setFolders] = useState<RoutineFolder[]>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_FOLDERS, 'fittrack_folders');
        if (saved) return JSON.parse(saved);
      } catch (e) {
        console.error('Failed reading folders from localStorage', e);
      }
    }
    return starterFolders;
  });

  // Save folders to localStorage
  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        localStorage.setItem(STORAGE_KEY_FOLDERS, JSON.stringify(folders));
      } catch (e) {
        console.error('Failed saving folders to localStorage', e);
      }
    }
  }, [folders]);

  const [routines, setRoutines] = useState<RoutineItem[]>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_ROUTINES, 'fittrack_routines');
        if (saved) return JSON.parse(saved);
      } catch (e) {
        console.error('Failed reading routines from localStorage', e);
      }
    }
    return starterRoutines;
  });

  // Save routines to localStorage
  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        localStorage.setItem(STORAGE_KEY_ROUTINES, JSON.stringify(routines));
      } catch (e) {
        console.error('Failed saving routines to localStorage', e);
      }
    }
  }, [routines]);

  // 3. Schedule (7 days: Thứ 2 -> Chủ nhật)
  const [schedule, setSchedule] = useState<DaySchedule[]>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_SCHEDULE, 'fittrack_schedule');
        if (saved) {
          const parsed: DaySchedule[] = JSON.parse(saved);
          return parsed.map((day) => ({
            ...day,
            assignedRoutines:
              day.assignedRoutines && day.assignedRoutines.length > 0
                ? day.assignedRoutines
                : day.assignedRoutine
                ? [day.assignedRoutine]
                : [],
          }));
        }
      } catch (e) {
        console.error('Failed reading schedule from localStorage', e);
      }
    }
    return starterSchedule.map((day) => ({
      ...day,
      assignedRoutines:
        day.assignedRoutines && day.assignedRoutines.length > 0
          ? day.assignedRoutines
          : day.assignedRoutine
          ? [day.assignedRoutine]
          : [],
    }));
  });

  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        localStorage.setItem(STORAGE_KEY_SCHEDULE, JSON.stringify(schedule));
      } catch (e) {
        console.error('Failed saving schedule to localStorage', e);
      }
    }
  }, [schedule]);

  const todayDayVi = getTodayDayOfWeekVi();
  const todaySchedule = schedule.find((s) => s.dayOfWeek === todayDayVi) || schedule[0];

  // 4. User Profile & Workout History
  const [workoutHistory, setWorkoutHistory] = useState<WorkoutHistoryRecord[]>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_HISTORY, 'fittrack_history');
        if (saved) return JSON.parse(saved);
      } catch (e) {
        console.error('Failed reading history from localStorage', e);
      }
    }
    return [];
  });

  const [profile, setProfile] = useState<UserFitnessProfile>(() => {
    const stats = calculateLevelFromWorkouts(0);
    return {
      id: user?.id || 'user-me',
      name: user?.displayName || 'Vận động viên',
      level: stats.level,
      xp: stats.xp,
      maxXp: stats.maxXp,
      avatar: (typeof window !== 'undefined' ? localStorage.getItem('fittrack_profile_avatar') : null) || user?.avatarUrl || DEFAULT_AVATAR,
      bio: 'Chiến binh thể hình FitLevel • Bắt đầu hành trình bứt phá',
      goal: (user?.goal as any) || 'gain_muscle',
      streak: 0,
      totalWorkouts: 0,
      followersCount: 0,
      followingCount: 0,
    };
  });

  // Prioritize server-authoritative gamification stats if available
  useEffect(() => {
    if (user?.gamification) {
      const activeStreak = getOrUpdateLoginStreak(user.gamification.current_streak);
      setProfile((prev) => ({
        ...prev,
        id: user.id || prev.id,
        name: user.displayName || prev.name,
        level: user.gamification?.level ?? prev.level,
        xp: user.gamification?.xp ?? prev.xp,
        maxXp: user.gamification?.next_level_xp ?? prev.maxXp,
        streak: activeStreak,
      }));
    }
  }, [user]);

  useEffect(() => {
    if (user?.gamification) return;
    const loginStreak = getOrUpdateLoginStreak();
    const workoutStreak = calculateRealStreak(workoutHistory);
    const effectiveStreak = Math.max(loginStreak, workoutStreak);
    const { level, xp, maxXp } = calculateLevelFromWorkouts(workoutHistory.length);
    setProfile((prev) => ({
      ...prev,
      streak: effectiveStreak,
      totalWorkouts: workoutHistory.length,
      level,
      xp,
      maxXp,
    }));
  }, [workoutHistory, user?.gamification]);

  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        localStorage.setItem(STORAGE_KEY_HISTORY, JSON.stringify(workoutHistory));
      } catch (e) {
        console.error('Failed saving history to localStorage', e);
      }
    }
  }, [workoutHistory]);

  // 5. Vitals State (Water, Weight, Sleep, Steps, Nutrition)
  const [vitals, setVitals] = useState<VitalsState>(() => {
    const todayNutrition = calculateTodayNutritionFromStorage();
    const todayStr = typeof window !== 'undefined' ? new Date().toISOString().split('T')[0] : '';
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_VITALS, 'fittrack_vitals');
        if (saved) {
          const parsed = JSON.parse(saved);
          const isSameDay = parsed.lastDate === todayStr;
          return {
            ...parsed,
            water: isSameDay ? (parsed.water || { current: 0, target: 2.0 }) : { current: 0, target: parsed.water?.target || 2.0 },
            weightHistory: parsed.weightHistory || [],
            steps: isSameDay ? (parsed.steps || 0) : 0,
            nutrition: {
              calories: {
                current: todayNutrition.calories.current,
                target: parsed.nutrition?.calories?.target || 2400,
              },
              macros: {
                protein: {
                  current: todayNutrition.macros.protein.current,
                  target: parsed.nutrition?.macros?.protein?.target || 150,
                },
                carbs: {
                  current: todayNutrition.macros.carbs.current,
                  target: parsed.nutrition?.macros?.carbs?.target || 250,
                },
                fat: {
                  current: todayNutrition.macros.fat.current,
                  target: parsed.nutrition?.macros?.fat?.target || 70,
                },
              },
            },
          };
        }
      } catch (e) {
        console.error('Failed reading vitals from localStorage', e);
      }
    }
    return {
      water: { current: 0, target: 2.0 },
      weightHistory: [],
      sleep: { hours: 0, minutes: 0 },
      steps: 0,
      nutrition: todayNutrition,
    };
  });

  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        const todayStr = new Date().toISOString().split('T')[0];
        localStorage.setItem(STORAGE_KEY_VITALS, JSON.stringify({ ...vitals, lastDate: todayStr }));
      } catch (e) {
        console.error('Failed saving vitals to localStorage', e);
      }
    }
  }, [vitals]);

  // Synchronize vitals.nutrition whenever food log changes in localStorage or another tab
  useEffect(() => {
    const handleFoodLogSync = () => {
      const todayNutrition = calculateTodayNutritionFromStorage();
      setVitals((prev) => ({
        ...prev,
        nutrition: {
          calories: {
            current: todayNutrition.calories.current,
            target: prev.nutrition?.calories?.target || 2400,
          },
          macros: {
            protein: {
              current: todayNutrition.macros.protein.current,
              target: prev.nutrition?.macros?.protein?.target || 150,
            },
            carbs: {
              current: todayNutrition.macros.carbs.current,
              target: prev.nutrition?.macros?.carbs?.target || 250,
            },
            fat: {
              current: todayNutrition.macros.fat.current,
              target: prev.nutrition?.macros?.fat?.target || 70,
            },
          },
        },
      }));
    };

    if (typeof window !== 'undefined') {
      window.addEventListener('fittrack:food-log-updated', handleFoodLogSync);
      window.addEventListener('storage', handleFoodLogSync);
      return () => {
        window.removeEventListener('fittrack:food-log-updated', handleFoodLogSync);
        window.removeEventListener('storage', handleFoodLogSync);
      };
    }
  }, []);

  // Sync profile & vitals with authenticated user and backend endpoints
  useEffect(() => {
    if (user) {
      setProfile((prev) => ({
        ...prev,
        id: user.id,
        name: user.displayName,
        avatar: user.avatarUrl || prev.avatar,
        goal: (user.goal as any) || prev.goal,
      }));

      // 1. Sync recent body metrics for weight history
      apiRequest<{ data: Array<{ log_date: string; weight_kg: number }> }>('/body-metrics?per_page=7')
        .then((res) => {
          if (res?.data && res.data.length > 0) {
            const history = res.data
              .map((m) => ({ date: m.log_date, weightKg: Number(m.weight_kg) }))
              .reverse();
            setVitals((prev) => ({ ...prev, weightHistory: history }));
          }
        })
        .catch(() => {});

      // 2. Sync workout count from workout-logs
      apiRequest<{ data: Array<{ id: string; log_date: string }> }>('/workout-logs?per_page=50')
        .then((res) => {
          if (res?.data) {
            setProfile((prev) => ({
              ...prev,
              totalWorkouts: res.data.length,
            }));
          }
        })
        .catch(() => {});

      // 3. Sync today's nutrition logs
      const todayStr = new Date().toISOString().split('T')[0];
      apiRequest<{ data: Array<{ calories: number; protein_g: number; carbs_g: number; fat_g: number; log_date: string }> }>(
        '/nutrition-logs?per_page=50'
      )
        .then((res) => {
          if (res?.data) {
            const todayLogs = res.data.filter((l) => l.log_date === todayStr);
            const totalCalories = todayLogs.reduce((acc, cur) => acc + (cur.calories || 0), 0);
            const totalProtein = todayLogs.reduce((acc, cur) => acc + Number(cur.protein_g || 0), 0);
            const totalCarbs = todayLogs.reduce((acc, cur) => acc + Number(cur.carbs_g || 0), 0);
            const totalFat = todayLogs.reduce((acc, cur) => acc + Number(cur.fat_g || 0), 0);

            setVitals((prev) => ({
              ...prev,
              nutrition: {
                calories: { current: totalCalories, target: prev.nutrition.calories.target },
                macros: {
                  protein: { current: totalProtein, target: prev.nutrition.macros.protein.target },
                  carbs: { current: totalCarbs, target: prev.nutrition.macros.carbs.target },
                  fat: { current: totalFat, target: prev.nutrition.macros.fat.target },
                },
              },
            }));
          }
        })
        .catch(() => {
          // If offline, recalculate from local storage
          const todayNutrition = calculateTodayNutritionFromStorage();
          setVitals((prev) => ({
            ...prev,
            nutrition: {
              calories: { current: todayNutrition.calories.current, target: prev.nutrition.calories.target },
              macros: {
                protein: { current: todayNutrition.macros.protein.current, target: prev.nutrition.macros.protein.target },
                carbs: { current: todayNutrition.macros.carbs.current, target: prev.nutrition.macros.carbs.target },
                fat: { current: todayNutrition.macros.fat.current, target: prev.nutrition.macros.fat.target },
              },
            },
          }));
        });

      // 4. Sync custom workout routines from /routines
      apiRequest<{ data: any[] }>('/routines')
        .then((res) => {
          if (res?.data && res.data.length > 0) {
            const serverRoutines: RoutineItem[] = res.data.map((r: any) => ({
              id: r.id,
              title: r.title,
              notes: r.description || '',
              restTimerSeconds: Number(r?.routine_data?.rest_timer_seconds) || 60,
              exercises: extractExercisesFromServerRoutine(r),
              createdBy: {
                userId: r.user_id,
                username: user?.displayName || 'Vận động viên',
                avatarUrl: user?.avatarUrl || DEFAULT_AVATAR,
              },
            }));
            setRoutines((prev) => {
              const serverIds = new Set(serverRoutines.map((sr) => sr.id));
              const remaining = prev.filter((p) => !serverIds.has(p.id));
              return [...serverRoutines, ...remaining];
            });
          }
        })
        .catch(() => {});

      // 5. Sync community posts from /community/posts
      apiRequest<{ data: any[] }>('/community/posts')
        .then((res) => {
          if (res?.data && Array.isArray(res.data)) {
            const serverPosts: CommunityPost[] = res.data.map((p: any) => {
              const rawMediaItems: CommunityMediaItem[] = Array.isArray(p.media_items) && p.media_items.length > 0
                ? p.media_items.map((m: any) => ({ ...m, url: normalizeMediaUrl(m.url) })).filter((m: any) => Boolean(m.url))
                : p.media_url
                ? [{ url: normalizeMediaUrl(p.media_url), type: p.media_type === 'video' ? 'video' : 'image' }]
                : [];
              const images = rawMediaItems.filter((m) => m.type !== 'video').map((m) => m.url);
              const firstVideo = rawMediaItems.find((m) => m.type === 'video')?.url;
              const ws: CommunityWorkoutSnapshot | undefined = p.workout_snapshot || undefined;
              const ms: CommunityMealSnapshot | undefined = p.meal_snapshot || undefined;

              return {
                id: p.id,
                title: ws?.title || p.workout_log?.notes || '',
                content: p.content || '',
                author: {
                  id: p.user?.id || 'user',
                  name: p.user?.name || 'Vận động viên',
                  avatar: normalizeMediaUrl(p.user?.avatar_url) || DEFAULT_AVATAR,
                  level: p.user?.level || 1,
                  badge: 'Athlete',
                },
                createdAt: new Date(p.created_at).toLocaleDateString('vi-VN'),
                images,
                videoUrl: firstVideo,
                mediaItems: rawMediaItems,
                workoutSnapshot: ws,
                mealSnapshot: ms,
                metrics: ws
                  ? {
                      durationMinutes: ws.duration_min,
                      volumeKg: ws.total_volume_kg,
                    }
                  : undefined,
                likesCount: p.likes_count || 0,
                isLiked: Boolean(p.is_liked),
                commentsCount: Number(p.comments_count || 0),
                comments: [],
                tags: ['FITTRACK'],
              };
            });
            setPosts(serverPosts);
          }
        })
        .catch(() => {});

      // 6. Sync suggested athletes from /community/suggested-athletes
      apiRequest<{ data: any[] }>('/community/suggested-athletes')
        .then((res) => {
          if (res?.data && Array.isArray(res.data)) {
            const mappedAthletes: SuggestedAthlete[] = res.data.map((a: any) => ({
              id: a.id,
              name: a.name || 'Vận động viên',
              avatar: normalizeMediaUrl(a.avatar_url) || DEFAULT_AVATAR,
              level: Number(a.level || 1),
              badge: a.badge || 'Vận động viên',
              followersCount: Number(a.followers_count || 0),
              isFollowing: Boolean(a.is_following),
            }));
            setAthletes(mappedAthletes);
          }
        })
        .catch(() => {});
    }
  }, [user]);

  // 6. Active Live Workout Session (with localStorage persistence)
  const [activeWorkout, setActiveWorkout] = useState<ActiveWorkoutSession | null>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = getSavedStorage(STORAGE_KEY_WORKOUT, 'fittrack_active_workout');
        if (saved) return JSON.parse(saved);
      } catch (e) {
        console.error('Failed restoring active workout session', e);
      }
    }
    return null;
  });

  // Sync activeWorkout to localStorage immediately whenever it changes
  useEffect(() => {
    if (typeof window !== 'undefined') {
      try {
        if (activeWorkout) {
          localStorage.setItem(STORAGE_KEY_WORKOUT, JSON.stringify(activeWorkout));
        } else {
          localStorage.removeItem(STORAGE_KEY_WORKOUT);
          localStorage.removeItem('fittrack_active_workout');
        }
      } catch (e) {
        console.error('Failed writing active workout session to localStorage', e);
      }
    }
  }, [activeWorkout]);

  // Global Workout Stopwatch & Rest Timer Tick (1s interval)
  const beepPlayedRef = useRef(false);

  useEffect(() => {
    if (!activeWorkout || activeWorkout.isPaused) return;

    const timer = setInterval(() => {
      setActiveWorkout((prev) => {
        if (!prev || prev.isPaused) return prev;

        const nextElapsed = prev.elapsedSeconds + 1;
        let nextRestTimer = prev.restTimer;

        if (nextRestTimer && nextRestTimer.isActive && !nextRestTimer.isPaused) {
          const nextRemaining = nextRestTimer.remainingSeconds - 1;
          if (nextRemaining <= 0) {
            // Reached 00:00 -> Play beep once!
            if (!beepPlayedRef.current) {
              beepPlayedRef.current = true;
              playRestTimerBeep();
            }
            nextRestTimer = {
              ...nextRestTimer,
              isActive: false,
              remainingSeconds: 0,
            };
          } else {
            nextRestTimer = {
              ...nextRestTimer,
              remainingSeconds: nextRemaining,
            };
          }
        }

        return {
          ...prev,
          elapsedSeconds: nextElapsed,
          restTimer: nextRestTimer,
        };
      });
    }, 1000);

    return () => clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeWorkout?.isPaused]);

  // 7. Community Posts & Athletes (hydrated from backend API)
  const [posts, setPosts] = useState<CommunityPost[]>([]);
  const [athletes, setAthletes] = useState<SuggestedAthlete[]>([]);

  // ----------------------------------------------------
  // Exercise Handlers
  // ----------------------------------------------------
  const addCustomExercise = useCallback((newEx: Omit<Exercise, 'id'>): Exercise => {
    const localId = `custom-ex-${Date.now()}`;
    const created: Exercise = {
      ...newEx,
      id: localId,
      targetMuscles: Array.isArray(newEx.targetMuscles) && newEx.targetMuscles.length > 0
        ? newEx.targetMuscles
        : ['chest'],
      equipment: newEx.equipment || 'dumbbell',
      type: newEx.type || 'weight_reps',
    };
    setExercises((prev) => {
      const next = [created, ...prev];
      if (typeof window !== 'undefined') {
        try {
          const saved = localStorage.getItem('fittrack_custom_exercises');
          const existing = saved ? JSON.parse(saved) : [];
          localStorage.setItem('fittrack_custom_exercises', JSON.stringify([created, ...existing]));
        } catch (e) {}
      }
      return next;
    });

    // Map muscle group & difficulty to StoreExerciseRequest enum values
    const rawMuscle = (created.targetMuscles[0] || 'chest').toLowerCase();
    const muscleGroup =
      rawMuscle.includes('chest')
        ? 'chest'
        : rawMuscle.includes('back') || rawMuscle.includes('lat') || rawMuscle.includes('trap')
        ? 'back'
        : rawMuscle.includes('leg') || rawMuscle.includes('quad') || rawMuscle.includes('ham') || rawMuscle.includes('glute') || rawMuscle.includes('calf')
        ? 'legs'
        : rawMuscle.includes('abs') || rawMuscle.includes('core') || rawMuscle.includes('oblique')
        ? 'core'
        : 'full_body';
    const rawDifficulty = (created as Exercise & { difficulty?: string }).difficulty;
    const difficulty =
      rawDifficulty === 'beginner' || rawDifficulty === 'advanced'
        ? rawDifficulty
        : 'intermediate';

    apiRequest<{ data?: { id?: string } }>('/exercises', {
      method: 'POST',
      body: JSON.stringify({
        name: created.name,
        description: created.description || created.instructions?.[0] || created.name,
        muscle_group: muscleGroup,
        equipment: String(created.equipment || 'bodyweight').slice(0, 50),
        difficulty,
      }),
    })
      .then((res) => {
        const serverId = res?.data?.id;
        if (!serverId) return;
        setExercises((prev) =>
          prev.map((ex) => (ex.id === localId ? { ...ex, id: serverId } : ex))
        );
        if (typeof window !== 'undefined') {
          try {
            const saved = localStorage.getItem('fittrack_custom_exercises');
            if (saved) {
              const parsed = JSON.parse(saved);
              if (Array.isArray(parsed)) {
                localStorage.setItem(
                  'fittrack_custom_exercises',
                  JSON.stringify(
                    parsed.map((ex: any) => (ex.id === localId ? { ...ex, id: serverId } : ex))
                  )
                );
              }
            }
          } catch (e) {}
        }
      })
      .catch(() => {});

    return created;
  }, []);

  // ----------------------------------------------------
  // Routine & Folder Handlers
  // ----------------------------------------------------
  const persistRoutineToBackend = useCallback(
    (
      localId: string,
      routine: Pick<RoutineItem, 'title' | 'notes' | 'restTimerSeconds' | 'exercises'>,
      scheduleDays: string[] = ['monday', 'wednesday', 'friday']
    ) => {
      apiRequest<{ data: { id: string } }>('/routines', {
        method: 'POST',
        useIdempotency: true,
        body: JSON.stringify({
          title: routine.title,
          description: routine.notes || '',
          target_split: 'custom',
          schedule_days: scheduleDays,
          routine_data: {
            exercises: routine.exercises,
            rest_timer_seconds: routine.restTimerSeconds ?? 60,
          },
        }),
      })
        .then((res) => {
          const serverId = res?.data?.id;
          if (!serverId) return;
          setRoutines((prev) =>
            prev.map((r) => (r.id === localId ? { ...r, id: serverId } : r))
          );
          setSchedule((prev) =>
            prev.map((day) =>
              day.assignedRoutine?.id === localId
                ? { ...day, assignedRoutine: { ...day.assignedRoutine, id: serverId } }
                : day
            )
          );
        })
        .catch(() => {});
    },
    []
  );

  const createRoutine = useCallback(
    (routine: Omit<RoutineItem, 'id' | 'createdBy'>): RoutineItem => {
      const created: RoutineItem = {
        ...routine,
        id: `routine-${Date.now()}`,
        createdBy: {
          userId: profile.id,
          username: profile.name,
          avatarUrl: profile.avatar,
        },
      };
      setRoutines((prev) => [created, ...prev]);
      persistRoutineToBackend(created.id, created);

      return created;
    },
    [profile, persistRoutineToBackend]
  );

  const updateRoutine = useCallback((updated: RoutineItem) => {
    setRoutines((prev) => prev.map((r) => (r.id === updated.id ? updated : r)));
    // Also sync assigned routine in schedule if it's currently assigned
    setSchedule((prev) =>
      prev.map((day) =>
        day.assignedRoutine?.id === updated.id ? { ...day, assignedRoutine: updated } : day
      )
    );

    if (/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(updated.id)) {
      apiRequest(`/routines/${updated.id}`, {
        method: 'PUT',
        body: JSON.stringify({
          title: updated.title,
          description: updated.notes || '',
          routine_data: {
            exercises: updated.exercises,
            rest_timer_seconds: updated.restTimerSeconds ?? 60,
          },
        }),
      }).catch(() => {});
    }
  }, []);

  const deleteRoutine = useCallback((routineId: string) => {
    setRoutines((prev) => prev.filter((r) => r.id !== routineId));
    // Clear from schedule if assigned
    setSchedule((prev) =>
      prev.map((day) =>
        day.assignedRoutine?.id === routineId
          ? { ...day, assignedRoutine: undefined, status: day.status === 'in_progress' ? 'planned' : day.status }
          : day
      )
    );

    if (/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(routineId)) {
      apiRequest(`/routines/${routineId}`, { method: 'DELETE' }).catch(() => {});
    }
  }, []);

  const duplicateRoutine = useCallback(
    (routineId: string): RoutineItem | null => {
      const original = routines.find((r) => r.id === routineId);
      if (!original) return null;

      return createRoutine({
        title: `${original.title} (Bản sao)`,
        folderId: original.folderId,
        notes: original.notes,
        restTimerSeconds: original.restTimerSeconds,
        exercises: original.exercises.map((item) => ({
          ...item,
          sets: item.sets.map((s, idx) => ({
            ...s,
            setNumber: idx + 1,
            isCompleted: false,
          })),
        })),
      });
    },
    [routines, createRoutine]
  );

  const cloneRoutine = useCallback(
    (sourceRoutine: RoutineItem, targetFolderId?: string): RoutineItem => {
      return createRoutine({
        title: sourceRoutine.title.includes('Bản sao')
          ? sourceRoutine.title
          : `${sourceRoutine.title} (Đã lưu)`,
        folderId: targetFolderId,
        notes: sourceRoutine.notes,
        restTimerSeconds: sourceRoutine.restTimerSeconds,
        exercises: sourceRoutine.exercises.map((item) => ({
          ...item,
          sets: item.sets.map((s, idx) => ({
            ...s,
            setNumber: idx + 1,
            isCompleted: false,
          })),
        })),
      });
    },
    [createRoutine]
  );

  const createFolder = useCallback((name: string) => {
    const newFolder: RoutineFolder = {
      id: `folder-${Date.now()}`,
      name: name.trim() || 'Thư mục mới',
      isExpanded: true,
    };
    setFolders((prev) => [...prev, newFolder]);
  }, []);

  const renameFolder = useCallback((folderId: string, newName: string) => {
    const trimmed = newName.trim();
    if (!trimmed) return;
    setFolders((prev) =>
      prev.map((f) => (f.id === folderId ? { ...f, name: trimmed } : f))
    );
  }, []);

  const deleteFolder = useCallback((folderId: string) => {
    setFolders((prev) => prev.filter((f) => f.id !== folderId));
    setRoutines((prev) =>
      prev.map((r) => (r.folderId === folderId ? { ...r, folderId: undefined } : r))
    );
  }, []);

  const toggleFolder = useCallback((folderId: string) => {
    setFolders((prev) =>
      prev.map((f) => (f.id === folderId ? { ...f, isExpanded: !f.isExpanded } : f))
    );
  }, []);

  // ----------------------------------------------------
  // Schedule Handlers
  // ----------------------------------------------------
  const assignRoutineToDay = useCallback(
    (dayOfWeek: WeekDayVi, routineId: string) => {
      const routine = routines.find((r) => r.id === routineId);
      if (!routine) return;

      setSchedule((prev) =>
        prev.map((day) => {
          if (day.dayOfWeek === dayOfWeek) {
            const currentList =
              day.assignedRoutines && day.assignedRoutines.length > 0
                ? day.assignedRoutines
                : day.assignedRoutine
                ? [day.assignedRoutine]
                : [];

            if (currentList.length >= 3) {
              if (typeof window !== 'undefined') {
                alert('Mỗi ngày chỉ có thể xếp tối đa 3 bài tập!');
              }
              return day;
            }

            const nextList = [...currentList, routine];
            return {
              ...day,
              assignedRoutines: nextList,
              assignedRoutine: nextList[0],
              status: day.status === 'rest' ? 'planned' : day.status,
            };
          }
          return day;
        })
      );
    },
    [routines]
  );

  const removeRoutineFromDay = useCallback((dayOfWeek: WeekDayVi, routineId?: string) => {
    setSchedule((prev) =>
      prev.map((day) => {
        if (day.dayOfWeek === dayOfWeek) {
          const currentList =
            day.assignedRoutines && day.assignedRoutines.length > 0
              ? day.assignedRoutines
              : day.assignedRoutine
              ? [day.assignedRoutine]
              : [];

          const nextList = routineId
            ? currentList.filter((r) => r.id !== routineId)
            : [];

          return {
            ...day,
            assignedRoutines: nextList,
            assignedRoutine: nextList.length > 0 ? nextList[0] : undefined,
            status: nextList.length === 0 ? 'planned' : day.status,
          };
        }
        return day;
      })
    );
  }, []);

  const applyWeeklySchedule = useCallback(
    async (
      newSchedule: DaySchedule[],
      createdRoutines?: RoutineItem[],
      targetSplit?: string
    ): Promise<{ ok: boolean; error?: string }> => {
      if (createdRoutines && createdRoutines.length > 0) {
        const routinesPayload = createdRoutines
          .map((routine) => {
            const days = newSchedule
              .filter((day) => day.assignedRoutine?.id === routine.id)
              .map((day) => WEEKDAY_VI_TO_EN[day.dayOfWeek])
              .filter(Boolean);
            return {
              localId: routine.id,
              routine,
              payload: {
                title: routine.title,
                description: routine.notes || '',
                target_split: targetSplit || 'custom',
                schedule_days: Array.from(new Set(days)),
                routine_data: {
                  exercises: routine.exercises,
                  rest_timer_seconds: routine.restTimerSeconds ?? 60,
                },
                is_active: true,
              },
            };
          })
          .filter((entry) => entry.payload.schedule_days.length > 0);

        let updatedRoutines = createdRoutines;
        let updatedSchedule = newSchedule;
        let deletedIds: string[] = [];

        if (routinesPayload.length > 0) {
          try {
            const res = await apiRequest<{
              data?: {
                created?: Array<{ id: string }>;
                deleted_ids?: string[];
              };
            }>('/routines/apply-ai-schedule', {
              method: 'POST',
              useIdempotency: true,
              body: JSON.stringify({
                conflict_strategy: 'overwrite',
                routines: routinesPayload.map((entry) => entry.payload),
              }),
            });

            const createdFromServer = res?.data?.created ?? [];
            deletedIds = res?.data?.deleted_ids ?? [];
            const idMap = new Map<string, string>();
            routinesPayload.forEach((entry, index) => {
              const serverId = createdFromServer[index]?.id;
              if (serverId) {
                idMap.set(entry.localId, serverId);
              }
            });

            if (idMap.size > 0) {
              updatedRoutines = createdRoutines.map((r) => {
                const realId = idMap.get(r.id);
                return realId ? { ...r, id: realId } : r;
              });
              updatedSchedule = newSchedule.map((day) => {
                const mapRoutine = (r?: RoutineItem): RoutineItem | undefined => {
                  if (!r) return undefined;
                  const realId = idMap.get(r.id);
                  return realId ? { ...r, id: realId } : r;
                };
                return {
                  ...day,
                  assignedRoutine: mapRoutine(day.assignedRoutine),
                  assignedRoutines: day.assignedRoutines?.map((r) => mapRoutine(r)!).filter(Boolean),
                };
              });
            }
          } catch (err: any) {
            return {
              ok: false,
              error: err?.message || 'Không thể lưu lịch tập vào cơ sở dữ liệu. Vui lòng thử lại.',
            };
          }
        }

        const deletedSet = new Set(deletedIds);
        setRoutines((prev) => {
          const filtered = prev.filter((r) => !deletedSet.has(r.id));
          const next = [...updatedRoutines, ...filtered];
          if (typeof window !== 'undefined') {
            try {
              localStorage.setItem(STORAGE_KEY_ROUTINES, JSON.stringify(next));
            } catch (e) {}
          }
          return next;
        });

        setSchedule(updatedSchedule);
        if (typeof window !== 'undefined') {
          try {
            localStorage.setItem(STORAGE_KEY_SCHEDULE, JSON.stringify(updatedSchedule));
          } catch (e) {}
        }

        return { ok: true };
      }

      setSchedule(newSchedule);
      if (typeof window !== 'undefined') {
        try {
          localStorage.setItem(STORAGE_KEY_SCHEDULE, JSON.stringify(newSchedule));
        } catch (e) {}
      }
      return { ok: true };
    },
    []
  );

  // ----------------------------------------------------
  // Live Workout Session Handlers
  // ----------------------------------------------------
  const startWorkout = useCallback((routine: RoutineItem) => {
    beepPlayedRef.current = false;
    const session: ActiveWorkoutSession = {
      routineId: routine.id,
      routineTitle: routine.title,
      startTime: Date.now(),
      elapsedSeconds: 0,
      currentExerciseIndex: 0,
      exercises: routine.exercises.map((item) => ({
        ...item,
        sets: item.sets.map((s, idx) => ({
          ...s,
          setNumber: idx + 1,
          isCompleted: false,
        })),
      })),
      isPaused: false,
      restTimer: null,
    };

    setActiveWorkout(session);

    // Update today's schedule status to 'in_progress'
    const todayLabel = getTodayDayOfWeekVi();
    setSchedule((prev) =>
      prev.map((day) =>
        day.dayOfWeek === todayLabel ? { ...day, status: 'in_progress', assignedRoutine: routine } : day
      )
    );
  }, []);

  const pauseWorkout = useCallback(() => {
    setActiveWorkout((prev) => (prev ? { ...prev, isPaused: true } : null));
  }, []);

  const resumeWorkoutTimer = useCallback(() => {
    setActiveWorkout((prev) => (prev ? { ...prev, isPaused: false } : null));
  }, []);

  const setCurrentExerciseIndex = useCallback((index: number) => {
    setActiveWorkout((prev) => {
      if (!prev || prev.exercises.length === 0) return prev;
      const clamped = Math.max(0, Math.min(index, prev.exercises.length - 1));
      return { ...prev, currentExerciseIndex: clamped };
    });
  }, []);

  const completeSet = useCallback(
    (
      exerciseIndex: number,
      setIndex: number,
      actualData?: { weightKg?: number; reps?: number; durationSeconds?: number; distanceKm?: number }
    ) => {
      beepPlayedRef.current = false;

      setActiveWorkout((prev) => {
        if (!prev) return null;

        const updatedExercises = [...prev.exercises];
        const currentExercise = { ...updatedExercises[exerciseIndex] };
        const sets = [...currentExercise.sets];
        const targetSet = { ...sets[setIndex] };

        // Mark set completed and update actual values
        targetSet.isCompleted = true;
        if (actualData) {
          if (actualData.weightKg !== undefined) targetSet.weightKg = actualData.weightKg;
          if (actualData.reps !== undefined) targetSet.reps = actualData.reps;
          if (actualData.durationSeconds !== undefined) targetSet.durationSeconds = actualData.durationSeconds;
          if (actualData.distanceKm !== undefined) targetSet.distanceKm = actualData.distanceKm;
        }
        sets[setIndex] = targetSet;
        currentExercise.sets = sets;
        updatedExercises[exerciseIndex] = currentExercise;

        // Auto-start Rest Timer!
        const restDuration =
          currentExercise.restTimerSeconds ||
          (prev.exercises[exerciseIndex]?.restTimerSeconds) ||
          60;

        const newRestTimer = {
          isActive: true,
          remainingSeconds: restDuration,
          targetSeconds: restDuration,
          isPaused: false,
          exerciseIndex,
          setIndex,
        };

        // Section 13.1: If final set of current exercise, advance to next exercise!
        const isLastSetOfExercise = setIndex === sets.length - 1;
        let nextExerciseIndex = prev.currentExerciseIndex;

        if (isLastSetOfExercise && exerciseIndex < updatedExercises.length - 1) {
          nextExerciseIndex = exerciseIndex + 1;
        }

        return {
          ...prev,
          exercises: updatedExercises,
          currentExerciseIndex: nextExerciseIndex,
          restTimer: newRestTimer,
        };
      });
    },
    []
  );

  const updateSet = useCallback(
    (exerciseIndex: number, setIndex: number, data: Partial<ExerciseSet>) => {
      setActiveWorkout((prev) => {
        if (!prev) return null;
        const exercisesCopy = [...prev.exercises];
        const ex = { ...exercisesCopy[exerciseIndex] };
        const setsCopy = [...ex.sets];
        setsCopy[setIndex] = { ...setsCopy[setIndex], ...data };
        ex.sets = setsCopy;
        exercisesCopy[exerciseIndex] = ex;
        return { ...prev, exercises: exercisesCopy };
      });
    },
    []
  );

  const adjustRestTimer = useCallback((deltaSeconds: number) => {
    setActiveWorkout((prev) => {
      if (!prev || !prev.restTimer || !prev.restTimer.isActive) return prev;
      const newRemaining = Math.max(0, prev.restTimer.remainingSeconds + deltaSeconds);
      return {
        ...prev,
        restTimer: {
          ...prev.restTimer,
          remainingSeconds: newRemaining,
        },
      };
    });
  }, []);

  const pauseRestTimer = useCallback(() => {
    setActiveWorkout((prev) => {
      if (!prev || !prev.restTimer) return prev;
      return {
        ...prev,
        restTimer: { ...prev.restTimer, isPaused: true },
      };
    });
  }, []);

  const resumeRestTimer = useCallback(() => {
    setActiveWorkout((prev) => {
      if (!prev || !prev.restTimer) return prev;
      return {
        ...prev,
        restTimer: { ...prev.restTimer, isPaused: false },
      };
    });
  }, []);

  const skipRestTimer = useCallback(() => {
    // Section 13: Beep must NOT play when user manually presses Skip!
    beepPlayedRef.current = true;
    setActiveWorkout((prev) => {
      if (!prev || !prev.restTimer) return prev;
      return {
        ...prev,
        restTimer: {
          ...prev.restTimer,
          isActive: false,
          remainingSeconds: 0,
        },
      };
    });
  }, []);

  const completeWorkout = useCallback((): WorkoutHistoryRecord | null => {
    if (!activeWorkout) return null;

    let totalVolumeKg = 0;
    let completedSetsCount = 0;
    let totalRepsCount = 0;
    const exercisesSummary: string[] = [];

    activeWorkout.exercises.forEach((item) => {
      exercisesSummary.push(item.exercise.name);
      item.sets.forEach((set) => {
        if (set.isCompleted) {
          completedSetsCount++;
          if (set.weightKg && set.reps) {
            totalVolumeKg += set.weightKg * set.reps;
          }
          if (set.reps) {
            totalRepsCount += set.reps;
          }
        }
      });
    });

    const record: WorkoutHistoryRecord = {
      id: `history-${Date.now()}`,
      routineId: activeWorkout.routineId,
      routineTitle: activeWorkout.routineTitle,
      completedAt: new Date().toISOString(),
      durationSeconds: activeWorkout.elapsedSeconds,
      totalVolumeKg,
      totalSets: completedSetsCount,
      totalReps: totalRepsCount,
      exercisesSummary,
    };

    // 1. Add to workout history
    setWorkoutHistory((prev) => [record, ...prev]);

    // 2. Section 15: Synchronize weekly schedule: today becomes 'completed'
    const todayLabel = getTodayDayOfWeekVi();
    setSchedule((prev) =>
      prev.map((day) =>
        day.dayOfWeek === todayLabel ? { ...day, status: 'completed' } : day
      )
    );

    // 3. Update profile stats: level up / XP
    setProfile((prev) => {
      const addedXp = 120;
      const nextXp = prev.xp + addedXp;
      const leveledUp = nextXp >= prev.maxXp;
      return {
        ...prev,
        streak: prev.streak + 1,
        totalWorkouts: prev.totalWorkouts + 1,
        level: leveledUp ? prev.level + 1 : prev.level,
        xp: leveledUp ? nextXp - prev.maxXp : nextXp,
      };
    });

    // 4. Synchronize with backend API (POST /api/v1/workout-logs)
    const todayStr = new Date().toISOString().split('T')[0];
    apiRequest<{ data: { id: string; gamification?: any } }>('/workout-logs', {
      method: 'POST',
      useIdempotency: true,
      body: JSON.stringify({
        log_date: todayStr,
        notes: activeWorkout.routineTitle,
      }),
    })
      .then(async (res) => {
        const logId = res?.data?.id;
        if (!logId) return;

        if (res.data.gamification) {
          const g = res.data.gamification;
          setProfile((prev) => ({
            ...prev,
            streak: g.streak ?? prev.streak,
            level: g.level ?? prev.level,
            xp: g.total_xp ?? prev.xp,
            maxXp: g.next_level_xp ?? prev.maxXp,
          }));
        }

        let setNum = 1;
        for (const item of activeWorkout.exercises) {
          const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(item.exercise.id);
          if (!isUuid) continue;

          for (const s of item.sets) {
            if (s.isCompleted) {
              await apiRequest(`/workout-logs/${logId}/sets`, {
                method: 'POST',
                useIdempotency: true,
                body: JSON.stringify({
                  exercise_id: item.exercise.id,
                  set_number: setNum++,
                  reps: s.reps || 10,
                  weight_kg: s.weightKg || 0,
                  duration_sec: s.durationSeconds || 0,
                }),
              }).catch(() => {});
            }
          }
        }

        // Finalize workout on backend to get final gamification summary
        apiRequest<{ data: { gamification?: any } }>(`/workout-logs/${logId}/complete`, {
          method: 'POST',
        })
          .then((compRes) => {
            if (compRes?.data?.gamification) {
              const g = compRes.data.gamification;
              setProfile((prev) => ({
                ...prev,
                streak: g.current_streak ?? prev.streak,
                level: g.level ?? prev.level,
                xp: g.xp ?? prev.xp,
                maxXp: g.next_level_xp ?? prev.maxXp,
              }));
            }
          })
          .catch(() => {});
      })
      .catch((err) => {
        console.warn('Could not sync workout session to backend', err);
      });

    // 5. Clear active workout session
    setActiveWorkout(null);

    return record;
  }, [activeWorkout]);

  const cancelWorkout = useCallback(() => {
    const todayLabel = getTodayDayOfWeekVi();
    setActiveWorkout(null);
    setSchedule((prev) =>
      prev.map((day) =>
        day.dayOfWeek === todayLabel ? { ...day, status: 'planned' } : day
      )
    );
  }, []);

  // ----------------------------------------------------
  // Vitals & Quick Log Handlers
  // ----------------------------------------------------
  const addWater = useCallback((amountLiters: number) => {
    setVitals((prev) => ({
      ...prev,
      water: {
        ...prev.water,
        current: parseFloat((prev.water.current + amountLiters).toFixed(2)),
      },
    }));
  }, []);

  const updateWeight = useCallback((weightKg: number) => {
    const todayStr = new Date().toISOString().split('T')[0];

    apiRequest('/body-metrics', {
      method: 'POST',
      body: JSON.stringify({
        log_date: todayStr,
        weight_kg: weightKg,
      }),
    }).catch((err) => {
      console.warn('Failed to sync weight to backend', err);
    });

    setVitals((prev) => {
      const history = [...prev.weightHistory];
      const existingTodayIndex = history.findIndex((h) => h.date === todayStr);
      if (existingTodayIndex >= 0) {
        history[existingTodayIndex] = { date: todayStr, weightKg };
      } else {
        history.push({ date: todayStr, weightKg });
        if (history.length > 7) history.shift();
      }
      return {
        ...prev,
        weightHistory: history,
      };
    });
  }, []);

  const updateSleep = useCallback((hours: number, minutes: number) => {
    setVitals((prev) => ({
      ...prev,
      sleep: { hours, minutes },
    }));
  }, []);

  const updateNutrition = useCallback((nutrition: VitalsState['nutrition']) => {
    setVitals((prev) => {
      if (
        prev.nutrition.calories.current === nutrition.calories.current &&
        prev.nutrition.calories.target === nutrition.calories.target &&
        prev.nutrition.macros.protein.current === nutrition.macros.protein.current &&
        prev.nutrition.macros.protein.target === nutrition.macros.protein.target &&
        prev.nutrition.macros.carbs.current === nutrition.macros.carbs.current &&
        prev.nutrition.macros.carbs.target === nutrition.macros.carbs.target &&
        prev.nutrition.macros.fat.current === nutrition.macros.fat.current &&
        prev.nutrition.macros.fat.target === nutrition.macros.fat.target
      ) {
        return prev;
      }
      return {
        ...prev,
        nutrition,
      };
    });
  }, []);

  // ----------------------------------------------------
  // Community Handlers
  // ----------------------------------------------------
  const uploadCommunityMedia = useCallback(async (file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    const res = await apiRequest<{ data: { url: string; media_type: 'image' | 'video' } }>('/community/media', {
      method: 'POST',
      body: formData,
      timeoutMs: 60000,
    });
    return {
      ...res.data,
      url: normalizeMediaUrl(res.data.url) || res.data.url,
    };
  }, []);

  const createPost = useCallback(
    (postData: {
      title: string;
      content: string;
      routineId?: string;
      workoutLogId?: string;
      images?: string[];
      videoUrl?: string;
      mediaItems?: CommunityMediaItem[];
      workoutSnapshot?: CommunityWorkoutSnapshot;
      mealSnapshot?: CommunityMealSnapshot;
      hasPoseCheck?: boolean;
      tags?: string[];
    }) => {
      const attached = postData.routineId
        ? routines.find((r) => r.id === postData.routineId)
        : undefined;

      let volumeKg = postData.workoutSnapshot?.total_volume_kg || 0;
      const durationMinutes = postData.workoutSnapshot?.duration_min || 45;

      let workoutSnapshot = postData.workoutSnapshot;
      if (!workoutSnapshot && attached) {
        volumeKg = 0;
        attached.exercises.forEach((item) => {
          item.sets.forEach((set) => {
            if (set.weightKg && set.reps) {
              volumeKg += set.weightKg * set.reps;
            }
          });
        });
        workoutSnapshot = {
          source: 'routine',
          id: attached.id,
          title: attached.title,
          duration_min: 45,
          total_volume_kg: volumeKg > 0 ? volumeKg : undefined,
          exercises: attached.exercises.map((ex) => ({
            exercise_id: ex.exercise.id,
            name: ex.exercise.name,
            target_muscle: ex.exercise.targetMuscles?.[0] || ex.exercise.target_muscle,
            equipment: ex.exercise.equipment,
            sets: ex.sets.map((s, idx) => ({
              set_number: s.setNumber || idx + 1,
              weight_kg: s.weightKg,
              reps: s.reps,
              duration_sec: s.durationSeconds,
            })),
          })),
        };
      }

      const resolvedMediaItems: CommunityMediaItem[] =
        postData.mediaItems && postData.mediaItems.length > 0
          ? postData.mediaItems
          : postData.videoUrl
          ? [{ url: postData.videoUrl, type: 'video' }]
          : (postData.images || []).map((url) => ({ url, type: 'image' as const }));

      const newPost: CommunityPost = {
        id: `post-com-${Date.now()}`,
        title: postData.title,
        content: postData.content,
        author: {
          id: profile.id,
          name: profile.name,
          avatar: profile.avatar,
          level: profile.level,
          badge: 'Member',
        },
        createdAt: 'Vừa xong',
        images: resolvedMediaItems.filter((m) => m.type !== 'video').map((m) => m.url),
        videoUrl: resolvedMediaItems.find((m) => m.type === 'video')?.url,
        mediaItems: resolvedMediaItems,
        attachedRoutine: attached,
        workoutSnapshot,
        mealSnapshot: postData.mealSnapshot,
        metrics: workoutSnapshot
          ? {
              durationMinutes,
              volumeKg: volumeKg > 0 ? volumeKg : undefined,
            }
          : undefined,
        likesCount: 0,
        isLiked: false,
        hasPoseCheck: postData.hasPoseCheck || false,
        tags: postData.tags || ['FITTRACK', 'LUYỆN TẬP'],
        comments: [],
      };

      setPosts((prev) => [newPost, ...prev]);

      const httpMediaItems = resolvedMediaItems.filter((m) => /^https?:\/\//i.test(m.url));
      const fullContent = postData.title.trim()
        ? `${postData.title.trim()}\n${postData.content.trim()}`
        : postData.content.trim();

      // Synchronize with backend API
      apiRequest<{ data: { id: string } }>('/community/posts', {
        method: 'POST',
        useIdempotency: true,
        body: JSON.stringify({
          content: fullContent,
          media_url: httpMediaItems[0]?.url,
          media_type: httpMediaItems[0]?.type,
          media_items: httpMediaItems.length > 0 ? httpMediaItems : undefined,
          workout_log_id: postData.workoutLogId || undefined,
          workout_snapshot: workoutSnapshot || undefined,
          meal_snapshot: postData.mealSnapshot || undefined,
        }),
      })
        .then((res) => {
          if (res?.data?.id) {
            setPosts((prev) =>
              prev.map((p) => (p.id === newPost.id ? { ...p, id: res.data.id } : p))
            );
          }
        })
        .catch(() => {});
    },
    [profile, routines]
  );

  const toggleLikePost = useCallback((postId: string) => {
    setPosts((prev) =>
      prev.map((p) => {
        if (p.id !== postId) return p;
        const isLiked = !p.isLiked;
        return {
          ...p,
          isLiked,
          likesCount: isLiked ? p.likesCount + 1 : Math.max(0, p.likesCount - 1),
        };
      })
    );

    if (/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(postId)) {
      apiRequest(`/community/posts/${postId}/like`, { method: 'POST' }).catch(() => {});
    }
  }, []);

  const addComment = useCallback(
    (postId: string, text: string) => {
      if (!text.trim()) return;
      const newComment: CommunityComment = {
        id: `c-${Date.now()}`,
        authorName: profile.name,
        authorAvatar: profile.avatar,
        text: text.trim(),
        createdAt: 'Vừa xong',
      };
      setPosts((prev) =>
        prev.map((p) =>
          p.id === postId
            ? {
                ...p,
                comments: [...p.comments, newComment],
                commentsCount: Math.max(p.comments.length, p.commentsCount ?? 0) + 1,
              }
            : p
        )
      );

      if (/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(postId)) {
        apiRequest(`/community/posts/${postId}/comments`, {
          method: 'POST',
          body: JSON.stringify({ content: text.trim() }),
        }).catch(() => {});
      }
    },
    [profile]
  );

  const fetchPostComments = useCallback(async (postId: string) => {
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(postId)) {
      return;
    }
    try {
      const res = await apiRequest<{ data: any[] }>(`/community/posts/${postId}/comments`);
      if (res?.data && Array.isArray(res.data)) {
        const mapped: CommunityComment[] = res.data.map((c: any) => ({
          id: String(c.id),
          authorName: c.user?.name || 'Vận động viên',
          authorAvatar: normalizeMediaUrl(c.user?.avatar_url) || DEFAULT_AVATAR,
          text: c.content || '',
          createdAt: c.created_at ? new Date(c.created_at).toLocaleDateString('vi-VN') : 'Vừa xong',
        }));
        setPosts((prev) =>
          prev.map((p) =>
            p.id === postId
              ? { ...p, comments: mapped, commentsCount: mapped.length }
              : p
          )
        );
      }
    } catch {
      // keep existing local comments on error
    }
  }, []);

  const toggleFollowAthlete = useCallback((athleteId: string) => {
    let delta = 0;
    setAthletes((prev) =>
      prev.map((ath) => {
        if (ath.id !== athleteId) return ath;
        const isFollowing = !ath.isFollowing;
        delta = isFollowing ? 1 : -1;
        return {
          ...ath,
          isFollowing,
          followersCount: Math.max(0, ath.followersCount + delta),
        };
      })
    );
    if (delta !== 0) {
      setProfile((prev) => ({
        ...prev,
        followingCount: Math.max(0, prev.followingCount + delta),
      }));
    }

    if (/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(athleteId)) {
      apiRequest<{ data: { following: boolean; followers_count: number } }>(
        `/community/users/${athleteId}/follow`,
        { method: 'POST' }
      )
        .then((res) => {
          if (res?.data) {
            setAthletes((prev) =>
              prev.map((ath) =>
                ath.id === athleteId
                  ? {
                      ...ath,
                      isFollowing: res.data.following,
                      followersCount: res.data.followers_count,
                    }
                  : ath
              )
            );
          }
        })
        .catch(() => {});
    }
  }, []);

  const updateProfile = useCallback((updated: Partial<UserFitnessProfile>) => {
    setProfile((prev) => {
      const next = { ...prev, ...updated };
      if (typeof window !== 'undefined') {
        try {
          if (updated.avatar) {
            localStorage.setItem('fittrack_profile_avatar', updated.avatar);
          }
          const savedUser = localStorage.getItem('fittrack_auth_user');
          if (savedUser) {
            const parsed = JSON.parse(savedUser);
            if (updated.name) parsed.name = updated.name;
            if (updated.avatar) parsed.avatarUrl = updated.avatar;
            localStorage.setItem('fittrack_auth_user', JSON.stringify(parsed));
          }
        } catch (e) {
          console.error(e);
        }
      }
      return next;
    });

    const payload: Record<string, unknown> = {};
    if (updated.name?.trim()) {
      payload.name = updated.name.trim().slice(0, 100);
    }
    if (updated.avatar && updated.avatar.length <= 500) {
      payload.avatar_url = updated.avatar;
    }
    if (updated.goal) {
      const g = updated.goal.toLowerCase();
      if (g === 'lose_weight' || g.includes('giảm') || g.includes('fat') || g.includes('cut')) {
        payload.goal = 'lose_weight';
      } else if (g === 'gain_muscle' || g.includes('tăng') || g.includes('muscle') || g.includes('bulk')) {
        payload.goal = 'gain_muscle';
      } else if (g === 'maintain' || g.includes('duy trì') || g.includes('giữ')) {
        payload.goal = 'maintain';
      }
    }

    if (Object.keys(payload).length > 0) {
      apiRequest('/auth/profile', {
        method: 'PUT',
        body: JSON.stringify(payload),
      }).catch(() => {});
    }
  }, []);

  const uploadAvatar = useCallback(async (file: File): Promise<string> => {
    const formData = new FormData();
    formData.append('file', file);
    const res = await apiRequest<{ data: { avatar_url: string } }>('/auth/avatar', {
      method: 'POST',
      body: formData,
      timeoutMs: 30000,
    });
    const nextUrl = normalizeMediaUrl(res.data.avatar_url) || res.data.avatar_url;
    if (nextUrl) {
      updateProfile({ avatar: nextUrl });
    }
    return nextUrl;
  }, [updateProfile]);

  return (
    <FitnessContext.Provider
      value={{
        exercises,
        addCustomExercise,
        routines,
        folders,
        createRoutine,
        updateRoutine,
        deleteRoutine,
        duplicateRoutine,
        cloneRoutine,
        createFolder,
        renameFolder,
        deleteFolder,
        toggleFolder,
        schedule,
        assignRoutineToDay,
        removeRoutineFromDay,
        applyWeeklySchedule,
        todaySchedule,
        activeWorkout,
        startWorkout,
        pauseWorkout,
        resumeWorkoutTimer,
        setCurrentExerciseIndex,
        completeSet,
        updateSet,
        adjustRestTimer,
        pauseRestTimer,
        resumeRestTimer,
        skipRestTimer,
        completeWorkout,
        cancelWorkout,
        vitals,
        addWater,
        updateWeight,
        updateSleep,
        updateNutrition,
        posts,
        uploadCommunityMedia,
        createPost,
        toggleLikePost,
        addComment,
        fetchPostComments,
        athletes,
        toggleFollowAthlete,
        profile,
        updateProfile,
        uploadAvatar,
        workoutHistory,
      }}
    >
      {children}
    </FitnessContext.Provider>
  );
};

export const useFitness = () => {
  const context = useContext(FitnessContext);
  if (!context) {
    throw new Error('useFitness must be used within a FitnessProvider');
  }
  return context;
};
