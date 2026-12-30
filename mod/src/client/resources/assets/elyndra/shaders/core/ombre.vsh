#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// L'ombre lumineuse (Ombre.java). Les réglages du moment voyagent avec les quatre coins, tous pareils.
in vec3 Position;
in vec4 Color;    // couleur de la rareté
in vec2 UV0;
in ivec2 UV1;     // coup d'oeil (0 : ombre, 10000 : vraies couleurs), chemin du reflet (0 à 10000)
in ivec2 UV2;     // haut et bas de l'objet dans le cadre, sur 10000
in vec3 Normal;   // souffle du liseré (négatif : rien ne bouge), pixels par mesure / 8

out vec2 texCoord0;
out vec4 vertexColor;
flat out vec4 moment;
flat out vec2 reglage;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
    moment = vec4(vec2(UV1), vec2(UV2)) / 10000.0;
    reglage = Normal.xy;
}
