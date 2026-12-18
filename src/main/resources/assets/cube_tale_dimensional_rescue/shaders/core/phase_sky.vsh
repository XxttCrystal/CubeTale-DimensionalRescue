#version 150
in vec3 Position;
uniform mat4 InvViewProjection;
out vec3 direction;
void main() {
    gl_Position = vec4(Position.xy, 0.99999, 1.0);
    direction = (InvViewProjection * vec4(Position.xy, 1.0, 1.0)).xyz;
}
