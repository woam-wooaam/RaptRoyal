package fr.raptroyal.scene;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.model.NodePart;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.graphics.g3d.utils.AnimationController;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Plane;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

import fr.raptroyal.game.Fx;
import fr.raptroyal.game.GameMap;
import fr.raptroyal.game.HatStand;
import fr.raptroyal.game.King;
import fr.raptroyal.game.Player;
import fr.raptroyal.game.PlayerClass;
import fr.raptroyal.game.Projectile;
import fr.raptroyal.game.World;
import fr.raptroyal.net.GameSession;

/**
 * Rendu 3D d'une partie : vue plongeante qui suit le joueur local, personnages animés,
 * châteaux décorés, effets de combat. Le monde est lu sous le verrou fourni.
 */
public final class Scene3D implements Disposable {
    static final float T = GameMap.T;
    /** Hauteur des personnages, en cases. */
    static final float CHAR_H = 1.25f;
    /** Reculs de caméra proposés dans le menu, en cases : proche, moyenne, large. */
    public static final float[] VIEW_DISTS = {11.5f, 13.5f, 16f};
    public float viewDist = VIEW_DISTS[0];

    /** Reçoit chaque effet de combat (utilisé pour les sons). */
    public interface FxListener {
        void onFx(Fx f, Player me);
    }

    public FxListener fxListener;

    /** Élément de décor : sphère englobante (hors champ = pas dessiné) et transparence. */
    private static final class Prop {
        ModelInstance mi;
        float x, y, z, r, alpha = 1f;
        boolean fades;
    }

    private final GameSession session;
    private final Object lock;

    public PerspectiveCamera cam;
    /** Zone du sol visible (coordonnées monde) : minX, minY, maxX, maxY. */
    public final float[] viewBounds = new float[4];
    /** Textes flottants (dégâts, soins...) à dessiner par l'interface. */
    public final List<Floater> floaters = new ArrayList<>();
    /** État de visée fourni par l'interface (bouton d'attaque maintenu et glissé). */
    public volatile boolean aiming;
    public volatile float aimAngle;
    private float shake;

    public static final class Floater {
        public float x, y, z, life = 1f;
        public String text;
        public int color;
    }

    private ModelBatch batch;
    private Environment env;
    private Models models;
    private Trees trees;
    private GateModels gateModels;
    private Furniture furniture;
    private Assets assets;
    private Particles particles;
    private Terrain ground3d;
    private Water water;
    private Model terrainModel;
    private ModelInstance terrain;
    private String terrainKey;
    private final List<ModelInstance> statics = new ArrayList<>();
    private final List<ModelInstance> fading = new ArrayList<>();
    private final List<Prop> props = new ArrayList<>();
    private final List<GateView> gateViews = new ArrayList<>();
    private final List<StandView> standViews = new ArrayList<>();
    private final HashMap<Integer, CharView> chars = new HashMap<>();
    private final ModelInstance[] kingInst = new ModelInstance[2];
    private final List<ModelInstance> pool = new ArrayList<>();
    private final List<Slash> slashes = new ArrayList<>();
    private final Array<ModelInstance> frame = new Array<>(false, 512);
    private final Array<ModelInstance> late = new Array<>(false, 128);
    private int poolUsed;
    private float time;
    private float camX = -1, camY, camDist = VIEW_DISTS[0];
    private Float overrideX, overrideY;
    private float overrideDist = -1;
    private final Vector3 tmp = new Vector3();
    private final Plane ground = new Plane(new Vector3(0, 1, 0), 0);

    private static final class GateView {
        int team, variant, state = -2;
        float x, y, z, yaw, shake;
        int lastHp;
        /** Porte dans son état actuel (null = en ruine). */
        ModelInstance wood;
        ModelInstance rubble;
    }

    private static final class StandView {
        ModelInstance figure;
        AnimationController anim;
    }

    private static final class CharView {
        int team = -1, cls = -1;
        ModelInstance inst, shadow, ring;
        AnimationController anim;
        String base = "";
        float scale, lastX, lastY, speed, koTime;
        boolean wasAlive = true;
    }

    private static final class Slash {
        float x, y, z, angle, life, delay, size;
    }

    public Scene3D(GameSession session, Object lock) {
        this.session = session;
        this.lock = lock;
    }

    public void setCameraOverride(float x, float y, float dist) {
        overrideX = x;
        overrideY = y;
        overrideDist = dist;
    }

    public void clearCameraOverride() {
        overrideX = null;
        overrideY = null;
    }

    public void create() {
        DefaultShader.Config cfg = new DefaultShader.Config();
        cfg.numBones = 48;
        cfg.numDirectionalLights = 1;
        cfg.numPointLights = 0;
        cfg.numSpotLights = 0;
        batch = new ModelBatch(new DefaultShaderProvider(cfg));
        env = new Environment();
        env.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.5f, 0.5f, 0.56f, 1f));
        env.add(new DirectionalLight().set(0.56f, 0.53f, 0.47f, -0.4f, -1f, -0.45f));
        cam = new PerspectiveCamera(40, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        cam.near = 3f; // meilleure précision de profondeur pour les détails au sol
        cam.far = 220f;
        models = new Models();
        trees = new Trees();
        gateModels = new GateModels();
        furniture = new Furniture();
        assets = new Assets();
        particles = new Particles(models.cube, models.disc);
        for (Assets.CharDef d : Assets.CHARS) assets.character(d.file); // préchargement
    }

    public void resize(int width, int height) {
        cam.viewportWidth = width;
        cam.viewportHeight = height;
    }

    // ------------------------------------------------------------------ outils

    static float sx(float x) { return x / T; }
    static float sz(float y) { return y / T; }

    static float groundY(GameMap m, float x, float y) {
        float h = m.groundZ(x, y) * Terrain.LEVEL;
        byte t = m.at(GameMap.tileOf(x), GameMap.tileOf(y));
        if (t == GameMap.SHALLOW) h -= Terrain.SHALLOW_D;
        return h;
    }

    private ModelInstance pooled(Model model) {
        ModelInstance mi;
        if (poolUsed < pool.size() && pool.get(poolUsed).model == model) {
            mi = pool.get(poolUsed);
        } else {
            mi = new ModelInstance(model);
            if (poolUsed < pool.size()) pool.set(poolUsed, mi);
            else pool.add(mi);
        }
        poolUsed++;
        frame.add(mi);
        return mi;
    }

    private static void tint(ModelInstance mi, Color c, float opacity) {
        Material mat = mi.materials.get(0);
        mat.set(ColorAttribute.createDiffuse(c));
        BlendingAttribute b = (BlendingAttribute) mat.get(BlendingAttribute.Type);
        if (b != null) b.opacity = opacity;
    }

    /** Calcule une fois pour toutes la sphère englobante de chaque élément de décor. */
    private void indexProps() {
        props.clear();
        BoundingBox bb = new BoundingBox();
        for (ModelInstance mi : statics) {
            Prop p = new Prop();
            p.mi = mi;
            mi.calculateBoundingBox(bb).mul(mi.transform);
            bb.getCenter(tmp);
            p.x = tmp.x;
            p.y = tmp.y;
            p.z = tmp.z;
            p.r = bb.getDimensions(tmp).len() / 2f;
            p.fades = fading.contains(mi);
            props.add(p);
        }
    }

    /** Ajoute le décor visible ; arbres et tours deviennent translucides devant un personnage ou un roi. */
    private void drawProps(World w, float dt) {
        for (Prop p : props) {
            if (!cam.frustum.sphereInFrustum(p.x, p.y, p.z, p.r)) continue;
            if (p.fades) {
                boolean hides = false;
                for (Player pl : w.players)
                    if (pl.alive && hides(p, pl.rx, pl.ry)) { hides = true; break; }
                if (!hides) for (King k : w.kings) if (hides(p, k.rx, k.ry)) { hides = true; break; }
                float a = p.alpha + ((hides ? 0.32f : 1f) - p.alpha) * Math.min(1f, dt * 10f);
                if (a > 0.98f) a = 1f;
                if (a != p.alpha) {
                    p.alpha = a;
                    for (Material mat : p.mi.materials) {
                        if (a >= 1f) mat.remove(BlendingAttribute.Type);
                        else mat.set(new BlendingAttribute(a));
                    }
                }
            }
            frame.add(p.mi);
        }
    }

    /** La caméra est au sud : un décor cache ce qui se trouve juste derrière lui (au nord). */
    private static boolean hides(Prop p, float wx, float wy) {
        float dx = Math.abs(sx(wx) - p.x), dz = p.z - sz(wy);
        return dx < p.r * 0.7f + 0.4f && dz > -0.6f && dz < p.r + 1.1f;
    }

    private void placeEnv(String name, float x, float y, float z, float yaw, float scale) {
        placeModel(assets.env(name), x, y, z, yaw, scale);
    }

    private void placeModel(Model model, float x, float y, float z, float yaw, float scale) {
        ModelInstance mi = new ModelInstance(model);
        mi.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw).scale(scale, scale, scale);
        statics.add(mi);
    }

    private static int hash(int x, int y) {
        int h = x * 73856093 ^ y * 19349663;
        return (h ^ (h >>> 13)) & 0x7fffffff;
    }

    /** Masque les accessoires inutiles et colore la cape aux couleurs de l'équipe. */
    private static void dress(ModelInstance mi, Assets.CharDef def, int team) {
        for (String acc : Assets.ACCESSORIES) {
            Node n = mi.getNode(acc, true);
            if (n == null) continue;
            boolean show = Arrays.asList(def.show).contains(acc);
            for (NodePart np : n.parts) np.enabled = show;
        }
        for (String cape : Assets.CAPES) {
            Node n = mi.getNode(cape, true);
            if (n == null) continue;
            for (NodePart np : n.parts) np.material = new Material("cape", ColorAttribute.createDiffuse(Models.TEAM[team]));
        }
    }

    // ------------------------------------------------------------------ décor

    private void buildMap(GameMap m) {
        if (terrainModel != null) terrainModel.dispose();
        if (ground3d == null) ground3d = new Terrain();
        terrainModel = ground3d.build(m);
        if (water != null) water.dispose();
        water = new Water(m);
        terrain = new ModelInstance(terrainModel);
        terrainKey = m.id + "@" + System.identityHashCode(m);
        statics.clear();
        fading.clear();
        gateViews.clear();
        standViews.clear();
        for (int y = 0; y < GameMap.H; y++)
            for (int x = 0; x < GameMap.W; x++) {
                byte t = m.at(x, y);
                float bx = x + 0.5f, bz = y + 0.5f, by = m.height(x, y) * Terrain.LEVEL;
                int h = hash(x, y);
                if (t == GameMap.TREE) {
                    placeModel(trees.tree(m.id, h), bx, by, bz, h % 360, 0.92f + (h % 5) * 0.05f);
                    fading.add(statics.get(statics.size() - 1));
                    ModelInstance shade = new ModelInstance(models.shadow);
                    shade.transform.setToTranslation(bx + 0.12f, by + 0.015f, bz + 0.1f).scale(2.1f, 1f, 1.9f);
                    statics.add(shade);
                } else if (t == GameMap.ORE) {
                    placeEnv("resource_stone", bx, by, bz, h % 360, 2.6f);
                    placeEnv("rock_single_B", bx + 0.35f, by, bz - 0.25f, h % 180, 2f);
                } else if (GameMap.gateTeam(t) >= 0) {
                    GateView g = new GateView();
                    g.team = GameMap.gateTeam(t);
                    boolean vertical = m.at(x, y - 1) == t || m.at(x, y + 1) == t;
                    g.variant = x + y;
                    g.x = bx;
                    g.y = by;
                    g.z = bz;
                    g.yaw = vertical ? 0 : 90;
                    g.rubble = new ModelInstance(models.rubble);
                    g.rubble.transform.setToTranslation(bx, by, bz).rotate(Vector3.Y, h % 360);
                    gateViews.add(g);
                } else if (t == GameMap.WATER && h % 9 == 0) {
                    placeEnv(h % 2 == 0 ? "waterlily_A" : "waterlily_B", bx, by - Terrain.SURFACE_D + 0.01f, bz, h % 360, 2.2f);
                } else if (t == GameMap.SHALLOW && h % 11 == 0) {
                    placeEnv("waterplant_A", bx, by - Terrain.SHALLOW_D, bz, h % 360, 2.2f);
                } else if (t == GameMap.GRASS && h % 37 == 0) {
                    placeEnv(h % 2 == 0 ? "rock_single_A" : "rock_single_C", bx, by, bz, h % 360, 1.6f);
                } else if (t == GameMap.GRASS && h % 9 == 0) {
                    // Buissons, fleurs, champignons et herbes : décor seulement, sans collision
                    placeModel(trees.plant(h / 9), bx + ((h >> 4) % 5 - 2) * 0.1f, by, bz + ((h >> 7) % 5 - 2) * 0.1f, h % 360, 1f);
                } else if (t == GameMap.BRIDGE) {
                    rails(m, x, y, by);
                }
            }
        castles(m);
        furnish(m);
        frameMountains();
        for (HatStand st : m.stands) {
            float gy = groundY(m, st.x, st.y);
            ModelInstance ped = new ModelInstance(models.pedestal);
            ped.transform.setToTranslation(sx(st.x), gy, sz(st.y));
            statics.add(ped);
            ModelInstance ring = new ModelInstance(models.standRing[st.team]);
            ring.transform.setToTranslation(sx(st.x), gy + 0.05f, sz(st.y));
            statics.add(ring);
            // Statue de la classe sur son socle : on voit tout de suite ce qu'on va devenir
            Assets.CharDef def = Assets.CHARS[st.cls.ordinal()];
            StandView sv = new StandView();
            sv.figure = new ModelInstance(assets.character(def.file));
            dress(sv.figure, def, st.team);
            float s = 0.8f * CHAR_H / assets.height(def.file);
            float yaw = (float) Math.toDegrees(Math.atan2(m.kingHomeX[st.team] - st.x, m.kingHomeY[st.team] - st.y));
            sv.figure.transform.setToTranslation(sx(st.x), gy + 0.24f, sz(st.y)).rotate(Vector3.Y, yaw).scale(s, s, s);
            sv.anim = new AnimationController(sv.figure);
            sv.anim.animate(def.idle, -1, 1f, null, 0f);
            standViews.add(sv);
        }
        for (int team = 0; team < 2; team++) {
            ModelInstance th = new ModelInstance(models.throne);
            float tx = m.throneX[team], ty = m.throneY[team];
            float yaw = (float) Math.toDegrees(Math.atan2(m.gateX[team] - tx, m.gateY[team] - ty));
            float gy = groundY(m, tx, ty);
            th.transform.setToTranslation(sx(tx), gy, sz(ty)).rotate(Vector3.Y, yaw);
            statics.add(th);
            String flag = team == 0 ? "flag_red" : "flag_blue";
            placeEnv(flag, sx(tx) - 0.9f, gy, sz(ty) - 0.9f, yaw, 4.5f);
            placeEnv(flag, sx(tx) + 0.9f, gy, sz(ty) - 0.9f, yaw, 4.5f);
        }
        indexProps();
        for (int t = 0; t < 2; t++) kingInst[t] = new ModelInstance(models.king[t]);
        chars.clear();
    }

    private void rails(GameMap m, int x, int y, float by) {
        float bx = x + 0.5f, bz = y + 0.5f;
        if (isWater(m.at(x, y - 1))) addRail(bx, by, y + 0.05f, 0);
        if (isWater(m.at(x, y + 1))) addRail(bx, by, y + 0.95f, 0);
        if (isWater(m.at(x - 1, y))) addRail(x + 0.05f, by, bz, 90);
        if (isWater(m.at(x + 1, y))) addRail(x + 0.95f, by, bz, 90);
    }

    private static boolean isWater(byte t) {
        return t == GameMap.WATER || t == GameMap.SHALLOW;
    }

    private void addRail(float x, float y, float z, float yaw) {
        ModelInstance r = new ModelInstance(models.rail);
        r.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw);
        statics.add(r);
    }

    /** Tours aux coins des châteaux et de part et d'autre de la porte, accessoires dans la cour. */
    private void castles(GameMap m) {
        for (int team = 0; team < 2; team++) {
            byte floor = team == 0 ? GameMap.FLOOR_RED : GameMap.FLOOR_BLUE;
            int x0 = GameMap.W, y0 = GameMap.H, x1 = -1, y1 = -1;
            for (int y = 0; y < GameMap.H; y++)
                for (int x = 0; x < GameMap.W; x++)
                    if (m.at(x, y) == floor) { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
            if (x1 < 0) continue;
            String tower = team == 0 ? "building_tower_B_red" : "building_tower_B_blue";
            String small = team == 0 ? "building_tower_A_red" : "building_tower_A_blue";
            int[][] corners = {{x0 - 1, y0 - 1}, {x1 + 1, y0 - 1}, {x0 - 1, y1 + 1}, {x1 + 1, y1 + 1}};
            for (int[] c : corners) {
                placeEnv(tower, c[0] + 0.5f, m.height(c[0], c[1]) * Terrain.LEVEL, c[1] + 0.5f, 0, 1.3f);
                fading.add(statics.get(statics.size() - 1));
            }
            int gx0 = GameMap.W, gy0 = GameMap.H, gx1 = -1, gy1 = -1;
            for (int[] g : m.gateTiles)
                if (g[2] == team) { gx0 = Math.min(gx0, g[0]); gy0 = Math.min(gy0, g[1]); gx1 = Math.max(gx1, g[0]); gy1 = Math.max(gy1, g[1]); }
            float base = gx1 >= 0 ? m.height(gx0, gy0) * Terrain.LEVEL : 0;
            if (gx1 >= 0) {
                if (gx0 == gx1) {
                    placeEnv(small, gx0 + 0.5f, base, gy0 - 0.5f, 0, 1.1f);
                    fading.add(statics.get(statics.size() - 1));
                    placeEnv(small, gx0 + 0.5f, base, gy1 + 1.5f, 0, 1.1f);
                    fading.add(statics.get(statics.size() - 1));
                } else {
                    placeEnv(small, gx0 - 0.5f, base, gy0 + 0.5f, 0, 1.1f);
                    fading.add(statics.get(statics.size() - 1));
                    placeEnv(small, gx1 + 1.5f, base, gy0 + 0.5f, 0, 1.1f);
                    fading.add(statics.get(statics.size() - 1));
                }
            }
            String[] props = {"barrel", "crate_A_big", "weaponrack", "bucket_arrows", "sack", "barrel"};
            int placed = m.furniture.isEmpty() ? 0 : 10; // déjà meublé par la carte
            for (int y = y0; y <= y1 && placed < 10; y++)
                for (int x = x0; x <= x1 && placed < 10; x++) {
                    if (m.at(x, y) != floor) continue;
                    boolean nearWall = m.at(x - 1, y) == GameMap.WALL || m.at(x + 1, y) == GameMap.WALL
                            || m.at(x, y - 1) == GameMap.WALL || m.at(x, y + 1) == GameMap.WALL;
                    if (!nearWall || nearSomething(m, x, y)) continue;
                    int h = hash(x, y);
                    if (h % 4 != 0) continue;
                    placeEnv(props[h % props.length], x + 0.5f, m.height(x, y) * Terrain.LEVEL, y + 0.5f, h % 360, 2.4f);
                    placed++;
                }
        }
    }

    /** Meubles de la carte, dos au mur le plus proche. */
    private void furnish(GameMap m) {
        for (int[] f : m.furniture) {
            int x = f[0], y = f[1], team = x < GameMap.W / 2 ? 0 : 1, h = hash(x, y);
            float by = m.height(x, y) * Terrain.LEVEL, yaw = 0;
            if (f[2] != 't' && f[2] != 'n') {
                if (m.at(x, y - 1) == GameMap.WALL) yaw = 0;
                else if (m.at(x, y + 1) == GameMap.WALL) yaw = 180;
                else if (m.at(x - 1, y) == GameMap.WALL) yaw = 90;
                else if (m.at(x + 1, y) == GameMap.WALL) yaw = 270;
            }
            Model model = furniture.get((char) f[2], team, h);
            if (model != null) placeModel(model, x + 0.5f, by, y + 0.5f, yaw, 1f);
            else placeEnv(h % 3 == 0 ? "crate_A_big" : "barrel", x + 0.5f, by, y + 0.5f, h % 360, 3f);
        }
    }

    private static boolean nearSomething(GameMap m, int x, int y) {
        float cx = (x + 0.5f) * T, cy = (y + 0.5f) * T;
        for (HatStand s : m.stands) if (World.dist(cx, cy, s.x, s.y) < 2.2f * T) return true;
        for (int t = 0; t < 2; t++) {
            if (World.dist(cx, cy, m.throneX[t], m.throneY[t]) < 3f * T) return true;
            if (World.dist(cx, cy, m.gateX[t], m.gateY[t]) < 3f * T) return true;
            for (int i = 0; i < m.spawnX[t].length; i++) if (World.dist(cx, cy, m.spawnX[t][i], m.spawnY[t][i]) < 1.5f * T) return true;
        }
        return false;
    }

    /** Montagnes et collines boisées tout autour de la carte. */
    private void frameMountains() {
        String[] big = {"mountain_A_grass_trees", "mountain_B_grass_trees", "mountain_C_grass", "hills_A_trees", "hills_B_trees"};
        int i = 0;
        for (float x = -2; x <= GameMap.W + 2; x += 3.2f, i++) {
            placeEnv(big[i % big.length], x, -0.2f, -2.6f, i * 47 % 360, 2.6f + (i % 3) * 0.4f);
            placeEnv(big[(i + 2) % big.length], x + 1.5f, -0.2f, GameMap.H + 2.6f, i * 31 % 360, 2.6f + (i % 2) * 0.5f);
        }
        for (float z = 0; z <= GameMap.H; z += 3.2f, i++) {
            placeEnv(big[i % big.length], -2.6f, -0.2f, z, i * 53 % 360, 2.8f);
            placeEnv(big[(i + 1) % big.length], GameMap.W + 2.6f, -0.2f, z + 1.5f, i * 17 % 360, 2.8f);
        }
    }

    // ------------------------------------------------------------------ image

    public void render(float dt) {
        time += dt;
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(0.55f, 0.78f, 0.95f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        frame.clear();
        poolUsed = 0;
        synchronized (lock) {
            World w = session.world();
            if (w == null) return;
            GameMap m = w.map;
            if (terrain == null || !terrainKey.equals(m.id + "@" + System.identityHashCode(m))) buildMap(m);
            consumeFx(w);
            placeCamera(w, dt);
            frame.add(terrain);
            drawProps(w, dt);
            for (StandView sv : standViews) {
                sv.figure.transform.getTranslation(tmp);
                if (!cam.frustum.sphereInFrustum(tmp.x, tmp.y + 0.6f, tmp.z, 1.5f)) continue;
                sv.anim.update(dt);
                frame.add(sv.figure);
            }
            drawGates(m, dt);
            drawKings(w);
            drawCharacters(w, dt);
            drawGuides(w);
            drawProjectiles(w);
            drawSlashes(dt);
            updateFloaters(dt);
            computeView();
        }
        particles.update(dt, frame);
        batch.begin(cam);
        late.clear();
        for (ModelInstance mi : frame) {
            if (mi.materials.size > 0 && mi.materials.get(0).has(BlendingAttribute.Type)) late.add(mi);
            else batch.render(mi, env);
        }
        batch.end();
        // L'eau passe avant les objets translucides : explosions et anneaux se dessinent par-dessus
        if (water != null) water.render(cam, time);
        batch.begin(cam);
        batch.render(late, env);
        batch.end();
    }

    /** Portes : modèle selon l'usure ou le renfort, secousse à chaque coup, éclats au changement d'état. */
    private void drawGates(GameMap m, float dt) {
        for (GateView g : gateViews) {
            int state = GateModels.state(m, g.team);
            if (state != g.state) {
                boolean first = g.state == -2, better = state >= 0 && m.gateHp[g.team] > g.lastHp;
                g.state = state;
                g.wood = state < 0 ? null : new ModelInstance(gateModels.get(state, g.variant));
                if (!first) {
                    if (better) particles.burst(g.x, g.y + 1f, g.z, 10, state >= GateModels.DAMAGE ? STEELC : GOLDC, 2.4f, 0.6f, 0.1f, 5f);
                    else particles.burst(g.x, g.y + 0.8f, g.z, state < 0 ? 22 : 12, WOODC, 3.4f, 0.8f, 0.2f, 9f);
                }
            }
            g.lastHp = m.gateHp[g.team];
            g.shake = Math.max(0, g.shake - dt * 4f);
            if (m.gateBroken[g.team]) frame.add(g.rubble);
            if (g.wood == null) continue;
            float wob = MathUtils.sin(time * 55f + g.variant) * g.shake;
            g.wood.transform.setToTranslation(g.x, g.y, g.z).rotate(Vector3.Y, g.yaw).rotate(Vector3.Z, wob * 4f);
            frame.add(g.wood);
        }
    }

    private void placeCamera(World w, float dt) {
        GameMap m = w.map;
        Player me = w.byId(session.localId());
        float tx, ty;
        if (overrideX != null) {
            tx = overrideX;
            ty = overrideY;
            camDist = overrideDist;
        } else if (me != null) {
            // Légère avance dans la direction du regard : on voit ce qui arrive
            tx = me.rx + (float) Math.cos(me.angle) * 24f;
            ty = me.ry + (float) Math.sin(me.angle) * 24f;
            camDist = viewDist;
        } else {
            tx = GameMap.W * T / 2;
            ty = GameMap.H * T / 2;
        }
        if (camX < 0 || overrideX != null) { camX = tx; camY = ty; }
        else {
            float k = 1f - (float) Math.exp(-dt * 6f);
            camX += (tx - camX) * k;
            camY += (ty - camY) * k;
        }
        shake = Math.max(0, shake - dt * 3f);
        float jx = shake > 0 ? MathUtils.random(-1f, 1f) * shake * 0.2f : 0, jz = shake > 0 ? MathUtils.random(-1f, 1f) * shake * 0.2f : 0;
        float gy = groundY(m, camX, camY);
        float pitch = (float) Math.toRadians(56);
        float px = sx(camX) + jx, pz = sz(camY) + jz;
        cam.position.set(px, gy + camDist * (float) Math.sin(pitch), pz + camDist * (float) Math.cos(pitch));
        cam.up.set(0, 1, 0);
        cam.direction.set(0, 0, -1);
        cam.lookAt(px, gy, pz);
        cam.update();
    }

    // ------------------------------------------------------------------ effets

    private void floater(float x, float y, float z, String text, int color) {
        Floater f = new Floater();
        f.x = x;
        f.y = y;
        f.z = z;
        f.text = text;
        f.color = color;
        floaters.add(f);
        if (floaters.size() > 40) floaters.remove(0);
    }

    private void updateFloaters(float dt) {
        for (Iterator<Floater> it = floaters.iterator(); it.hasNext(); ) {
            Floater f = it.next();
            f.life -= dt * 0.9f;
            f.y += dt * 0.9f;
            if (f.life <= 0) it.remove();
        }
    }

    private static final Color STEELC = new Color(0.78f, 0.86f, 0.95f, 1f);
    private static final Color SPLASH = new Color(0.85f, 0.97f, 1f, 1f);
    private static final Color SPARK = new Color(1f, 0.95f, 0.6f, 1f), DUST = new Color(0.85f, 0.8f, 0.7f, 0.8f),
            HEALC = new Color(0.4f, 1f, 0.6f, 1f), WOODC = new Color(0.55f, 0.36f, 0.18f, 1f),
            STONEC = new Color(0.6f, 0.58f, 0.62f, 1f), GOLDC = new Color(1f, 0.82f, 0.25f, 1f),
            SMOKE = new Color(0.9f, 0.9f, 0.92f, 0.9f), FIRE = new Color(1f, 0.55f, 0.1f, 1f),
            DANGER = new Color(1f, 0.2f, 0.15f, 1f), TARGET = new Color(1f, 0.3f, 0.2f, 1f);

    private void consumeFx(World w) {
        GameMap m = w.map;
        int me = session.localId();
        Player mePlayer = w.byId(me);
        for (Fx f : w.fxRender) {
            if (fxListener != null) fxListener.onFx(f, mePlayer);
            float x = sx(f.x), z = sz(f.y), y = groundY(m, f.x, f.y);
            CharView v = chars.get((int) f.who);
            boolean animOk = v != null && v.anim != null && v.koTime <= 0;
            switch (f.type) {
                case Fx.SWING: {
                    if (animOk) playAttack(v);
                    Player p = w.byId(f.who);
                    Slash s = new Slash();
                    s.x = x;
                    s.z = z;
                    s.y = y + 0.55f;
                    s.angle = f.a;
                    s.delay = p != null && p.bot ? 0.26f : 0.16f;
                    s.life = 0.22f;
                    s.size = p != null && p.cls == PlayerClass.GUERRIER ? 1.5f : 1.2f;
                    slashes.add(s);
                    break;
                }
                case Fx.SHOOT:
                    if (animOk) playAttack(v);
                    break;
                case Fx.HIT:
                    particles.burst(x, y + 0.6f, z, 9, SPARK, 3.2f, 0.35f, 0.09f, 9f);
                    floater(x, y + 1.6f, z, "-" + Math.round(f.v), f.who == me ? 0xFF5252 : 0xFFFFFF);
                    if (f.who == me) shake = Math.min(1f, shake + 0.6f);
                    if (animOk) v.anim.action("Hit_A", 1, 2f, null, 0.05f);
                    break;
                case Fx.HEAL:
                    for (int i = 0; i < 6; i++)
                        particles.spawn(x + MathUtils.random(-0.3f, 0.3f), y + 0.3f, z + MathUtils.random(-0.3f, 0.3f),
                                0, 1.4f, 0, 0.7f, 0.1f, HEALC, 0, 0, false);
                    floater(x, y + 1.6f, z, "+" + Math.round(f.v), 0x69F0AE);
                    break;
                case Fx.KO:
                    particles.burst(x, y + 0.4f, z, 14, SMOKE, 2.2f, 0.7f, 0.22f, 1f);
                    break;
                case Fx.GATE:
                    particles.burst(x, y + 0.8f, z, 8, f.v > 0 ? GOLDC : m.gateReinforcement(f.team & 1) > 0 ? STEELC : WOODC, 2.8f, 0.5f, 0.12f, 9f);
                    if (f.v < 0) for (GateView g : gateViews) if (g.team == f.team) g.shake = 1f;
                    break;
                case Fx.MINE:
                    particles.burst(x, y + 0.5f, z, 7, f.v >= 4 ? GOLDC : STONEC, 2.6f, 0.5f, 0.1f, 9f);
                    if (f.v >= 4) floater(x, y + 1.4f, z, "Minerai !", 0xFFD54F);
                    break;
                case Fx.DASH:
                    for (int i = 0; i < 5; i++)
                        particles.spawn(x + MathUtils.random(-0.2f, 0.2f), y + 0.1f, z + MathUtils.random(-0.2f, 0.2f),
                                0, 0.4f, 0, 0.45f, 0.18f, DUST, 0, 1.5f, false);
                    if (animOk) v.anim.action("Dodge_Forward", 1, 1.8f, null, 0.05f);
                    break;
                case Fx.GRAB:
                case Fx.CAPTURE:
                case Fx.CLASS:
                case Fx.ARMOR: {
                    Color c = f.type == Fx.CLASS ? Models.TEAM[Math.max(0, Math.min(1, f.team))] : GOLDC;
                    particles.burst(x, y + 0.8f, z, f.type == Fx.CAPTURE ? 30 : 14, c, 3f, 0.8f, 0.1f, 4f);
                    if (f.type == Fx.CLASS && f.who == me) floater(x, y + 1.7f, z, PlayerClass.V[(int) f.v].label + " !", 0xFFE082);
                    if (f.type == Fx.ARMOR) floater(x, y + 1.7f, z, "Armure " + Math.round(f.v), 0xCFD8DC);
                    if (f.type == Fx.GRAB && animOk) v.anim.action("PickUp", 1, 2f, null, 0.05f);
                    break;
                }
                default:
                    break;
            }
        }
        w.fxRender.clear();
    }

    private void playAttack(CharView v) {
        Assets.CharDef def = Assets.CHARS[v.cls];
        v.anim.action(def.attack, 1, def.attackSpeed, null, 0.05f);
    }

    private void drawSlashes(float dt) {
        for (Iterator<Slash> it = slashes.iterator(); it.hasNext(); ) {
            Slash s = it.next();
            if (s.delay > 0) { s.delay -= dt; continue; }
            s.life -= dt;
            if (s.life <= 0) { it.remove(); continue; }
            float f = s.life / 0.22f;
            ModelInstance mi = pooled(models.slash);
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(s.angle), Math.sin(s.angle)));
            float sc = s.size * (1.15f - 0.25f * f);
            mi.transform.setToTranslation(s.x, s.y, s.z).rotate(Vector3.Y, yaw + (1 - f) * 40f - 20f).scale(sc, 1, sc);
            tint(mi, Color.WHITE, 0.85f * f);
        }
    }

    // ------------------------------------------------------------------ rois

    private void drawKings(World w) {
        GameMap m = w.map;
        for (King k : w.kings) {
            ModelInstance mi = kingInst[k.team];
            float x, y, lift = 0, scale = 1.45f;
            if (k.state == King.CARRIED) {
                Player c = w.byId(k.carrier);
                if (c == null) continue;
                x = c.rx;
                y = c.ry;
                lift = CHAR_H * 0.95f + 0.05f * Math.abs(MathUtils.sin(time * 9));
                scale = 1.05f;
            } else {
                x = k.rx;
                y = k.ry;
                if (k.state == King.DROPPED) lift = 0.05f + 0.1f * Math.abs(MathUtils.sin(time * 4));
            }
            float gy = groundY(m, x, y) + lift;
            float yaw = k.state == King.HOME ? (float) Math.toDegrees(Math.atan2(m.gateX[k.team] - x, m.gateY[k.team] - y))
                    : k.state == King.DROPPED ? time * 60f : 0;
            mi.transform.setToTranslation(sx(x), gy, sz(y)).rotate(Vector3.Y, yaw).scale(scale, scale, scale);
            frame.add(mi);
            if (k.state != King.CARRIED) {
                ModelInstance sh = pooled(models.shadow);
                sh.transform.setToTranslation(sx(x), groundY(m, x, y) + 0.02f, sz(y)).scale(1.5f, 1f, 1.5f);
            }
            for (int i = 0; i < k.armor; i++) {
                ModelInstance pl = pooled(models.armorPlate);
                double a = i * Math.PI * 2 / King.MAX_ARMOR;
                float r = 0.4f * scale;
                pl.transform.setToTranslation(sx(x) + (float) Math.sin(a) * r, gy + 0.45f * scale, sz(y) + (float) Math.cos(a) * r)
                        .rotate(Vector3.Y, (float) Math.toDegrees(a)).scale(scale, scale, scale);
            }
        }
    }

    // ------------------------------------------------------------------ personnages

    private void drawCharacters(World w, float dt) {
        GameMap m = w.map;
        int me = session.localId();
        for (Iterator<Integer> it = chars.keySet().iterator(); it.hasNext(); )
            if (w.byId(it.next()) == null) it.remove();
        for (Player p : w.players) {
            CharView v = chars.get(p.id);
            if (v == null) {
                v = new CharView();
                v.lastX = p.rx;
                v.lastY = p.ry;
                v.shadow = new ModelInstance(models.shadow);
                v.ring = new ModelInstance(models.ring);
                chars.put(p.id, v);
            }
            if (v.team != p.team || v.cls != p.cls.ordinal()) {
                v.team = p.team;
                v.cls = p.cls.ordinal();
                Assets.CharDef def = Assets.CHARS[v.cls];
                v.inst = new ModelInstance(assets.character(def.file));
                dress(v.inst, def, p.team);
                v.scale = CHAR_H / assets.height(def.file);
                v.anim = new AnimationController(v.inst);
                v.base = "";
            }
            Assets.CharDef def = Assets.CHARS[v.cls];
            float moved = World.dist(p.rx, p.ry, v.lastX, v.lastY);
            v.lastX = p.rx;
            v.lastY = p.ry;
            float spd = dt > 0 ? moved / dt : 0;
            v.speed += (spd - v.speed) * Math.min(1f, dt * 10f);

            if (!p.alive) {
                if (v.wasAlive) {
                    v.wasAlive = false;
                    v.koTime = 1.4f;
                    v.anim.animate("Death_A", 1, 1.2f, null, 0.1f);
                    v.base = "Death_A";
                }
                v.koTime -= dt;
                if (v.koTime <= 0) continue;
            } else if (!v.wasAlive) {
                v.wasAlive = true;
                v.koTime = 0;
                v.base = "";
            }

            if (p.alive) {
                boolean moving = v.speed > 25f;
                String want = moving ? def.run : def.idle;
                if (p.carrying >= 0) want = moving ? "Running_B" : "Idle";
                if (!want.equals(v.base)) {
                    v.base = want;
                    v.anim.animate(want, -1, 1f, null, 0.15f);
                }
                if (moving && v.anim.current != null) v.anim.current.speed = Math.max(0.6f, Math.min(1.6f, v.speed / 110f));
            }
            v.anim.update(dt);

            float x = sx(p.rx), z = sz(p.ry);
            float gy = groundY(m, p.rx, p.ry);
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(p.angle), Math.sin(p.angle)));
            v.inst.transform.setToTranslation(x, gy, z).rotate(Vector3.Y, yaw).scale(v.scale, v.scale, v.scale);
            for (Material mat : v.inst.materials) {
                if (p.hurtAnim > 0) mat.set(ColorAttribute.createEmissive(0.6f, 0.15f, 0.15f, 1f));
                else mat.remove(ColorAttribute.Emissive);
            }
            frame.add(v.inst);
            // Éclaboussures quand on court dans l'eau
            if (p.alive && v.speed > 25f && m.at(GameMap.tileOf(p.rx), GameMap.tileOf(p.ry)) == GameMap.SHALLOW && MathUtils.randomBoolean(0.35f))
                particles.spawn(x + MathUtils.random(-0.2f, 0.2f), gy + 0.2f, z + MathUtils.random(-0.15f, 0.15f), MathUtils.random(-0.8f, 0.8f), 1.6f,
                        MathUtils.random(-0.8f, 0.8f), 0.4f, 0.09f, SPLASH, 7f, 0, false);
            if (p.alive) {
                v.shadow.transform.setToTranslation(x, gy + 0.02f, z);
                frame.add(v.shadow);
                v.ring.transform.setToTranslation(x, gy + 0.04f, z).scale(1.15f, 1f, 1.15f);
                tint(v.ring, p.id == me ? Color.WHITE : Models.TEAM[p.team], p.id == me ? 0.95f : 0.75f);
                frame.add(v.ring);
            }
            // Coup ennemi en préparation : zone rouge au sol = « attention, ça va frapper ici »
            if (p.alive && p.windup > 0 && p.cls.melee()) {
                Player meP = w.byId(me);
                if (meP == null || meP.team != p.team) {
                    ModelInstance sec = pooled(models.sector);
                    float r = (p.cls.reach + World.PR) / T;
                    sec.transform.setToTranslation(x, gy + 0.05f, z).rotate(Vector3.Y, yaw).scale(r, 1, r);
                    tint(sec, DANGER, 0.45f);
                }
            }
            if (p.ore && p.alive) {
                ModelInstance o = pooled(models.cube);
                o.transform.setToTranslation(x, gy + CHAR_H + 0.2f, z).rotate(Vector3.Y, time * 90f).scale(0.22f, 0.22f, 0.22f);
                tint(o, GOLDC, 1f);
            }
        }
    }

    /** Balise d'objectif, flèche au sol, cible de la visée assistée, ligne ou cône de visée. */
    private void drawGuides(World w) {
        GameMap m = w.map;
        Player me = w.byId(session.localId());
        if (me == null || !me.alive || w.phase != World.PLAYING) return;
        King own = w.kings[me.team], enemy = w.kings[1 - me.team];
        float ox, oy;
        Color col;
        if (me.carrying >= 0) {
            ox = m.throneX[me.team]; oy = m.throneY[me.team]; col = Models.GOLD;
        } else if (own.state == King.CARRIED) {
            Player thief = w.byId(own.carrier);
            if (thief == null) return;
            ox = thief.rx; oy = thief.ry; col = DANGER;
        } else if (own.state == King.DROPPED) {
            ox = own.rx; oy = own.ry; col = Models.TEAM[me.team];
        } else if (enemy.state == King.CARRIED) {
            Player c = w.byId(enemy.carrier);
            if (c == null) return;
            ox = c.rx; oy = c.ry; col = new Color(0.5f, 1f, 0.5f, 1f);
        } else {
            ox = enemy.rx; oy = enemy.ry; col = Models.GOLD;
        }
        ModelInstance b = pooled(models.beam);
        float pulse = 1f + 0.1f * MathUtils.sin(time * 4);
        b.transform.setToTranslation(sx(ox), groundY(m, ox, oy), sz(oy)).scale(pulse, 1, pulse);
        tint(b, col, 0.22f + 0.08f * MathUtils.sin(time * 4));
        float d = World.dist(me.rx, me.ry, ox, oy);
        if (d > 3 * T) {
            float a = (float) Math.atan2(oy - me.ry, ox - me.rx);
            ModelInstance ar = pooled(models.sector);
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(a), Math.sin(a)));
            float gx = me.rx + (float) Math.cos(a) * 42f, gz = me.ry + (float) Math.sin(a) * 42f;
            ar.transform.setToTranslation(sx(gx), groundY(m, gx, gz) + 0.06f, sz(gz)).rotate(Vector3.Y, yaw).scale(0.55f, 1, 0.75f);
            tint(ar, col, 0.8f);
        }
        Player t = w.previewTarget(me, aiming);
        if (t != null) {
            ModelInstance r = pooled(models.ring);
            float s = 1.5f + 0.12f * MathUtils.sin(time * 10);
            r.transform.setToTranslation(sx(t.rx), groundY(m, t.rx, t.ry) + 0.07f, sz(t.ry)).scale(s, 1, s);
            tint(r, t.team == me.team ? HEALC : TARGET, 0.9f);
        }
        if (aiming) {
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(aimAngle), Math.sin(aimAngle)));
            float gy = groundY(m, me.rx, me.ry) + 0.06f;
            if (me.cls.melee()) {
                ModelInstance s = pooled(models.sector);
                float r = (me.cls.reach + World.PR) / T;
                s.transform.setToTranslation(sx(me.rx), gy, sz(me.ry)).rotate(Vector3.Y, yaw).scale(r, 1, r);
                tint(s, Color.WHITE, 0.4f);
            } else {
                ModelInstance l = pooled(models.line);
                float len = me.cls.attackRange() * (1f + 0.15f * m.heightAt(me.x, me.y)) / T;
                l.transform.setToTranslation(sx(me.rx), gy, sz(me.ry)).rotate(Vector3.Y, yaw).scale(1, 1, len);
                tint(l, Color.WHITE, 0.55f);
            }
        }
    }

    private void drawProjectiles(World w) {
        GameMap m = w.map;
        float lag = w.renderLag;
        for (Projectile pr : w.projectiles) {
            float x = pr.x + pr.vx * lag, y = pr.y + pr.vy * lag;
            float gy = Math.max(groundY(m, x, y), pr.z * Terrain.LEVEL) + 0.7f;
            float yaw = (float) Math.toDegrees(Math.atan2(pr.vx, pr.vy));
            if (pr.type == Projectile.ARROW) {
                ModelInstance mi = pooled(assets.arrow());
                mi.transform.setToTranslation(sx(x), gy, sz(y)).rotate(Vector3.Y, yaw).rotate(Vector3.X, 90).scale(0.8f, 0.8f, 0.8f);
            } else {
                ModelInstance mi = pooled(pr.type == Projectile.FIREBALL ? models.fireball : models.heal);
                float s = 1f + 0.15f * MathUtils.sin(time * 30);
                mi.transform.setToTranslation(sx(x), gy, sz(y)).scale(s, s, s);
                if (MathUtils.randomBoolean(0.6f))
                    particles.spawn(sx(x), gy, sz(y), MathUtils.random(-0.3f, 0.3f), 0.3f, MathUtils.random(-0.3f, 0.3f), 0.3f, 0.14f,
                            pr.type == Projectile.FIREBALL ? FIRE : HEALC, 0, -0.5f, false);
            }
        }
        for (float[] b : w.blasts) {
            float f = Math.max(0, b[2] / 0.35f);
            float s = 2.6f * (1.2f - f * 0.6f);
            ModelInstance mi = pooled(models.blast);
            mi.transform.setToTranslation(sx(b[0]), groundY(m, b[0], b[1]) + 0.3f, sz(b[1])).scale(s, s * 0.6f, s);
            tint(mi, FIRE, 0.45f * f);
            if (f > 0.9f) particles.burst(sx(b[0]), groundY(m, b[0], b[1]) + 0.4f, sz(b[1]), 10, FIRE, 3.5f, 0.45f, 0.14f, 6f);
        }
    }

    private void computeView() {
        int sw = Gdx.graphics.getWidth(), sh = Gdx.graphics.getHeight();
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float[][] corners = {{0, 0}, {sw, 0}, {0, sh}, {sw, sh}};
        for (float[] c : corners) {
            Ray r = cam.getPickRay(c[0], c[1]);
            if (Intersector.intersectRayPlane(r, ground, tmp)) {
                minX = Math.min(minX, tmp.x * T);
                maxX = Math.max(maxX, tmp.x * T);
                minY = Math.min(minY, tmp.z * T);
                maxY = Math.max(maxY, tmp.z * T);
            }
        }
        viewBounds[0] = minX;
        viewBounds[1] = minY;
        viewBounds[2] = maxX;
        viewBounds[3] = maxY;
    }

    /** Projette un point du monde (coordonnées jeu + hauteur en cases) à l'écran ; y vers le haut. */
    public Vector3 project(GameMap m, float x, float y, float lift, Vector3 out) {
        out.set(sx(x), groundY(m, x, y) + lift, sz(y));
        return cam.project(out);
    }

    public Vector3 projectRaw(float x, float y, float z, Vector3 out) {
        return cam.project(out.set(x, y, z));
    }

    @Override
    public void dispose() {
        batch.dispose();
        models.dispose();
        trees.dispose();
        gateModels.dispose();
        furniture.dispose();
        assets.dispose();
        if (ground3d != null) ground3d.dispose();
        if (water != null) water.dispose();
        if (terrainModel != null) terrainModel.dispose();
    }
}
