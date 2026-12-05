'use client';

import { useState, useMemo } from 'react';
import { FoodItem } from '@/types/nutrition.types';

export function removeVietnameseTones(str: string): string {
  return str
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .trim();
}

function scoreFoodMatch(food: FoodItem, rawLower: string, normalizedQuery: string): number {
  const nameLower = food.name.toLowerCase().trim();
  const normName = removeVietnameseTones(nameLower);

  if (nameLower === rawLower) return 0;
  if (nameLower.startsWith(rawLower)) return 1;
  if (nameLower.includes(` ${rawLower}`)) return 2;
  if (nameLower.includes(rawLower)) return 3;

  if (normName === normalizedQuery) return 4;
  if (normName.startsWith(normalizedQuery)) return 5;
  if (normName.includes(` ${normalizedQuery}`)) return 6;
  if (normName.includes(normalizedQuery)) return 7;

  const normCategory = removeVietnameseTones(food.category || '');
  if (normCategory.includes(normalizedQuery)) return 8;

  return 9;
}

export function useFoodSearch(foods: FoodItem[]) {
  const [query, setQuery] = useState('');

  const results = useMemo(() => {
    const rawTrimmed = query.trim().toLowerCase();
    if (!rawTrimmed) {
      return foods;
    }

    const normalizedQuery = removeVietnameseTones(rawTrimmed);
    const queryTokens = normalizedQuery.split(/\s+/).filter(Boolean);

    const matched = foods.filter((food) => {
      const name = food.name.toLowerCase();
      const normalizedName = removeVietnameseTones(name);
      const nameEn = (food.name_en || '').toLowerCase();
      const category = food.category.toLowerCase();
      const normalizedCategory = removeVietnameseTones(category);
      const tags = (food.tags || []).map((t) => t.toLowerCase());
      const normalizedTags = (food.tags || []).map((t) => removeVietnameseTones(t));

      const fullMatch =
        name.includes(rawTrimmed) ||
        normalizedName.includes(normalizedQuery) ||
        nameEn.includes(rawTrimmed) ||
        category.includes(rawTrimmed) ||
        normalizedCategory.includes(normalizedQuery) ||
        tags.some((t) => t.includes(rawTrimmed)) ||
        normalizedTags.some((t) => t.includes(normalizedQuery));

      if (fullMatch) return true;

      if (queryTokens.length > 1) {
        const matchesAllTokens = queryTokens.every(
          (token) =>
            normalizedName.includes(token) ||
            normalizedCategory.includes(token) ||
            nameEn.includes(token) ||
            normalizedTags.some((t) => t.includes(token))
        );
        if (matchesAllTokens) return true;
      }

      return false;
    });

    return matched.sort((a, b) => {
      const sa = scoreFoodMatch(a, rawTrimmed, normalizedQuery);
      const sb = scoreFoodMatch(b, rawTrimmed, normalizedQuery);
      if (sa !== sb) return sa - sb;
      if (a.name.length !== b.name.length) return a.name.length - b.name.length;
      return a.name.localeCompare(b.name, 'vi');
    });
  }, [foods, query]);

  const clearSearch = () => {
    setQuery('');
  };

  return {
    query,
    setQuery,
    results,
    clearSearch,
  };
}
