// SPDX-License-Identifier: LGPL-3.0-or-later
#version 450
layout(location=0) in vec4 v_color;
layout(location=1) in vec2 v_uv;
layout(location=2) in vec4 v_uvBounds;
layout(location=3) flat in uint flags;
layout(location=0) out vec4 outputColor;
layout(binding=0) uniform sampler2D images[8];
layout(push_constant) uniform Params { vec2 logical; vec2 scale; } pc;
vec2 clampUvCoord(vec2 c) {
    return (flags & 16u) != 0u ? clamp(c, v_uvBounds.xy, v_uvBounds.zw) : c;
}
// Use explicit LOD inside non-uniform branches. No descriptor indexing extension required.
#define TEX2D(tex, uv) textureLod(tex,uv,0.0)
vec4 sampleSprite(sampler2D u_texture) {
    vec2 size = vec2(textureSize(u_texture,0));
    vec4 u_texMetrics = vec4(size,1.0/size);
    vec4 u_sharpParams = vec4(float((flags>>5)&3u),pc.scale,1.0);
    vec2 uv = clampUvCoord(v_uv);
    if (u_sharpParams.x > 0.5 && u_sharpParams.w > 0.5) {
        vec2 texel = uv * u_texMetrics.xy - 0.5;
        vec2 base = floor(texel);
        vec2 fPart = texel - base;
        float softness = (u_sharpParams.x > 1.5) ? 0.95 : 1.12;
        vec2 region = clamp(vec2(softness) / max(u_sharpParams.yz, vec2(1.0)), vec2(0.20), vec2(0.88));
        vec2 sf = clamp((fPart - 0.5) / region + 0.5, 0.0, 1.0);
        uv = clampUvCoord((base + sf + 0.5) * u_texMetrics.zw);
    }
    vec4 texSample = TEX2D(u_texture, uv);
    if (u_sharpParams.x > 1.5 && u_sharpParams.w > 0.5 && texSample.a > 0.02) {
        vec2 d = u_texMetrics.zw;
        vec4 nL = TEX2D(u_texture, clampUvCoord(uv - vec2(d.x, 0.0)));
        vec4 nR = TEX2D(u_texture, clampUvCoord(uv + vec2(d.x, 0.0)));
        vec4 nU = TEX2D(u_texture, clampUvCoord(uv - vec2(0.0, d.y)));
        vec4 nD = TEX2D(u_texture, clampUvCoord(uv + vec2(0.0, d.y)));
        float wL = nL.a;
        float wR = nR.a;
        float wU = nU.a;
        float wD = nD.a;
        float wSum = wL + wR + wU + wD;
        if (wSum > 0.02) {
            vec3 avgRgb = (nL.rgb * wL + nR.rgb * wR + nU.rgb * wU + nD.rgb * wD) / wSum;
            vec3 minRgb = min(texSample.rgb, min(min(mix(texSample.rgb, nL.rgb, wL), mix(texSample.rgb, nR.rgb, wR)),
                                                 min(mix(texSample.rgb, nU.rgb, wU), mix(texSample.rgb, nD.rgb, wD))));
            vec3 maxRgb = max(texSample.rgb, max(max(mix(texSample.rgb, nL.rgb, wL), mix(texSample.rgb, nR.rgb, wR)),
                                                 max(mix(texSample.rgb, nU.rgb, wU), mix(texSample.rgb, nD.rgb, wD))));
            vec3 contrast = maxRgb - minRgb;
            float lumaContrast = max(contrast.r, max(contrast.g, contrast.b));
            float amount = mix(0.48, 0.18, clamp(lumaContrast * 1.4, 0.0, 1.0)) * (wSum * 0.25);
            vec3 sharpened = texSample.rgb + (texSample.rgb - avgRgb) * amount;
            texSample.rgb = clamp(sharpened, max(vec3(0.0), minRgb - vec3(0.08)), min(vec3(1.0), maxRgb + vec3(0.08)));
        }
    }
    return texSample * v_color;
}
void main(){
    // Only mixed draws encode additive coverage as zero alpha.
    vec4 c;
    switch(flags & 7u) {
        case 0u: c = sampleSprite(images[0]); break;
        case 1u: c = sampleSprite(images[1]); break;
        case 2u: c = sampleSprite(images[2]); break;
        case 3u: c = sampleSprite(images[3]); break;
        case 4u: c = sampleSprite(images[4]); break;
        case 5u: c = sampleSprite(images[5]); break;
        case 6u: c = sampleSprite(images[6]); break;
        case 7u: c = sampleSprite(images[7]); break;
    }
    if ((flags & 512u) != 0u) {
        c.rgb *= c.a;
        if ((flags & 256u) != 0u) c.a = 0.0;
    }
    outputColor = c;
}
