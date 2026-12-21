#!/usr/bin/env bash
set -euo pipefail
out="${1:-app/build/generated/diagnostic-assets/diagnostics}"
mkdir -p "$out"
# Original, procedurally generated media. Moving fine detail stresses the decoder.
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc2=size=3840x2160:rate=30" -f lavfi -i "sine=frequency=440:sample_rate=48000" -t 24 -c:v libx264 -preset veryfast -crf 18 -maxrate 24M -bufsize 48M -pix_fmt yuv420p -c:a aac -b:a 128k -movflags +faststart "$out/motion-4k.mp4"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc2=size=1920x1080:rate=60" -f lavfi -i "sine=frequency=660:sample_rate=48000" -t 18 -c:v libx264 -preset veryfast -crf 18 -maxrate 12M -bufsize 24M -pix_fmt yuv420p -c:a aac -b:a 128k -movflags +faststart "$out/motion-1080.mp4"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "smptehdbars=size=1280x720:rate=30" -f lavfi -i "sine=frequency=1000:sample_rate=48000" -t 12 -c:v libx264 -preset fast -crf 16 -pix_fmt yuv420p -c:a aac -b:a 128k -movflags +faststart "$out/color-720.mp4"
du -h "$out"/*
