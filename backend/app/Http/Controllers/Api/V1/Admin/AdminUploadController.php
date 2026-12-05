<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1\Admin;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Routing\Controller;
use Illuminate\Support\Facades\Storage;
use Illuminate\Support\Str;
use Symfony\Component\HttpFoundation\BinaryFileResponse;

class AdminUploadController extends Controller
{
    private const ALLOWED_FOLDERS = ['exercises', 'foods', 'community', 'avatars'];
    private const FILENAME_PATTERN = '/^[a-f0-9-]+\.(jpg|jpeg|png|webp|gif|mp4|mov|webm)$/i';

    public function store(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'file' => 'required|file|mimes:jpg,jpeg,png,webp,gif|max:10240',
            'folder' => 'required|in:exercises,foods',
        ]);

        $file = $request->file('file');
        $folder = $validated['folder'];
        $ext = strtolower($file->getClientOriginalExtension() ?: $file->extension() ?: 'png');
        $filename = Str::uuid()->toString() . '.' . $ext;
        $path = $file->storeAs("uploads/{$folder}", $filename, 'public');

        $useHttps = $request->isSecure()
            || strcasecmp((string) $request->header('X-Forwarded-Proto', ''), 'https') === 0
            || str_starts_with((string) config('app.url'), 'https://');
        $mediaPath = "/api/v1/media/{$folder}/{$filename}";

        return response()->json([
            'data' => [
                'url' => $useHttps ? secure_url($mediaPath) : url($mediaPath),
                'path' => $path,
            ],
        ], 201);
    }

    public function serve(string $folder, string $filename): BinaryFileResponse
    {
        if (!in_array($folder, self::ALLOWED_FOLDERS, true) || !preg_match(self::FILENAME_PATTERN, $filename)) {
            abort(404);
        }

        $path = "uploads/{$folder}/{$filename}";
        if (!Storage::disk('public')->exists($path)) {
            abort(404);
        }

        return response()->file(Storage::disk('public')->path($path), [
            'Cache-Control' => 'public, max-age=31536000, immutable',
        ]);
    }
}
