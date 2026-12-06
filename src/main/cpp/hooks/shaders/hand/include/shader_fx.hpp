#ifndef RAVEX_SHADER_FX_HPP
#define RAVEX_SHADER_FX_HPP

#include "shader_color.hpp"
#include "shader_noise.hpp"
#include <algorithm>
#include <cmath>

namespace ravex::shaders::fx {

enum Effect {
    EFFECT_STATIC      = 0,
    EFFECT_FIRE_AURA   = 1,
    EFFECT_ENERGY_GLOW = 2,
    EFFECT_CHROMA      = 3
};

struct Context {
    int   effect = EFFECT_STATIC;
    float time   = 0.0f;
    float baseR  = 1.0f;
    float baseG  = 1.0f;
    float baseB  = 1.0f;
    int   alpha  = 255;
    bool  tint   = false;
};

struct Result {
    int   r = 255, g = 255, b = 255, a = 255;
    float offsetX = 0.0f, offsetY = 0.0f, offsetZ = 0.0f;
    float glow = 0.0f;
};

inline float clamp01(float v) {
    return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
}

inline int toByte(float v) {
    int b = (int)(v * 255.0f);
    return b < 0 ? 0 : (b > 255 ? 255 : b);
}

inline Result process(const Context& ctx, float x, float y, float z,
                      float nx, float ny, float nz, float u, float v) {
    (void)u; (void)v; (void)nx; (void)ny; (void)nz;
    Result out;
    out.a = ctx.alpha;
    if (ctx.effect == EFFECT_STATIC) {
        out.r = toByte(ctx.baseR);
        out.g = toByte(ctx.baseG);
        out.b = toByte(ctx.baseB);
        return out;
    }

    // every effect is built from the picked colour, only its brightness and
    // saturation move, so the configured hue always stays recognisable
    ColorRGB hsb = rgbToHsb({ctx.baseR, ctx.baseG, ctx.baseB});
    ColorRGB c;
    float glow;

    if (ctx.effect == EFFECT_FIRE_AURA) {
        float noise = perlinNoise(x * 1.2f, y * 1.2f - ctx.time * 0.8f, z * 1.2f);
        float f = (noise + 1.0f) * 0.5f;
        // gentle, even flame breathing, no abrupt bright pops
        float flicker = 0.95f + 0.05f * std::sin(ctx.time * 1.6f + f * 2.0f);
        float sat = std::min(1.0f, hsb.g * 1.10f + 0.05f);
        float val = clamp01(hsb.b * (0.72f + 0.42f * f) * flicker);
        c = hsbToRgb({hsb.r, sat, val});
        glow = f;
    } else if (ctx.effect == EFFECT_ENERGY_GLOW) {
        float pulse = std::sin(y * 2.5f - ctx.time * 2.4f) * 0.5f + 0.5f;
        float sat = hsb.g * (0.85f - 0.50f * pulse);
        float val = clamp01(hsb.b * (0.50f + 0.90f * pulse));
        c = hsbToRgb({hsb.r, sat, val});
        glow = pulse;
    } else {
        // chroma drifts the picked hue in a soft range instead of a full rainbow
        float hue = hsb.r + 0.22f * std::sin(ctx.time * 0.9f + x * 0.35f + y * 0.35f + z * 0.15f);
        float sat = std::max(0.6f, hsb.g);
        float val = clamp01(hsb.b * (0.75f + 0.40f * std::sin(ctx.time * 2.1f)));
        c = hsbToRgb({hue, sat, val});
        glow = 1.0f;
    }

    out.r = toByte(c.r);
    out.g = toByte(c.g);
    out.b = toByte(c.b);
    out.glow = glow;
    return out;
}

}

#endif
