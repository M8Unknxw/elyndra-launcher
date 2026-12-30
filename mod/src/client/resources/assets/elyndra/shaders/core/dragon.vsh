#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Le dragon de la fete des votes. Position dans la petite image : x, y en pixels, z pour cacher ce qui est derriere.
// ColorModulator : fissures ouvertes, force du feu, milieu x, milieu y. ModelOffset : d'ou vient la lumiere du feu.
// TextureMat : [fissure, pixels par unite] [fond de fissure, distance de l'oeil] [couleur du feu, trait] [brume, sa part]
in vec3 Position;
in vec2 UV0;      // lumiere propre, seuil de fissure
in vec4 Color;    // couleur, creux
in vec3 Normal;

out vec3 couleur;

void main() {
    vec4 v = ModelViewMat * vec4(Position, 1.0);
    vec3 n = normalize(transpose(inverse(mat3(ModelViewMat))) * Normal);
    float k = TextureMat[0].w * TextureMat[1].w / max(8.0, TextureMat[1].w - v.z);
    vec2 p = vec2(ColorModulator.z + v.x * k, ColorModulator.w - v.y * k);
#ifdef TRAIT
    vec2 q = vec2(n.x, -n.y);
    float l = length(q);
    p += (l > 0.001 ? q / l : q) * TextureMat[2].w;
    couleur = mix(vec3(0.071, 0.039, 0.110), TextureMat[3].rgb, TextureMat[3].w);
#else
    float creux = Color.a, propre = UV0.x, cle = dot(n, vec3(-0.44, 0.62, 0.65));
    float d = clamp((cle + 0.15) / 0.6, 0.0, 1.0), bord = 1.0 - max(0.0, n.z);
    float lum = (0.62 + 0.50 * d * d * (3.0 - 2.0 * d) + 0.07 * n.y) * creux;
    float liseret = bord * bord * bord * max(0.0, 0.45 + n.x * 0.55 + n.y * 0.4) * 0.55;
    float feu = ColorModulator.y > 0.0 ? max(0.0, 0.22 + dot(n, ModelOffset)) * ColorModulator.y * creux : 0.0;
    vec3 c = Color.rgb;
    float fis = ColorModulator.x, seuil = UV0.y * 9.0;
    if (fis > 0.0 && seuil < fis) {
        c = mix(TextureMat[0].rgb, TextureMat[1].rgb, min(0.7, (fis - seuil) * 3.0));
        propre = 1.0;
    }
    float pe = 1.0 - propre;
    lum = lum * pe + propre * 1.1;
    vec3 r = c * (lum + feu * pe * TextureMat[2].rgb) + pe * (liseret * vec3(0.431, 0.329, 0.745) + feu * TextureMat[2].rgb * vec3(0.275, 0.235, 0.235));
    couleur = mix(min(r, vec3(1.0)), TextureMat[3].rgb, TextureMat[3].w);
#endif
    gl_Position = ProjMat * vec4(p, v.z, 1.0);
}
