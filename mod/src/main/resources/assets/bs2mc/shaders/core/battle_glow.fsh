#version 330

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

// A small core with a smooth falloff. Fade the emission in fog instead of adding a fog-coloured quad.
void main() {
    vec2 d = texCoord0 * 2.0 - 1.0;
    float intensity = max(0.0, 1.0 - dot(d, d));
    float glow = intensity * intensity * (0.32 + 0.68 * pow(intensity, 8.0));
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = texture(Sampler0, texCoord0) * vec4(vertexColor.rgb, vertexColor.a * glow * (1.0 - fog));
}
