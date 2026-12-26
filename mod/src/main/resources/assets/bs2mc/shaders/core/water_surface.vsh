#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec3 toSurface;
out vec2 water;
out vec3 shore;
flat out int kind;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    toSurface = Position;
    water = UV0;
    shore = Color.rga;
    kind = int(Color.b * 255.0 + 0.5);
}
