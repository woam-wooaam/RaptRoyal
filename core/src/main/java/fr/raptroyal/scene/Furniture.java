package fr.raptroyal.scene;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;

import java.util.HashMap;
import java.util.Random;

/** Mobilier original des châteaux, assemblé en code. Unité : 1 = une case ; face avant vers +Z. */
final class Furniture implements Disposable {
    private static final Color OAK = new Color(0x9A6236FF), OAK_LIGHT = new Color(0xC08A52FF), OAK_DARK = new Color(0x663D20FF),
            IRON = new Color(0x4A4A55FF), GOLD = new Color(0xFFC94AFF), STONE = new Color(0x9C96A8FF), STONE_DARK = new Color(0x6B6678FF),
            WAX = new Color(0xFFF3D6FF), LINEN = new Color(0xF6F1E6FF);
    private static final int[] BOOKS = {0xC0443CFF, 0x3F78B8FF, 0x4E9A55FF, 0xD9A23AFF, 0x8A5AA8FF, 0xE0D3B8FF};

    private final HashMap<String, Model> cache = new HashMap<>();
    private final ModelBuilder mb = new ModelBuilder();
    private final Matrix4 m = new Matrix4();
    private MeshPartBuilder b;

    /** Meuble d'après son caractère dans le fichier de carte, ou null s'il vient d'un autre pack. */
    Model get(char kind, int team, int variant) {
        String key = kind + "" + team + (kind == 'l' || kind == 't' ? variant % 3 : 0);
        Model model = cache.get(key);
        if (model == null) {
            model = build(kind, team, variant % 3);
            if (model != null) cache.put(key, model);
        }
        return model;
    }

    private Model build(char kind, int team, int variant) {
        if ("tlfcden".indexOf(kind) < 0) return null;
        mb.begin();
        b = mb.part("meuble", GL20.GL_TRIANGLES, Models.ATTR, new Material("meuble"));
        switch (kind) {
            case 't': table(team, variant); break;
            case 'l': shelf(variant); break;
            case 'f': fireplace(); break;
            case 'c': chest(); break;
            case 'd': bed(team); break;
            case 'e': weapons(team); break;
            default: candelabra(); break;
        }
        return mb.end();
    }

    private void box(Color c, float x, float y, float z, float w, float h, float d) {
        m.setToTranslation(x, y, z);
        b.setVertexTransform(m);
        b.setColor(c);
        BoxShapeBuilder.build(b, w, h, d);
    }

    private void cyl(Color c, float x, float y, float z, float w, float h) {
        m.setToTranslation(x, y, z);
        b.setVertexTransform(m);
        b.setColor(c);
        CylinderShapeBuilder.build(b, w, h, w, 12);
    }

    private void ball(Color c, float x, float y, float z, float w, float h, float d) {
        m.setToTranslation(x, y, z);
        b.setVertexTransform(m);
        b.setColor(c);
        SphereShapeBuilder.build(b, w, h, d, 10, 7);
    }

    /** Partie lumineuse : flammes et braises. */
    private void glow() {
        b = mb.part("feu", GL20.GL_TRIANGLES, Models.ATTR, new Material("feu", ColorAttribute.createEmissive(0.75f, 0.42f, 0.1f, 1f)));
    }

    private void flame(float x, float y, float z, float s) {
        m.setToTranslation(x, y + s * 0.5f, z);
        b.setVertexTransform(m);
        b.setColor(new Color(0xFF9A2EFF));
        ConeShapeBuilder.build(b, s * 0.55f, s, s * 0.55f, 8);
        m.setToTranslation(x, y + s * 0.32f, z + s * 0.12f);
        b.setVertexTransform(m);
        b.setColor(new Color(0xFFE27AFF));
        ConeShapeBuilder.build(b, s * 0.36f, s * 0.6f, s * 0.36f, 8);
    }

    private void table(int team, int variant) {
        box(OAK, 0, 0.5f, 0, 1f, 0.08f, 0.8f);
        box(OAK_LIGHT, 0, 0.545f, 0, 1f, 0.02f, 0.72f);
        box(Models.TEAM[team], 0, 0.56f, 0, 1f, 0.015f, 0.26f);
        for (int i = -1; i <= 1; i += 2) {
            box(OAK_DARK, i * 0.4f, 0.23f, 0, 0.1f, 0.46f, 0.6f);
            box(OAK, 0, 0.24f, i * 0.62f, 1f, 0.06f, 0.2f); // bancs
            box(OAK_DARK, 0, 0.11f, i * 0.62f, 0.12f, 0.22f, 0.16f);
        }
        float y = 0.57f;
        if (variant == 0) { // miche de pain et chope
            cyl(LINEN, -0.18f, y + 0.01f, 0.2f, 0.3f, 0.02f);
            ball(new Color(0xD9964AFF), -0.18f, y + 0.09f, 0.2f, 0.24f, 0.16f, 0.18f);
            cyl(OAK_DARK, 0.25f, y + 0.08f, -0.2f, 0.13f, 0.17f);
            cyl(LINEN, 0.25f, y + 0.175f, -0.2f, 0.12f, 0.03f);
        } else if (variant == 1) { // coupe de fruits
            cyl(GOLD, 0, y + 0.04f, 0, 0.32f, 0.07f);
            ball(new Color(0xE04A3FFF), -0.07f, y + 0.13f, 0.03f, 0.14f, 0.14f, 0.14f);
            ball(new Color(0x8CC74AFF), 0.08f, y + 0.13f, 0.04f, 0.14f, 0.14f, 0.14f);
            ball(new Color(0xF2A93BFF), 0.01f, y + 0.16f, -0.07f, 0.14f, 0.14f, 0.14f);
            cyl(LINEN, 0.32f, y + 0.01f, 0.22f, 0.22f, 0.02f);
        } else { // carte dépliée, encrier et bougie
            box(new Color(0xEAD9ACFF), -0.08f, y + 0.008f, 0.02f, 0.5f, 0.012f, 0.4f);
            box(new Color(0x5A9AC8FF), -0.12f, y + 0.017f, 0.02f, 0.06f, 0.006f, 0.34f);
            cyl(IRON, 0.32f, y + 0.05f, 0.2f, 0.09f, 0.1f);
            cyl(WAX, 0.3f, y + 0.09f, -0.2f, 0.08f, 0.18f);
            glow();
            flame(0.3f, y + 0.18f, -0.2f, 0.12f);
        }
    }

    private void shelf(int variant) {
        float w = 0.96f, h = 1.35f, d = 0.42f, z = -0.24f;
        box(OAK_DARK, 0, h / 2, z - d / 2 + 0.03f, w, h, 0.05f);
        for (int i = -1; i <= 1; i += 2) box(OAK, i * (w / 2 - 0.04f), h / 2, z, 0.08f, h, d);
        box(OAK_LIGHT, 0, h, z, w + 0.06f, 0.07f, d + 0.06f);
        Random r = new Random(variant * 31L + 5);
        for (int s = 0; s < 3; s++) {
            float y = 0.06f + s * 0.43f;
            box(OAK, 0, y, z, w, 0.05f, d);
            float x = -w / 2 + 0.1f;
            while (x < w / 2 - 0.14f) {
                float bw = 0.05f + r.nextFloat() * 0.05f, bh = 0.24f + r.nextFloat() * 0.1f;
                if (r.nextInt(8) == 0) { x += 0.09f; continue; }
                Color c = new Color(BOOKS[r.nextInt(BOOKS.length)]);
                box(c, x + bw / 2, y + 0.025f + bh / 2, z + 0.05f, bw * 0.92f, bh, 0.26f);
                box(GOLD, x + bw / 2, y + 0.025f + bh * 0.75f, z + 0.182f, bw * 0.92f, 0.025f, 0.01f);
                x += bw;
            }
        }
        ball(new Color(0x5AA0C8FF), 0.18f, h + 0.17f, z, 0.24f, 0.24f, 0.24f); // globe
        cyl(GOLD, 0.18f, h + 0.05f, z, 0.14f, 0.03f);
        box(new Color(BOOKS[variant]), -0.2f, h + 0.06f, z, 0.26f, 0.06f, 0.2f);
    }

    private void fireplace() {
        for (int i = -1; i <= 1; i += 2) {
            box(STONE, i * 0.38f, 0.4f, -0.1f, 0.22f, 0.8f, 0.6f);
            box(STONE_DARK, i * 0.38f, 0.05f, -0.06f, 0.27f, 0.1f, 0.68f);
        }
        box(STONE_DARK, 0, 0.4f, -0.36f, 0.6f, 0.8f, 0.1f);
        box(STONE, 0, 0.88f, -0.1f, 1.04f, 0.18f, 0.7f);
        box(STONE, 0, 1.25f, -0.2f, 0.7f, 0.6f, 0.45f);
        box(STONE_DARK, 0, 1.57f, -0.2f, 0.8f, 0.08f, 0.54f);
        box(OAK_DARK, -0.08f, 0.08f, 0, 0.42f, 0.1f, 0.1f);
        box(OAK, 0.08f, 0.16f, -0.05f, 0.4f, 0.09f, 0.1f);
        cyl(IRON, 0.3f, 1.03f, 0, 0.14f, 0.12f);
        glow();
        flame(-0.12f, 0.16f, -0.05f, 0.36f);
        flame(0.1f, 0.18f, -0.08f, 0.44f);
        flame(0, 0.14f, 0.06f, 0.3f);
    }

    private void chest() {
        box(OAK, 0, 0.18f, 0, 0.7f, 0.34f, 0.46f);
        for (int i = -1; i <= 1; i++) box(IRON, i * 0.28f, 0.18f, 0, 0.06f, 0.36f, 0.49f);
        box(GOLD, 0, 0.27f, 0.25f, 0.12f, 0.12f, 0.04f);
        m.setToTranslation(0, 0.52f, -0.24f).rotate(1, 0, 0, -65); // couvercle ouvert
        b.setVertexTransform(m);
        b.setColor(OAK_LIGHT);
        BoxShapeBuilder.build(b, 0.72f, 0.1f, 0.44f);
        Random r = new Random(3);
        for (int i = 0; i < 26; i++) { // pièces en tas
            float x = (r.nextFloat() - 0.5f) * 0.54f, z = (r.nextFloat() - 0.5f) * 0.32f;
            cyl(i % 4 == 0 ? new Color(0xFFE08AFF) : GOLD, x, 0.37f + (0.1f - Math.abs(x) * 0.3f) * r.nextFloat(), z, 0.1f, 0.03f);
        }
        ball(new Color(0xE0405AFF), 0.13f, 0.45f, 0.08f, 0.09f, 0.09f, 0.09f);
        ball(new Color(0x45C0E8FF), -0.15f, 0.44f, 0.05f, 0.08f, 0.08f, 0.08f);
    }

    private void bed(int team) {
        box(OAK_DARK, 0, 0.4f, -0.46f, 0.84f, 0.8f, 0.08f);
        box(OAK, 0, 0.16f, 0.02f, 0.8f, 0.2f, 0.94f);
        box(OAK_DARK, 0, 0.22f, 0.5f, 0.84f, 0.42f, 0.07f);
        box(LINEN, 0, 0.31f, 0, 0.74f, 0.14f, 0.9f);
        ball(LINEN, 0, 0.42f, -0.29f, 0.56f, 0.16f, 0.26f);
        box(Models.TEAM[team], 0, 0.37f, 0.14f, 0.79f, 0.1f, 0.64f);
        box(LINEN, 0, 0.385f, -0.15f, 0.795f, 0.1f, 0.1f);
        for (int i = -1; i <= 1; i += 2) ball(GOLD, i * 0.38f, 0.84f, -0.46f, 0.12f, 0.12f, 0.12f);
    }

    /** Râtelier : lances, épées et bouclier aux couleurs du château. */
    private void weapons(int team) {
        Color steel = new Color(0xDDE4EAFF);
        for (int i = -1; i <= 1; i += 2) box(OAK_DARK, i * 0.44f, 0.55f, -0.26f, 0.08f, 1.1f, 0.12f);
        box(OAK, 0, 0.3f, -0.24f, 0.92f, 0.08f, 0.16f);
        box(OAK, 0, 0.9f, -0.24f, 0.92f, 0.08f, 0.12f);
        for (int i = 0; i < 2; i++) { // lances
            float x = -0.32f + i * 0.64f;
            box(OAK_LIGHT, x, 0.72f, -0.14f, 0.045f, 1.36f, 0.045f);
            m.setToTranslation(x, 1.5f, -0.14f);
            b.setVertexTransform(m);
            b.setColor(steel);
            ConeShapeBuilder.build(b, 0.12f, 0.26f, 0.07f, 6);
        }
        for (int i = -1; i <= 1; i += 2) { // épées
            box(steel, i * 0.17f, 0.62f, -0.13f, 0.07f, 0.66f, 0.03f);
            box(GOLD, i * 0.17f, 0.97f, -0.13f, 0.2f, 0.05f, 0.06f);
            box(OAK_DARK, i * 0.17f, 1.07f, -0.13f, 0.05f, 0.16f, 0.05f);
        }
        ball(steel, 0, 0.5f, -0.09f, 0.46f, 0.46f, 0.08f); // bouclier
        ball(Models.TEAM[team], 0, 0.5f, -0.07f, 0.38f, 0.38f, 0.09f);
        ball(GOLD, 0, 0.5f, -0.03f, 0.13f, 0.13f, 0.08f);
    }

    private void candelabra() {
        cyl(IRON, 0, 0.03f, 0, 0.36f, 0.06f);
        cyl(IRON, 0, 0.55f, 0, 0.07f, 1.05f);
        ball(GOLD, 0, 0.6f, 0, 0.13f, 0.13f, 0.13f);
        box(IRON, 0, 1.0f, 0, 0.62f, 0.05f, 0.05f);
        for (int i = -1; i <= 1; i++) {
            cyl(GOLD, i * 0.28f, 1.06f, 0, 0.15f, 0.04f);
            cyl(WAX, i * 0.28f, 1.17f, 0, 0.08f, 0.2f);
        }
        glow();
        for (int i = -1; i <= 1; i++) flame(i * 0.28f, 1.27f, 0, 0.17f);
    }

    @Override
    public void dispose() {
        for (Model x : cache.values()) x.dispose();
    }
}
