package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector3;

import fr.raptroyal.game.GameMap;

/**
 * Maillage du terrain construit à partir des hauteurs de la carte : dessus des cases (plats ou
 * inclinés pour les pentes) + faces verticales (falaises, murs, berges).
 */
final class Terrain {
    /** Hauteur 3D d'un niveau de relief. */
    static final float LEVEL = 1.0f;
    static final float WALL_H = 1.35f, WATER_D = 0.35f, SHALLOW_D = 0.14f;
    static final int ROWS_PER_PART = 6; // limite de sommets par morceau de maillage

    private Terrain() {}

    /** Décalage vertical du dessus d'une case par rapport à son niveau. */
    static float topOffset(byte t) {
        switch (t) {
            case GameMap.WALL: return WALL_H;
            case GameMap.WATER: return -WATER_D;
            case GameMap.SHALLOW: return -SHALLOW_D;
            default: return 0f;
        }
    }

    /** Hauteurs des 4 coins du dessus d'une case : NO, NE, SO, SE. */
    static void corners(GameMap m, int x, int y, float[] out) {
        if (x < 0 || y < 0 || x >= GameMap.W || y >= GameMap.H) {
            out[0] = out[1] = out[2] = out[3] = -1.5f;
            return;
        }
        float h = m.height(x, y) * LEVEL + topOffset(m.at(x, y));
        float hi = h + LEVEL;
        out[0] = out[1] = out[2] = out[3] = h;
        switch (m.slopeDir[y * GameMap.W + x]) {
            case 1: out[1] = out[3] = hi; break;   // monte vers +x
            case 2: out[0] = out[2] = hi; break;   // monte vers -x
            case 3: out[2] = out[3] = hi; break;   // monte vers +y
            case 4: out[0] = out[1] = hi; break;   // monte vers -y
            default: break;
        }
    }

    static Color topColor(GameMap m, int x, int y) {
        byte t = m.at(x, y);
        boolean odd = ((x + y) & 1) == 0;
        int noise = ((x * 73856093) ^ (y * 19349663)) & 7;
        switch (t) {
            case GameMap.WALL: return new Color(0x9A97A6FF);
            case GameMap.WATER: return new Color(0x2F78C4FF);
            case GameMap.SHALLOW: return new Color(0x5BA3D9FF);
            case GameMap.FLOOR_RED: return new Color(odd ? 0xB08F80FF : 0xA88676FF);
            case GameMap.FLOOR_BLUE: return new Color(odd ? 0x8494B0FF : 0x7C8CA8FF);
            case GameMap.GATE_RED: return new Color(0xA88676FF);
            case GameMap.GATE_BLUE: return new Color(0x7C8CA8FF);
            case GameMap.BRIDGE: return new Color(0xA0703FFF);
            case GameMap.SLOPE: return new Color(0x8FA35AFF);
            default: {
                Color c = new Color(odd ? 0x62AB47FF : 0x5BA342FF);
                // Plus on monte, plus l'herbe est claire et jaunie : les niveaux se lisent d'un coup d'œil
                float k = 1f + (noise - 3.5f) * 0.012f + m.height(x, y) * 0.09f;
                c.r += m.height(x, y) * 0.05f;
                return c.mul(k, k, k, 1f);
            }
        }
    }

    static Color sideColor(GameMap m, int x, int y) {
        byte t = m.at(x, y);
        switch (t) {
            case GameMap.WALL: return new Color(0x6E6A78FF);
            case GameMap.BRIDGE: return new Color(0x7A5230FF);
            case GameMap.FLOOR_RED: case GameMap.FLOOR_BLUE: case GameMap.GATE_RED: case GameMap.GATE_BLUE:
                return new Color(0x7F7A70FF);
            default: return new Color(0x7A6248FF);
        }
    }

    static Model build(GameMap m) {
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        Material mat = new Material("terrain", IntAttribute.createCullFace(GL20.GL_NONE));
        float[] c = new float[4], n = new float[4];
        int[][] edges = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}}; // nord, est, sud, ouest
        for (int y0 = 0; y0 < GameMap.H; y0 += ROWS_PER_PART) {
            MeshPartBuilder b = mb.part("t" + y0, GL20.GL_TRIANGLES, Models.ATTR, mat);
            for (int y = y0; y < Math.min(GameMap.H, y0 + ROWS_PER_PART); y++)
                for (int x = 0; x < GameMap.W; x++) {
                    corners(m, x, y, c);
                    b.setColor(topColor(m, x, y));
                    // dessus : NO(x,y) NE(x+1,y) SE(x+1,y+1) SO(x,y+1)
                    quad(b, x, c[0], y, x + 1, c[1], y, x + 1, c[3], y + 1, x, c[2], y + 1, 0, 1, 0);
                    b.setColor(sideColor(m, x, y));
                    for (int e = 0; e < 4; e++) {
                        int nx = x + edges[e][0], ny = y + edges[e][1];
                        corners(m, nx, ny, n);
                        float a1, a2, b1, b2, ex1, ez1, ex2, ez2;
                        switch (e) {
                            case 0: a1 = c[0]; a2 = c[1]; b1 = n[2]; b2 = n[3]; ex1 = x; ez1 = y; ex2 = x + 1; ez2 = y; break;
                            case 1: a1 = c[1]; a2 = c[3]; b1 = n[0]; b2 = n[2]; ex1 = x + 1; ez1 = y; ex2 = x + 1; ez2 = y + 1; break;
                            case 2: a1 = c[2]; a2 = c[3]; b1 = n[0]; b2 = n[1]; ex1 = x; ez1 = y + 1; ex2 = x + 1; ez2 = y + 1; break;
                            default: a1 = c[0]; a2 = c[2]; b1 = n[1]; b2 = n[3]; ex1 = x; ez1 = y; ex2 = x; ez2 = y + 1; break;
                        }
                        if (a1 - b1 < 0.001f && a2 - b2 < 0.001f) continue;
                        float bot1 = Math.min(a1, b1), bot2 = Math.min(a2, b2);
                        quad(b, ex1, a1, ez1, ex2, a2, ez2, ex2, bot2, ez2, ex1, bot1, ez1,
                                edges[e][0], 0, edges[e][1]);
                    }
                }
        }
        return mb.end();
    }

    private static final Vector3 U = new Vector3(), V = new Vector3(), N = new Vector3();

    /** Quadrilatère p0 p1 p2 p3 ; la normale est orientée du côté (ox, oy, oz). */
    private static void quad(MeshPartBuilder b, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float ox, float oy, float oz) {
        U.set(x1 - x0, y1 - y0, z1 - z0);
        V.set(x2 - x0, y2 - y0, z2 - z0);
        N.set(U).crs(V).nor();
        if (N.x * ox + N.y * oy + N.z * oz < 0) N.scl(-1);
        b.rect(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, N.x, N.y, N.z);
    }
}
