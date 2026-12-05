<?php

declare(strict_types=1);

$provider = strtolower((string) env('AI_PROVIDER', 'openai'));
$defaultBaseUrl = $provider === 'gemini'
    ? 'https://generativelanguage.googleapis.com/v1beta/openai'
    : 'https://api.openai.com/v1';

return [
    'provider' => $provider,
    'base_url' => rtrim((string) (env('LLM_BASE_URL') ?: env('AI_BASE_URL') ?: $defaultBaseUrl), '/'),
    'api_key' => env('LLM_API_KEY') ?: env('AI_API_KEY'),
    'model' => env('LLM_MODEL_NAME') ?: env('AI_MODEL', 'gpt-4o-mini'),
    'judge_model' => env('AI_JUDGE_MODEL') ?: (env('LLM_MODEL_NAME') ?: env('AI_MODEL', 'gpt-4o-mini')),
    'timeout' => (int) env('AI_TIMEOUT_SECONDS', 30),
    'reasoning_effort' => env('AI_REASONING_EFFORT', ''),
];
