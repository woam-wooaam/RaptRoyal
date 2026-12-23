package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

import java.util.Random;

import fr.raptroyal.game.GameMap;

/**
 * Portes des châteaux, une forme par état : cinq stades d'usure (planches fendues, cassées puis
 * arrachées), deux niveaux de renfort (ferrures, puis blindage à pointes) et trois étapes de
 * reconstruction. La porte est dans le plan Z, épaisse selon X.
 */
final class GateModels implements Disposable {
    static final int DAMAGE = 5, REINFORCED = 2, REBUILD = 3, STATES = DAMAGE + REINFORCED + REBUILD, VARIANTS = 2;
    private static final int BOARDS = 5;
    private static final float H = 1.5f;
    private static final Color[] WOOD = {new Color(0xA06A38FF), new Color(0x8D5A2BFF), new Color(0x96622FFF), new Color(0x84522AFF), new Color(0xA8713FFF)};
    private static final Color INSIDE = new Color(0xDDB27AFF), CRACK = new Color(0x2E1B10FF), IRON = new Color(0x4A4A52FF),
            STEEL = new Color(0xB4BECBFF), STEEL_DARK = new Color(0x74808FFF), GOLD = new Color(0xFFC94AFF);

    private final Model[][] models = new Model[STATES][VARIANTS];
    private final ModelBuilder mb = new ModelBuilder();
    private final Matrix4 m = new Matrix4();
    private MeshPartBuilder b;

    GateModels() {
        for (int v = 0; v < VARIANTS; v++) {
            for (int s = 0; s < DAMAGE; s++) models[s][v] = damaged(s, v);
            for (int r = 1; r <= REINFORCED; r++) models[DAMAGE + r - 1][v] = reinforced(r);
            for (int k = 0; k < REBUILD; k++) models[DAMAGE + REINFORCED + k][v] = rebuilding(k, v);
        }
    }

    /** État visuel de la porte, ou -1 si elle est en ruine et que rien n'est encore reconstruit. */
    static int state(GameMap map, int team) {
        float f = map.gateHp[team] / (float) GameMap.GATE_MAX_HP;
        if (map.gateBroken[team]) return f < 0.12f ? -1 : DAMAGE + REINFORCED + Math.min(REBUILD - 1, (int) (f * REBUILD));
        int r = map.gateReinforcement(team);
        if (r > 0) return DAMAGE + r - 1;
        return f > 0.85f ? 0 : f > 0.65f ? 1 : f > 0.42f ? 2 : f > 0.2f ? 3 : 4;
    }

    Model get(int state, int variant) {
        return models[state][variant % VARIANTS];
    }

    private void begin() {
        mb.begin();
        b = mb.part("porte", GL20.GL_TRIANGLES, Models.ATTR, new Material("porte"));
    }

    /** Pavé centré, incliné de tilt degrés dans le plan de la porte et de lean degrés vers l'avant. */
    private void box(Color c, float x, float y, float z, float w, float h, float d, float tilt, float lean) {
        m.setToTranslation(x, y, z).rotate(1, 0, 0, tilt).rotate(0, 0, 1, lean);
        b.setVertexTransform(m);
        b.setColor(c);
        BoxShapeBuilder.build(b, w, h, d);
    }

    private void box(Color c, float x, float y, float z, float w, float h, float d) {
        box(c, x, y, z, w, h, d, 0, 0);
    }

    private static float boardZ(int i) {
        return (i + 0.5f) / BOARDS - 0.5f;
    }

    /** Pointes de bois clair au bout d'une planche cassée. */
    private void splinters(float y, float z, int dir, Random r) {
        for (int k = -1; k <= 1; k++) {
            float h = 0.12f + r.nextFloat() * 0.16f;
            m.setToTranslation(0, y + dir * h * 0.45f, z + k * 0.055f);
            if (dir < 0) m.rotate(1, 0, 0, 180);
            b.setVertexTransform(m);
            b.setColor(INSIDE);
            ConeShapeBuilder.build(b, 0.2f, h, 0.075f, 5);
        }
    }

    private void crack(float y, float z, Random r) {
        for (int side = -1; side <= 1; side += 2) {
            float cy = y, cz = z;
            for (int k = 0; k < 4; k++) {
                float tilt = (k % 2 == 0 ? 28 : -32) + r.nextFloat() * 12;
                box(CRACK, side * 0.153f, cy, cz, 0.012f, 0.17f, 0.028f, tilt, 0);
                cy -= 0.14f;
                cz += (k % 2 == 0 ? 0.025f : -0.025f);
            }
        }
    }

    private Model damaged(int stage, int variant) {
        begin();
        Random r = new Random(100 + variant * 17L);
        // Sort de chaque planche : 0 entière, 1 fendue, 2 cassée en haut, 3 trouée au milieu, 4 arrachée
        int[][] fate = {{0, 0, 0, 0, 0}, {1, 0, 1, 0, 1}, {1, 2, 1, 2, 1}, {2, 4, 1, 4, 2}, {4, 2, 4, 4, 2}};
        for (int i = 0; i < BOARDS; i++) {
            int slot = variant == 0 ? i : BOARDS - 1 - i;
            float z = boardZ(i), w = 0.185f, tilt = stage >= 2 ? (r.nextFloat() - 0.5f) * 3f * stage : 0;
            Color c = WOOD[(i + variant * 2) % WOOD.length];
            switch (fate[stage][slot]) {
                case 0:
                    box(c, 0, H / 2, z, 0.3f, H, w);
                    break;
                case 1:
                {
                    // Haut éclaté et planche déjetée : l'usure se voit aussi d'en haut
                    float h = H - 0.1f - 0.09f * stage - r.nextFloat() * 0.1f, lean = (i % 2 == 0 ? 1 : -1) * 3.5f * stage;
                    box(c, 0, h / 2, z, 0.3f, h, w, tilt * 0.4f, lean);
                    float ox = -(float) Math.sin(Math.toRadians(lean)) * h / 2;
                    box(INSIDE, ox + 0.04f, h + 0.01f, z, 0.17f, 0.05f, w * 0.7f, 0, lean);
                    box(CRACK, ox - 0.07f, h + 0.012f, z + 0.02f, 0.1f, 0.05f, 0.04f, 0, lean);
                    crack(1.15f - r.nextFloat() * 0.3f, z, r);
                    break;
                }
                case 2: {
                    float h = 0.75f + r.nextFloat() * 0.25f - stage * 0.06f;
                    box(c, 0, h / 2, z, 0.3f, h, w, tilt, 0);
                    splinters(h, z, 1, r);
                    break;
                }
                case 3:
                    box(c, 0, 0.25f, z, 0.3f, 0.5f, w);
                    splinters(0.5f, z, 1, r);
                    box(c, 0, 1.3f, z, 0.3f, 0.4f, w, tilt, 0);
                    splinters(1.1f, z, -1, r);
                    break;
                default:
                    box(c, 0, 0.09f, z, 0.3f, 0.18f, w);
                    splinters(0.18f, z, 1, r);
                    break;
            }
        }
        float sag = new float[]{0, 0, 2, -7, 13}[stage] * (variant == 0 ? 1 : -1);
        box(IRON, 0, 0.4f, 0, 0.37f, 0.11f, stage == 4 ? 0.7f : 1f, sag * 0.4f, 0);
        if (stage < 4) box(IRON, 0, stage == 0 ? 1.15f : 0.86f, 0, 0.36f, 0.11f, 1f, sag, 0);
        else box(IRON, 0.08f, 0.85f, 0.12f, 0.12f, 0.1f, 0.62f, 34 * (variant == 0 ? 1 : -1), 0);
        if (stage == 0) studs(0.19f, GOLD, 0.06f);
        for (int k = 0; k < stage * 2; k++) { // éclats de bois au pied de la porte
            float side = k % 2 == 0 ? 1 : -1;
            m.setToTranslation(side * (0.32f + r.nextFloat() * 0.3f), 0.04f, r.nextFloat() - 0.5f).rotate(0, 1, 0, r.nextInt(180));
            b.setVertexTransform(m);
            b.setColor(k % 3 == 0 ? INSIDE : WOOD[k % WOOD.length]);
            BoxShapeBuilder.build(b, 0.09f, 0.06f, 0.16f + r.nextFloat() * 0.24f);
        }
        return mb.end();
    }

    private void studs(float x, Color c, float s) {
        for (int side = -1; side <= 1; side += 2)
            for (int i = 0; i < BOARDS; i++)
                for (int k = 0; k < 2; k++) {
                    m.setToTranslation(side * x, k == 0 ? 0.4f : 1.15f, boardZ(i));
                    b.setVertexTransform(m);
                    b.setColor(c);
                    SphereShapeBuilder.build(b, s, s, s, 6, 4);
                }
    }

    private Model reinforced(int level) {
        begin();
        for (int i = 0; i < BOARDS; i++) box(WOOD[i], 0, H / 2, boardZ(i), 0.3f, H, 0.185f);
        float x = 0.17f;
        for (int s = -1; s <= 1; s += 2) {
            if (level == 1) { // ferrures : larges bandes et croisillon
                for (float y : new float[]{0.22f, 0.76f, 1.3f}) box(STEEL, s * x, y, 0, 0.06f, 0.17f, 1f);
                box(STEEL_DARK, s * x, 0.76f, 0, 0.045f, 1.3f, 0.12f, 38, 0);
                box(STEEL_DARK, s * x, 0.76f, 0, 0.045f, 1.3f, 0.12f, -38, 0);
            } else { // blindage : plaques rivetées et pointes
                box(STEEL_DARK, s * x, H / 2, 0, 0.06f, H, 1f);
                for (int i = -1; i <= 1; i += 2)
                    for (int k = -1; k <= 1; k += 2) box(STEEL, s * (x + 0.035f), H / 2 + k * 0.36f, i * 0.245f, 0.05f, 0.64f, 0.43f);
                for (int i = -1; i <= 1; i += 2)
                    for (int k = -1; k <= 1; k += 2) {
                        m.setToTranslation(s * (x + 0.17f), H / 2 + k * 0.36f, i * 0.245f).rotate(0, 0, 1, -90 * s);
                        b.setVertexTransform(m);
                        b.setColor(GOLD);
                        ConeShapeBuilder.build(b, 0.2f, 0.26f, 0.2f, 8);
                    }
            }
        }
        if (level == 1) studs(0.215f, GOLD, 0.08f);
        // Traverse supérieure : le renfort se voit aussi d'en haut
        if (level == 1) {
            for (int i = -1; i <= 1; i++) { // étriers d'acier à cheval sur les planches
                box(STEEL, 0, H + 0.03f, i * 0.34f, 0.46f, 0.09f, 0.15f);
                m.setToTranslation(0, H + 0.09f, i * 0.34f);
                b.setVertexTransform(m);
                b.setColor(GOLD);
                SphereShapeBuilder.build(b, 0.13f, 0.09f, 0.13f, 8, 5);
            }
        } else box(STEEL, 0, H + 0.04f, 0, 0.44f, 0.1f, 1f);
        if (level == 2)
            for (int i = 0; i < 3; i++) {
                m.setToTranslation(0, H + 0.21f, (i - 1) * 0.33f);
                b.setVertexTransform(m);
                b.setColor(GOLD);
                ConeShapeBuilder.build(b, 0.17f, 0.26f, 0.17f, 8);
            }
        return mb.end();
    }

    /** Chantier : les planches remontent peu à peu, mais on passe encore. */
    private Model rebuilding(int step, int variant) {
        begin();
        float h = 0.16f + step * 0.2f;
        for (int i = 0; i < BOARDS; i++) {
            float hh = h * (0.8f + 0.4f * ((i * 3 + variant * 2) % 5) / 4f);
            box(WOOD[(i + variant) % WOOD.length], 0, hh / 2, boardZ(i), 0.28f, hh, 0.185f);
        }
        if (step > 0) box(IRON, 0, 0.17f, 0, 0.35f, 0.08f, 1f);
        box(INSIDE, 0.4f, 0.05f, 0.1f, 0.12f, 0.07f, 0.8f);
        box(WOOD[1], 0.52f, 0.05f, -0.05f, 0.11f, 0.07f, 0.7f);
        return mb.end();
    }

    @Override
    public void dispose() {
        for (Model[] s : models) for (Model x : s) x.dispose();
    }
}
