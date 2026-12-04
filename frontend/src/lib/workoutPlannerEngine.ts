import exerciseDataset from '@/data/exerciseDataset.json';
import {
  DaySchedule,
  Exercise,
  RoutineExerciseItem,
  RoutineItem,
  WeekDayVi,
} from '@/types/fittrack.types';

// ─── TYPES ───────────────────────────────────────────────────────────────────

export type SplitType = 'full_body' | 'upper_lower' | 'ppl' | 'bro_split' | 'strength';

export interface SplitInfo {
  id: SplitType;
  name: string;
  shortDesc: string;
  rationale: string;
  recommendedDays: number[];
  minDays: number;
  maxDays: number;
  suitableFor: string;
}

export interface PlannerExerciseItem {
  exercise_id: string;
  external_id?: string;
  exercise_name: string;
  target_muscle: string;
  equipment: string;
  gif_url?: string;
  thumbnail_url?: string;
  has_ai_check?: boolean;
  goal_track?: 'hypertrophy' | 'strength';
  sets: number;
  rep_range?: [number, number];
  reps: string;
  target_rir?: number;
  rpe: number;
  rest_seconds: number;
  notes?: string;
}

export interface PlannerSession {
  day_of_week: WeekDayVi;
  is_rest: boolean;
  session_title: string;
  focus_area: string;
  estimated_duration_min: number;
  exercises: PlannerExerciseItem[];
}

export interface PlannerValidationSummary {
  request_id?: string;
  baseline_version?: string;
  action_taken?: string;
  safety_status?: string;
  data_integrity_status?: string;
  program_quality_score?: number | null;
  attempts?: number;
  used_fallback?: boolean;
  recovery_warnings?: string[];
  needs_review?: Array<{ original: string; reason: string }>;
}

export interface WeeklyWorkoutPlan {
  plan_id: string;
  plan_name: string;
  split_type: SplitType;
  split_label: string;
  rationale: string;
  duration_weeks: number;
  days_per_week: number;
  goal_mode?: 'hypertrophy' | 'strength' | 'hybrid';
  sessions: PlannerSession[];
  medical_disclaimer?: string | null;
  validation_summary?: PlannerValidationSummary;
}

export interface PlannerConfig {
  splitMode: 'auto' | 'manual';
  splitType: SplitType;
  daysPerWeek: number;
  targetDays?: WeekDayVi[];
  durationMinutes: number;
  equipment: 'all' | 'dumbbell' | 'bodyweight';
  injuryConstraints?: string[];
  goal?: 'gain_muscle' | 'lose_fat' | 'endurance' | 'strength';
  experience?: 'beginner' | 'intermediate' | 'advanced';
}

// ─── SPLITS CATALOGUE ────────────────────────────────────────────────────────

export const SPLIT_DEFINITIONS: Record<SplitType, SplitInfo> = {
  full_body: {
    id: 'full_body',
    name: 'Full Body (Toàn thân)',
    shortDesc: 'Tập toàn bộ nhóm cơ chính trong mỗi buổi',
    rationale:
      'Kích thích tất cả nhóm cơ lớn đều đặn, tối ưu tần suất phục hồi cho người bận rộn hoặc mới bắt đầu (2-3 buổi/tuần).',
    recommendedDays: [2, 3],
    minDays: 2,
    maxDays: 4,
    suitableFor: 'Người mới, bận rộn, người tập calisthenics',
  },
  upper_lower: {
    id: 'upper_lower',
    name: 'Upper / Lower (Thân trên / Thân dưới)',
    shortDesc: 'Chia đều 2 buổi Thân trên & 2 buổi Thân dưới',
    rationale:
      'Cân bằng hoàn hảo giữa khối lượng vận động và thời gian phục hồi, cho phép nâng mức tạ nặng hơn (4 buổi/tuần).',
    recommendedDays: [4],
    minDays: 3,
    maxDays: 4,
    suitableFor: 'Người tập trung cấp, hướng tới sức mạnh & hình thể cân đối',
  },
  ppl: {
    id: 'ppl',
    name: 'Push / Pull / Legs (Đẩy / Kéo / Chân)',
    shortDesc: 'Phân bổ theo chuỗi chuyển động học cơ thể',
    rationale:
      'Tập trung tối đa hóa kích thích phì đại cơ bắp (Hypertrophy), giảm xung đột khớp và mỏi thần kinh (3-6 buổi/tuần).',
    recommendedDays: [3, 4, 5, 6],
    minDays: 3,
    maxDays: 6,
    suitableFor: 'Mục tiêu tăng cơ tối đa, thể hình chuyên sâu',
  },
  bro_split: {
    id: 'bro_split',
    name: 'Bro Split (1 Nhóm cơ mỗi ngày)',
    shortDesc: 'Mỗi ngày tập chuyên sâu 1 nhóm cơ lớn',
    rationale:
      'Tập trung khối lượng tạ cực cao vào từng nhóm cơ (Ngực, Lưng, Vai, Tay, Chân), tạo độ phì đại và cảm giác pump đỉnh cao.',
    recommendedDays: [4, 5],
    minDays: 4,
    maxDays: 5,
    suitableFor: 'Người tập trung cấp - nâng cao thích cô lập cơ bắp',
  },
  strength: {
    id: 'strength',
    name: 'Strength & Powerlifting (Sức mạnh nền tảng)',
    shortDesc: 'Xoay quanh Squat, Bench Press, Deadlift & Overhead Press',
    rationale:
      'Xây dựng sức mạnh thô, tăng mật độ xương và khả năng phát lực tối đa thông qua các bài phức hợp compound nặng.',
    recommendedDays: [3, 4],
    minDays: 3,
    maxDays: 4,
    suitableFor: 'Người muốn tăng sức mạnh tuyệt đối và chỉ số 1RM',
  },
};

export const ALL_WEEK_DAYS: WeekDayVi[] = [
  'Thứ 2',
  'Thứ 3',
  'Thứ 4',
  'Thứ 5',
  'Thứ 6',
  'Thứ 7',
  'Chủ nhật',
];

// ─── RECOMMENDATION & VALIDATION LOGIC ────────────────────────────────────────

export function recommendSplit(
  experience: 'beginner' | 'intermediate' | 'advanced' = 'intermediate',
  daysCount: number = 4,
  goal: string = 'gain_muscle'
): SplitType {
  if (daysCount <= 3) {
    if (goal === 'strength' && experience !== 'beginner') return 'strength';
    return 'full_body';
  }
  if (daysCount === 4) {
    if (goal === 'strength') return 'strength';
    return 'upper_lower';
  }
  // daysCount >= 5
  if (experience === 'advanced' && goal === 'gain_muscle') {
    return 'ppl';
  }
  return 'ppl';
}

export function validateSplit(
  split: SplitType,
  daysCount: number,
  experience: string = 'intermediate'
): { isValid: boolean; warning?: string } {
  const meta = SPLIT_DEFINITIONS[split];
  if (!meta) return { isValid: true };

  if (daysCount < meta.minDays) {
    return {
      isValid: false,
      warning: `Lịch ${meta.name} cần tối thiểu ${meta.minDays} buổi/tuần để đảm bảo phân bổ đủ các nhóm cơ. Bạn đang chọn ${daysCount} buổi.`,
    };
  }

  if (daysCount > meta.maxDays) {
    return {
      isValid: false,
      warning: `Lịch ${meta.name} tối ưu nhất trong khoảng ${meta.recommendedDays.join(', ')} buổi/tuần. ${daysCount} buổi có thể dẫn đến quá tải phục hồi.`,
    };
  }

  if (split === 'bro_split' && experience === 'beginner') {
    return {
      isValid: true,
      warning:
        'Lưu ý: Bro Split tần suất kích thích mỗi cơ chỉ 1 lần/tuần, người mới tập thường đạt hiệu quả kích hoạt cơ tốt hơn với Full Body hoặc Upper/Lower.',
    };
  }

  return { isValid: true };
}

// ─── EXERCISE DATASET INDEXING & SELECTION ───────────────────────────────────

const datasetCache: Exercise[] = exerciseDataset as unknown as Exercise[];

// ─── SCHEDULE & ROUTINE CONVERSION HELPER ───────────────────────────────────

export function convertPlanToScheduleAndRoutines(
  plan: WeeklyWorkoutPlan,
  currentSchedule: DaySchedule[],
  user: { id: string; name: string; avatar: string }
): { newSchedule: DaySchedule[]; newRoutines: RoutineItem[] } {
  const newRoutines: RoutineItem[] = [];

  const newSchedule: DaySchedule[] = ALL_WEEK_DAYS.map((dayName, idx) => {
    const session = plan.sessions.find((s) => s.day_of_week === dayName);
    const existingDay = currentSchedule.find((s) => s.dayOfWeek === dayName);
    const dateStr =
      existingDay?.dateStr ||
      new Date(Date.now() + idx * 86400000).toISOString().split('T')[0];

    if (!session || session.is_rest || session.exercises.length === 0) {
      return {
        dayOfWeek: dayName,
        dateStr,
        status: 'rest',
        assignedRoutine: undefined,
        assignedRoutines: [],
      };
    }

    // Build RoutineExerciseItem[]
    const routineExercises: RoutineExerciseItem[] = session.exercises.map((item) => {
      // Find full exercise in dataset by ID, exact name, or token matching
      const nameNorm = (item.exercise_name || '').toLowerCase().trim();
      const tokens = nameNorm.split(/[\s\-_,]+/).filter((w) => w.length > 2);

      const foundInDataset =
        (item.exercise_id ? datasetCache.find((d) => d.id === item.exercise_id) : undefined) ||
        (item.external_id ? datasetCache.find((d) => d.id === `ex-${item.external_id}`) : undefined) ||
        datasetCache.find((d) => d.name?.toLowerCase().trim() === nameNorm) ||
        datasetCache.find((d) => (d as any).nameVi?.toLowerCase().trim() === nameNorm) ||
        datasetCache.find(
          (d) =>
            nameNorm &&
            (d.name?.toLowerCase().includes(nameNorm) || nameNorm.includes(d.name?.toLowerCase() || ''))
        ) ||
        (tokens.length > 1
          ? datasetCache.find((d) => {
              const dName = d.name?.toLowerCase() || '';
              return tokens.every((t) => dName.includes(t));
            })
          : undefined);

      const exObj: Exercise = foundInDataset
        ? {
            ...foundInDataset,
            // Preserve PostgreSQL UUID from backend instead of overwriting with local 'ex-XXXX'
            id: item.exercise_id || foundInDataset.id,
            gif_url: item.gif_url || foundInDataset.gif_url,
            thumbnail_url: item.thumbnail_url || foundInDataset.thumbnail_url,
            targetMuscles: Array.isArray(foundInDataset.targetMuscles)
              ? foundInDataset.targetMuscles
              : [foundInDataset.target_muscle || item.target_muscle || 'Toàn thân'],
            type: foundInDataset.type || 'weight_reps',
          }
        : {
            id: item.exercise_id || `ex-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
            name: item.exercise_name,
            targetMuscles: [item.target_muscle || 'Toàn thân'],
            type: 'weight_reps',
            category: item.target_muscle || 'Toàn thân',
            equipment: item.equipment || 'dumbbell',
            gif_url: item.gif_url,
            thumbnail_url: item.thumbnail_url,
            has_ai_check: item.has_ai_check,
          };

      const setsCount = item.sets || 3;
      const parsedReps = parseInt(item.reps, 10) || 10;

      const sets = Array.from({ length: setsCount }, (_, i) => ({
        setNumber: i + 1,
        weightKg: 20,
        reps: parsedReps,
        isCompleted: false,
      }));

      return {
        exercise: exObj,
        sets,
        restTimerSeconds: item.rest_seconds || 60,
        pinnedNote: item.notes,
      };
    });

    const routine: RoutineItem = {
      id: `routine-ai-${dayName.toLowerCase().replace(/\s+/g, '')}-${Date.now()}`,
      title: session.session_title,
      notes: `Kế hoạch AI (${plan.split_label}) - ${session.focus_area}`,
      restTimerSeconds: 60,
      exercises: routineExercises,
      createdBy: {
        userId: user.id,
        username: user.name,
        avatarUrl: user.avatar,
      },
    };

    newRoutines.push(routine);

    return {
      dayOfWeek: dayName,
      dateStr,
      status: 'planned',
      assignedRoutine: routine,
      assignedRoutines: [routine],
    };
  });

  return { newSchedule, newRoutines };
}
