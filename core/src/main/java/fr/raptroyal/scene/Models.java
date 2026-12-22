package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

/**
 * Modèles construits en code : le Roi Patate (création originale du jeu), le mobilier des
 * châteaux et les formes utilitaires (ombres, anneaux, balises, zones d'attaque, effets).
 * Unité : 1 = une case. Les modèles regardent vers +Z.
 */
final class Models implements Disposable {
    static final long ATTR = Usage.Position | Usage.Normal | Usage.ColorPacked;
    static final Color[] TEAM = {new Color(0xE8453CFF), new Color(0x3D7FE6FF)};
    static final Color[] TEAM_DARK = {new Color(0x8E2323FF), new Color(0x23468EFF)};
    static final Color GOLD = new Color(0xFFC94AFF), WOOD = new Color(0x8D5A2BFF), DARK = new Color(0x222222FF),
            WHITE = new Color(0xFFFFFFFF), POTATO = new Color(0xD2A86AFF), POTATO_SPOT = new Color(0xA9824AFF);

    final Model[] king = new Model[2];
    final Model[] standRing = new Model[2];
    final Model shadow, ring, beam, line, sector, slash, cube, disc, fireball, heal, blast, gateWood, rubble, throne,
            pedestal, armorPlate, rail;

    private final ModelBuilder mb = new ModelBuilder();
    private final Matrix4 m = new Matrix4();

    Models() {
        for (int t = 0; t < 2; t++) {
            king[t] = potatoKing(t);
            standRing[t] = single(TEAM[t], b -> CylinderShapeBuilder.build(b, 0.95f, 0.08f, 0.95f, 24));
        }
        shadow = blended(new Color(0, 0, 0, 1), 0.3f, b -> CylinderShapeBuilder.build(b, 0.75f, 0.01f, 0.75f, 18));
        ring = blended(WHITE, 1f, b -> ringShape(b, 0.42f, 0.52f, 0, 360, 28));
        beam = blended(WHITE, 0.28f, b -> {
            at(b, 0, 4f, 0);
            CylinderShapeBuilder.build(b, 0.7f, 8f, 0.7f, 16);
        });
        line = blended(WHITE, 0.5f, b -> flatRect(b, -0.09f, 0, 0.09f, 1f));
        sector = blended(WHITE, 0.5f, b -> ringShape(b, 0.15f, 1f, -45, 45, 12));
        slash = blended(WHITE, 0.9f, b -> ringShape(b, 0.55f, 0.95f, -70, 70, 16));
        cube = single(WHITE, b -> BoxShapeBuilder.build(b, 1f, 1f, 1f));
        disc = single(WHITE, b -> CylinderShapeBuilder.build(b, 1f, 0.02f, 1f, 12));
        fireball = emissive(new Color(0xFF7A1AFF), b -> SphereShapeBuilder.build(b, 0.42f, 0.42f, 0.42f, 10, 8));
        heal = emissive(new Color(0x69F0AEFF), b -> SphereShapeBuilder.build(b, 0.32f, 0.32f, 0.32f, 10, 8));
        blast = blended(new Color(0xFF9A2AFF), 0.55f, b -> SphereShapeBuilder.build(b, 1f, 1f, 1f, 16, 12));
        gateWood = gate();
        rubble = rubbleModel();
        throne = throneModel();
        pedestal = single(new Color(0x9C8C7AFF), b -> {
            at(b, 0, 0.12f, 0);
            CylinderShapeBuilder.build(b, 0.85f, 0.24f, 0.85f, 18);
        });
        armorPlate = single(new Color(0xCFD8DCFF), b -> BoxShapeBuilder.build(b, 0.2f, 0.26f, 0.08f));
        rail = single(WOOD, b -> {
            at(b, 0, 0.3f, 0);
            BoxShapeBuilder.build(b, 1f, 0.08f, 0.08f);
            at(b, -0.4f, 0.15f, 0);
            BoxShapeBuilder.build(b, 0.08f, 0.3f, 0.08f);
            at(b, 0.4f, 0.15f, 0);
            BoxShapeBuilder.build(b, 0.08f, 0.3f, 0.08f);
        });
    }

    interface Shape {
        void build(MeshPartBuilder b);
    }

    private Model single(Color c, Shape s) {
        mb.begin();
        MeshPartBuilder b = mb.part("p", GL20.GL_TRIANGLES, ATTR, new Material("p"));
        b.setColor(c);
        s.build(b);
        return mb.end();
    }

    private Model blended(Color c, float opacity, Shape s) {
        mb.begin();
        MeshPartBuilder b = mb.part("p", GL20.GL_TRIANGLES, ATTR, new Material("p", new BlendingAttribute(opacity),
                IntAttribute.createCullFace(GL20.GL_NONE)));
        b.setColor(c);
        s.build(b);
        return mb.end();
    }

    private Model emissive(Color c, Shape s) {
        mb.begin();
        MeshPartBuilder b = mb.part("p", GL20.GL_TRIANGLES, ATTR, new Material("p", ColorAttribute.createEmissive(c)));
        b.setColor(c);
        s.build(b);
        return mb.end();
    }

    private void at(MeshPartBuilder b, float x, float y, float z) {
        m.setToTranslation(x, y, z);
        b.setVertexTransform(m);
    }

    /** Rectangle plat au sol, de z0 à z1 (vers l'avant). */
    private static void flatRect(MeshPartBuilder b, float x0, float z0, float x1, float z1) {
        b.rect(x0, 0, z0, x0, 0, z1, x1, 0, z1, x1, 0, z0, 0, 1, 0);
    }

    /** Anneau (ou portion d'anneau) plat au sol, angles en degrés autour de +Z. */
    private static void ringShape(MeshPartBuilder b, float r0, float r1, float a0, float a1, int seg) {
        for (int i = 0; i < seg; i++) {
            float u = MathUtils.degreesToRadians * (a0 + (a1 - a0) * i / seg);
            float v = MathUtils.degreesToRadians * (a0 + (a1 - a0) * (i + 1) / seg);
            float su = MathUtils.sin(u), cu = MathUtils.cos(u), sv = MathUtils.sin(v), cv = MathUtils.cos(v);
            b.rect(su * r0, 0, cu * r0, su * r1, 0, cu * r1, sv * r1, 0, cv * r1, sv * r0, 0, cv * r0, 0, 1, 0);
        }
    }

    /** Le Roi Patate : une pomme de terre couronnée, avec une cape aux couleurs de l'équipe. */
    private Model potatoKing(int team) {
        mb.begin();
        MeshPartBuilder b = mb.part("king", GL20.GL_TRIANGLES, ATTR, new Material("king"));
        b.setColor(TEAM[team]);
        at(b, 0, 0.2f, -0.05f);
        ConeShapeBuilder.build(b, 0.86f, 0.4f, 0.78f, 18);
        b.setColor(POTATO);
        at(b, 0, 0.48f, 0);
        SphereShapeBuilder.build(b, 0.7f, 0.86f, 0.64f, 18, 14);
        b.setColor(POTATO_SPOT);
        float[][] spots = {{-0.2f, 0.34f, 0.26f}, {0.19f, 0.58f, 0.27f}, {0.1f, 0.26f, 0.29f}, {-0.27f, 0.62f, 0.16f}};
        for (float[] s : spots) {
            at(b, s[0], s[1], s[2]);
            SphereShapeBuilder.build(b, 0.08f, 0.08f, 0.05f, 6, 4);
        }
        b.setColor(WHITE);
        at(b, -0.11f, 0.63f, 0.27f);
        SphereShapeBuilder.build(b, 0.15f, 0.17f, 0.07f, 10, 8);
        at(b, 0.11f, 0.63f, 0.27f);
        SphereShapeBuilder.build(b, 0.15f, 0.17f, 0.07f, 10, 8);
        b.setColor(DARK);
        at(b, -0.1f, 0.62f, 0.31f);
        SphereShapeBuilder.build(b, 0.07f, 0.08f, 0.03f, 6, 4);
        at(b, 0.12f, 0.62f, 0.31f);
        SphereShapeBuilder.build(b, 0.07f, 0.08f, 0.03f, 6, 4);
        b.setColor(new Color(0x7A3B1AFF));
        at(b, 0, 0.47f, 0.3f);
        BoxShapeBuilder.build(b, 0.16f, 0.04f, 0.04f);
        b.setColor(new Color(0x5D3A1AFF));
        at(b, -0.12f, 0.77f, 0.27f);
        BoxShapeBuilder.build(b, 0.13f, 0.03f, 0.03f);
        at(b, 0.12f, 0.77f, 0.27f);
        BoxShapeBuilder.build(b, 0.13f, 0.03f, 0.03f);
        b.setColor(GOLD);
        at(b, 0, 0.93f, 0);
        CylinderShapeBuilder.build(b, 0.4f, 0.14f, 0.4f, 14);
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            at(b, (float) Math.cos(a) * 0.17f, 1.07f, (float) Math.sin(a) * 0.17f);
            ConeShapeBuilder.build(b, 0.1f, 0.16f, 0.1f, 6);
        }
        b.setColor(TEAM[team]);
        at(b, 0, 0.93f, 0.2f);
        SphereShapeBuilder.build(b, 0.08f, 0.08f, 0.04f, 6, 4);
        return mb.end();
    }

    private Model gate() {
        mb.begin();
        MeshPartBuilder b = mb.part("gate", GL20.GL_TRIANGLES, ATTR, new Material("gate"));
        b.setColor(WOOD);
        at(b, 0, 0.75f, 0);
        BoxShapeBuilder.build(b, 0.45f, 1.5f, 1f);
        b.setColor(new Color(0x4A4A52FF));
        at(b, 0, 0.4f, 0);
        BoxShapeBuilder.build(b, 0.52f, 0.1f, 1f);
        at(b, 0, 1.15f, 0);
        BoxShapeBuilder.build(b, 0.52f, 0.1f, 1f);
        b.setColor(GOLD);
        at(b, 0.24f, 0.78f, 0.3f);
        SphereShapeBuilder.build(b, 0.08f, 0.08f, 0.08f, 6, 4);
        return mb.end();
    }

    private Model rubbleModel() {
        mb.begin();
        MeshPartBuilder b = mb.part("rubble", GL20.GL_TRIANGLES, ATTR, new Material("rubble"));
        b.setColor(new Color(0x6D5A48FF));
        at(b, -0.2f, 0.08f, -0.2f);
        BoxShapeBuilder.build(b, 0.3f, 0.16f, 0.25f);
        at(b, 0.18f, 0.06f, 0.22f);
        BoxShapeBuilder.build(b, 0.25f, 0.12f, 0.3f);
        b.setColor(WOOD);
        at(b, 0.05f, 0.05f, -0.05f);
        BoxShapeBuilder.build(b, 0.55f, 0.06f, 0.12f);
        return mb.end();
    }

    private Model throneModel() {
        mb.begin();
        MeshPartBuilder b = mb.part("throne", GL20.GL_TRIANGLES, ATTR, new Material("throne"));
        b.setColor(new Color(0xB8860BFF));
        at(b, 0, 0.12f, 0);
        BoxShapeBuilder.build(b, 1.4f, 0.24f, 1.2f);
        b.setColor(GOLD);
        at(b, 0, 0.45f, 0);
        BoxShapeBuilder.build(b, 0.9f, 0.42f, 0.8f);
        at(b, 0, 1.15f, -0.34f);
        BoxShapeBuilder.build(b, 0.9f, 1.4f, 0.16f);
        at(b, -0.42f, 1.95f, -0.34f);
        SphereShapeBuilder.build(b, 0.2f, 0.2f, 0.2f, 8, 6);
        at(b, 0.42f, 1.95f, -0.34f);
        SphereShapeBuilder.build(b, 0.2f, 0.2f, 0.2f, 8, 6);
        at(b, 0, 2.0f, -0.34f);
        ConeShapeBuilder.build(b, 0.3f, 0.35f, 0.3f, 8);
        return mb.end();
    }

    @Override
    public void dispose() {
        for (Model x : king) x.dispose();
        for (Model x : standRing) x.dispose();
        Model[] all = {shadow, ring, beam, line, sector, slash, cube, disc, fireball, heal, blast, gateWood, rubble,
                throne, pedestal, armorPlate, rail};
        for (Model x : all) x.dispose();
    }
}
