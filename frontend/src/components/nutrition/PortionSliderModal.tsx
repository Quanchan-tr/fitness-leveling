'use client';

import React, { useState, useEffect } from 'react';
import { FoodItem, FoodLogItem, MealType } from '@/types/nutrition.types';
import { getDefaultMealByTime } from '@/hooks/useFoodLog';
import { X, Sliders, Check, Clock, Scale, Utensils } from 'lucide-react';

interface PortionSliderModalProps {
  isOpen: boolean;
  onClose: () => void;
  food: FoodItem | null;
  editingLogItem?: FoodLogItem | null;
  onSave: (payload: {
    foodId: string;
    name: string;
    meal: MealType;
    multiplier: number;
    calories: number;
    macros: { protein: number; carbs: number; fat: number };
  }) => void;
}

function deriveQuantityAndPercent(multiplier: number): { quantity: number; percent: number } {
  const safeMult = multiplier > 0 ? multiplier : 1.0;
  let bestQ = 1;
  let bestP = 100;
  let bestErr = Number.POSITIVE_INFINITY;
  for (let q = 1; q <= 20; q++) {
    const rawP = Math.round(((safeMult / q) * 100) / 5) * 5;
    const clampedP = Math.min(150, Math.max(50, rawP));
    const product = q * (clampedP / 100);
    const err = Math.abs(product - safeMult) + Math.abs(clampedP - 100) * 1e-5;
    if (err < bestErr) {
      bestErr = err;
      bestQ = q;
      bestP = clampedP;
    }
  }
  return { quantity: bestQ, percent: bestP };
}

export const PortionSliderModal: React.FC<PortionSliderModalProps> = ({
  isOpen,
  onClose,
  food,
  editingLogItem,
  onSave,
}) => {
  const isRaw = food?.item_type === 'RAW';
  const baseWeightG = (food?.serving_weight_g && food.serving_weight_g > 0 ? food.serving_weight_g : 100);

  const [gramsInput, setGramsInput] = useState<string>('100');
  const [quantityInput, setQuantityInput] = useState<string>('1');
  const [portionPercent, setPortionPercent] = useState<number>(100);
  const [selectedMeal, setSelectedMeal] = useState<MealType>('lunch');

  useEffect(() => {
    if (isOpen && food) {
      if (editingLogItem) {
        setSelectedMeal(editingLogItem.meal);
        const m = editingLogItem.multiplier || 1.0;
        const derived = deriveQuantityAndPercent(m);
        setQuantityInput(String(derived.quantity));
        setPortionPercent(derived.percent);
        setGramsInput(String(Math.round(m * baseWeightG)));
      } else {
        setSelectedMeal(getDefaultMealByTime());
        setQuantityInput('1');
        setPortionPercent(100);
        setGramsInput(String(Math.round(baseWeightG)));
      }
    }
  }, [isOpen, editingLogItem, food, baseWeightG]);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && isOpen) onClose();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen || !food) return null;

  const parsedGrams = parseFloat(gramsInput.replace(',', '.'));
  const validGrams = Number.isFinite(parsedGrams) && parsedGrams > 0 ? parsedGrams : 0;

  const parsedQuantity = parseInt(quantityInput, 10);
  const validQuantity = Number.isFinite(parsedQuantity) && parsedQuantity >= 1 ? Math.min(20, parsedQuantity) : 0;

  const currentMultiplier = isRaw
    ? Math.max(0, Math.round((validGrams / baseWeightG) * 1000) / 1000)
    : validQuantity > 0
    ? Number((validQuantity * (portionPercent / 100)).toFixed(3))
    : 0;

  const currentCalories = Math.round(food.base_calories * currentMultiplier);
  const currentProtein = Number((food.base_macros.protein * currentMultiplier).toFixed(1));
  const currentCarbs = Number((food.base_macros.carbs * currentMultiplier).toFixed(1));
  const currentFat = Number((food.base_macros.fat * currentMultiplier).toFixed(1));

  const portionDescription = isRaw
    ? `${validGrams}g (nền chuẩn ${baseWeightG}g = ${food.base_calories} kcal)`
    : `${validQuantity} suất × ${portionPercent}% (= ${Number(currentMultiplier.toFixed(2))} phần chuẩn • ${food.base_serving || '1 khẩu phần'})`;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (currentMultiplier <= 0) return;
    onSave({
      foodId: food.id,
      name: food.name,
      meal: selectedMeal,
      multiplier: currentMultiplier,
      calories: currentCalories,
      macros: {
        protein: currentProtein,
        carbs: currentCarbs,
        fat: currentFat,
      },
    });
    onClose();
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="portion-modal-title"
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-xs animate-in fade-in duration-200"
    >
      <div className="absolute inset-0" onClick={onClose} aria-hidden="true" />

      <div className="relative w-full max-w-lg bg-white rounded-2xl border border-slate-200 shadow-2xl overflow-hidden max-h-[92vh] flex flex-col z-10 animate-in zoom-in-95 duration-150">
        {/* Header */}
        <div className="flex items-center justify-between px-6 py-4 border-b border-slate-100 bg-slate-50/50">
          <div className="flex items-center gap-2.5">
            <div
              className={`w-8 h-8 rounded-lg flex items-center justify-center ${
                isRaw ? 'bg-sky-100 text-sky-600' : 'bg-orange-100 text-[#FF5722]'
              }`}
            >
              {isRaw ? <Scale className="w-4 h-4" /> : <Sliders className="w-4 h-4" />}
            </div>
            <div>
              <h2 id="portion-modal-title" className="font-bold text-base text-slate-900">
                {editingLogItem
                  ? 'Chỉnh sửa khẩu phần'
                  : isRaw
                  ? 'Nhập khối lượng nguyên liệu'
                  : 'Khẩu phần món ăn'}
              </h2>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng cửa sổ"
            className="w-8 h-8 rounded-lg text-slate-400 hover:text-slate-600 hover:bg-slate-100 flex items-center justify-center transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Form Body */}
        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-6 space-y-5">
          {/* Food Info Summary */}
          <div
            className={`p-4 rounded-xl border flex items-start justify-between gap-4 ${
              isRaw ? 'bg-sky-50/40 border-sky-100' : 'bg-orange-50/40 border-orange-100'
            }`}
          >
            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2 flex-wrap mb-1">
                <span
                  className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-md ${
                    isRaw ? 'bg-sky-100 text-sky-700' : 'bg-orange-100 text-[#FF5722]'
                  }`}
                >
                  {isRaw ? 'Nguyên liệu' : food.category}
                </span>
                {isRaw && (
                  <span className="text-[10px] text-slate-500 font-medium">
                    {food.category}
                  </span>
                )}
              </div>
              <h3 className="text-lg font-black text-slate-900 tracking-tight truncate">
                {food.name}
              </h3>
              <p className="text-xs text-slate-500 mt-0.5">
                Định lượng cơ bản: <span className="font-semibold text-slate-700">{food.base_serving || '100g'}</span>
                {food.base_calories ? ` (${food.base_calories} kcal)` : ''}
              </p>
            </div>
            <div className="text-right shrink-0">
              <span
                className={`text-2xl font-black tabular-nums block ${
                  isRaw ? 'text-sky-600' : 'text-[#FF5722]'
                }`}
              >
                {currentCalories}
              </span>
              <span className="text-[11px] font-semibold text-slate-400">kcal tính được</span>
            </div>
          </div>

          {/* Meal Selection Dropdown */}
          <div className="space-y-1.5">
            <label
              htmlFor="meal-select"
              className="text-xs font-bold text-slate-700 flex items-center gap-1.5"
            >
              <Clock className="w-3.5 h-3.5 text-slate-400" />
              <span>Bữa ăn</span>
            </label>
            <select
              id="meal-select"
              value={selectedMeal}
              onChange={(e) => setSelectedMeal(e.target.value as MealType)}
              className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-[#FF5722]/30 focus:border-[#FF5722] transition-colors cursor-pointer"
            >
              <option value="breakfast">Bữa sáng</option>
              <option value="lunch">Bữa trưa</option>
              <option value="dinner">Bữa tối</option>
            </select>
          </div>

          {/* Portion Controls: RAW = direct numeric gram input only; DISH = independent integer quantity × portion percent slider */}
          {isRaw ? (
            <div className="space-y-3 p-4 bg-slate-50 rounded-xl border border-slate-200">
              <div className="flex items-center justify-between text-xs">
                <span className="font-bold text-slate-800 flex items-center gap-1.5">
                  <Scale className="w-3.5 h-3.5 text-sky-600" />
                  <span>Nhập khối lượng (gram)</span>
                </span>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setGramsInput(String(Math.max(5, Math.round(validGrams - 25))))}
                    className="w-7 h-7 rounded-lg bg-white border border-slate-200 text-slate-700 font-bold hover:bg-slate-100 cursor-pointer"
                  >
                    −
                  </button>
                  <input
                    type="number"
                    min="1"
                    step="any"
                    value={gramsInput}
                    onChange={(e) => setGramsInput(e.target.value)}
                    className="w-24 px-2.5 py-1.5 text-center font-bold text-sky-700 bg-white border border-sky-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-sky-400"
                    aria-label="Nhập số gram"
                  />
                  <span className="text-xs font-bold text-slate-500">g</span>
                  <button
                    type="button"
                    onClick={() => setGramsInput(String(Math.round((validGrams || 0) + 25)))}
                    className="w-7 h-7 rounded-lg bg-white border border-slate-200 text-slate-700 font-bold hover:bg-slate-100 cursor-pointer"
                  >
                    +
                  </button>
                </div>
              </div>

              <p className="text-xs text-sky-900 bg-sky-50/80 p-2.5 rounded-lg border border-sky-100 font-medium text-center">
                {portionDescription}
              </p>
            </div>
          ) : (
            <div className="space-y-3 p-4 bg-slate-50 rounded-xl border border-slate-200">
              <div className="flex items-center justify-between text-xs gap-2">
                <span className="font-bold text-slate-800 flex items-center gap-1.5">
                  <Utensils className="w-3.5 h-3.5 text-[#FF5722]" />
                  <span>Số lượng ({food.base_serving || '1 phần'})</span>
                </span>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => setQuantityInput(String(Math.max(1, (validQuantity || 1) - 1)))}
                    className="w-7 h-7 rounded-lg bg-white border border-slate-200 text-slate-700 font-bold hover:bg-slate-100 cursor-pointer"
                  >
                    −
                  </button>
                  <input
                    type="number"
                    min="1"
                    max="20"
                    step="1"
                    value={quantityInput}
                    onChange={(e) => {
                      const digitsOnly = e.target.value.replace(/\D/g, '');
                      if (digitsOnly === '') {
                        setQuantityInput('');
                        return;
                      }
                      const n = Math.min(20, Math.max(1, parseInt(digitsOnly, 10)));
                      setQuantityInput(String(n));
                    }}
                    onBlur={() => {
                      if (!validQuantity) setQuantityInput('1');
                    }}
                    className="w-20 px-2 py-1.5 text-center font-bold text-[#FF5722] bg-white border border-orange-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-[#FF5722]/40"
                    aria-label="Nhập số lượng suất"
                  />
                  <span className="text-xs font-bold text-slate-500">suất</span>
                  <button
                    type="button"
                    onClick={() => setQuantityInput(String(Math.min(20, (validQuantity || 0) + 1)))}
                    className="w-7 h-7 rounded-lg bg-white border border-slate-200 text-slate-700 font-bold hover:bg-slate-100 cursor-pointer"
                  >
                    +
                  </button>
                </div>
              </div>

              {/* Independent Portion Size Slider (50% - 150%) */}
              <div className="py-1 pt-2 border-t border-slate-200/80">
                <div className="flex items-center justify-between text-xs mb-1.5">
                  <span className="font-bold text-slate-700">Cỡ phần ăn</span>
                  <span className="font-bold text-[#FF5722]">
                    {portionPercent}% ({portionPercent < 100 ? 'Ít hơn' : portionPercent === 100 ? 'Tiêu chuẩn' : 'Nhiều hơn'})
                  </span>
                </div>
                <input
                  type="range"
                  min="50"
                  max="150"
                  step="5"
                  id="portion-range-slider"
                  value={portionPercent}
                  onChange={(e) => setPortionPercent(Number(e.target.value))}
                  aria-label="Điều chỉnh cỡ tô / đĩa theo phần trăm"
                  className="w-full h-2.5 bg-slate-200 rounded-lg appearance-none cursor-pointer accent-[#FF5722] focus:outline-none focus:ring-2 focus:ring-[#FF5722]/40"
                />
                <div className="flex justify-between items-center text-[11px] font-semibold text-slate-400 mt-1.5">
                  <span>50% (Ít)</span>
                  <span className="text-slate-600">100% (Chuẩn)</span>
                  <span>150% (Nhiều)</span>
                </div>
              </div>

              <p className="text-xs text-slate-600 bg-white p-2.5 rounded-lg border border-slate-200/80 font-medium text-center">
                {portionDescription}
              </p>
            </div>
          )}

          {/* Calculated Realtime Macros Grid */}
          <div className="space-y-1.5">
            <span className="text-xs font-bold text-slate-700 block">Dinh dưỡng tự động tính:</span>
            <div className="grid grid-cols-3 gap-2.5">
              <div className="p-3 rounded-xl bg-orange-50/50 border border-orange-100 text-center">
                <span className="text-[11px] font-bold text-orange-700 block">Đạm (Protein)</span>
                <span className="text-lg font-black text-slate-900 tabular-nums">
                  {currentProtein}g
                </span>
              </div>
              <div className="p-3 rounded-xl bg-sky-50/50 border border-sky-100 text-center">
                <span className="text-[11px] font-bold text-sky-700 block">Tinh bột (Carb)</span>
                <span className="text-lg font-black text-slate-900 tabular-nums">
                  {currentCarbs}g
                </span>
              </div>
              <div className="p-3 rounded-xl bg-amber-50/50 border border-amber-100 text-center">
                <span className="text-[11px] font-bold text-amber-700 block">Chất béo (Fat)</span>
                <span className="text-lg font-black text-slate-900 tabular-nums">{currentFat}g</span>
              </div>
            </div>
          </div>

          {/* Modal Action Buttons */}
          <div className="flex items-center justify-end gap-3 pt-3 border-t border-slate-100">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2.5 rounded-xl border border-slate-200 text-slate-600 text-xs sm:text-sm font-bold hover:bg-slate-50 transition-colors cursor-pointer"
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={currentMultiplier <= 0}
              className={`px-5 py-2.5 rounded-xl text-white text-xs sm:text-sm font-bold shadow-sm transition-colors flex items-center gap-1.5 cursor-pointer disabled:opacity-40 ${
                isRaw
                  ? 'bg-sky-600 hover:bg-sky-700'
                  : 'bg-[#FF5722] hover:bg-[#E64A19]'
              }`}
            >
              <Check className="w-4 h-4" />
              <span>{editingLogItem ? 'Lưu thay đổi' : 'Thêm vào nhật ký'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
