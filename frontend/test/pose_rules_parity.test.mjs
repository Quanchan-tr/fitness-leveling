import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { evaluatePoseSequence } from '../src/lib/poseRuleEngine.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const repoRoot = path.resolve(__dirname, '..', '..');

function makeLandmarks(entries) {
  const arr = Array.from({ length: 33 }, () => ({ x: 0.5, y: 0.5, z: 0, visibility: 0.0 }));
  for (const [idx, pt] of Object.entries(entries)) {
    arr[Number(idx)] = { x: pt.x, y: pt.y, z: pt.z ?? 0, visibility: pt.visibility ?? 0.95 };
  }
  return arr;
}

function buildSquatFrame(kneeAngleDeg) {
  const rad = (kneeAngleDeg * Math.PI) / 180;
  const hipY = 0.30;
  const kneeY = 0.55;
  const shinLen = 0.25;
  const ankleDx = shinLen * Math.sin(Math.PI - rad);
  const ankleDy = shinLen * Math.cos(Math.PI - rad);
  return {
    landmarks: makeLandmarks({
      11: { x: 0.45, y: hipY - 0.25 },
      23: { x: 0.50, y: hipY },
      25: { x: 0.50, y: kneeY },
      27: { x: 0.50 + ankleDx, y: kneeY + ankleDy },
    }),
  };
}

function buildPushupFrame(elbowAngleDeg, hipYOffset = 0.0) {
  const rad = (elbowAngleDeg * Math.PI) / 180;
  const shoulderX = 0.30;
  const shoulderY = 0.40;
  const elbowX = 0.45;
  const elbowY = 0.40;
  const wristX = elbowX + 0.15 * Math.cos(Math.PI - rad);
  const wristY = elbowY + 0.15 * Math.sin(Math.PI - rad);
  return {
    landmarks: makeLandmarks({
      0: { x: 0.25, y: 0.35 },
      11: { x: shoulderX, y: shoulderY },
      13: { x: elbowX, y: elbowY },
      15: { x: wristX, y: wristY },
      23: { x: 0.50, y: 0.50 + hipYOffset },
      27: { x: 0.70, y: 0.60 },
    }),
  };
}

test('frontend pose_rules.json matches pose-worker canonical pose_rules.json', () => {
  const pyPath = path.join(repoRoot, 'pose-worker', 'app', 'rules', 'pose_rules.json');
  const fePath = path.join(repoRoot, 'frontend', 'src', 'data', 'pose_rules.json');
  const pyJson = JSON.parse(fs.readFileSync(pyPath, 'utf8'));
  const feJson = JSON.parse(fs.readFileSync(fePath, 'utf8'));
  assert.deepEqual(feJson, pyJson);
});

test('TS poseRuleEngine matches Python SquatRule & PushupRule issue codes and evidence within 1 deg', () => {
  const squatAngles = [
    ...Array(5).fill(170),
    ...Array.from({ length: 10 }, (_, i) => 170 - (i + 1) * 4),
    ...Array(15).fill(130),
    ...Array.from({ length: 10 }, (_, i) => 130 + (i + 1) * 4),
    ...Array(10).fill(170),
  ];
  const squatReps = evaluatePoseSequence('squat', squatAngles.map(buildSquatFrame), 30);
  assert.equal(squatReps.length, 1);
  const squatIssues = Object.fromEntries(squatReps[0].issues.map((i) => [i.issueCode, i]));
  assert.ok(squatIssues.HALF_SQUAT, 'expected HALF_SQUAT');
  assert.ok(squatIssues.HALF_SQUAT.evidence);
  assert.ok(Math.abs(squatIssues.HALF_SQUAT.evidence.measured - 130.0) <= 1.0);

  const pushupAngles = [
    ...Array(5).fill(165),
    ...Array.from({ length: 11 }, (_, i) => 165 - (i + 1) * 5),
    ...Array(15).fill(110),
    ...Array.from({ length: 11 }, (_, i) => 110 + (i + 1) * 5),
    ...Array(10).fill(165),
  ];
  const pushupReps = evaluatePoseSequence(
    'pushup',
    pushupAngles.map((a) => buildPushupFrame(a, 0.14)),
    30,
  );
  assert.equal(pushupReps.length, 1);
  const pushupIssues = Object.fromEntries(pushupReps[0].issues.map((i) => [i.issueCode, i]));
  assert.ok(pushupIssues.INSUFFICIENT_DEPTH, 'expected INSUFFICIENT_DEPTH');
  assert.ok(pushupIssues.HIPS_SAGGING, 'expected HIPS_SAGGING');
  assert.ok(Math.abs(pushupIssues.INSUFFICIENT_DEPTH.evidence.measured - 110.0) <= 1.0);
  assert.ok(pushupIssues.HIPS_SAGGING.evidence.measured < 160.0);
});
