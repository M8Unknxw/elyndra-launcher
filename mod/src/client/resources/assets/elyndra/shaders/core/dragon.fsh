#version 330

in vec3 couleur;

out vec4 fragColor;

void main() {
    fragColor = vec4(couleur, 1.0);
}
