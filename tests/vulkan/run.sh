#!/bin/sh
# SPDX-License-Identifier: LGPL-3.0-or-later
# Linux, SDL3, Vulkan, X11, glslc and an X11 display (or xvfb-run).
set -eu
cd "$(dirname "$0")/../.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
graphics=src/SexyAppFramework/graphics
for shader in sprite.vert mesh.vert scene.frag particles.comp; do
    "${GLSLC:-glslc}" --target-env=vulkan1.0 -O -mfmt=c "$graphics/vk/$shader" -o "$out/$shader.inc"
done
"${CXX:-c++}" -std=c++20 -DPVZP_VULKAN=1 -Isrc -Isrc/SexyAppFramework -I"$out" \
    tests/vulkan/Smoke.cpp "$graphics/VkRenderer.cpp" $(pkg-config --cflags --libs sdl3 x11 vulkan) -pthread -o "$out/smoke"
SDL_VIDEO_DRIVER=x11 "$out/smoke"
SDL_VIDEO_DRIVER=x11 PVZ_TEST_NO_VULKAN=1 VK_DRIVER_FILES=/nonexistent.json VK_ICD_FILENAMES=/nonexistent.json "$out/smoke"
