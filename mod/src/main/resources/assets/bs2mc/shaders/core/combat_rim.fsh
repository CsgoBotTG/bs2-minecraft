#version 330

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

// Look inside the painted contour. Never outline the rectangular billboard or brighten its backdrop.
float coverage(vec2 uv) {
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return 0.0;
    return texture(Sampler0, uv).a;
}

float edge(vec2 stepSize) {
    vec2 h = vec2(stepSize.x, 0.0);
    vec2 v = vec2(0.0, stepSize.y);
    return 1.0 - min(min(coverage(texCoord0 - h), coverage(texCoord0 + h)),
                     min(coverage(texCoord0 - v), coverage(texCoord0 + v)));
}

void main() {
    // At range keep the fine highlight about a pixel thick. Up close respect the original brush strokes.
    vec2 stepSize = max(fwidth(texCoord0), 1.25 / vec2(textureSize(Sampler0, 0)));
    float alpha = texture(Sampler0, texCoord0).a;
    if (alpha < 0.1) discard;
    float strength = 0.64 * edge(stepSize) + 0.24 * edge(2.2 * stepSize) + 0.12 * edge(4.0 * stepSize);
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha * strength * (1.0 - fog));
}
