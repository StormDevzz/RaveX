#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    float rawCov = texture(Sampler0, texCoord0).r;
    if (rawCov < 0.004) {
        discard;
    }
    vec4 baseColor = vertexColor * ColorModulator;
    float luma = dot(baseColor.rgb, vec3(0.299, 0.587, 0.114));
    float gamma = mix(1.10, 0.80, luma);
    float cov = pow(rawCov, gamma);
    vec4 color = vec4(baseColor.rgb, baseColor.a * cov);
    if (color.a < 0.004) {
        discard;
    }
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
