import React from 'react';

export const Skeleton: React.FC<{ className?: string }> = ({ className = '' }) => {
  return (
    <div
      className={`animate-pulse bg-slate-200/80 rounded-xl ${className}`}
      aria-hidden="true"
    />
  );
};

export const ExerciseCardSkeleton: React.FC = () => {
  return (
    <div className="bg-white rounded-2xl border border-slate-200/90 p-4 flex flex-col justify-between gap-3.5 shadow-2xs">
      <div className="flex items-start gap-3">
        <Skeleton className="w-20 h-20 rounded-xl shrink-0" />
        <div className="flex-1 space-y-2">
          <div className="flex items-center gap-1.5">
            <Skeleton className="w-16 h-4 rounded-md" />
            <Skeleton className="w-12 h-4 rounded-md" />
          </div>
          <Skeleton className="w-3/4 h-5 rounded-md" />
          <Skeleton className="w-1/2 h-3.5 rounded-md" />
        </div>
      </div>
      <div className="flex items-center gap-2 pt-2 border-t border-slate-100">
        <Skeleton className="flex-1 h-8 rounded-xl" />
        <Skeleton className="w-20 h-8 rounded-xl" />
      </div>
    </div>
  );
};

