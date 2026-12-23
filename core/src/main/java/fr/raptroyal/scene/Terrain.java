package fr.raptroyal.scene;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;

import fr.raptroyal.game.GameMap;

/**
 * Maillage texturé du terrain, construit à partir des hauteurs de la carte : dessus des cases,
 * faces verticales (falaises, murs, berges), créneaux et franges d'herbe au bord des prés.
 * Les couleurs de sommets nuancent les textures (altitude, grandes taches, ombre au pied des murs).
 */
final class Terrain implements Disposable {
    /** Hauteur 3D d'un niveau de relief. */
    static final float LEVEL = 1.0f;
    /** Profondeurs sous le niveau de la case : fond profond, fond peu profond, surface de l'eau. */
    static final float WATER_D = 0.7f, SHALLOW_D = 0.24f, SURFACE_D = 0.1f;
    static final float WALL_H = 1.5f, INNER_H = 0.85f, MERLON = 0.32f;
    private static final int ROWS_PER_PART = 6; // limite de sommets par morceau de maillage
    private static final long ATTR = Usage.Position | Usage.Normal | Usage.ColorPacked | Usage.TextureCoordinates;

    private static final int GRASS = 0, PATH = 1, CLIFF = 2, STONE = 3, FLOOR = 4, PLANKS = 5, SAND = 6, FRINGE = 7, CARPET = 8;
    private static final String[] FILES = {"grass.jpg", "path.jpg", "cliff.jpg", "stone.jpg", "floor.jpg", "planks.jpg",
            "sand.jpg", "fringe.png", "carpet.jpg"};
    /** Répétitions de la texture par case. */
    private static final float[] SCALE = {1 / 4f, 1 / 4f, 1 / 3f, 1 / 2f, 1 / 3f, 1 / 3f, 1 / 4f, 1 / 3f, 1 / 2f};
    private static final int[][] EDGES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}}; // nord, est, sud, ouest

    private final Texture[] textures = new Texture[FILES.length];
    private final Material[] materials = new Material[FILES.length];

    // État pendant la construction
    private GameMap m;
    private ModelBuilder mb;
    private MeshPartBuilder b;
    private int current;
    private final Color tint = new Color(Color.WHITE);
    private final Vector3 u = new Vector3(), v = new Vector3(), n = new Vector3();
    private final MeshPartBuilder.VertexInfo[] vi = {new MeshPartBuilder.VertexInfo(), new MeshPartBuilder.VertexInfo(),
            new MeshPartBuilder.VertexInfo(), new MeshPartBuilder.VertexInfo()};

    Terrain() {
        for (int i = 0; i < FILES.length; i++) {
            Texture t = new Texture(Gdx.files.internal("textures/" + FILES[i]), true);
            t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
            t.setWrap(Texture.TextureWrap.Repeat, i == FRINGE ? Texture.TextureWrap.ClampToEdge : Texture.TextureWrap.Repeat);
            textures[i] = t;
            materials[i] = new Material("sol" + i, TextureAttribute.createDiffuse(t), IntAttribute.createCullFace(GL20.GL_NONE));
        }
        materials[FRINGE].set(FloatAttribute.createAlphaTest(0.45f));
    }

    private static float topOffset(byte t) {
        switch (t) {
            case GameMap.WALL: return WALL_H;
            case GameMap.WATER: return -WATER_D;
            case GameMap.SHALLOW: return -SHALLOW_D;
            default: return 0f;
        }
    }

    /** Hauteurs des 4 coins du dessus d'une case : NO, NE, SO, SE. */
    private static void corners(GameMap m, int x, int y, float[] out) {
        if (x < 0 || y < 0 || x >= GameMap.W || y >= GameMap.H) {
            out[0] = out[1] = out[2] = out[3] = -1.5f;
            return;
        }
        float off = m.inner[y * GameMap.W + x] ? INNER_H : topOffset(m.at(x, y));
        float h = m.height(x, y) * LEVEL + off, hi = h + LEVEL;
        out[0] = out[1] = out[2] = out[3] = h;
        switch (m.slopeDir[y * GameMap.W + x]) {
            case 1: out[1] = out[3] = hi; break;   // monte vers +x
            case 2: out[0] = out[2] = hi; break;   // monte vers -x
            case 3: out[2] = out[3] = hi; break;   // monte vers +y
            case 4: out[0] = out[1] = hi; break;   // monte vers -y
            default: break;
        }
    }

    private static boolean grassy(byte t) {
        return t == GameMap.GRASS || t == GameMap.TREE || t == GameMap.ORE;
    }

    private static int topTexture(byte t) {
        switch (t) {
            case GameMap.WALL: return STONE;
            case GameMap.WATER: case GameMap.SHALLOW: return SAND;
            case GameMap.FURNITURE: return FLOOR;
            case GameMap.FLOOR_RED: case GameMap.FLOOR_BLUE: case GameMap.GATE_RED: case GameMap.GATE_BLUE: return FLOOR;
            case GameMap.BRIDGE: return PLANKS;
            case GameMap.SLOPE: return PATH;
            default: return GRASS;
        }
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
    }

    /** Grandes taches douces, pour casser la répétition des textures. */
    private static float patches(float x, float y) {
        float gx = x / 5f, gy = y / 5f;
        int ix = (int) Math.floor(gx), iy = (int) Math.floor(gy);
        float fx = gx - ix, fy = gy - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        return MathUtils.lerp(MathUtils.lerp(hash(ix, iy), hash(ix + 1, iy), fx), MathUtils.lerp(hash(ix, iy + 1), hash(ix + 1, iy + 1), fx), fy);
    }

    /** Couleur d'un coin de case (cx, cy = croisement de la grille), à la hauteur h. */
    private Color cornerTint(int x, int y, int cx, int cy, float h, Color out) {
        byte t = m.at(x, y);
        if (t == GameMap.FURNITURE) t = x < GameMap.W / 2 ? GameMap.FLOOR_RED : GameMap.FLOOR_BLUE;
        float k = 0.9f + 0.16f * (patches(cx, cy) - 0.5f);
        switch (t) {
            case GameMap.FLOOR_RED: case GameMap.GATE_RED: out.set(0.98f, 0.8f, 0.7f, 1f); break;
            case GameMap.FLOOR_BLUE: case GameMap.GATE_BLUE: out.set(0.74f, 0.83f, 1f, 1f); break;
            case GameMap.WATER: {
                // Fond clair au contact des hauts-fonds, sombre au large : pas de marche visible
                boolean open = m.at(cx - 1, cy - 1) == t && m.at(cx, cy - 1) == t && m.at(cx - 1, cy) == t && m.at(cx, cy) == t;
                if (open) out.set(0.55f, 0.7f, 0.75f, 1f);
                else out.set(1f, 1f, 1f, 1f);
                return out.mul(k, k, k, 1f);
            }
            case GameMap.WALL: case GameMap.BRIDGE: case GameMap.SLOPE: case GameMap.SHALLOW: out.set(1f, 1f, 1f, 1f); break;
            default: {
                // Plus on monte, plus l'herbe est claire et dorée : les niveaux se lisent d'un coup d'œil
                float up = Math.min(2, m.height(x, y)) / 2f;
                out.set(0.88f + 0.2f * up, 0.97f + 0.08f * up, 0.9f - 0.12f * up, 1f);
            }
        }
        float[] c = new float[4];
        for (int dy = -1; dy <= 0; dy++)
            for (int dx = -1; dx <= 0; dx++) {
                corners(m, cx + dx, cy + dy, c);
                float at = c[(dy == -1 ? 2 : 0) + (dx == -1 ? 1 : 0)]; // coin de cette case qui touche (cx, cy)
                if (at > h + 0.3f) k = Math.min(k, 0.66f); // ombre au pied des murs et des falaises
            }
        return out.mul(k, k, k, 1f);
    }

    Model build(GameMap map) {
        m = map;
        mb = new ModelBuilder();
        mb.begin();
        for (int y0 = 0; y0 < GameMap.H; y0 += ROWS_PER_PART)
            for (current = 0; current < FILES.length; current++) {
                b = null;
                for (int y = y0; y < Math.min(GameMap.H, y0 + ROWS_PER_PART); y++)
                    for (int x = 0; x < GameMap.W; x++) tile(x, y);
            }
        Model out = mb.end();
        b = null;
        return out;
    }

    private void tile(int x, int y) {
        byte t = m.at(x, y);
        float[] c = new float[4], o = new float[4];
        corners(m, x, y, c);
        int top = topTexture(t);
        boolean stairs = m.stairs(x, y), inner = m.inner[y * GameMap.W + x];
        if (stairs) steps(x, y);
        else if (m.carpet[y * GameMap.W + x] && current == CARPET) carpet(x, y, c[0]);
        if (top == current && !stairs) {
            float s = SCALE[top];
            Color[] k = {new Color(), new Color(), new Color(), new Color()};
            cornerTint(x, y, x, y, c[0], k[0]);
            cornerTint(x, y, x + 1, y, c[1], k[1]);
            cornerTint(x, y, x + 1, y + 1, c[3], k[2]);
            cornerTint(x, y, x, y + 1, c[2], k[3]);
            quad(x, c[0], y, x * s, y * s, k[0], x + 1, c[1], y, (x + 1) * s, y * s, k[1],
                    x + 1, c[3], y + 1, (x + 1) * s, (y + 1) * s, k[2], x, c[2], y + 1, x * s, (y + 1) * s, k[3], 0, 1, 0);
        }
        if (inner && current == FLOOR) { // cloison : couronnement de pierre claire
            tint.set(0.93f, 0.9f, 0.96f, 1f);
            box(x, c[0], y, x + 1, c[0] + 0.07f, y + 1);
        }
        if (t == GameMap.WALL && !inner && current == STONE) {
            tint.set(1f, 1f, 1f, 1f);
            for (int k = 0; k < 4; k++) { // créneaux
                float mx = x + ((k & 1) == 0 ? 0.08f : 0.58f), mz = y + ((k & 2) == 0 ? 0.08f : 0.58f);
                box(mx, c[0], mz, mx + 0.34f, c[0] + MERLON, mz + 0.34f);
            }
        }
        int side = t == GameMap.WALL ? STONE : t == GameMap.BRIDGE ? PLANKS : top == FLOOR || stairs ? STONE : top == SAND ? SAND : CLIFF;
        for (int e = 0; e < 4; e++) {
            int nx = x + EDGES[e][0], ny = y + EDGES[e][1];
            corners(m, nx, ny, o);
            float a1, a2, b1, b2, x1, z1, x2, z2;
            switch (e) {
                case 0: a1 = c[0]; a2 = c[1]; b1 = o[2]; b2 = o[3]; x1 = x; z1 = y; x2 = x + 1; z2 = y; break;
                case 1: a1 = c[1]; a2 = c[3]; b1 = o[0]; b2 = o[2]; x1 = x + 1; z1 = y; x2 = x + 1; z2 = y + 1; break;
                case 2: a1 = c[2]; a2 = c[3]; b1 = o[0]; b2 = o[1]; x1 = x; z1 = y + 1; x2 = x + 1; z2 = y + 1; break;
                default: a1 = c[0]; a2 = c[2]; b1 = o[1]; b2 = o[3]; x1 = x; z1 = y; x2 = x; z2 = y + 1; break;
            }
            boolean drop = a1 - b1 > 0.001f || a2 - b2 > 0.001f;
            if (drop && side == current) {
                float bot1 = Math.min(a1, b1), bot2 = Math.min(a2, b2), s = SCALE[side];
                Color hi = new Color(1f, 1f, 1f, 1f), lo = side == SAND ? new Color(0.95f, 0.95f, 0.95f, 1f) : new Color(0.62f, 0.6f, 0.66f, 1f); // plus sombre en bas
                float w1 = (x1 + z1) * s, w2 = (x2 + z2) * s;
                quad(x1, a1, z1, w1, -a1 * s, hi, x2, a2, z2, w2, -a2 * s, hi, x2, bot2, z2, w2, -bot2 * s, lo,
                        x1, bot1, z1, w1, -bot1 * s, lo, EDGES[e][0], 0, EDGES[e][1]);
            }
            if (current == FRINGE && grassy(t)) fringe(x, y, nx, ny, e, c, a1, a2, b1, b2, x1, z1, x2, z2);
        }
    }

    /** Escalier : cinq marches de pierre, avec tapis dans le prolongement de l'allée d'honneur. */
    private void steps(int x, int y) {
        int d = m.slopeDir[y * GameMap.W + x], count = 5;
        boolean rug = (d <= 2) && (m.carpet[y * GameMap.W + x - 1] || m.carpet[y * GameMap.W + x + 1]);
        if (current != STONE && !(rug && current == CARPET)) return;
        float base = m.height(x, y) * LEVEL;
        for (int i = 0; i < count; i++) {
            float a = i / (float) count, e = (i + 1) / (float) count, top = base + LEVEL * (i + 0.8f) / count;
            float x0 = x, x1 = x + 1, z0 = y, z1 = y + 1;
            if (d == 1) { x0 = x + a; x1 = x + e; }
            else if (d == 2) { x0 = x + 1 - e; x1 = x + 1 - a; }
            else if (d == 3) { z0 = y + a; z1 = y + e; }
            else { z0 = y + 1 - e; z1 = y + 1 - a; }
            float k = 0.88f + 0.05f * i;
            if (current == STONE) {
                tint.set(k, k, k, 1f);
                box(x0, base - 0.02f, z0, x1, top, z1);
            } else {
                rugTint(x);
                box(x0 - 0.012f, top - LEVEL / count, z0, x1 + 0.012f, top + 0.015f, z1);
            }
        }
    }

    private void rugTint(int x) {
        if (x < GameMap.W / 2) tint.set(0.95f, 0.26f, 0.24f, 1f);
        else tint.set(0.26f, 0.5f, 1f, 1f);
    }

    private void carpet(int x, int y, float h) {
        rugTint(x);
        box(x, h, y, x + 1, h + 0.015f, y + 1);
        for (int e = 0; e < 4; e++) { // galon doré sur les bords libres
            int nx = x + EDGES[e][0], ny = y + EDGES[e][1];
            if (m.carpet[ny * GameMap.W + nx] || m.stairs(nx, ny)) continue;
            tint.set(1f, 0.82f, 0.3f, 1f);
            float in = 0.09f, x0 = e == 1 ? x + 1 - in : x, x1 = e == 3 ? x + in : x + 1, z0 = e == 2 ? y + 1 - in : y, z1 = e == 0 ? y + in : y + 1;
            box(x0, h, z0, x1, h + 0.024f, z1);
        }
    }

    /** Herbe qui retombe sur une falaise ou une berge, ou qui déborde sur un chemin voisin. */
    private void fringe(int x, int y, int nx, int ny, int e, float[] c, float a1, float a2, float b1, float b2,
                        float x1, float z1, float x2, float z2) {
        if (nx < 0 || ny < 0 || nx >= GameMap.W || ny >= GameMap.H || grassy(m.at(nx, ny)) && a1 - b1 < 0.05f) return;
        byte nt = m.at(nx, ny);
        if (nt == GameMap.WALL) return;
        float ox = EDGES[e][0], oz = EDGES[e][1], s = SCALE[FRINGE], w1 = (x1 + z1) * s, w2 = (x2 + z2) * s;
        Color k1 = cornerTint(x, y, (int) x1, (int) z1, c[0], new Color()), k2 = cornerTint(x, y, (int) x2, (int) z2, c[0], new Color());
        if (a1 - b1 > 0.05f || a2 - b2 > 0.05f) {
            float len = isWater(nt) ? 0.2f : 0.36f, out = 0.05f;
            if (a1 - b1 < -0.05f || a2 - b2 < -0.05f) return;
            quad(x1, a1 + 0.012f, z1, w1, 0, k1, x2, a2 + 0.012f, z2, w2, 0, k2,
                    x2 + ox * out, a2 - len, z2 + oz * out, w2, 1, k2, x1 + ox * out, a1 - len, z1 + oz * out, w1, 1, k1, ox, 0.4f, oz);
        } else if (nt == GameMap.SLOPE && Math.abs(a1 - b1) < 0.01f && Math.abs(a2 - b2) < 0.01f) {
            float d = 0.3f, rise = m.slopeDir[ny * GameMap.W + nx] == 0 ? 0 : (Math.abs(b1 - m.height(nx, ny) * LEVEL) < 0.01f ? d : -d);
            float up = 0.02f;
            quad(x1, a1 + up, z1, w1, 0, k1, x2, a2 + up, z2, w2, 0, k2,
                    x2 + ox * d, a2 + up + rise * LEVEL, z2 + oz * d, w2, 1, k2, x1 + ox * d, a1 + up + rise * LEVEL, z1 + oz * d, w1, 1, k1, 0, 1, 0);
        }
    }

    static boolean isWater(byte t) {
        return t == GameMap.WATER || t == GameMap.SHALLOW;
    }

    /** Pavé (5 faces visibles) dont la texture suit les coordonnées du monde. */
    private void box(float x0, float y0, float z0, float x1, float y1, float z1) {
        float s = SCALE[current];
        Color k = tint;
        quad(x0, y1, z0, x0 * s, z0 * s, k, x1, y1, z0, x1 * s, z0 * s, k, x1, y1, z1, x1 * s, z1 * s, k, x0, y1, z1, x0 * s, z1 * s, k, 0, 1, 0);
        side(x0, z1, x1, z1, y0, y1, 0, 1);
        side(x0, z0, x1, z0, y0, y1, 0, -1);
        side(x1, z0, x1, z1, y0, y1, 1, 0);
        side(x0, z0, x0, z1, y0, y1, -1, 0);
    }

    private void side(float x0, float z0, float x1, float z1, float lo, float hi, float ox, float oz) {
        float s = SCALE[current], w0 = (x0 + z0) * s, w1 = (x1 + z1) * s;
        quad(x0, hi, z0, w0, -hi * s, tint, x1, hi, z1, w1, -hi * s, tint, x1, lo, z1, w1, -lo * s, tint, x0, lo, z0, w0, -lo * s, tint, ox, 0, oz);
    }

    /** Quadrilatère texturé ; la normale est orientée du côté (ox, oy, oz). */
    private void quad(float x0, float y0, float z0, float u0, float v0, Color c0, float x1, float y1, float z1, float u1, float v1, Color c1,
                      float x2, float y2, float z2, float u2, float v2, Color c2, float x3, float y3, float z3, float u3, float v3, Color c3,
                      float ox, float oy, float oz) {
        if (b == null) b = mb.part("sol", GL20.GL_TRIANGLES, ATTR, materials[current]); // pas de morceau vide
        // Produit des diagonales : reste valable quand la face est un triangle (côté d'une pente)
        u.set(x2 - x0, y2 - y0, z2 - z0);
        v.set(x3 - x1, y3 - y1, z3 - z1);
        n.set(u).crs(v).nor();
        if (n.x * ox + n.y * oy + n.z * oz < 0) n.scl(-1);
        vi[0].setPos(x0, y0, z0).setNor(n).setCol(c0).setUV(u0, v0);
        vi[1].setPos(x1, y1, z1).setNor(n).setCol(c1).setUV(u1, v1);
        vi[2].setPos(x2, y2, z2).setNor(n).setCol(c2).setUV(u2, v2);
        vi[3].setPos(x3, y3, z3).setNor(n).setCol(c3).setUV(u3, v3);
        b.rect(vi[0], vi[1], vi[2], vi[3]);
    }

    @Override
    public void dispose() {
        for (Texture t : textures) t.dispose();
    }
}
