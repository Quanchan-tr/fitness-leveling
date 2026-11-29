// types/dashboard.types.ts

export interface UserProfile {
  name: string;
  level: number;
  exp: { current: number; max: number };
  stats: { STR: number; END: number; AGI: number };
}

export interface NutritionData {
  calories: { current: number; target: number };
  macros: {
    protein: { current: number; target: number }; // gram
    carbs: { current: number; target: number };
    fat: { current: number; target: number };
  };
}
