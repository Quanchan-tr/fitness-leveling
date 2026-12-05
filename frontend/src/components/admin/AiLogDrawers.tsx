'use client';

import React, { useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Clock,
  ShieldAlert,
  X,
  XCircle,
} from 'lucide-react';
import type { AdminAiPlannerLogDetail, AdminAiPoseLogDetail } from '@/lib/adminApi';
import { getPoseRuleMeta } from '@/lib/poseRuleEngine';

const ERROR_CODE_VI: Record<string, string> = {
  LLM_TIMEOUT: 'LLM chính phản hồi quá thời gian chờ (timeout)',
  LLM_EXCEPTION: 'Lỗi kết nối hoặc ngoại lệ khi gọi LLM chính',
  LLM_JSON_DECODE_FAILED: 'Nội dung LLM trả về không thể parse thành JSON hợp lệ',
  LLM_JSON_SCHEMA_FAILED: 'JSON của LLM thiếu trường hoặc sai cấu trúc schema Baseline v2',
  SAFETY_FAIL: 'Vi phạm ràng buộc an toàn (chấn thương, thiết bị, giới hạn set/thời gian)',
  DATA_INTEGRITY_FAIL: 'LLM bịa bài tập (hallucination) hoặc ID không tồn tại trong kho bài tập',
  JUDGE_TIMEOUT: 'LLM đánh giá (Judge) phản hồi quá thời gian chờ (timeout)',
  JUDGE_JSON_INVALID: 'LLM đánh giá trả về JSON sai định dạng chấm điểm',
  QUALITY_BELOW_THRESHOLD: 'Điểm đánh giá tổng có trọng số thấp hơn ngưỡng 90',
  AI_KEY_NOT_CONFIGURED: 'Chưa cấu hình API Key cho dịch vụ LLM',
  NO_SAFE_VERIFIED_EXERCISES: 'Không có bài tập đã xác minh phù hợp thiết bị & chấn thương',
};

function explainErrorCode(code: string | null): string {
  if (!code) return '—';
  if (ERROR_CODE_VI[code]) return ERROR_CODE_VI[code];
  if (code.startsWith('LLM_HTTP_')) {
    return `LLM chính trả về mã lỗi HTTP ${code.replace('LLM_HTTP_', '')}`;
  }
  if (code.startsWith('JUDGE_HTTP_')) {
    return `LLM đánh giá trả về mã lỗi HTTP ${code.replace('JUDGE_HTTP_', '')}`;
  }
  return code;
}

export function formatMmSs(sec: number | null | undefined): string {
  if (sec === null || sec === undefined || Number.isNaN(sec)) return '—';
  const totalTenths = Math.round(sec * 10);
  const mins = Math.floor(totalTenths / 600);
  const remTenths = totalTenths % 600;
  const wholeSec = Math.floor(remTenths / 10);
  const tenths = remTenths % 10;
  return `${String(mins).padStart(2, '0')}:${String(wholeSec).padStart(2, '0')}.${tenths}`;
}

function formatDateTime(iso: string | null): string {
  if (!iso) return '—';
  try {
    return new Date(iso).toLocaleString('vi-VN');
  } catch {
    return iso;
  }
}

function CollapsibleJson({ title, data }: { title: string; data: unknown }) {
  const [open, setOpen] = useState(false);
  if (data === null || data === undefined) return null;
  const text = typeof data === 'string' ? data : JSON.stringify(data, null, 2);

  return (
    <div className="border border-[#E5E7EB] rounded-xl overflow-hidden bg-[#F8FAFC]">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="w-full px-3.5 py-2.5 flex items-center justify-between text-xs font-semibold text-[#111111] hover:bg-slate-100/70 transition-colors cursor-pointer"
      >
        <span>{title}</span>
        {open ? <ChevronDown className="w-4 h-4 text-[#6B7280]" /> : <ChevronRight className="w-4 h-4 text-[#6B7280]" />}
      </button>
      {open && (
        <pre className="p-3.5 text-[11px] font-mono text-[#111111] bg-white border-t border-[#E5E7EB] overflow-x-auto max-h-72 whitespace-pre-wrap break-words">
          {text}
        </pre>
      )}
    </div>
  );
}

const STAGE_ORDER = ['LLM_CALL', 'JSON_PARSE', 'SAFETY', 'JUDGE', 'THRESHOLD'] as const;
const STAGE_LABELS: Record<string, string> = {
  LLM_CALL: '1. Gọi LLM đề xuất',
  JSON_PARSE: '2. Parse & Schema',
  SAFETY: '3. Layer 1 An toàn',
  JUDGE: '4. LLM Đánh giá',
  THRESHOLD: '5. So ngưỡng 90',
};

function stageStatusForAttempt(
  stage: string,
  stageFailed: string | null,
  actionTaken: string,
): 'pass' | 'fail' | 'skip' {
  if (actionTaken === 'FALLBACK' && !stageFailed) return 'skip';
  if (!stageFailed) return 'pass';
  const failIdx = STAGE_ORDER.indexOf(stageFailed as (typeof STAGE_ORDER)[number]);
  const curIdx = STAGE_ORDER.indexOf(stage as (typeof STAGE_ORDER)[number]);
  if (failIdx === -1) return 'skip';
  if (curIdx < failIdx) return 'pass';
  if (curIdx === failIdx) return 'fail';
  return 'skip';
}

export const PlannerDetailDrawer: React.FC<{
  detail: AdminAiPlannerLogDetail | null;
  loading: boolean;
  onClose: () => void;
  onSelectUser: (user: { id: string; name: string; email: string }) => void;
}> = ({ detail, loading, onClose, onSelectUser }) => {
  if (!loading && !detail) return null;

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-[#111111]/40 backdrop-blur-[1px]">
      <div className="w-full max-w-2xl bg-[#FFFFFF] h-full shadow-2xl border-l border-[#E5E7EB] flex flex-col">
        <div className="px-6 py-4 border-b border-[#E5E7EB] flex items-center justify-between gap-4">
          <div className="min-w-0">
            <h3 className="text-base font-bold text-[#111111] truncate">
              Chi tiết AI Planner Trace
            </h3>
            {detail && (
              <p className="text-[11px] font-mono text-[#6B7280] truncate mt-0.5">
                request_id: {detail.request_id}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-lg text-[#6B7280] hover:text-[#111111] hover:bg-[#F8FAFC] cursor-pointer"
            aria-label="Đóng"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-6 space-y-5">
          {loading || !detail ? (
            <div className="space-y-3">
              <div className="h-24 rounded-xl bg-slate-100 animate-pulse" />
              <div className="h-44 rounded-xl bg-slate-100 animate-pulse" />
            </div>
          ) : (
            <>
              {/* Summary Header */}
              <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-4 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <span
                      className={`px-2.5 py-1 rounded-full text-xs font-bold ${
                        detail.result === 'LLM_OK'
                          ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                          : detail.result === 'REJECT'
                          ? 'bg-rose-50 text-rose-700 border border-rose-200'
                          : 'bg-amber-50 text-amber-800 border border-amber-200'
                      }`}
                    >
                      {detail.result === 'FALLBACK' ? 'FALLBACK (Dùng lịch cứng)' : detail.result}
                    </span>
                    <span className="text-xs font-mono text-[#6B7280]">
                      {formatDateTime(detail.logged_at)}
                    </span>
                  </div>
                  {detail.user && (
                    <button
                      type="button"
                      onClick={() => onSelectUser(detail.user!)}
                      className="text-xs font-semibold text-[#2563EB] hover:underline cursor-pointer"
                    >
                      {detail.user.name} ({detail.user.email})
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Level / Goal</div>
                    <div className="font-semibold text-[#111111]">
                      {detail.user_level} • {detail.goal_mode}
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Model / Prompt</div>
                    <div className="font-mono text-[#111111] truncate">
                      {detail.recommendation?.model_used ?? '—'} ({detail.prompt_version})
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Tổng Latency</div>
                    <div className="font-mono font-semibold text-[#111111]">
                      {detail.recommendation?.latency_ms != null ? `${detail.recommendation.latency_ms} ms` : '—'}
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Tổng Tokens (gồm Judge)</div>
                    <div className="font-mono font-semibold text-[#111111]">
                      {detail.recommendation
                        ? (detail.recommendation.prompt_tokens ?? 0) + (detail.recommendation.completion_tokens ?? 0)
                        : '—'}
                    </div>
                  </div>
                </div>

                {detail.result === 'FALLBACK' && (
                  <div className="rounded-lg bg-amber-50 border border-amber-200 p-3 text-xs text-amber-900 flex items-start gap-2">
                    <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
                    <div>
                      <div className="font-bold">FALLBACK đã được kích hoạt</div>
                      <div className="mt-0.5 font-mono text-[11px] break-all">
                        Lý do: {detail.recommendation?.fallback_reason || 'Hết lượt retry hoặc chưa cấu hình LLM'}
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* Attempt Timeline */}
              <div className="space-y-3">
                <h4 className="text-xs font-bold uppercase tracking-[0.05em] text-[#6B7280]">
                  Luồng thực thi theo Attempt ({detail.attempts.length})
                </h4>

                {detail.attempts.map((a) => {
                  const judgeScores = a.judge_score_json;
                  return (
                    <div
                      key={a.id}
                      className="rounded-xl border border-[#E5E7EB] bg-[#FFFFFF] p-4 space-y-3"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          <span className="px-2 py-0.5 rounded bg-slate-100 text-[#111111] font-mono text-xs font-bold">
                            Attempt #{a.attempt_number}
                          </span>
                          <span
                            className={`px-2 py-0.5 rounded text-xs font-semibold ${
                              a.action_taken === 'ACCEPT'
                                ? 'bg-emerald-50 text-emerald-700'
                                : a.action_taken === 'FALLBACK'
                                ? 'bg-amber-50 text-amber-800'
                                : 'bg-rose-50 text-rose-700'
                            }`}
                          >
                            {a.action_taken}
                          </span>
                          {a.stage_failed && (
                            <span className="px-2 py-0.5 rounded bg-rose-50 text-rose-700 text-[11px] font-mono">
                              Fail @ {a.stage_failed}
                            </span>
                          )}
                        </div>
                        <div className="text-[11px] font-mono text-[#6B7280] flex items-center gap-3">
                          <span>LLM: {a.llm_latency_ms != null ? `${a.llm_latency_ms}ms` : '—'}</span>
                          <span>Judge: {a.judge_latency_ms != null ? `${a.judge_latency_ms}ms` : '—'}</span>
                          <span>
                            Tok: {a.prompt_tokens != null || a.completion_tokens != null
                              ? `${(a.prompt_tokens ?? 0) + (a.completion_tokens ?? 0)}`
                              : '—'}
                          </span>
                        </div>
                      </div>

                      {/* 5-Stage Progress Pills */}
                      <div className="grid grid-cols-2 sm:grid-cols-5 gap-1.5">
                        {STAGE_ORDER.map((stage) => {
                          const st = stageStatusForAttempt(stage, a.stage_failed, a.action_taken);
                          return (
                            <div
                              key={stage}
                              className={`px-2 py-1.5 rounded-lg border text-[11px] font-medium flex items-center gap-1 ${
                                st === 'pass'
                                  ? 'bg-emerald-50/70 border-emerald-200 text-emerald-800'
                                  : st === 'fail'
                                  ? 'bg-rose-50 border-rose-200 text-rose-800'
                                  : 'bg-slate-50 border-slate-200 text-slate-400'
                              }`}
                            >
                              {st === 'pass' && <CheckCircle2 className="w-3 h-3 shrink-0" />}
                              {st === 'fail' && <XCircle className="w-3 h-3 shrink-0" />}
                              {st === 'skip' && <Clock className="w-3 h-3 shrink-0" />}
                              <span className="truncate">{STAGE_LABELS[stage]}</span>
                            </div>
                          );
                        })}
                      </div>

                      {a.error_code && (
                        <div className="rounded-lg bg-rose-50/70 border border-rose-200/80 p-2.5 text-xs text-rose-900">
                          <span className="font-mono font-bold">{a.error_code}:</span>{' '}
                          <span>{explainErrorCode(a.error_code)}</span>
                        </div>
                      )}

                      {/* Judge 3-Criteria Score Card */}
                      {(a.program_quality_score !== null || judgeScores) && (
                        <div className="rounded-lg bg-[#F8FAFC] border border-[#E5E7EB] p-3 space-y-2">
                          <div className="flex items-center justify-between text-xs">
                            <span className="font-semibold text-[#111111]">
                              Điểm LLM Judge {a.judge_model ? `(${a.judge_model})` : ''}
                            </span>
                            <span
                              className={`font-mono font-bold ${
                                (a.program_quality_score ?? 0) >= 90 ? 'text-emerald-600' : 'text-amber-700'
                              }`}
                            >
                              {a.program_quality_score ?? '—'} / 100 (ngưỡng 90)
                            </span>
                          </div>

                          <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 text-[11px]">
                            {[
                              { key: 'volume_and_track_alignment', label: 'Volume & Track (40%)' },
                              { key: 'structure_and_sub_muscle_coverage', label: 'Cấu trúc & Nhóm cơ (30%)' },
                              { key: 'recovery_and_time', label: 'Phục hồi & Thời gian (30%)' },
                            ].map((c) => {
                              const critScore = judgeScores?.[c.key]?.score ?? a.score_breakdown?.[c.key] ?? null;
                              const critRationale = judgeScores?.[c.key]?.rationale;
                              return (
                                <div key={c.key} className="bg-white border border-[#E5E7EB] rounded-lg p-2">
                                  <div className="text-[#6B7280]">{c.label}</div>
                                  <div className="font-mono font-bold text-sm text-[#111111] mt-0.5">
                                    {critScore !== null ? `${critScore}/100` : '—'}
                                  </div>
                                  {critRationale && (
                                    <div className="text-[#6B7280] mt-1 leading-snug">{critRationale}</div>
                                  )}
                                </div>
                              );
                            })}
                          </div>
                          {a.judge_rationale && (
                            <p className="text-[11px] text-[#6B7280] italic">
                              Nhận xét chung: {a.judge_rationale}
                            </p>
                          )}
                        </div>
                      )}

                      {a.failed_reasons.length > 0 && (
                        <div className="text-xs text-rose-800 space-y-1">
                          <div className="font-semibold">Lý do chi tiết:</div>
                          <ul className="list-disc pl-5 space-y-0.5 text-[11px]">
                            {a.failed_reasons.map((r, idx) => (
                              <li key={idx} className="break-words">{r}</li>
                            ))}
                          </ul>
                        </div>
                      )}

                      {(a.hallucinated_exercises.length > 0 || a.auto_substituted.length > 0 || a.recovery_warnings.length > 0) && (
                        <div className="flex flex-wrap gap-2 text-[11px]">
                          {a.hallucinated_exercises.length > 0 && (
                            <span className="px-2 py-1 rounded bg-rose-50 text-rose-700">
                              Bịa bài tập: {a.hallucinated_exercises.join(', ')}
                            </span>
                          )}
                          {a.auto_substituted.length > 0 && (
                            <span className="px-2 py-1 rounded bg-blue-50 text-blue-700">
                              Auto-substituted: {a.auto_substituted.length}
                            </span>
                          )}
                          {a.recovery_warnings.length > 0 && (
                            <span className="px-2 py-1 rounded bg-amber-50 text-amber-800">
                              Recovery warnings: {a.recovery_warnings.join('; ')}
                            </span>
                          )}
                        </div>
                      )}

                      {a.raw_response_excerpt && (
                        <CollapsibleJson
                          title="Raw Response Excerpt (Attempt thất bại, ≤ 8KB)"
                          data={a.raw_response_excerpt}
                        />
                      )}
                    </div>
                  );
                })}
              </div>

              {/* Input Context & Final Output */}
              {detail.recommendation && (
                <div className="space-y-2.5">
                  <CollapsibleJson
                    title="Input Context gửi AI (input_context_json)"
                    data={detail.recommendation.input_context_json}
                  />
                  <CollapsibleJson
                    title="Kết quả trả về cuối cùng (output_json)"
                    data={detail.recommendation.output_json}
                  />
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
};

export const PoseDetailDrawer: React.FC<{
  detail: AdminAiPoseLogDetail | null;
  loading: boolean;
  onClose: () => void;
  onSelectUser: (user: { id: string; name: string; email: string }) => void;
}> = ({ detail, loading, onClose, onSelectUser }) => {
  if (!loading && !detail) return null;

  const reps = [...(detail?.feedback_json?.rep_feedback ?? [])].sort(
    (a, b) => (a.timestamp_sec ?? a.rep_number) - (b.timestamp_sec ?? b.rep_number),
  );
  const warnings = detail?.feedback_json?.visibility_warnings ?? [];

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-[#111111]/40 backdrop-blur-[1px]">
      <div className="w-full max-w-2xl bg-[#FFFFFF] h-full shadow-2xl border-l border-[#E5E7EB] flex flex-col">
        <div className="px-6 py-4 border-b border-[#E5E7EB] flex items-center justify-between gap-4">
          <div className="min-w-0">
            <h3 className="text-base font-bold text-[#111111] truncate">
              Chi tiết Pose Check Session
            </h3>
            {detail && (
              <p className="text-[11px] font-mono text-[#6B7280] truncate mt-0.5">
                session_id: {detail.id}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-2 rounded-lg text-[#6B7280] hover:text-[#111111] hover:bg-[#F8FAFC] cursor-pointer"
            aria-label="Đóng"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-6 space-y-5">
          {loading || !detail ? (
            <div className="space-y-3">
              <div className="h-24 rounded-xl bg-slate-100 animate-pulse" />
              <div className="h-44 rounded-xl bg-slate-100 animate-pulse" />
            </div>
          ) : (
            <>
              <div className="rounded-xl bg-[#F8FAFC] border border-[#E5E7EB] p-4 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-sm text-[#111111]">
                      {detail.exercise?.name ?? 'Bài tập'}
                    </span>
                    <span className="px-2 py-0.5 rounded bg-indigo-50 text-indigo-700 text-[11px] font-semibold uppercase">
                      {detail.mode}
                    </span>
                    <span
                      className={`px-2 py-0.5 rounded text-[11px] font-bold ${
                        detail.status === 'completed'
                          ? 'bg-emerald-50 text-emerald-700'
                          : detail.status === 'failed'
                          ? 'bg-rose-50 text-rose-700'
                          : 'bg-amber-50 text-amber-800'
                      }`}
                    >
                      {detail.status}
                    </span>
                  </div>
                  {detail.user && (
                    <button
                      type="button"
                      onClick={() => onSelectUser(detail.user!)}
                      className="text-xs font-semibold text-[#2563EB] hover:underline cursor-pointer"
                    >
                      {detail.user.name} ({detail.user.email})
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Điểm / Số rep</div>
                    <div className="font-mono font-bold text-[#111111]">
                      {detail.score != null ? `${detail.score}/100` : '—'} • {detail.rep_count ?? 0} rep
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Độ dài video</div>
                    <div className="font-mono text-[#111111]">
                      {detail.video_duration_sec != null ? `${detail.video_duration_sec}s` : '—'}
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Thời gian xử lý</div>
                    <div className="font-mono text-[#111111]">
                      {detail.processing_duration_sec != null ? `${detail.processing_duration_sec}s` : '—'}
                    </div>
                  </div>
                  <div>
                    <div className="text-[#6B7280] text-[11px]">Worker / Lúc</div>
                    <div className="font-mono text-[#111111] truncate">
                      {detail.worker_version ?? '—'} • {formatDateTime(detail.created_at)}
                    </div>
                  </div>
                </div>

                {detail.status === 'failed' && (
                  <div className="rounded-lg bg-rose-50 border border-rose-200 p-3 text-xs text-rose-900 flex items-start gap-2">
                    <ShieldAlert className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
                    <div>
                      <div className="font-bold">
                        Session lỗi ở worker — không có mốc thời gian
                      </div>
                      <div className="mt-0.5 font-mono text-[11px]">
                        {detail.error_code ?? 'UNKNOWN_ERROR'}: {detail.error_message || 'Không có thông báo lỗi chi tiết'}
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* Rep-by-rep timeline */}
              <div className="space-y-3">
                <h4 className="text-xs font-bold uppercase tracking-[0.05em] text-[#6B7280]">
                  Lịch sử chấm điểm &amp; vi phạm theo thời gian ({reps.length} rep)
                </h4>

                {reps.length === 0 ? (
                  <div className="rounded-xl border border-dashed border-[#E5E7EB] p-6 text-center text-xs text-[#6B7280]">
                    Không có dữ liệu rep_feedback trong session này.
                  </div>
                ) : (
                  <div className="space-y-2.5">
                    {reps.map((rep) => {
                      const issues = rep.issues ?? [];
                      return (
                        <div
                          key={rep.rep_number}
                          className="rounded-xl border border-[#E5E7EB] bg-[#FFFFFF] p-3.5 space-y-2.5"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <div className="flex items-center gap-2">
                              <span className="font-mono font-bold text-xs text-[#111111]">
                                Rep #{rep.rep_number}
                              </span>
                              <span className="px-2 py-0.5 rounded bg-slate-100 font-mono text-[11px] text-[#111111]">
                                {formatMmSs(rep.timestamp_sec)}
                              </span>
                              <span
                                className={`px-2 py-0.5 rounded text-[11px] font-semibold ${
                                  rep.status === 'GOOD_REP'
                                    ? 'bg-emerald-50 text-emerald-700'
                                    : rep.status === 'BAD_FORM'
                                    ? 'bg-amber-50 text-amber-800'
                                    : 'bg-rose-50 text-rose-700'
                                }`}
                              >
                                {rep.status}
                              </span>
                            </div>
                            <span className="font-mono font-bold text-xs text-[#111111]">
                              {rep.score}/100
                            </span>
                          </div>

                          {issues.length === 0 ? (
                            <div className="text-[11px] text-emerald-700">
                              Không phát hiện lỗi kỹ thuật.
                            </div>
                          ) : (
                            <div className="space-y-2">
                              {issues.map((iss, idx) => {
                                const meta = getPoseRuleMeta(iss.issue_code);
                                const ev = iss.evidence;
                                return (
                                  <div
                                    key={`${iss.issue_code}-${idx}`}
                                    className="rounded-lg bg-[#F8FAFC] border border-[#E5E7EB] p-2.5 text-xs space-y-1"
                                  >
                                    <div className="flex flex-wrap items-center justify-between gap-2">
                                      <div className="flex items-center gap-2">
                                        <span className="font-semibold text-[#111111]">
                                          {meta?.name_vi ?? iss.issue_code}
                                        </span>
                                        <span className="font-mono text-[10px] text-[#6B7280]">
                                          ({iss.issue_code})
                                        </span>
                                      </div>
                                      <div className="flex items-center gap-1.5">
                                        {ev ? (
                                          <span className="px-2 py-0.5 rounded bg-blue-50 text-[#2563EB] font-mono text-[11px] font-semibold">
                                            Đo: {ev.measured}{ev.unit} ({ev.comparator} ngưỡng {ev.threshold}{ev.unit})
                                          </span>
                                        ) : (
                                          <span className="text-[11px] font-mono text-[#6B7280]">
                                            Minh chứng: —
                                          </span>
                                        )}
                                        <span
                                          className={`px-1.5 py-0.5 rounded text-[10px] font-bold uppercase ${
                                            iss.severity === 'high'
                                              ? 'bg-rose-100 text-rose-800'
                                              : iss.severity === 'medium'
                                              ? 'bg-amber-100 text-amber-800'
                                              : 'bg-slate-200 text-slate-700'
                                          }`}
                                        >
                                          {iss.severity}
                                        </span>
                                      </div>
                                    </div>
                                    <div className="text-[11px] text-[#111111]">{iss.message}</div>
                                    {iss.detail && iss.detail !== iss.message && (
                                      <div className="text-[11px] text-[#6B7280]">{iss.detail}</div>
                                    )}
                                  </div>
                                );
                              })}
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Visibility Warnings */}
              {warnings.length > 0 && (
                <div className="space-y-2">
                  <h4 className="text-xs font-bold uppercase tracking-[0.05em] text-[#6B7280]">
                    Cảnh báo góc quay / che khuất ({warnings.length})
                  </h4>
                  <div className="space-y-1.5">
                    {warnings.map((w, idx) => (
                      <div
                        key={idx}
                        className="rounded-lg bg-amber-50/70 border border-amber-200 px-3 py-2 text-xs text-amber-900 flex items-center justify-between gap-2"
                      >
                        <span>
                          <span className="font-mono font-semibold">{w.warning_code}:</span> {w.message}
                        </span>
                        <span className="font-mono text-[11px] shrink-0">
                          {formatMmSs(w.timestamp_sec)}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
};
