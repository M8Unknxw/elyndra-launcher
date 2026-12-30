#version 330

// Un cosmétique qu'on n'a pas encore : sa forme en nuit, un liseré et une lueur à la couleur de sa rareté, un reflet qui passe ; ou, le temps d'un coup d'oeil, ses vraies couleurs.
uniform sampler2D Sampler0;   // tout le personnage, en vraies couleurs
uniform sampler2D Sampler1;   // l'objet seul, là où on le voit vraiment (caché derrière le corps : absent)

in vec2 texCoord0;
in vec4 vertexColor;
flat in vec4 moment;
flat in vec2 reglage;

out vec4 fragColor;

const vec3 GRIS = vec3(0.30, 0.59, 0.11);

float la(vec2 p) { return min(1.0, texture(Sampler1, p).a * 4.0); }
float clair(ivec2 p, ivec2 t) { vec4 c = texelFetch(Sampler0, clamp(p, ivec2(0), t - 1), 0); return dot(c.rgb, GRIS) * step(0.02, texelFetch(Sampler1, clamp(p, ivec2(0), t - 1), 0).a); }
float hasard(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

void main() {
    ivec2 t = textureSize(Sampler0, 0);
    vec2 px = 1.0 / vec2(t);
    ivec2 ici = clamp(ivec2(texCoord0 * vec2(t)), ivec2(0), t - 1);
    vec4 tout = texelFetch(Sampler0, ici, 0);
    float m = step(0.02, texelFetch(Sampler1, ici, 0).a), s = max(0.35, reglage.y * 8.0), souffle = abs(reglage.x);
    vec3 c = vertexColor.rgb;

    // autour de ce point : combien d'objet, tout près, près, et plus loin
    float pres = 0.0, moyen = 0.0, loin = 0.0, trait = 1.0;
    for (int i = 0; i < 12; i++) {
        float a = 6.2831853 * float(i) / 12.0;
        vec2 d = vec2(cos(a), sin(a)) * px * s, e = vec2(cos(a + 0.26), sin(a + 0.26)) * px * s;
        pres += la(texCoord0 + d * 3.0);
        moyen += la(texCoord0 + e * 7.0);
        loin += la(texCoord0 + d * 13.0) + la(texCoord0 + e * 20.0);
        if (i % 3 == 0) trait = min(trait, la(texCoord0 + d * 1.6));
    }
    pres /= 12.0; moyen /= 12.0; loin /= 24.0;

    vec2 q = vec2(texCoord0.x, 1.0 - texCoord0.y) * vec2(t) / s;              // en mesures, y vers le bas
    float h = clamp(((1.0 - texCoord0.y) - moment.z) / max(0.05, moment.w - moment.z), 0.0, 1.0);
    float b = dot(q, vec2(0.8, 0.6)) - moment.z * float(t.y) / s * 0.6;
    float bout = (0.8 * float(t.x) + 0.6 * (moment.w - moment.z) * float(t.y)) / s;
    float x = b - mix(-90.0, bout + 90.0, moment.y);
    float reflet = exp(-x * x / 900.0) + 0.5 * exp(-(x + 58.0) * (x + 58.0) / 90.0);

    // dedans : la nuit, à peine teintée ; les arêtes du modèle se devinent
    float lum = clair(ici, t);
    int un = max(1, int(s + 0.5));
    float arete = min(1.0, 2.4 * length(vec2(clair(ici + ivec2(un, 0), t) - clair(ici - ivec2(un, 0), t), clair(ici + ivec2(0, un), t) - clair(ici - ivec2(0, un), t))));
    float bord = 1.0 - (0.5 * pres + 0.5 * moyen);
    float ligne = 1.0 - trait;
    vec3 nuit = (vec3(0.020, 0.027, 0.058) + c * c * 0.20 * (1.0 - 0.75 * h)) * (0.72 + 0.65 * lum);
    vec3 dedans = nuit + c * c * (0.080 * arete * (1.0 - ligne)) + c * ((0.60 * bord * bord + 0.80 * ligne) * (0.80 + 0.20 * souffle));
    dedans += (c * 0.8 + 0.2) * reflet * (0.24 + 0.55 * bord + 0.25 * lum + 0.12 * arete);

    // dehors : la lueur
    float lueur = (0.46 * pres + 0.34 * moyen + 0.42 * loin) * (0.78 + 0.22 * souffle) * (1.0 + 0.5 * reflet);

    // le coup d'oeil : les couleurs montent de bas en haut derrière un front de lumière, puis se retirent
    float r = moment.x, montre = r, front = 0.0;
    if (reglage.x >= 0.0) {
        float grain = hasard(floor(q / 5.0)), f = (1.0 - h) * 0.84 + grain * 0.16, k = r * 1.32 - 0.16;
        montre = smoothstep(-0.03, 0.03, k - f);
        front = exp(-(k - f) * (k - f) / 0.0055) * smoothstep(0.0, 0.08, r) * smoothstep(0.0, 0.08, 1.0 - r);
    }
    vec3 vrai = tout.rgb + c * 0.35 * ligne * m * (1.0 - smoothstep(0.85, 1.0, r));
    vec3 objet = mix(dedans, vrai, montre) + (c * 0.7 + 0.3) * front * 0.95;
    lueur *= mix(1.0, 0.72, r) * (1.0 + 0.9 * front);

    vec4 fin = m > 0.5 ? vec4(min(objet, vec3(1.0)), mix(1.0, tout.a, step(0.999, montre))) : vec4(min(tout.rgb + c * lueur * mix(1.0, 0.55, tout.a), vec3(1.0)), max(tout.a, lueur * 0.35));
    if (fin.a < 0.002) discard;
    fragColor = fin * vertexColor.a;
}
