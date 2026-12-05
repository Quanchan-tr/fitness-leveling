'use client';

import React from 'react';
import { Bot, Camera } from 'lucide-react';
import type { AdminStatsData, AdminStatsRange } from '@/lib/adminApi';

type AiPlanCardData = AdminStatsData['ai_exercise_plan'] & {
  p50_latency_ms?: number;
  p95_latency_ms?: number;
  avg_tokens_per_request?: number;
  judge_calls_count?: number;
  avg_judge_latency_ms?: number;
};

interface AiTelemetryCardsProps {
  range: AdminStatsRange;
  aiPlan: AiPlanCardData;
  aiPose: AdminStatsData['ai_pose'];
  showP5Details?: boolean;
}

function formatNumber(n: number): string {
  return new Intl.NumberFormat('vi-VN').format(n);
}

export const AiTelemetryCards: React.FC<AiTelemetryCardsProps> = ({
  range,
  aiPlan,
  aiPose,
  showP5Details = false,
}) => {
  const totalAiDecisions = Math.max(1, aiPlan.llm_calls + aiPlan.fallback_calls);
  const llmSuccessPct = Math.round((aiPlan.llm_calls / totalAiDecisions) * 100);
  const fallbackPct = Math.max(0, 100 - llmSuccessPct);
  const latencyMs = aiPlan.avg_llm_latency_ms || aiPlan.avg_latency_ms;

  const totalPoseModes = Math.max(1, aiPose.video_upload_uses + aiPose.realtime_uses);
  const poseUploadPct = Math.round((aiPose.video_upload_uses / totalPoseModes) * 100);
  const poseRealtimePct = Math.max(0, 100 - poseUploadPct);

  const totalPoseResults = Math.max(1, aiPose.completed_uses + aiPose.failed_uses);
  const poseCompletedPct = Math.round((aiPose.completed_uses / totalPoseResults) * 100);

  return (
    <section className="grid grid-cols-1 lg:grid-cols-2 gap-6">
      {/* AI Exercise Plan */}
      <div className="bg-[#FFFFFF] border border-[#E5E7EB] rounded-2xl p-6 shadow-[0_1px_2px_rgba(15,23,42,0.04)] space-y-5">
        <div className="flex items-center justify-between gap-4 pb-4 border-b border-[#E5E7EB]">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-blue-50 text-[#2563EB] ring-1 ring-blue-500/15 flex items-center justify-center shrink-0">
              <Bot className="w-5 h-5" />
            </div>
            <div>
              <h3 className="text-base font-bold text-[#111111]">AI Đề xuất bài tập (LLM)</h3>
              <p className="text-[11px] text-[#6B7280]">Hiệu suất gọi API &amp; mức tiêu thụ Token</p>
            </div>
          </div>
          <span className="text-[11px] font-semibold uppercase tracking-[0.05em] px-2.5 py-1 rounded-lg bg-[#EFF6FF] text-[#2563EB]">
            Kỳ {range}
          </span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-3.5">
            <div className="text-[11px] font-semibold uppercase tracking-[0.04em] text-[#6B7280]">
              Số lần dùng
            </div>
            <div className="mt-1 text-2xl font-bold text-[#111111] font-mono tabular-nums">
              {formatNumber(aiPlan.total_uses)}
            </div>
            <div className="mt-1 text-[11px] text-[#6B7280] font-mono tabular-nums">
              Tổng tích lũy: {formatNumber(aiPlan.all_time_uses)}
            </div>
          </div>

          <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-3.5">
            <div className="text-[11px] font-semibold uppercase tracking-[0.04em] text-[#6B7280]">
              Tokens
            </div>
            <div className="mt-1 text-2xl font-bold text-[#111111] font-mono tabular-nums">
              {formatNumber(aiPlan.total_tokens)}
            </div>
            <div className="mt-1 text-[11px] text-[#6B7280] font-mono tabular-nums">
              In {formatNumber(aiPlan.prompt_tokens)} • Out {formatNumber(aiPlan.completion_tokens)}
            </div>
            {showP5Details && (
              <div className="mt-1 text-[11px] text-[#2563EB] font-mono tabular-nums font-medium">
                TB/request: {formatNumber(aiPlan.avg_tokens_per_request ?? 0)} tok
              </div>
            )}
          </div>

          <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-3.5">
            <div className="text-[11px] font-semibold uppercase tracking-[0.04em] text-[#6B7280]">
              {showP5Details ? 'Phản hồi (p50 / p95)' : 'Phản hồi TB'}
            </div>
            <div className="mt-1 text-2xl font-bold text-[#111111] font-mono tabular-nums">
              {showP5Details ? formatNumber(aiPlan.p50_latency_ms ?? latencyMs) : formatNumber(latencyMs)}{' '}
              <span className="text-sm font-semibold">ms</span>
            </div>
            <div className="mt-1 text-[11px] text-[#6B7280] font-mono tabular-nums">
              {showP5Details
                ? `p95: ${formatNumber(aiPlan.p95_latency_ms ?? 0)} ms • Judge TB: ${formatNumber(aiPlan.avg_judge_latency_ms ?? 0)} ms`
                : `TB chung: ${formatNumber(aiPlan.avg_latency_ms)} ms`}
            </div>
          </div>
        </div>

        {/* Success vs Fallback Ratio Bar */}
        <div className="pt-1">
          <div className="flex items-center justify-between text-xs mb-1.5">
            <span className="font-semibold text-[#111111]">Tỷ lệ LLM vs Fallback</span>
            <span className="font-mono text-[11px] text-[#6B7280] tabular-nums">
              {llmSuccessPct}% LLM • {fallbackPct}% FB
            </span>
          </div>
          <div className="h-2.5 w-full rounded-full bg-amber-100 overflow-hidden flex">
            <div
              className="h-full bg-emerald-500 transition-all duration-300"
              style={{ width: `${llmSuccessPct}%` }}
            />
            <div
              className="h-full bg-amber-400 transition-all duration-300"
              style={{ width: `${fallbackPct}%` }}
            />
          </div>
          <div className="mt-1.5 flex items-center justify-between text-[11px] text-[#6B7280] font-mono">
            <span className="text-emerald-700 font-medium">LLM: {aiPlan.llm_calls}</span>
            <span className="text-amber-700 font-medium">Fallback: {aiPlan.fallback_calls}</span>
          </div>
        </div>
      </div>

      {/* AI Pose Check */}
      <div className="bg-[#FFFFFF] border border-[#E5E7EB] rounded-2xl p-6 shadow-[0_1px_2px_rgba(15,23,42,0.04)] space-y-5">
        <div className="flex items-center justify-between gap-4 pb-4 border-b border-[#E5E7EB]">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-indigo-50 text-indigo-600 ring-1 ring-indigo-500/15 flex items-center justify-center shrink-0">
              <Camera className="w-5 h-5" />
            </div>
            <div>
              <h3 className="text-base font-bold text-[#111111]">AI Pose Check (MediaPipe)</h3>
              <p className="text-[11px] text-[#6B7280]">Phân tích tư thế qua Video Upload &amp; Realtime</p>
            </div>
          </div>
          <span className="text-[11px] font-semibold uppercase tracking-[0.05em] px-2.5 py-1 rounded-lg bg-[#EFF6FF] text-[#2563EB]">
            Kỳ {range}
          </span>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-3.5">
            <div className="text-[11px] font-semibold uppercase tracking-[0.04em] text-[#6B7280]">
              Số lần dùng
            </div>
            <div className="mt-1 text-2xl font-bold text-[#111111] font-mono tabular-nums">
              {formatNumber(aiPose.total_uses)}
            </div>
            <div className="mt-1 text-[11px] text-[#6B7280] font-mono tabular-nums">
              Tổng tích lũy: {formatNumber(aiPose.all_time_uses)}
            </div>
          </div>

          <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-3.5">
            <div className="text-[11px] font-semibold uppercase tracking-[0.04em] text-[#6B7280]">
              Điểm Form TB
            </div>
            <div className="mt-1 text-2xl font-bold text-[#10B981] font-mono tabular-nums">
              {aiPose.avg_score}
              <span className="text-sm text-[#6B7280]">/100</span>
            </div>
            <div className="mt-1 text-[11px] text-[#6B7280] font-mono tabular-nums">
              Xong: {aiPose.completed_uses} • Lỗi: {aiPose.failed_uses}
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-1">
          <div>
            <div className="flex items-center justify-between text-xs mb-1.5">
              <span className="font-semibold text-[#111111]">Phân bổ luồng sử dụng</span>
              <span className="font-mono text-[11px] text-[#6B7280] tabular-nums">
                {poseUploadPct}% Upload • {poseRealtimePct}% Live
              </span>
            </div>
            <div className="h-2.5 w-full rounded-full bg-slate-100 overflow-hidden flex">
              <div
                className="h-full bg-indigo-500 transition-all duration-300"
                style={{ width: `${poseUploadPct}%` }}
              />
              <div
                className="h-full bg-sky-400 transition-all duration-300"
                style={{ width: `${poseRealtimePct}%` }}
              />
            </div>
            <div className="mt-1.5 flex items-center justify-between text-[11px] text-[#6B7280] font-mono">
              <span className="text-indigo-700 font-medium">Upload: {aiPose.video_upload_uses}</span>
              <span className="text-sky-700 font-medium">Realtime: {aiPose.realtime_uses}</span>
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between text-xs mb-1.5">
              <span className="font-semibold text-[#111111]">Tỷ lệ xử lý thành công</span>
              <span className="font-mono text-[11px] text-[#6B7280] tabular-nums">
                {poseCompletedPct}% hoàn tất
              </span>
            </div>
            <div className="h-2.5 w-full rounded-full bg-rose-100 overflow-hidden flex">
              <div
                className="h-full bg-emerald-500 transition-all duration-300"
                style={{ width: `${poseCompletedPct}%` }}
              />
            </div>
            <div className="mt-1.5 flex items-center justify-between text-[11px] text-[#6B7280] font-mono">
              <span className="text-emerald-700 font-medium">Xong: {aiPose.completed_uses}</span>
              <span className="text-rose-600 font-medium">Thất bại: {aiPose.failed_uses}</span>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};
