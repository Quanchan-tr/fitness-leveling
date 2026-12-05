export type EquipmentType =
  | 'barbell'
  | 'dumbbell'
  | 'machine'
  | 'bodyweight'
  | 'cable'
  | 'cardio'
  | string;

export type ExerciseType =
  | 'weight_reps'
  | 'bodyweight_reps'
  | 'duration'
  | 'distance_duration'
  | string;

export type WeekDayVi =
  | 'Thứ 2'
  | 'Thứ 3'
  | 'Thứ 4'
  | 'Thứ 5'
  | 'Thứ 6'
  | 'Thứ 7'
  | 'Chủ nhật';

export type ScheduleStatus =
  | 'completed'
  | 'in_progress'
  | 'rest'
  | 'planned';

export interface Exercise {
  id: string;
  name: string;
  nameVi?: string;
  name_vi?: string;
  slug?: string;
  targetMuscles: string[];
  target_muscle?: string;
  muscle_group?: string;
  secondary_muscles?: string[] | null;
  equipment: EquipmentType;
  type: ExerciseType;
  category?: string;
  body_part?: string;
  difficulty_level?: string;
  gifPlaceholderUrl?: string;
  gif_url?: string;
  thumbnail_url?: string;
  description?: string;
  instructions?: string;
  has_ai_check?: boolean;
}

export type ApiExercise = Exercise;

export interface PaginatedExercisesResponse {
  data: Exercise[];
  current_page: number;
  last_page: number;
  per_page: number;
  total: number;
  meta?: {
    page?: number;
    per_page?: number;
    total?: number;
    last_page?: number;
  };
}

export interface ExerciseSet {
  setNumber: number;
  weightKg?: number;
  reps?: number;
  durationSeconds?: number;
  distanceKm?: number;
  isCompleted?: boolean;
  completedAt?: string;
}

export interface RoutineExerciseItem {
  exercise: Exercise;
  sets: ExerciseSet[];
  restTimerSeconds?: number;
  pinnedNote?: string;
}

export interface RoutineItem {
  id: string;
  title: string;
  folderId?: string;
  notes?: string;
  restTimerSeconds: number; // default rest timer
  exercises: RoutineExerciseItem[];
  createdBy: {
    userId: string;
    username: string;
    avatarUrl: string;
  };
}

export interface RoutineFolder {
  id: string;
  name: string;
  isExpanded?: boolean;
}

export interface DaySchedule {
  dayOfWeek: WeekDayVi;
  dateStr: string;
  assignedRoutine?: RoutineItem;
  assignedRoutines?: RoutineItem[];
  status: ScheduleStatus;
}

export interface ActiveWorkoutSession {
  routineId?: string;
  routineTitle: string;
  startTime: number; // timestamp
  elapsedSeconds: number;
  currentExerciseIndex: number;
  exercises: RoutineExerciseItem[];
  isPaused: boolean;
  restTimer: {
    isActive: boolean;
    remainingSeconds: number;
    targetSeconds: number;
    isPaused: boolean;
    exerciseIndex?: number;
    setIndex?: number;
  } | null;
}

export interface WorkoutHistoryRecord {
  id: string;
  routineId?: string;
  routineTitle: string;
  completedAt: string; // ISO string
  durationSeconds: number;
  totalVolumeKg: number;
  totalSets: number;
  totalReps: number;
  exercisesSummary: string[];
}

export interface CommunityComment {
  id: string;
  authorName: string;
  authorAvatar: string;
  text: string;
  createdAt: string;
}

export interface CommunityMediaItem {
  url: string;
  type: 'image' | 'video';
}

export interface CommunityWorkoutSet {
  set_number: number;
  weight_kg?: number;
  reps?: number;
  duration_sec?: number;
}

export interface CommunityWorkoutExercise {
  exercise_id?: string;
  name: string;
  target_muscle?: string;
  equipment?: string;
  sets: CommunityWorkoutSet[];
}

export interface CommunityWorkoutSnapshot {
  source?: 'routine' | 'log';
  id?: string;
  title: string;
  date?: string;
  duration_min?: number;
  total_volume_kg?: number;
  exercises: CommunityWorkoutExercise[];
}

export interface CommunityMealItem {
  id?: string;
  food_name: string;
  meal_type?: string;
  log_date?: string;
  calories: number;
  protein_grams: number;
  carbs_grams: number;
  fat_grams: number;
}

export interface CommunityMealSnapshot {
  title?: string;
  total_calories: number;
  total_protein: number;
  total_carbs: number;
  total_fat: number;
  items: CommunityMealItem[];
}

export interface CommunityPost {
  id: string;
  title: string;
  content: string;
  author: {
    id: string;
    name: string;
    avatar: string;
    level: number;
    badge?: string;
  };
  createdAt: string;
  images?: string[];
  videoUrl?: string;
  mediaItems?: CommunityMediaItem[];
  attachedRoutine?: RoutineItem;
  workoutSnapshot?: CommunityWorkoutSnapshot;
  mealSnapshot?: CommunityMealSnapshot;
  metrics?: {
    durationMinutes?: number;
    volumeKg?: number;
    distanceKm?: number;
    personalRecords?: string[];
  };
  likesCount: number;
  isLiked?: boolean;
  commentsCount?: number;
  comments: CommunityComment[];
  tags?: string[];
  hasPoseCheck?: boolean;
}

export interface SuggestedAthlete {
  id: string;
  name: string;
  avatar: string;
  level: number;
  badge: string;
  followersCount: number;
  isFollowing: boolean;
}
