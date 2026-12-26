#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;

out vec3 relativePosition;
out vec2 ground;
flat out vec3 tint;
flat out int shape;
flat out int pattern;
flat out float flash;
flat out float radius;
flat out vec2 side;
flat out float front;

// Telegraph.submit supplies distances in blocks on the attack's own forward and lateral axes.
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    relativePosition = Position;
    ground = UV0;
    tint = Color.rgb;
    pattern = int(round(255.0 * Color.a));
    shape = abs(UV2.x);
    flash = UV2.x < 0 ? 1.0 : 0.0;
    radius = float(UV1.x) / 256.0;
    front = radius * float(UV2.y) / 32767.0;
    float halfAngle = float(UV1.y) / 8192.0;
    side = shape == 1 ? vec2(sin(halfAngle), -cos(halfAngle)) : vec2(0.0, float(UV1.y) / 256.0);
}
