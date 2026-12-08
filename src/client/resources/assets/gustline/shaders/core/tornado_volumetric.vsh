#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 TornadoPos;

out vec3 localPos;
out vec3 worldPos;

void main() {
    // Position is tornado-local; ModelViewMat is View * T(tornado - camera)
    localPos = Position;
    worldPos = TornadoPos + Position;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
