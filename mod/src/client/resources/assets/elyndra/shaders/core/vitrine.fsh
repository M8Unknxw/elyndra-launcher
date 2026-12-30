#version 330

// Un modèle en relief posé dans un menu : ses bords s'effacent au ras du cadre. OMBRE : une silhouette d'une seule couleur, où l'on devine à peine le relief.
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0);
    vec2 b = smoothstep(vec2(0.0), vec2(0.045), min(texCoord0, 1.0 - texCoord0));
    float a = vertexColor.a * b.x * b.y;
    if (c.a * a < 0.002) {
        discard;
    }
#ifdef OMBRE
    float clair = dot(c.rgb, vec3(0.30, 0.59, 0.11));
    c.rgb = vertexColor.rgb * (0.96 * c.a + 0.5 * clair);
#endif
    fragColor = c * a;
}
