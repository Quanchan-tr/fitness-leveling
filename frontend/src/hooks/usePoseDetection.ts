/**
 * usePoseDetection.ts
 *
 * Custom hook for real-time pose detection using @mediapipe/tasks-vision.
 * All biomechanical rules, thresholds, and angle math are imported from
 * `@/lib/poseRuleEngine` (which reads `frontend/src/data/pose_rules.json`,
 * mirrored from `pose-worker/app/rules/pose_rules.json`).
 */

'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import type {
  PoseLandmarker,
  PoseLandmarkerResult,
} from '@mediapipe/tasks-vision';
import {
  LM,
  checkVisibility,
  createEmaAngles,
  createInitialMetrics,
  createRepState,
  detectCameraView,
  processPlankFrame,
  processPushupFrame,
  processSquatFrame,
  type CameraView,
  type EmaAngles,
  type ExerciseType,
  type IssueSeverity,
  type NormalisedLandmark,
  type PoseFeedbackIssue,
  type PoseIssueEvidence,
  type PoseMetrics,
  type RepEngineState,
  type RepStatus,
  type VisibilityWarning,
} from '@/lib/poseRuleEngine';

export type {
  CameraView,
  ExerciseType,
  IssueSeverity,
  NormalisedLandmark,
  PoseFeedbackIssue,
  PoseIssueEvidence,
  PoseMetrics,
  RepStatus,
  VisibilityWarning,
};

interface UsePoseDetectionOptions {
  exercise: ExerciseType;
  onRepCompleted?: (
    repNum: number,
    score: number,
    issues: PoseFeedbackIssue[],
    status?: RepStatus,
    isRepValid?: boolean,
    timestampSec?: number,
  ) => void;
  onVideoEnded?: (finalState: RepEngineState) => void;
}

const WASM_BUNDLE_URL = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@latest/wasm';
const MODEL_URL =
  'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task';

// ---------------------------------------------------------------------------
// Skeleton Drawing
// ---------------------------------------------------------------------------

const POSE_CONNECTIONS: [number, number][] = [
  [LM.LEFT_SHOULDER, LM.RIGHT_SHOULDER],
  [LM.LEFT_SHOULDER, LM.LEFT_ELBOW],
  [LM.LEFT_ELBOW, LM.LEFT_WRIST],
  [LM.RIGHT_SHOULDER, LM.RIGHT_ELBOW],
  [LM.RIGHT_ELBOW, LM.RIGHT_WRIST],
  [LM.LEFT_SHOULDER, LM.LEFT_HIP],
  [LM.RIGHT_SHOULDER, LM.RIGHT_HIP],
  [LM.LEFT_HIP, LM.RIGHT_HIP],
  [LM.LEFT_HIP, LM.LEFT_KNEE],
  [LM.LEFT_KNEE, LM.LEFT_ANKLE],
  [LM.RIGHT_HIP, LM.RIGHT_KNEE],
  [LM.RIGHT_KNEE, LM.RIGHT_ANKLE],
];

function drawSkeleton(
  ctx: CanvasRenderingContext2D,
  lms: NormalisedLandmark[],
  canvasWidth: number,
  canvasHeight: number,
  score: number,
  isFrameValid: boolean,
  isMirrored: boolean = false,
) {
  const alpha = isFrameValid ? 1.0 : 0.3;
  const colour = isFrameValid
    ? score >= 80 ? '#22c55e' : score >= 60 ? '#f59e0b' : '#ef4444'
    : '#94a3b8';

  ctx.globalAlpha = alpha;
  ctx.strokeStyle = colour;
  ctx.lineWidth = 3;
  ctx.lineCap = 'round';

  const getX = (lm: NormalisedLandmark) => isMirrored ? (1 - lm.x) * canvasWidth : lm.x * canvasWidth;
  const getY = (lm: NormalisedLandmark) => lm.y * canvasHeight;

  for (const [a, b] of POSE_CONNECTIONS) {
    const la = lms[a];
    const lb = lms[b];
    if (!la || !lb) continue;
    if ((la.visibility ?? 1) < 0.35 || (lb.visibility ?? 1) < 0.35) continue;
    ctx.beginPath();
    ctx.moveTo(getX(la), getY(la));
    ctx.lineTo(getX(lb), getY(lb));
    ctx.stroke();
  }

  for (let i = 0; i < lms.length; i++) {
    const lm = lms[i];
    if (!lm || (lm.visibility ?? 1) < 0.35) continue;
    const isKeyJoint = Object.values(LM).includes(i as typeof LM[keyof typeof LM]);
    const radius = isKeyJoint ? 5 : 3;
    ctx.fillStyle = isKeyJoint ? colour : 'rgba(255,255,255,0.5)';
    ctx.beginPath();
    ctx.arc(getX(lm), getY(lm), radius, 0, Math.PI * 2);
    ctx.fill();
  }

  ctx.globalAlpha = 1.0;
}

// ---------------------------------------------------------------------------
// Hook
// ---------------------------------------------------------------------------

export function usePoseDetection({ exercise, onRepCompleted, onVideoEnded }: UsePoseDetectionOptions) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const landmarkerRef = useRef<PoseLandmarker | null>(null);
  const animFrameRef = useRef<number>(0);
  const streamRef = useRef<MediaStream | null>(null);
  const videoUrlRef = useRef<string | null>(null);
  const isVideoFileRef = useRef<boolean>(false);
  const repStateRef = useRef<RepEngineState>(createRepState());
  const emaRef = useRef<EmaAngles>(createEmaAngles());
  const lastFrameTimeRef = useRef<number>(0);
  const sessionStartTimeRef = useRef<number>(0);
  const fpsRef = useRef<number>(0);

  const [isModelLoading, setIsModelLoading] = useState(false);
  const [isRunning, setIsRunning] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [metrics, setMetrics] = useState<PoseMetrics>(createInitialMetrics());

  const loadModel = useCallback(async () => {
    if (landmarkerRef.current) return;
    setIsModelLoading(true);
    setError(null);
    try {
      const { PoseLandmarker, FilesetResolver } = await import('@mediapipe/tasks-vision');
      const vision = await FilesetResolver.forVisionTasks(WASM_BUNDLE_URL);
      try {
        landmarkerRef.current = await PoseLandmarker.createFromOptions(vision, {
          baseOptions: { modelAssetPath: MODEL_URL, delegate: 'GPU' },
          runningMode: 'VIDEO',
          numPoses: 1,
          minPoseDetectionConfidence: 0.5,
          minPosePresenceConfidence: 0.5,
          minTrackingConfidence: 0.5,
        });
      } catch (gpuErr) {
        console.warn('[usePoseDetection] GPU delegate not supported, falling back to CPU:', gpuErr);
        landmarkerRef.current = await PoseLandmarker.createFromOptions(vision, {
          baseOptions: { modelAssetPath: MODEL_URL, delegate: 'CPU' },
          runningMode: 'VIDEO',
          numPoses: 1,
          minPoseDetectionConfidence: 0.5,
          minPosePresenceConfidence: 0.5,
          minTrackingConfidence: 0.5,
        });
      }
    } catch (err) {
      console.warn('[usePoseDetection] Failed to load MediaPipe PoseLandmarker:', err);
      setError('Không thể tải mô hình MediaPipe Pose. Vui lòng thử lại hoặc kiểm tra kết nối mạng.');
    } finally {
      setIsModelLoading(false);
    }
  }, []);

  const processFrame = useCallback(
    (timestamp: number) => {
      const video = videoRef.current;
      const canvas = canvasRef.current;
      const landmarker = landmarkerRef.current;

      if (!video || !canvas || !landmarker || video.readyState < 2) {
        if (!video?.ended) {
          animFrameRef.current = requestAnimationFrame(processFrame);
        }
        return;
      }

      if (video.ended) {
        setIsRunning(false);
        cancelAnimationFrame(animFrameRef.current);
        return;
      }

      if (video.videoWidth > 0 && canvas.width !== video.videoWidth) {
        canvas.width = video.videoWidth;
        canvas.height = video.videoHeight;
      }

      const dt = timestamp - lastFrameTimeRef.current;
      if (dt > 0) fpsRef.current = Math.round(1000 / dt);
      lastFrameTimeRef.current = timestamp;

      const result: PoseLandmarkerResult = landmarker.detectForVideo(video, timestamp);
      const ctx = canvas.getContext('2d');
      if (!ctx) {
        animFrameRef.current = requestAnimationFrame(processFrame);
        return;
      }

      ctx.save();
      if (isVideoFileRef.current) {
        ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      } else {
        ctx.scale(-1, 1);
        ctx.translate(-canvas.width, 0);
        ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      }
      ctx.restore();

      const lms = (result.landmarks?.[0] ?? null) as NormalisedLandmark[] | null;
      const worldLms = (result.worldLandmarks?.[0] ?? null) as NormalisedLandmark[] | null;
      const cameraView = detectCameraView(lms);

      const visWarning = checkVisibility(lms, exercise);
      const isFrameValid = visWarning === null;

      if (lms) {
        drawSkeleton(
          ctx,
          lms,
          canvas.width,
          canvas.height,
          repStateRef.current.score,
          isFrameValid,
          !isVideoFileRef.current
        );
      }

      if (!isFrameValid || !lms) {
        setMetrics((prev) => ({
          ...prev,
          fps: fpsRef.current,
          landmarks: lms,
          cameraView,
          isFrameValid: false,
          visibilityWarning: visWarning,
        }));
        animFrameRef.current = requestAnimationFrame(processFrame);
        return;
      }

      const nowMs = performance.now();
      if (sessionStartTimeRef.current === 0) {
        sessionStartTimeRef.current = nowMs;
      }
      const timestampSec = isVideoFileRef.current
        ? Number((video.currentTime || 0).toFixed(2))
        : Number(((nowMs - sessionStartTimeRef.current) / 1000).toFixed(2));

      const onRep = (s: RepEngineState, status: RepStatus, isRepValid: boolean) => {
        onRepCompleted?.(s.repCount, s.currentRepScore, s.issues, status, isRepValid, timestampSec);
      };

      let engineResult: { state: RepEngineState; ema: EmaAngles };

      switch (exercise) {
        case 'squat':
          engineResult = processSquatFrame(lms, worldLms, cameraView, repStateRef.current, emaRef.current, nowMs, onRep);
          break;
        case 'pushup':
          engineResult = processPushupFrame(lms, worldLms, repStateRef.current, emaRef.current, nowMs, onRep);
          break;
        case 'plank':
          engineResult = processPlankFrame(lms, repStateRef.current, emaRef.current, nowMs, onRep);
          break;
        default:
          engineResult = { state: repStateRef.current, ema: emaRef.current };
      }

      repStateRef.current = engineResult.state;
      emaRef.current = engineResult.ema;

      const ns = repStateRef.current;
      setMetrics({
        repCount: ns.repCount,
        validRepCount: ns.validRepCount,
        goodRepCount: ns.goodRepCount,
        lastRepStatus: ns.lastRepStatus,
        score: ns.score,
        isInRep: ns.isInRep,
        currentRepScore: ns.currentRepScore,
        cameraView,
        issues: ns.issues,
        landmarks: lms,
        fps: fpsRef.current,
        isFrameValid: true,
        visibilityWarning: null,
      });

      animFrameRef.current = requestAnimationFrame(processFrame);
    },
    [exercise, onRepCompleted],
  );

  const stop = useCallback(() => {
    cancelAnimationFrame(animFrameRef.current);
    setIsRunning(false);
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.pause();
      videoRef.current.srcObject = null;
      if (videoUrlRef.current) {
        URL.revokeObjectURL(videoUrlRef.current);
        videoUrlRef.current = null;
        videoRef.current.src = '';
      }
    }
    return repStateRef.current;
  }, []);

  const start = useCallback(async (videoFile?: File) => {
    setError(null);
    if (!landmarkerRef.current) await loadModel();
    if (!landmarkerRef.current) return;

    try {
      if (videoFile) {
        isVideoFileRef.current = true;
        if (streamRef.current) {
          streamRef.current.getTracks().forEach((t) => t.stop());
          streamRef.current = null;
        }
        if (videoRef.current) {
          if (videoUrlRef.current) {
            URL.revokeObjectURL(videoUrlRef.current);
          }
          const url = URL.createObjectURL(videoFile);
          videoUrlRef.current = url;
          videoRef.current.srcObject = null;
          videoRef.current.src = url;
          videoRef.current.muted = true;
          videoRef.current.playsInline = true;
          videoRef.current.onended = () => {
            stop();
            onVideoEnded?.(repStateRef.current);
          };
          await videoRef.current.play();
        }
      } else {
        isVideoFileRef.current = false;
        if (videoUrlRef.current) {
          URL.revokeObjectURL(videoUrlRef.current);
          videoUrlRef.current = null;
        }
        const stream = await navigator.mediaDevices.getUserMedia({
          video: { width: 640, height: 480, facingMode: 'user' },
          audio: false,
        });
        streamRef.current = stream;
        if (videoRef.current) {
          videoRef.current.onended = null;
          videoRef.current.src = '';
          videoRef.current.srcObject = stream;
          await videoRef.current.play();
        }
      }
    } catch {
      setError(videoFile ? 'Không thể phát video đã tải lên.' : 'Khong the truy cap webcam. Vui long cap quyen camera.');
      return;
    }

    repStateRef.current = createRepState();
    emaRef.current = createEmaAngles();
    sessionStartTimeRef.current = performance.now();
    setMetrics(createInitialMetrics());

    setIsRunning(true);
    animFrameRef.current = requestAnimationFrame(processFrame);
  }, [loadModel, onVideoEnded, processFrame, stop]);

  const reset = useCallback(() => {
    repStateRef.current = createRepState();
    emaRef.current = createEmaAngles();
    sessionStartTimeRef.current = performance.now();
    setMetrics(createInitialMetrics());
  }, []);

  useEffect(() => {
    return () => {
      cancelAnimationFrame(animFrameRef.current);
      streamRef.current?.getTracks().forEach((t) => t.stop());
      if (videoUrlRef.current) {
        URL.revokeObjectURL(videoUrlRef.current);
      }
    };
  }, []);

  return { videoRef, canvasRef, isModelLoading, isRunning, error, metrics, start, stop, reset };
}
