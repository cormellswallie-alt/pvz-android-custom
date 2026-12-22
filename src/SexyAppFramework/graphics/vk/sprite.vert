// SPDX-License-Identifier: LGPL-3.0-or-later
#version 450
layout(location=0) in vec4 axis;
layout(location=1) in vec2 center;
layout(location=2) in vec4 color;
layout(location=3) in uint state;
layout(location=4) in vec4 rect;
layout(location=5) in vec4 bounds;
layout(location=0) out vec4 v_color;
layout(location=1) out vec2 v_uv;
layout(location=2) out vec4 v_uvBounds;
layout(location=3) flat out uint flags;
layout(push_constant) uniform Params { vec2 logical; vec2 scale; } pc;
void main() {
    vec2 corner = vec2(gl_VertexIndex >> 1, gl_VertexIndex & 1);
    vec2 p = mat2(axis.xy, axis.zw) * (corner * 2.0 - 1.0) + center;
    gl_Position = vec4(p * (2.0 / pc.logical) - 1.0, 0.0, 1.0);
    v_color = color;
    v_uv = mix(rect.xy, rect.zw, corner);
    v_uvBounds = bounds;
    flags = state;
}
