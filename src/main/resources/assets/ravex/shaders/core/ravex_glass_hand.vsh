#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;

out vec4 vertexColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec4 clipPos;
out vec3 viewNormal;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * viewPos;
    clipPos = gl_Position;

    vec3 nRaw = mat3(ModelViewMat) * Normal;
    float nLen = length(nRaw);
    viewNormal = nLen > 0.0001 ? (nRaw / nLen) : vec3(0.0, 0.0, 1.0);

    vertexColor = Color;
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
}
