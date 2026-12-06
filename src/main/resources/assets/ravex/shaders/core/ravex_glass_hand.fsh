#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;

in vec4 vertexColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec4 clipPos;
in vec3 viewNormal;

out vec4 fragColor;

float hash12(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

vec3 sampleBlur(vec2 uv, vec2 spread) {
    vec2 lo = vec2(0.003);
    vec2 hi = vec2(0.997);
    vec3 c = texture(Sampler3, clamp(uv, lo, hi)).rgb * 0.20;
    // Inner ring (4 taps)
    vec2 r1 = spread * 0.55;
    c += texture(Sampler3, clamp(uv + vec2( r1.x,  r1.y), lo, hi)).rgb * 0.10;
    c += texture(Sampler3, clamp(uv + vec2(-r1.x,  r1.y), lo, hi)).rgb * 0.10;
    c += texture(Sampler3, clamp(uv + vec2( r1.x, -r1.y), lo, hi)).rgb * 0.10;
    c += texture(Sampler3, clamp(uv + vec2(-r1.x, -r1.y), lo, hi)).rgb * 0.10;
    // Outer ring (8 taps) for creamy silky bokeh frost
    c += texture(Sampler3, clamp(uv + vec2( spread.x,  0.0),      lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2(-spread.x,  0.0),      lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2( 0.0,       spread.y), lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2( 0.0,      -spread.y), lo, hi)).rgb * 0.05;
    vec2 diag = spread * 0.72;
    c += texture(Sampler3, clamp(uv + vec2( diag.x,  diag.y), lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2(-diag.x,  diag.y), lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2( diag.x, -diag.y), lo, hi)).rgb * 0.05;
    c += texture(Sampler3, clamp(uv + vec2(-diag.x, -diag.y), lo, hi)).rgb * 0.05;
    return c;
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    vec3 n = normalize(viewNormal);
    vec2 screenUv = (clipPos.xy / max(clipPos.w, 0.0001)) * 0.5 + 0.5;

    // Optical refraction + subtle prismatic edge dispersion (real thick crystal glass look)
    vec2 refractShift = n.xy * 0.015;
    vec2 baseUv = screenUv + refractShift;
    vec2 spread = vec2(0.0105, 0.0185);
    vec2 disp = n.xy * 0.0032;

    float rCh = sampleBlur(baseUv + disp, spread).r;
    float gCh = sampleBlur(baseUv,        spread).g;
    float bCh = sampleBlur(baseUv - disp, spread).b;
    vec3 glassRgb = vec3(rCh, gCh, bCh);

    // Preserve rich natural optical vibrancy (zero muddy dark gray or milky white washout)
    float luma = dot(glassRgb, vec3(0.2126, 0.7152, 0.0722));
    glassRgb = mix(vec3(luma), glassRgb, 1.12);

    // Subtle cool crystal sheen + ultra-fine frosted micro-grain
    glassRgb = mix(glassRgb, glassRgb * vec3(0.95, 0.99, 1.04) + vec3(0.025, 0.032, 0.042), 0.28);
    float grain = (hash12(floor(gl_FragCoord.xy)) - 0.5) * 0.016;
    glassRgb += vec3(grain);

    // Sharp beveled Fresnel rim reflection (only along grazing 3D edges) + crisp directional glint
    float ndotv = abs(n.z);
    float fresnel = pow(clamp(1.0 - ndotv, 0.0, 1.0), 3.8);
    vec3 lightDir = normalize(vec3(0.32, 0.78, 0.54));
    float spec = pow(max(dot(n, lightDir), 0.0), 28.0);
    glassRgb += vec3(0.86, 0.94, 1.0) * (fresnel * 0.34 + spec * 0.22);

    // Subtle hit/damage overlay feedback
    glassRgb = mix(overlayColor.rgb, glassRgb, overlayColor.a);

    // Fully opaque frosted refraction so zero sharp unblurred world pixels bleed through
    fragColor = vec4(clamp(glassRgb, 0.0, 1.0), 1.0);
}
