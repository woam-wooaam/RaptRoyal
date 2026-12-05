package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

import fr.raptroyal.game.PlayerClass;

/**
 * Tous les modèles 3D du jeu, assemblés à partir de formes simples (aucun fichier externe).
 * Unité : 1 = une case. Les personnages regardent vers +Z.
 */
final class Models implements Disposable {
    static final long ATTR = Usage.Position | Usage.Normal | Usage.ColorPacked;
    static final Color[] TEAM = {new Color(0xE04848FF), new Color(0x4A86E8FF)};
    static final Color[] TEAM_DARK = {new Color(0x8E2323FF), new Color(0x23468EFF)};
    static final Color SKIN = new Color(0xFFE0BDFF), GOLD = new Color(0xFFC94AFF), WOOD = new Color(0x8D5A2BFF),
            DARK = new Color(0x222222FF), WHITE = new Color(0xFFFFFFFF), STEEL = new Color(0xCFD8DCFF),
            POTATO = new Color(0xC8A165FF), POTATO_SPOT = new Color(0xA9824AFF), STONE = new Color(0x7D7A80FF);

    final Model[] body = new Model[2];
    final Model[] king = new Model[2];
    final Model[] hat = new Model[PlayerClass.V.length];
    final Model[] weapon = new Model[PlayerClass.V.length];
    final Model tree, rock, armorPlate, shadow, ring, arrow, fireball, heal, blast, gateWood, rubble, throne, pedestal;
    final Model[] standRing = new Model[2];

    private final ModelBuilder mb = new ModelBuilder();
    private final Matrix4 m = new Matrix4();

    Models() {
        for (int t = 0; t < 2; t++) {
            body[t] = character(t);
            king[t] = potatoKing(t);
            standRing[t] = single(TEAM[t], b -> CylinderShapeBuilder.build(b, 0.62f, 0.06f, 0.62f, 20));
        }
        for (PlayerClass c : PlayerClass.V) {
            hat[c.ordinal()] = hat(c);
            weapon[c.ordinal()] = weapon(c);
        }
        tree = tree();
        rock = rock();
        armorPlate = single(STEEL, b -> BoxShapeBuilder.build(b, 0.16f, 0.2f, 0.06f));
        shadow = blended(new Color(0, 0, 0, 1), 0.32f, b -> CylinderShapeBuilder.build(b, 0.62f, 0.01f, 0.62f, 16));
        ring = blended(WHITE, 0.55f, b -> CylinderShapeBuilder.build(b, 0.95f, 0.01f, 0.95f, 24));
        arrow = arrowModel();
        fireball = emissive(new Color(0xFF6D00FF), b -> SphereShapeBuilder.build(b, 0.32f, 0.32f, 0.32f, 10, 8));
        heal = emissive(new Color(0x69F0AEFF), b -> SphereShapeBuilder.build(b, 0.26f, 0.26f, 0.26f, 10, 8));
        blast = blended(new Color(0xFF8A00FF), 0.55f, b -> SphereShapeBuilder.build(b, 1f, 1f, 1f, 16, 12));
        gateWood = gate();
        rubble = rubbleModel();
        throne = throneModel();
        pedestal = single(new Color(0x4E3B2AFF), b -> {
            m.setToTranslation(0, 0.12f, 0);
            b.setVertexTransform(m);
            CylinderShapeBuilder.build(b, 0.5f, 0.24f, 0.5f, 16);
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
        MeshPartBuilder b = mb.part("p", GL20.GL_TRIANGLES, ATTR, new Material("p", new BlendingAttribute(opacity)));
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

    /** Place la prochaine forme en (x, y, z). */
    private void at(MeshPartBuilder b, float x, float y, float z) {
        m.setToTranslation(x, y, z);
        b.setVertexTransform(m);
    }

    // ------------------------------------------------------------------ personnages

    /** Soldat trapu : corps aux couleurs de l'équipe, grosse tête ronde, petits pieds. */
    private Model character(int team) {
        mb.begin();
        MeshPartBuilder b = mb.part("body", GL20.GL_TRIANGLES, ATTR, new Material("body"));
        b.setColor(TEAM_DARK[team]);
        at(b, -0.11f, 0.06f, 0.02f);
        BoxShapeBuilder.build(b, 0.14f, 0.12f, 0.2f);
        at(b, 0.11f, 0.06f, 0.02f);
        BoxShapeBuilder.build(b, 0.14f, 0.12f, 0.2f);
        b.setColor(TEAM[team]);
        at(b, 0, 0.3f, 0);
        CylinderShapeBuilder.build(b, 0.46f, 0.38f, 0.42f, 14);
        b.setColor(TEAM_DARK[team]);
        at(b, 0, 0.16f, 0);
        CylinderShapeBuilder.build(b, 0.5f, 0.08f, 0.46f, 14);
        b.setColor(SKIN);
        at(b, -0.27f, 0.32f, 0.02f);
        SphereShapeBuilder.build(b, 0.13f, 0.13f, 0.13f, 8, 6);
        at(b, 0.27f, 0.32f, 0.02f);
        SphereShapeBuilder.build(b, 0.13f, 0.13f, 0.13f, 8, 6);
        at(b, 0, 0.7f, 0);
        SphereShapeBuilder.build(b, 0.5f, 0.46f, 0.48f, 16, 12);
        b.setColor(WHITE);
        at(b, -0.09f, 0.73f, 0.2f);
        SphereShapeBuilder.build(b, 0.11f, 0.13f, 0.06f, 8, 6);
        at(b, 0.09f, 0.73f, 0.2f);
        SphereShapeBuilder.build(b, 0.11f, 0.13f, 0.06f, 8, 6);
        b.setColor(DARK);
        at(b, -0.09f, 0.72f, 0.23f);
        SphereShapeBuilder.build(b, 0.05f, 0.06f, 0.03f, 6, 4);
        at(b, 0.09f, 0.72f, 0.23f);
        SphereShapeBuilder.build(b, 0.05f, 0.06f, 0.03f, 6, 4);
        return mb.end();
    }

    /** Chapeau posé sur la tête (origine = haut du crâne, y ≈ 0.88). */
    private Model hat(PlayerClass c) {
        mb.begin();
        MeshPartBuilder b = mb.part("hat", GL20.GL_TRIANGLES, ATTR, new Material("hat"));
        switch (c) {
            case PAYSAN:
                b.setColor(new Color(0xE0C068FF));
                at(b, 0, 0, 0);
                CylinderShapeBuilder.build(b, 0.62f, 0.04f, 0.62f, 16);
                at(b, 0, 0.07f, 0);
                CylinderShapeBuilder.build(b, 0.3f, 0.12f, 0.3f, 12);
                b.setColor(new Color(0xB5452FFF));
                at(b, 0, 0.03f, 0);
                CylinderShapeBuilder.build(b, 0.31f, 0.04f, 0.31f, 12);
                break;
            case GUERRIER:
                b.setColor(new Color(0xB0B7BFFF));
                at(b, 0, -0.08f, 0);
                SphereShapeBuilder.build(b, 0.54f, 0.36f, 0.52f, 14, 8);
                b.setColor(new Color(0xE53935FF));
                at(b, 0, 0.13f, -0.02f);
                BoxShapeBuilder.build(b, 0.06f, 0.14f, 0.34f);
                break;
            case ARCHER:
                b.setColor(new Color(0x2E7D32FF));
                at(b, 0, 0.1f, -0.02f);
                ConeShapeBuilder.build(b, 0.5f, 0.38f, 0.5f, 12);
                b.setColor(new Color(0xFFF59DFF));
                at(b, 0.16f, 0.22f, -0.08f);
                BoxShapeBuilder.build(b, 0.03f, 0.3f, 0.05f);
                break;
            case MAGE:
                b.setColor(new Color(0x7E57C2FF));
                at(b, 0, 0.01f, 0);
                CylinderShapeBuilder.build(b, 0.66f, 0.03f, 0.66f, 16);
                at(b, 0, 0.28f, -0.03f);
                ConeShapeBuilder.build(b, 0.4f, 0.56f, 0.4f, 12);
                b.setColor(new Color(0xFFEB3BFF));
                at(b, 0.06f, 0.2f, 0.17f);
                SphereShapeBuilder.build(b, 0.07f, 0.07f, 0.07f, 6, 4);
                break;
            case SOIGNEUR:
                b.setColor(WHITE);
                at(b, 0, 0.04f, 0);
                CylinderShapeBuilder.build(b, 0.4f, 0.16f, 0.4f, 14);
                b.setColor(new Color(0xE53935FF));
                at(b, 0, 0.05f, 0.2f);
                BoxShapeBuilder.build(b, 0.05f, 0.13f, 0.02f);
                at(b, 0, 0.05f, 0.2f);
                BoxShapeBuilder.build(b, 0.13f, 0.05f, 0.02f);
                break;
            case OUVRIER:
                b.setColor(new Color(0xFFC107FF));
                at(b, 0, -0.05f, 0);
                SphereShapeBuilder.build(b, 0.52f, 0.34f, 0.5f, 14, 8);
                at(b, 0, -0.02f, 0.08f);
                CylinderShapeBuilder.build(b, 0.6f, 0.03f, 0.62f, 16);
                b.setColor(WHITE);
                at(b, 0, 0.06f, 0.24f);
                SphereShapeBuilder.build(b, 0.07f, 0.07f, 0.03f, 6, 4);
                break;
        }
        return mb.end();
    }

    /** Arme tenue à droite, pointant vers +Z (origine = la main). */
    private Model weapon(PlayerClass c) {
        mb.begin();
        MeshPartBuilder b = mb.part("w", GL20.GL_TRIANGLES, ATTR, new Material("w"));
        switch (c) {
            case PAYSAN:
                b.setColor(new Color(0x8D6E63FF));
                at(b, 0, 0, 0.2f);
                BoxShapeBuilder.build(b, 0.05f, 0.05f, 0.5f);
                break;
            case GUERRIER:
                b.setColor(STEEL);
                at(b, 0, 0, 0.32f);
                BoxShapeBuilder.build(b, 0.05f, 0.1f, 0.5f);
                b.setColor(GOLD);
                at(b, 0, 0, 0.06f);
                BoxShapeBuilder.build(b, 0.2f, 0.05f, 0.05f);
                break;
            case ARCHER:
                b.setColor(new Color(0x8D6E63FF));
                at(b, 0, 0, 0.12f);
                BoxShapeBuilder.build(b, 0.04f, 0.6f, 0.05f);
                at(b, 0, 0.27f, 0.06f);
                BoxShapeBuilder.build(b, 0.04f, 0.08f, 0.12f);
                at(b, 0, -0.27f, 0.06f);
                BoxShapeBuilder.build(b, 0.04f, 0.08f, 0.12f);
                b.setColor(WHITE);
                at(b, 0, 0, 0.0f);
                BoxShapeBuilder.build(b, 0.01f, 0.62f, 0.01f);
                break;
            case MAGE:
                b.setColor(new Color(0x8D6E63FF));
                at(b, 0, 0.15f, 0.08f);
                BoxShapeBuilder.build(b, 0.05f, 0.7f, 0.05f);
                b.setColor(new Color(0xB388FFFF));
                at(b, 0, 0.52f, 0.08f);
                SphereShapeBuilder.build(b, 0.16f, 0.16f, 0.16f, 8, 6);
                break;
            case SOIGNEUR:
                b.setColor(WHITE);
                at(b, 0, 0.1f, 0.08f);
                BoxShapeBuilder.build(b, 0.04f, 0.45f, 0.04f);
                b.setColor(new Color(0x69F0AEFF));
                at(b, 0, 0.36f, 0.08f);
                SphereShapeBuilder.build(b, 0.13f, 0.13f, 0.13f, 8, 6);
                break;
            case OUVRIER:
                b.setColor(new Color(0x8D6E63FF));
                at(b, 0, 0, 0.2f);
                BoxShapeBuilder.build(b, 0.05f, 0.05f, 0.45f);
                b.setColor(new Color(0x9E9E9EFF));
                at(b, 0, 0, 0.42f);
                BoxShapeBuilder.build(b, 0.06f, 0.36f, 0.07f);
                break;
        }
        return mb.end();
    }

    /** Le Roi Patate : une pomme de terre couronnée, avec une cape aux couleurs de l'équipe. */
    private Model potatoKing(int team) {
        mb.begin();
        MeshPartBuilder b = mb.part("king", GL20.GL_TRIANGLES, ATTR, new Material("king"));
        b.setColor(TEAM[team]);
        at(b, 0, 0.18f, -0.04f);
        ConeShapeBuilder.build(b, 0.78f, 0.36f, 0.7f, 16);
        b.setColor(POTATO);
        at(b, 0, 0.45f, 0);
        SphereShapeBuilder.build(b, 0.66f, 0.82f, 0.6f, 16, 12);
        b.setColor(POTATO_SPOT);
        float[][] spots = {{-0.2f, 0.32f, 0.24f}, {0.18f, 0.55f, 0.25f}, {0.1f, 0.25f, 0.27f}, {-0.25f, 0.6f, 0.15f}};
        for (float[] s : spots) {
            at(b, s[0], s[1], s[2]);
            SphereShapeBuilder.build(b, 0.07f, 0.07f, 0.05f, 6, 4);
        }
        b.setColor(WHITE);
        at(b, -0.1f, 0.6f, 0.26f);
        SphereShapeBuilder.build(b, 0.12f, 0.13f, 0.06f, 8, 6);
        at(b, 0.1f, 0.6f, 0.26f);
        SphereShapeBuilder.build(b, 0.12f, 0.13f, 0.06f, 8, 6);
        b.setColor(DARK);
        at(b, -0.09f, 0.6f, 0.29f);
        SphereShapeBuilder.build(b, 0.05f, 0.06f, 0.03f, 6, 4);
        at(b, 0.11f, 0.6f, 0.29f);
        SphereShapeBuilder.build(b, 0.05f, 0.06f, 0.03f, 6, 4);
        b.setColor(new Color(0x5D3A1AFF));
        at(b, 0, 0.45f, 0.28f);
        BoxShapeBuilder.build(b, 0.14f, 0.03f, 0.03f);
        b.setColor(GOLD);
        at(b, 0, 0.88f, 0);
        CylinderShapeBuilder.build(b, 0.36f, 0.12f, 0.36f, 12);
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            at(b, (float) Math.cos(a) * 0.15f, 1.0f, (float) Math.sin(a) * 0.15f);
            ConeShapeBuilder.build(b, 0.09f, 0.14f, 0.09f, 6);
        }
        b.setColor(TEAM[team]);
        at(b, 0, 0.88f, 0.18f);
        SphereShapeBuilder.build(b, 0.07f, 0.07f, 0.04f, 6, 4);
        return mb.end();
    }

    // ------------------------------------------------------------------ décor

    private Model tree() {
        mb.begin();
        MeshPartBuilder b = mb.part("tree", GL20.GL_TRIANGLES, ATTR, new Material("tree"));
        b.setColor(new Color(0x6D4C2EFF));
        at(b, 0, 0.3f, 0);
        CylinderShapeBuilder.build(b, 0.2f, 0.6f, 0.2f, 8);
        b.setColor(new Color(0x2E7D32FF));
        at(b, 0, 0.95f, 0);
        ConeShapeBuilder.build(b, 0.95f, 0.9f, 0.95f, 10);
        b.setColor(new Color(0x43A047FF));
        at(b, 0, 1.45f, 0);
        ConeShapeBuilder.build(b, 0.7f, 0.75f, 0.7f, 10);
        return mb.end();
    }

    private Model rock() {
        mb.begin();
        MeshPartBuilder b = mb.part("rock", GL20.GL_TRIANGLES, ATTR, new Material("rock"));
        b.setColor(STONE);
        at(b, 0, 0.3f, 0);
        SphereShapeBuilder.build(b, 0.9f, 0.65f, 0.85f, 7, 5);
        at(b, 0.2f, 0.55f, 0.1f);
        SphereShapeBuilder.build(b, 0.45f, 0.4f, 0.45f, 6, 4);
        b.setColor(new Color(0xFFD54FFF));
        float[][] g = {{-0.25f, 0.35f, 0.35f}, {0.1f, 0.55f, 0.3f}, {0.3f, 0.3f, 0.3f}, {-0.1f, 0.62f, -0.2f}};
        for (float[] s : g) {
            at(b, s[0], s[1], s[2]);
            SphereShapeBuilder.build(b, 0.12f, 0.12f, 0.12f, 6, 4);
        }
        return mb.end();
    }

    private Model arrowModel() {
        mb.begin();
        MeshPartBuilder b = mb.part("arrow", GL20.GL_TRIANGLES, ATTR, new Material("arrow"));
        b.setColor(new Color(0x8D6E63FF));
        at(b, 0, 0, 0);
        BoxShapeBuilder.build(b, 0.04f, 0.04f, 0.45f);
        b.setColor(WHITE);
        at(b, 0, 0, 0.24f);
        BoxShapeBuilder.build(b, 0.07f, 0.07f, 0.08f);
        return mb.end();
    }

    private Model gate() {
        mb.begin();
        MeshPartBuilder b = mb.part("gate", GL20.GL_TRIANGLES, ATTR, new Material("gate"));
        b.setColor(WOOD);
        at(b, 0, 0.65f, 0);
        BoxShapeBuilder.build(b, 0.5f, 1.3f, 1f);
        b.setColor(new Color(0x5D3A1AFF));
        at(b, 0, 0.35f, 0);
        BoxShapeBuilder.build(b, 0.56f, 0.1f, 1f);
        at(b, 0, 1.0f, 0);
        BoxShapeBuilder.build(b, 0.56f, 0.1f, 1f);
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
        BoxShapeBuilder.build(b, 0.5f, 0.06f, 0.1f);
        return mb.end();
    }

    private Model throneModel() {
        mb.begin();
        MeshPartBuilder b = mb.part("throne", GL20.GL_TRIANGLES, ATTR, new Material("throne"));
        b.setColor(new Color(0xC79A1EFF));
        at(b, 0, 0.25f, 0);
        BoxShapeBuilder.build(b, 0.8f, 0.5f, 0.7f);
        b.setColor(GOLD);
        at(b, 0, 0.85f, -0.3f);
        BoxShapeBuilder.build(b, 0.8f, 1.2f, 0.14f);
        at(b, -0.38f, 1.5f, -0.3f);
        SphereShapeBuilder.build(b, 0.16f, 0.16f, 0.16f, 8, 6);
        at(b, 0.38f, 1.5f, -0.3f);
        SphereShapeBuilder.build(b, 0.16f, 0.16f, 0.16f, 8, 6);
        return mb.end();
    }

    @Override
    public void dispose() {
        for (Model x : body) x.dispose();
        for (Model x : king) x.dispose();
        for (Model x : hat) x.dispose();
        for (Model x : weapon) x.dispose();
        for (Model x : standRing) x.dispose();
        Model[] all = {tree, rock, armorPlate, shadow, ring, arrow, fireball, heal, blast, gateWood, rubble, throne, pedestal};
        for (Model x : all) x.dispose();
    }
}
