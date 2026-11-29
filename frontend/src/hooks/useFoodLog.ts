'use client';

import { apiRequest } from '@/lib/api';

import { useState, useMemo, useCallback, useEffect } from 'react';
import {
  FoodItem,
  FoodLogItem,
  MealType,
  SavedCombo,
  MacroNutrients,
} from '@/types/nutrition.types';
import { useLocalStorage } from './useLocalStorage';
import { vietnameseFoods, initialDefaultCombos } from '@/data/vietnameseFoods';

const STORAGE_KEY_FOOD_LOG = 'fittrack_food_log_v1';
const STORAGE_KEY_COMBOS = 'fittrack_saved_combos_v1';

export function getDefaultMealByTime(date: Date = new Date()): MealType {
  const totalMinutes = date.getHours() * 60 + date.getMinutes();

  // 05:00 (300p) - 10:59 (659p) -> Bữa sáng
  if (totalMinutes >= 5 * 60 && totalMinutes < 11 * 60) {
    return 'breakfast';
  }
  // 11:00 (660p) - 16:59 (1019p) -> Bữa trưa
  if (totalMinutes >= 11 * 60 && totalMinutes < 17 * 60) {
    return 'lunch';
  }
  // 17:00 - 04:59 -> Bữa tối
  return 'dinner';
}

function isSameCalendarDay(d1: Date, d2: Date): boolean {
  return (
    d1.getFullYear() === d2.getFullYear() &&
    d1.getMonth() === d2.getMonth() &&
    d1.getDate() === d2.getDate()
  );
}

const initialSampleFoodLog: FoodLogItem[] = [];

export function useFoodLog(availableFoods: FoodItem[] = vietnameseFoods) {
  const [allLogs, setAllLogs] = useLocalStorage<FoodLogItem[]>(
    STORAGE_KEY_FOOD_LOG,
    initialSampleFoodLog
  );

  // Notify global context and other listeners whenever food logs change
  useEffect(() => {
    if (typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('fittrack:food-log-updated'));
    }
  }, [allLogs]);

  const [savedCombos, setSavedCombos] = useLocalStorage<SavedCombo[]>(
    STORAGE_KEY_COMBOS,
    initialDefaultCombos
  );

  const [selectedLogIds, setSelectedLogIds] = useState<string[]>([]);

  // Filter logs strictly for the current calendar day
  const todayFoodLog = useMemo(() => {
    const today = new Date();
    return allLogs.filter((item) => {
      if (!item.loggedAt) return true;
      const itemDate = new Date(item.loggedAt);
      return !isNaN(itemDate.getTime()) && isSameCalendarDay(itemDate, today);
    });
  }, [allLogs]);

  // Initial sync with backend API GET /api/v1/nutrition-logs
  useEffect(() => {
    apiRequest<{
      data: Array<{
        id: string;
        food_name: string;
        meal_type: MealType;
        calories: number;
        protein_g: number;
        carbs_g: number;
        fat_g: number;
        log_date: string;
      }>;
    }>('/nutrition-logs?per_page=50')
      .then((res) => {
        if (res?.data && res.data.length > 0) {
          const todayStr = new Date().toISOString().split('T')[0];
          const backendTodayLogs: FoodLogItem[] = res.data
            .filter((item) => item.log_date === todayStr)
            .map((item) => ({
              id: item.id,
              foodId: `backend-${item.id}`,
              name: item.food_name,
              meal: item.meal_type || 'lunch',
              multiplier: 1,
              calories: Number(item.calories),
              macros: {
                protein: Number(item.protein_g || 0),
                carbs: Number(item.carbs_g || 0),
                fat: Number(item.fat_g || 0),
              },
              loggedAt: `${item.log_date}T12:00:00.000Z`,
            }));

          setAllLogs((prev) => {
            const existingNames = new Set(prev.map((p) => `${p.name}-${p.meal}`));
            const toAdd = backendTodayLogs.filter((b) => !existingNames.has(`${b.name}-${b.meal}`));
            return toAdd.length > 0 ? [...toAdd, ...prev] : prev;
          });
        }
      })
      .catch(() => {});
  }, [setAllLogs]);

  // Add new food log entry with API POST sync
  const addFood = useCallback(
    (item: {
      foodId: string;
      name: string;
      meal: MealType;
      multiplier: number;
      calories: number;
      macros: MacroNutrients;
    }) => {
      const tempId = `food-log-${Date.now()}-${Math.random().toString(36).substring(2, 7)}`;
      const newEntry: FoodLogItem = {
        id: tempId,
        foodId: item.foodId,
        name: item.name,
        meal: item.meal,
        multiplier: item.multiplier,
        calories: item.calories,
        macros: item.macros,
        loggedAt: new Date().toISOString(),
      };

      setAllLogs((prev) => [newEntry, ...prev]);

      // Post to backend API with Idempotency-Key and reconcile returned UUID
      const todayStr = new Date().toISOString().split('T')[0];
      apiRequest<{ data: { id: string } }>('/nutrition-logs', {
        method: 'POST',
        useIdempotency: true,
        body: JSON.stringify({
          log_date: todayStr,
          meal_type: item.meal,
          food_name: item.name,
          calories: Math.round(item.calories),
          protein_g: Number(item.macros.protein.toFixed(1)),
          carbs_g: Number(item.macros.carbs.toFixed(1)),
          fat_g: Number(item.macros.fat.toFixed(1)),
        }),
      })
        .then((res) => {
          const serverId = res?.data?.id;
          if (!serverId) return;
          setAllLogs((prev) =>
            prev.map((entry) => (entry.id === tempId ? { ...entry, id: serverId } : entry))
          );
          setSelectedLogIds((prev) => prev.map((id) => (id === tempId ? serverId : id)));
        })
        .catch((err) => {
          console.warn('Could not sync nutrition log to backend API, saved locally:', err);
        });

      return newEntry;
    },
    [setAllLogs]
  );

  // Update existing food log entry
  const updateFood = useCallback(
    (id: string, updated: Partial<Omit<FoodLogItem, 'id'>>) => {
      setAllLogs((prev) =>
        prev.map((item) => (item.id === id ? { ...item, ...updated } : item))
      );
    },
    [setAllLogs]
  );

  // Remove food log entry with API DELETE
  const removeFood = useCallback(
    (id: string) => {
      setAllLogs((prev) => prev.filter((item) => item.id !== id));
      setSelectedLogIds((prev) => prev.filter((selectedId) => selectedId !== id));

      // Attempt remote delete if valid backend UUID
      if (id && !id.startsWith('food-log-')) {
        apiRequest(`/nutrition-logs/${id}`, { method: 'DELETE' }).catch(() => {});
      }
    },
    [setAllLogs]
  );

  // Toggle multi-select checkbox for combo creation
  const toggleLogSelection = useCallback((id: string) => {
    setSelectedLogIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  }, []);

  const clearSelection = useCallback(() => {
    setSelectedLogIds([]);
  }, []);

  // Create a reusable combo from selected log items
  const createComboFromSelected = useCallback(
    (comboName: string): SavedCombo | null => {
      const trimmed = comboName.trim();
      if (!trimmed || selectedLogIds.length === 0) return null;

      const selectedItems = todayFoodLog.filter((item) =>
        selectedLogIds.includes(item.id)
      );
      if (selectedItems.length === 0) return null;

      const newCombo: SavedCombo = {
        id: `combo-${Date.now()}`,
        name: trimmed,
        items: selectedItems.map((item) => ({
          foodId: item.foodId,
          multiplier: item.multiplier,
        })),
        createdAt: new Date().toISOString(),
      };

      setSavedCombos((prev) => [newCombo, ...prev]);
      clearSelection();
      return newCombo;
    },
    [selectedLogIds, todayFoodLog, setSavedCombos, clearSelection]
  );

  // Delete a saved combo
  const removeCombo = useCallback(
    (comboId: string) => {
      setSavedCombos((prev) => prev.filter((combo) => combo.id !== comboId));
    },
    [setSavedCombos]
  );

  // Update an existing combo (name and items)
  const updateCombo = useCallback(
    (comboId: string, updated: { name: string; items: { foodId: string; multiplier: number }[] }) => {
      setSavedCombos((prev) =>
        prev.map((c) =>
          c.id === comboId
            ? { ...c, name: updated.name.trim(), items: updated.items }
            : c
        )
      );
    },
    [setSavedCombos]
  );

  // Create a brand new combo directly from editor
  const createCustomCombo = useCallback(
    (newComboData: { name: string; items: { foodId: string; multiplier: number }[] }): SavedCombo => {
      const created: SavedCombo = {
        id: `combo-${Date.now()}`,
        name: newComboData.name.trim(),
        items: newComboData.items,
        createdAt: new Date().toISOString(),
      };
      setSavedCombos((prev) => [created, ...prev]);
      return created;
    },
    [setSavedCombos]
  );

  // Quick Add Combo: expand items using base nutrition from food list, add to current default meal
  const quickAddCombo = useCallback(
    (combo: SavedCombo, targetMeal?: MealType) => {
      const meal = targetMeal || getDefaultMealByTime();

      combo.items.forEach((ref) => {
        const food = availableFoods.find((f) => f.id === ref.foodId);
        if (!food) return;

        const currentMultiplier = ref.multiplier;
        const calories = Math.round(food.base_calories * currentMultiplier);
        const macros = {
          protein: Math.round(food.base_macros.protein * currentMultiplier),
          carbs: Math.round(food.base_macros.carbs * currentMultiplier),
          fat: Math.round(food.base_macros.fat * currentMultiplier),
        };

        addFood({
          foodId: food.id,
          name: food.name,
          meal,
          multiplier: currentMultiplier,
          calories,
          macros,
        });
      });
    },
    [availableFoods, addFood]
  );

  return {
    foodLog: todayFoodLog,
    allFoodLogs: allLogs,
    addFood,
    updateFood,
    removeFood,
    savedCombos,
    createComboFromSelected,
    updateCombo,
    createCustomCombo,
    removeCombo,
    quickAddCombo,
    selectedLogIds,
    toggleLogSelection,
    clearSelection,
  };
}
