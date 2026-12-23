package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;

import java.util.Random;

/**
 * Végétation cartoon originale, modelée en code : feuillages en touffes bosselées avec dégradé
 * (sombre dessous, clair dessus), troncs courbés, racines, branches, fruits et fleurs.
 * Unité : 1 = une case ; l'origine est au pied de la plante.
 */
final class Trees implements Disposable {
    private static final int VARIANTS = 2;
    private static final Color BARK = new Color(0x8A5A36FF), BARK_DARK = new Color(0x5A3822FF),
            BIRCH = new Color(0xEDE6D8FF), BIRCH_MARK = new Color(0x4A4038FF);

    private final Model[] oak = new Model[VARIANTS], apple = new Model[VARIANTS], pine = new Model[VARIANTS],
            birch = new Model[VARIANTS], maple = new Model[VARIANTS], blossom = new Model[VARIANTS];
    private final Model[] small;
    private final ModelBuilder mb = new ModelBuilder();
    private final MeshPartBuilder.VertexInfo vi = new MeshPartBuilder.VertexInfo();
    private final Color tmpC = new Color();
    private MeshPartBuilder b;
    private Random rnd;

    Trees() {
        for (int v = 0; v < VARIANTS; v++) {
            oak[v] = leafy(10 + v, new Color(0x2E7A35FF), new Color(0x8FD14FFF), null, false);
            apple[v] = leafy(20 + v, new Color(0x357F38FF), new Color(0x9BD657FF), new Color(0xE53A35FF), false);
            maple[v] = leafy(30 + v, new Color(0xB4431FFF), new Color(0xFFB03AFF), null, false);
            blossom[v] = leafy(40 + v, new Color(0xC95F92FF), new Color(0xFFCBE0FF), new Color(0xFFF6FAFF), false);
            birch[v] = leafy(50 + v, new Color(0x7C9A2BFF), new Color(0xE3E26AFF), null, true);
            pine[v] = pine(60 + v);
        }
        small = new Model[]{bush(70, false), bush(71, true), flowers(72, new Color(0xFFD84AFF)),
                flowers(73, new Color(0xF27BB5FF)), mushrooms(74), grassTuft(75)};
    }

    /** Arbre d'une case : chaque carte a ses espèces dominantes. */
    Model tree(String mapId, int hash) {
        Model[][] set;
        switch (mapId) {
            case "lac": set = new Model[][]{birch, blossom, birch, oak}; break;
            case "collines": set = new Model[][]{maple, maple, oak, birch}; break;
            case "forteresses": set = new Model[][]{pine, pine, oak, pine}; break;
            default: set = new Model[][]{oak, apple, oak, pine}; break;
        }
        return set[hash % set.length][(hash / 7) % VARIANTS];
    }

    /** Petite plante décorative (sans collision). */
    Model plant(int hash) {
        return small[hash % small.length];
    }

    // ------------------------------------------------------------------ modèles

    private void begin(int seed) {
        rnd = new Random(seed);
        mb.begin();
        b = mb.part("plante", GL20.GL_TRIANGLES, Models.ATTR, new Material("plante"));
    }

    private float r(float a, float c) {
        return a + rnd.nextFloat() * (c - a);
    }

    private Model leafy(int seed, Color dark, Color light, Color fruit, boolean slim) {
        begin(seed);
        Color bark = slim ? BIRCH : BARK, foot = slim ? new Color(0xC9BEACFF) : BARK_DARK;
        float h = slim ? 1.15f : 0.85f, rad = slim ? 0.1f : 0.17f;
        float bendX = r(-0.12f, 0.12f), bendZ = r(-0.08f, 0.08f);
        tube(0, 0, 0, bendX * 0.4f, h * 0.5f, bendZ * 0.4f, rad * 1.25f, rad, foot, bark);
        tube(bendX * 0.4f, h * 0.5f, bendZ * 0.4f, bendX, h, bendZ, rad, rad * 0.75f, bark, bark);
        for (int i = 0; i < 5; i++) { // racines
            float a = MathUtils.PI2 * i / 5 + r(-0.25f, 0.25f), l = rad * r(2.0f, 2.7f);
            tube(0, rad * 0.9f, 0, MathUtils.cos(a) * l, 0f, MathUtils.sin(a) * l, rad * 0.6f, rad * 0.16f, bark, foot);
        }
        for (int i = 0; i < 3; i++) { // branches qui portent les touffes
            float a = MathUtils.PI2 * i / 3 + r(-0.4f, 0.4f);
            tube(bendX * 0.7f, h * 0.72f, bendZ * 0.7f, bendX + MathUtils.cos(a) * 0.42f, h + 0.18f,
                    bendZ + MathUtils.sin(a) * 0.42f, rad * 0.5f, rad * 0.25f, bark, bark);
        }
        if (slim) {
            for (int i = 0; i < 7; i++) { // marques sombres du bouleau
                float y = 0.15f + i * 0.13f, a = r(0, MathUtils.PI2), k = Math.min(1f, y / h) * 0.8f;
                blob(bendX * k + MathUtils.cos(a) * rad * 0.8f, y, bendZ * k + MathUtils.sin(a) * rad * 0.8f,
                        0.05f, 0.018f, 0.05f, 0, BIRCH_MARK, BIRCH_MARK, 6, 4);
            }
        } else {
            blob(bendX * 0.35f, h * 0.45f, bendZ * 0.35f + rad * 0.95f, 0.055f, 0.07f, 0.03f, 0, BARK_DARK, BARK_DARK, 8, 5);
        }
        // Couronne : une grosse touffe centrale entourée de plus petites
        float top = h + (slim ? 0.45f : 0.42f), w = slim ? 0.42f : 0.55f;
        blob(bendX, top, bendZ, w, w * (slim ? 1.15f : 0.85f), w, 0.09f, dark, light, 14, 10);
        int n = slim ? 5 : 6;
        for (int i = 0; i < n; i++) {
            float a = MathUtils.PI2 * i / n + r(-0.2f, 0.2f), s = w * r(0.58f, 0.74f), d = w * r(0.72f, 0.88f);
            float y = top + (i % 2 == 0 ? -0.14f : 0.06f) + r(-0.04f, 0.04f);
            float x = bendX + MathUtils.cos(a) * d, z = bendZ + MathUtils.sin(a) * d;
            blob(x, y, z, s, s * 0.85f, s, 0.11f, dark, light, 11, 8);
            if (fruit != null) {
                for (int k = 0; k < 2; k++) {
                    float fa = a + r(-0.6f, 0.6f), up = r(-0.1f, 0.65f), c = (float) Math.sqrt(1 - up * up);
                    blob(x + MathUtils.cos(fa) * s * c, y + up * s * 0.85f, z + MathUtils.sin(fa) * s * c,
                            0.07f, 0.07f, 0.07f, 0, fruit, tmpLight(fruit), 7, 5);
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            float a = MathUtils.PI2 * i / 3 + r(0, 1f), s = w * r(0.48f, 0.6f);
            blob(bendX + MathUtils.cos(a) * w * 0.4f, top + w * 0.68f, bendZ + MathUtils.sin(a) * w * 0.4f,
                    s, s * 0.8f, s, 0.11f, mix(dark, light, 0.45f), light, 10, 7);
        }
        return mb.end();
    }

    private static Color tmpLight(Color c) {
        return mix(c, Color.WHITE, 0.35f);
    }

    private static Color mix(Color a, Color c, float t) {
        return new Color(a).lerp(c, t);
    }

    /** Sapin : étages de branches tombantes au bord dentelé. */
    private Model pine(int seed) {
        begin(seed);
        Color dark = new Color(0x1C5A46FF), light = new Color(0x63B96CFF);
        tube(0, 0, 0, 0, 0.6f, 0, 0.16f, 0.12f, BARK_DARK, BARK);
        for (int i = 0; i < 4; i++) {
            float a = MathUtils.PI2 * i / 4 + 0.4f;
            tube(0, 0.14f, 0, MathUtils.cos(a) * 0.32f, 0, MathUtils.sin(a) * 0.32f, 0.09f, 0.03f, BARK, BARK_DARK);
        }
        int tiers = 5;
        for (int i = 0; i < tiers; i++) {
            float f = i / (float) (tiers - 1);
            float rad = MathUtils.lerp(0.74f, 0.27f, f), y = 0.42f + i * 0.33f;
            tier(y, rad, MathUtils.lerp(0.58f, 0.46f, f), 9, r(0, 1f), dark, mix(light, Color.WHITE, 0.12f * f));
        }
        for (int i = 0; i < 6; i++) { // pommes de pin
            float a = r(0, MathUtils.PI2), f = i / 6f, rad = MathUtils.lerp(0.58f, 0.3f, f);
            blob(MathUtils.cos(a) * rad, 0.47f + f * 1.2f, MathUtils.sin(a) * rad, 0.05f, 0.08f, 0.05f, 0, BARK_DARK, BARK, 6, 5);
        }
        return mb.end();
    }

    /** Un étage de sapin : pointes tombantes et creux, dessus clair au bout, dessous sombre. */
    private void tier(float y, float rad, float h, int points, float phase, Color dark, Color light) {
        int seg = points * 2;
        Vector3 top = new Vector3(0, y + h, 0), under = new Vector3(0, y + h * 0.25f, 0);
        Vector3[] rim = new Vector3[seg];
        for (int i = 0; i < seg; i++) {
            boolean tip = (i & 1) == 0;
            float a = MathUtils.PI2 * i / seg + phase, d = rad * (tip ? r(0.95f, 1.08f) : 0.74f);
            rim[i] = new Vector3(MathUtils.cos(a) * d, y + (tip ? -0.09f : 0.05f), MathUtils.sin(a) * d);
        }
        Color mid = mix(dark, light, 0.4f);
        for (int i = 0; i < seg; i++) {
            Vector3 p = rim[i], q = rim[(i + 1) % seg];
            face(top, p, q, mid, (i & 1) == 0 ? light : dark, (i & 1) == 0 ? dark : light, true);
            face(under, p, q, dark, dark, dark, false);
        }
    }

    private Model bush(int seed, boolean berries) {
        begin(seed);
        Color dark = new Color(0x2F7D3AFF), light = new Color(0x93D45AFF), berry = new Color(0xD93A5EFF);
        blob(0, 0.2f, 0, 0.3f, 0.26f, 0.28f, 0.1f, dark, light, 11, 8);
        for (int i = 0; i < 4; i++) {
            float a = MathUtils.PI2 * i / 4 + r(-0.3f, 0.3f), s = r(0.17f, 0.23f);
            float x = MathUtils.cos(a) * 0.26f, z = MathUtils.sin(a) * 0.24f;
            blob(x, 0.14f, z, s, s * 0.9f, s, 0.1f, dark, light, 9, 6);
            if (berries) blob(x * 1.3f, 0.27f, z * 1.3f, 0.045f, 0.045f, 0.045f, 0, berry, tmpLight(berry), 6, 4);
        }
        return mb.end();
    }

    private Model flowers(int seed, Color petal) {
        begin(seed);
        Color stem = new Color(0x3F8F3AFF), heart = new Color(0xF08A24FF);
        for (int i = 0; i < 5; i++) {
            float x = r(-0.32f, 0.32f), z = r(-0.32f, 0.32f), h = r(0.16f, 0.28f);
            tube(x, 0, z, x, h, z, 0.018f, 0.014f, stem, stem);
            for (int k = 0; k < 5; k++) {
                float a = MathUtils.PI2 * k / 5;
                blob(x + MathUtils.cos(a) * 0.055f, h, z + MathUtils.sin(a) * 0.055f, 0.042f, 0.018f, 0.042f, 0, petal, tmpLight(petal), 6, 4);
            }
            blob(x, h + 0.015f, z, 0.034f, 0.026f, 0.034f, 0, heart, heart, 6, 4);
        }
        return mb.end();
    }

    private Model mushrooms(int seed) {
        begin(seed);
        Color foot = new Color(0xF2E6CEFF), cap = new Color(0xC7683AFF), capTop = new Color(0xEFA25FFF);
        float[][] at = {{0, 0, 1.25f}, {0.27f, 0.05f, 0.85f}, {0.44f, -0.12f, 0.6f}, {0.12f, 0.3f, 0.5f}};
        for (float[] p : at) {
            float s = p[2];
            tube(p[0], 0, p[1], p[0], 0.17f * s, p[1], 0.055f * s, 0.045f * s, foot, foot);
            blob(p[0], 0.19f * s, p[1], 0.15f * s, 0.09f * s, 0.15f * s, 0.03f, cap, capTop, 10, 7);
            for (int i = 0; i < 4; i++) { // pastilles claires sur le chapeau
                float a = MathUtils.PI2 * i / 4 + r(0, 0.8f), d = (i == 0 ? 0.02f : 0.085f) * s;
                blob(p[0] + MathUtils.cos(a) * d, (i == 0 ? 0.278f : 0.262f) * s, p[1] + MathUtils.sin(a) * d,
                        0.026f * s, 0.012f * s, 0.026f * s, 0, foot, Color.WHITE, 6, 4);
            }
        }
        return mb.end();
    }

    private Model grassTuft(int seed) {
        begin(seed);
        Color dark = new Color(0x7CCB4EFF), light = new Color(0xE6FF9AFF);
        for (int i = 0; i < 11; i++) {
            float a = r(0, MathUtils.PI2), d = r(0, 0.2f), x = MathUtils.cos(a) * d, z = MathUtils.sin(a) * d;
            float h = r(0.16f, 0.32f), lean = r(0.05f, 0.14f);
            tube(x, 0, z, x + MathUtils.cos(a) * lean, h, z + MathUtils.sin(a) * lean, 0.028f, 0.004f, dark, light);
        }
        return mb.end();
    }

    // ------------------------------------------------------------------ formes de base

    /** Boule bosselée à dégradé vertical : la brique de tous les feuillages. */
    private void blob(float cx, float cy, float cz, float rx, float ry, float rz, float bump, Color low, Color high, int seg, int rings) {
        float p1 = r(0, 6f), p2 = r(0, 6f);
        Vector3 pos = new Vector3(), n = new Vector3();
        short[][] id = new short[rings + 1][seg + 1];
        b.ensureVertices((rings + 1) * (seg + 1));
        b.ensureTriangleIndices(rings * seg * 2);
        for (int j = 0; j <= rings; j++) {
            float v = MathUtils.PI * j / rings, y = MathUtils.cos(v), s = MathUtils.sin(v);
            for (int i = 0; i <= seg; i++) {
                float u = MathUtils.PI2 * (i % seg) / seg, x = MathUtils.cos(u) * s, z = MathUtils.sin(u) * s;
                float k = 1f + bump * s * (MathUtils.sin(u * 4 + p1) * MathUtils.sin(v * 5 + p2) + 0.5f * MathUtils.sin(u * 7 + p2));
                pos.set(cx + x * rx * k, cy + y * ry * k, cz + z * rz * k);
                n.set(x / rx, y / ry, z / rz).nor();
                float t = MathUtils.clamp(0.5f + 0.5f * y + (k - 1f) * 2.2f, 0f, 1f); // bosses claires, creux sombres
                id[j][i] = b.vertex(vi.set(pos, n, tmpC.set(low).lerp(high, t), null));
            }
        }
        for (int j = 0; j < rings; j++)
            for (int i = 0; i < seg; i++) {
                if (j > 0) b.triangle(id[j][i], id[j][i + 1], id[j + 1][i]);
                if (j < rings - 1) b.triangle(id[j][i + 1], id[j + 1][i + 1], id[j + 1][i]);
            }
    }

    /** Tronçon conique entre deux points (tronc, racine, branche, brin d'herbe). */
    private void tube(float x0, float y0, float z0, float x1, float y1, float z1, float r0, float r1, Color c0, Color c1) {
        int seg = 8;
        Vector3 axis = new Vector3(x1 - x0, y1 - y0, z1 - z0).nor();
        Vector3 u = new Vector3(Math.abs(axis.y) > 0.9f ? Vector3.X : Vector3.Y).crs(axis).nor();
        Vector3 w = new Vector3(axis).crs(u).nor(), n = new Vector3(), pos = new Vector3();
        short[] lo = new short[seg + 1], hi = new short[seg + 1];
        b.ensureVertices(2 * (seg + 1));
        b.ensureTriangleIndices(2 * seg);
        for (int i = 0; i <= seg; i++) {
            float a = MathUtils.PI2 * (i % seg) / seg;
            n.set(u).scl(MathUtils.cos(a)).mulAdd(w, MathUtils.sin(a));
            float shade = (i % 2 == 0) ? 1f : 0.86f; // stries de l'écorce
            pos.set(x0, y0, z0).mulAdd(n, r0);
            lo[i] = b.vertex(vi.set(pos, n, tmpC.set(c0).mul(shade, shade, shade, 1f), null));
            pos.set(x1, y1, z1).mulAdd(n, r1);
            hi[i] = b.vertex(vi.set(pos, n, tmpC.set(c1).mul(shade, shade, shade, 1f), null));
        }
        for (int i = 0; i < seg; i++) {
            b.triangle(lo[i], lo[i + 1], hi[i]);
            b.triangle(lo[i + 1], hi[i + 1], hi[i]);
        }
    }

    /** Facette plate, orientée vers le haut ou vers le bas. */
    private void face(Vector3 p, Vector3 q, Vector3 s, Color cp, Color cq, Color cs, boolean up) {
        Vector3 n = new Vector3(q).sub(p).crs(new Vector3(s).sub(p)).nor();
        boolean flip = (n.y > 0) != up;
        if (flip) n.scl(-1);
        b.ensureVertices(3);
        b.ensureTriangleIndices(1);
        short a = b.vertex(vi.set(p, n, cp, null)), c = b.vertex(vi.set(q, n, cq, null)), d = b.vertex(vi.set(s, n, cs, null));
        if (flip) b.triangle(a, d, c);
        else b.triangle(a, c, d);
    }

    @Override
    public void dispose() {
        for (Model[] set : new Model[][]{oak, apple, pine, birch, maple, blossom, small})
            for (Model m : set) m.dispose();
    }
}
