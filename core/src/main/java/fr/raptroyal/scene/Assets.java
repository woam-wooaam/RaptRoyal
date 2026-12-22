package fr.raptroyal.scene;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.model.NodePart;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.Disposable;

import net.mgsx.gltf.loaders.glb.GLBLoader;
import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.scene3d.attributes.PBRColorAttribute;
import net.mgsx.gltf.scene3d.attributes.PBRTextureAttribute;
import net.mgsx.gltf.scene3d.scene.SceneAsset;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import fr.raptroyal.game.PlayerClass;

/**
 * Modèles 3D externes (packs KayKit, licence CC0 — voir assets/licences/) chargés depuis
 * assets/models. Les matériaux glTF sont convertis pour le shader standard de libGDX
 * (texture diffuse), plus léger que le rendu PBR sur téléphone.
 */
final class Assets implements Disposable {
    /** Personnage + accessoires à afficher pour une classe. */
    static final class CharDef {
        final String file;
        final String[] show;
        final String idle, run, attack;
        final float attackSpeed;

        CharDef(String file, String idle, String run, String attack, float attackSpeed, String... show) {
            this.file = file;
            this.idle = idle;
            this.run = run;
            this.attack = attack;
            this.attackSpeed = attackSpeed;
            this.show = show;
        }
    }

    /** Une apparence par classe (index = PlayerClass.ordinal()). */
    static final CharDef[] CHARS = new CharDef[PlayerClass.V.length];

    static {
        CHARS[PlayerClass.PAYSAN.ordinal()] = new CharDef("Rogue", "Unarmed_Idle", "Running_A", "Unarmed_Melee_Attack_Punch_A", 1.4f);
        CHARS[PlayerClass.GUERRIER.ordinal()] = new CharDef("Knight", "Idle", "Running_A", "1H_Melee_Attack_Slice_Diagonal", 1.5f,
                "1H_Sword", "Round_Shield", "Knight_Helmet");
        CHARS[PlayerClass.ARCHER.ordinal()] = new CharDef("Rogue_Hooded", "2H_Ranged_Aiming", "Running_A", "2H_Ranged_Shoot", 1.6f,
                "2H_Crossbow");
        CHARS[PlayerClass.MAGE.ordinal()] = new CharDef("Mage", "Idle", "Running_A", "Spellcast_Shoot", 1.5f,
                "2H_Staff", "Mage_Hat");
        CHARS[PlayerClass.SOIGNEUR.ordinal()] = new CharDef("Mage", "Idle", "Running_A", "Spellcast_Raise", 1.6f,
                "1H_Wand", "Spellbook_open");
        CHARS[PlayerClass.OUVRIER.ordinal()] = new CharDef("Barbarian", "2H_Melee_Idle", "Running_A", "2H_Melee_Attack_Chop", 1.5f,
                "2H_Axe", "Barbarian_Hat");
    }

    /** Accessoires présents dans les fichiers personnages : masqués sauf ceux listés dans CharDef.show. */
    static final String[] ACCESSORIES = {
            "1H_Sword_Offhand", "Badge_Shield", "Rectangle_Shield", "Round_Shield", "Spike_Shield", "1H_Sword", "2H_Sword",
            "Knight_Helmet", "Spellbook", "Spellbook_open", "1H_Wand", "2H_Staff", "Mage_Hat", "1H_Axe_Offhand",
            "Barbarian_Round_Shield", "1H_Axe", "2H_Axe", "Mug", "Barbarian_Hat", "Knife_Offhand", "1H_Crossbow",
            "2H_Crossbow", "Knife", "Throwable"};
    static final String[] CAPES = {"Knight_Cape", "Mage_Cape", "Barbarian_Cape", "Rogue_Cape"};

    private final HashMap<String, SceneAsset> loaded = new HashMap<>();
    private final HashMap<String, Model> models = new HashMap<>();
    private final HashMap<String, Float> heights = new HashMap<>();
    private final List<Texture> textures = new ArrayList<>();

    /** Personnage par nom de fichier (Knight, Mage...). */
    Model character(String name) {
        return load("models/chars/" + name + ".glb", name);
    }

    /** Décor par nom (tree_single_A, flag_red...). */
    Model env(String name) {
        return load("models/env/" + name + ".gltf", name);
    }

    Model arrow() {
        return load("models/chars/arrow.gltf", "arrow");
    }

    /** Hauteur du modèle au repos (pour le mettre à l'échelle). */
    float height(String key) {
        Float h = heights.get(key);
        return h == null ? 1f : h;
    }

    private Model load(String path, String key) {
        Model m = models.get(key);
        if (m != null) return m;
        SceneAsset a = path.endsWith(".glb")
                ? new GLBLoader().load(Gdx.files.internal(path))
                : new GLTFLoader().load(Gdx.files.internal(path));
        loaded.put(key, a);
        m = a.scene.model;
        for (Node n : m.nodes) convert(n);
        BoundingBox bb = new BoundingBox();
        m.calculateBoundingBox(bb);
        heights.put(key, Math.max(0.01f, bb.max.y));
        models.put(key, m);
        return m;
    }

    private void convert(Node n) {
        for (NodePart np : n.parts) toDefault(np.material);
        for (Node c : n.getChildren()) convert(c);
    }

    /** Matériau PBR glTF -> matériau diffus standard (texture + couleur). */
    private void toDefault(Material m) {
        if (m == null || m.has(TextureAttribute.Diffuse) || m.has(ColorAttribute.Diffuse)) return;
        PBRTextureAttribute tex = (PBRTextureAttribute) m.get(PBRTextureAttribute.BaseColorTexture);
        PBRColorAttribute col = (PBRColorAttribute) m.get(PBRColorAttribute.BaseColorFactor);
        String id = m.id;
        m.clear();
        m.id = id;
        if (tex != null && tex.textureDescription.texture != null) {
            Texture t = tex.textureDescription.texture;
            // Textures « palette » : pas de mélange entre cases de couleur
            t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            m.set(TextureAttribute.createDiffuse(t));
        }
        if (col != null) m.set(ColorAttribute.createDiffuse(col.color));
        else if (tex == null) m.set(ColorAttribute.createDiffuse(Color.WHITE));
    }

    @Override
    public void dispose() {
        for (SceneAsset a : loaded.values()) a.dispose();
        for (Texture t : textures) t.dispose();
    }
}
