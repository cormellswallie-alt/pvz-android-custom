// SPDX-License-Identifier: LGPL-3.0-or-later
#pragma once
#include <cstdint>
struct SDL_Window;
namespace Sexy {
struct GLVertex;
namespace Vulkan {
bool start(SDL_Window*, int logicalWidth, int logicalHeight, int vsyncMode);
bool active();
void shutdown();
void setVsync(int mode);
void viewport(int x, int y, int width, int height, int fullWidth, int fullHeight);
int maxTextureSize();
uint32_t upload(uint32_t previous, int width, int height, const uint32_t* rgba, bool repeat);
void release(uint32_t texture);
bool read(uint32_t texture, int width, int height, uint32_t* rgba);
void draw(const GLVertex*, int count, bool lineStrip, uint32_t texture, int blend, bool linear, bool clamp, int sharpness);
// axis: two transformed half-axes. For particles: half-scales, angle, 0.
struct Sprite {
    float axis[4], center[2];
    uint32_t color, flags;
    float uv[4], bounds[4];
};
static_assert(sizeof(Sprite) == 64);
void sprite(Sprite, uint32_t texture, bool additive, bool linear, bool clamp, int sharpness, bool particle);
void drainLegacy();
int sharpness();
void present();
}
}
