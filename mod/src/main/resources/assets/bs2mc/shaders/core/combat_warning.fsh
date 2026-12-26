#version 330

#moj_import <minecraft:fog.glsl>

in vec3 relativePosition;
in vec2 ground;
flat in vec3 tint;
flat in int shape;
flat in int pattern;
flat in float flash;
flat in float radius;
flat in vec2 side;
flat in float front;

out vec4 fragColor;

const vec3 ivory = vec3(1.0, 0.96, 0.86);

// The outer boundary stays continuous, even between dashes or dots. The pattern sits just inside it.
float edgeMark(float depth, float along, float aa) {
    float offset = abs(depth - 0.095);
    if (pattern == 3) offset = min(offset, abs(depth - 0.275));
    if (pattern == 2) {
        float centre = mod(along + 0.205, 0.41) - 0.205;
        return 1.0 - smoothstep(0.087 - aa, 0.087 + aa, length(vec2(centre, offset)));
    }
    float mark = 1.0 - smoothstep(0.056 - aa, 0.056 + aa, offset);
    if (pattern == 1) mark *= 1.0 - smoothstep(0.24 - aa, 0.24 + aa, abs(mod(along + 0.38, 0.76) - 0.38));
    return mark;
}

void main() {
    vec2 p = vec2(ground.x, abs(ground.y));
    float reach = shape == 3 ? p.x : length(p);
    float depth = radius - reach;
    float lateral = shape == 1 ? dot(p, side) : side.y - p.y;
    if (shape == 3) depth = min(depth, p.x);
    bool flank = shape != 2 && lateral < depth;
    if (flank) depth = lateral;
    float aa = clamp(0.55 * fwidth(depth), 0.004, 0.055);
    float frontAA = clamp(0.55 * fwidth(reach), 0.004, 0.07);
    if (depth < 0.0) discard;

    float lag = front - reach;
    float fill = smoothstep(-frontAA, frontAA, lag);
    float trail = fill * (1.0 - smoothstep(0.0, 0.48, lag));
    float crest = fill * (1.0 - smoothstep(0.065 - frontAA, 0.065 + frontAA, lag));
    float halo = 1.0 - smoothstep(0.0, 0.45, depth);
    vec3 rgb = mix(tint, ivory, 0.18 * trail + 0.62 * crest);
    float alpha = 0.22 + 0.22 * fill + 0.25 * trail + 0.22 * crest;
    if (depth < 0.45) {
        float along = flank ? reach : p.y;
        if (shape != 3 && !flank && (pattern == 1 || pattern == 2))
            along = radius * atan(p.y, p.x);
        float mark = edgeMark(depth, along, aa);
        // Dark inset improves contrast on snow, stone and overlapping marks.
        rgb = mix(rgb, tint * 0.35, halo * 0.75);
        // The second crimson stroke needs its own light on the throne room's red carpet.
        float sheen = pattern == 3 && depth > 0.18 ? 0.56 : 0.34;
        rgb = mix(rgb, mix(tint, ivory, mix(sheen, 1.0, flash)), mark);
        alpha = max(alpha, 0.72 * halo + 0.28 * mark);
        if (pattern == 3) alpha = max(alpha, 0.86 * mark);
    }
    float fog = total_fog_value(fog_spherical_distance(relativePosition), fog_cylindrical_distance(relativePosition),
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(rgb, alpha * (1.0 - fog));
}
