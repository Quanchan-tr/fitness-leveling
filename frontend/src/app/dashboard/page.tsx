'use strict';
'use client';

import React, { useState, useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { MainGrid } from '@/components/layout/MainGrid';
import { WardrobeModal } from '@/components/home/WardrobeModal';
import { useAuth } from '@/contexts/AuthContext';
import { useFitness } from '@/contexts/FitnessContext';
import { Skeleton } from '@/components/ui/Skeleton';

export default function DashboardPage() {
  const { user, isLoading } = useAuth();
  const { profile } = useFitness();
  const router = useRouter();

  const [isOutfitModalOpen, setIsOutfitModalOpen] = useState(false);
  const [isAutoRotating, setIsAutoRotating] = useState(false);

  // Strict Auth Protection: Redirect to Login if unauthenticated
  useEffect(() => {
    if (!isLoading && !user) {
      router.replace('/auth/login');
    }
  }, [isLoading, user, router]);

  const handleToggleAutoRotate = () => {
    setIsAutoRotating((prev) => !prev);
  };

  // Loading skeleton while verifying authentication
  if (isLoading || !user) {
    return (
      <main className="flex-1 flex flex-col min-w-0 bg-slate-50 min-h-screen animate-in fade-in duration-150">
        <div className="p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto w-full space-y-6">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
            <div className="lg:col-span-8 bg-white rounded-3xl border border-slate-200/90 h-[480px] p-6 flex flex-col items-center justify-center space-y-3 shadow-2xs">
              <div className="w-16 h-16 rounded-full bg-slate-100 flex items-center justify-center text-slate-300">
                <div className="w-8 h-8 rounded-full border-2 border-slate-200 border-t-[#FF5722] animate-spin" />
              </div>
              <p className="text-xs font-bold text-slate-500">Đang đồng bộ dữ liệu phòng tập...</p>
            </div>
            <div className="lg:col-span-4 space-y-4">
              <div className="bg-white p-5 rounded-2xl border border-slate-200/90 space-y-3">
                <Skeleton className="w-32 h-4 rounded" />
                <div className="grid grid-cols-2 gap-2.5">
                  <Skeleton className="h-24 rounded-xl" />
                  <Skeleton className="h-24 rounded-xl" />
                  <Skeleton className="h-24 rounded-xl" />
                  <Skeleton className="h-24 rounded-xl" />
                </div>
              </div>
              <div className="bg-white p-5 rounded-2xl border border-slate-200/90 space-y-3">
                <Skeleton className="w-40 h-4 rounded" />
                <Skeleton className="h-28 rounded-xl" />
              </div>
            </div>
          </div>
        </div>
      </main>
    );
  }

  // Logged in but not verified
  if (!user.isEmailVerified) {
    router.replace('/auth/verify');
    return null;
  }

  // Verified but hasn't done onboarding
  if (!user.hasCompletedOnboarding) {
    router.replace('/onboarding');
    return null;
  }

  return (
    <main className="dashboard-shell flex-1 flex flex-col min-w-0 min-h-screen bg-slate-50">
      <MainGrid
        isAutoRotating={isAutoRotating}
        onToggleAutoRotate={handleToggleAutoRotate}
        onOpenOutfit={() => setIsOutfitModalOpen(true)}
      />

      <WardrobeModal
        isOpen={isOutfitModalOpen}
        onClose={() => setIsOutfitModalOpen(false)}
        userLevel={profile.level}
        userStreak={profile.streak}
        userStats={{
          str: Math.min(99, 10 + profile.totalWorkouts * 2),
          end: Math.min(99, 10 + profile.streak * 2),
          mob: Math.min(99, 10 + profile.level * 2),
        }}
      />
    </main>
  );
}
