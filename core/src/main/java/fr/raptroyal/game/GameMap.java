package fr.raptroyal.game;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Carte à relief chargée depuis un fichier texte (voir core/src/main/resources/maps/).
 * Chaque case a un type et une hauteur (0 à 9). Entre deux hauteurs différentes il y a une
 * falaise infranchissable, sauf si l'une des cases est une pente ('/') : une pente de hauteur h
 * relie le niveau h au niveau h+1.
 */
public final class GameMap {
    public static final int T = 32;          // taille d'une case (unités monde)
    public static final int W = 64, H = 36;  // toutes les cartes ont cette taille
    public static final byte GRASS = 0, WALL = 1, WATER = 2, TREE = 3, GATE_RED = 4, GATE_BLUE = 5,
            FLOOR_RED = 6, FLOOR_BLUE = 7, BRIDGE = 8, ORE = 9, SHALLOW = 10, SLOPE = 11, FURNITURE = 12;
    public static final int GATE_MAX_HP = 600;
    /** Solidité d'une porte entièrement renforcée, et seuils des deux niveaux de renfort. */
    public static final int GATE_TOP_HP = 1200, GATE_IRON_HP = 750, GATE_STEEL_HP = 1000;
    /** Cartes fournies avec le jeu (fichiers maps/<id>.txt). */
    public static final String[] BUILT_IN = {"vallee", "lac", "collines", "forteresses", "citadelle"};

    public final String id, name, description, source;
    public final byte[] tiles = new byte[W * H];
    public final byte[] heights = new byte[W * H];
    /** Direction de montée des pentes : 0 aucune, 1 +x, 2 -x, 3 +y, 4 -y. */
    public final byte[] slopeDir = new byte[W * H];
    /** Cloison intérieure (basse, sans créneaux) : le type de case reste WALL. */
    public final boolean[] inner = new boolean[W * H];
    /** Tapis aux couleurs du château. */
    public final boolean[] carpet = new boolean[W * H];
    /** Meubles : {x, y, caractère du fichier}. */
    public final List<int[]> furniture = new ArrayList<>();
    public final int[] gateHp = {GATE_MAX_HP, GATE_MAX_HP};
    /** Porte détruite : reste ouverte tant qu'elle n'est pas réparée à 100 %. */
    public final boolean[] gateBroken = new boolean[2];
    /** Cases de porte : {x, y, équipe}. */
    public final List<int[]> gateTiles = new ArrayList<>();
    public final float[] gateX = new float[2], gateY = new float[2];
    /** Point (côté intérieur) où un ouvrier se place pour réparer sa porte. */
    public final float[] repairX = new float[2], repairY = new float[2];
    public final List<HatStand> stands = new ArrayList<>();
    public final List<int[]> ores = new ArrayList<>();
    public final float[] throneX = new float[2], throneY = new float[2];
    public final float[] kingHomeX = new float[2], kingHomeY = new float[2];
    public final float[][] spawnX = new float[2][], spawnY = new float[2][];
    /** Ordonnées (monde) des passages au centre de la carte : couloirs d'attaque des bots. */
    public float[] laneY;

    private GameMap(String id, String name, String description, String source) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.source = source;
    }

    // ------------------------------------------------------------------ chargement

    public static GameMap load(String id) {
        try (InputStream in = GameMap.class.getResourceAsStream("/maps/" + id + ".txt")) {
            if (in == null) throw new IllegalArgumentException("Carte introuvable : " + id);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return parse(id, new String(b.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Format :
     * <pre>
     * name=Nom affiché
     * description=Une phrase
     * ---
     * 36 lignes de 64 caractères (types de case)
     * ---
     * 36 lignes de 64 chiffres (hauteurs)
     * </pre>
     * Caractères : . herbe, # mur, ~ eau profonde, , eau peu profonde, T arbre, * minerai, = pont,
     * / pente, r/b sol de château, ]/[ porte rouge/bleue, @/&amp; trône rouge/bleu,
     * K/k roi rouge/bleu, P/p apparition rouge/bleue, G A M S O / g a m s o chapeaux
     * i cloison, q tapis, meubles : t table, l bibliothèque, f cheminée, c coffre, d lit, v tonneau,
     * e râtelier, n chandelier,
     * (Guerrier, Archer, Mage, Soigneur, Ouvrier) rouges/bleus.
     */
    public static GameMap parse(String id, String text) {
        String[] lines = text.replace("\r", "").split("\n", -1);
        String name = id, desc = "";
        int i = 0;
        for (; i < lines.length && !lines[i].startsWith("---"); i++) {
            String l = lines[i];
            if (l.startsWith("name=")) name = l.substring(5).trim();
            else if (l.startsWith("description=")) desc = l.substring(12).trim();
        }
        i++;
        if (i + H > lines.length) throw new IllegalArgumentException(id + " : grille des cases incomplète");
        GameMap m = new GameMap(id, name, desc, text);
        List<float[]> sp0 = new ArrayList<>(), sp1 = new ArrayList<>();
        boolean[] throne = new boolean[2], king = new boolean[2];
        for (int y = 0; y < H; y++, i++) {
            String l = lines[i];
            if (l.length() < W) throw new IllegalArgumentException(id + " : ligne de cases " + y + " trop courte (" + l.length() + ")");
            for (int x = 0; x < W; x++) {
                char c = l.charAt(x);
                byte t;
                float cx = (x + 0.5f) * T, cy = (y + 0.5f) * T;
                switch (c) {
                    case '.': t = GRASS; break;
                    case '#': t = WALL; break;
                    case 'i': t = WALL; m.inner[y * W + x] = true; break;
                    case 'q': t = floorOf(x); m.carpet[y * W + x] = true; break;
                    case 't': case 'l': case 'f': case 'c': case 'd': case 'v': case 'e': case 'n':
                        t = FURNITURE; m.furniture.add(new int[]{x, y, c}); break;
                    case '~': t = WATER; break;
                    case ',': t = SHALLOW; break;
                    case 'T': t = TREE; break;
                    case '*': t = ORE; m.ores.add(new int[]{x, y}); break;
                    case '=': t = BRIDGE; break;
                    case '/': t = SLOPE; break;
                    case 'r': t = FLOOR_RED; break;
                    case 'b': t = FLOOR_BLUE; break;
                    case ']': t = GATE_RED; m.gateTiles.add(new int[]{x, y, 0}); break;
                    case '[': t = GATE_BLUE; m.gateTiles.add(new int[]{x, y, 1}); break;
                    case '@': t = FLOOR_RED; m.throneX[0] = cx; m.throneY[0] = cy; throne[0] = true; break;
                    case '&': t = FLOOR_BLUE; m.throneX[1] = cx; m.throneY[1] = cy; throne[1] = true; break;
                    case 'K': t = FLOOR_RED; m.kingHomeX[0] = cx; m.kingHomeY[0] = cy; king[0] = true; break;
                    case 'k': t = FLOOR_BLUE; m.kingHomeX[1] = cx; m.kingHomeY[1] = cy; king[1] = true; break;
                    case 'P': t = FLOOR_RED; sp0.add(new float[]{cx, cy}); break;
                    case 'p': t = FLOOR_BLUE; sp1.add(new float[]{cx, cy}); break;
                    default: {
                        PlayerClass pc = standClass(Character.toUpperCase(c));
                        if (pc == null) throw new IllegalArgumentException(id + " : caractère inconnu '" + c + "' en " + x + "," + y);
                        int team = Character.isUpperCase(c) ? 0 : 1;
                        t = team == 0 ? FLOOR_RED : FLOOR_BLUE;
                        m.stands.add(new HatStand(team, pc, cx, cy));
                    }
                }
                m.tiles[y * W + x] = t;
            }
        }
        while (i < lines.length && !lines[i].startsWith("---")) i++;
        i++;
        if (i + H > lines.length) throw new IllegalArgumentException(id + " : grille des hauteurs incomplète");
        for (int y = 0; y < H; y++, i++) {
            String l = lines[i];
            if (l.length() < W) throw new IllegalArgumentException(id + " : ligne de hauteurs " + y + " trop courte");
            for (int x = 0; x < W; x++) {
                char c = l.charAt(x);
                if (c < '0' || c > '9') throw new IllegalArgumentException(id + " : hauteur invalide '" + c + "' en " + x + "," + y);
                m.heights[y * W + x] = (byte) (c - '0');
            }
        }
        for (int t = 0; t < 2; t++) {
            if (!throne[t] || !king[t]) throw new IllegalArgumentException(id + " : trône ou roi manquant pour l'équipe " + t);
        }
        if (sp0.isEmpty() || sp1.isEmpty()) throw new IllegalArgumentException(id + " : points d'apparition manquants");
        m.spawnX[0] = new float[sp0.size()]; m.spawnY[0] = new float[sp0.size()];
        for (int k = 0; k < sp0.size(); k++) { m.spawnX[0][k] = sp0.get(k)[0]; m.spawnY[0][k] = sp0.get(k)[1]; }
        m.spawnX[1] = new float[sp1.size()]; m.spawnY[1] = new float[sp1.size()];
        for (int k = 0; k < sp1.size(); k++) { m.spawnX[1][k] = sp1.get(k)[0]; m.spawnY[1][k] = sp1.get(k)[1]; }
        m.computeSlopes();
        m.computeGates();
        m.computeLanes();
        return m;
    }

    private static PlayerClass standClass(char c) {
        switch (c) {
            case 'G': return PlayerClass.GUERRIER;
            case 'A': return PlayerClass.ARCHER;
            case 'M': return PlayerClass.MAGE;
            case 'S': return PlayerClass.SOIGNEUR;
            case 'O': return PlayerClass.OUVRIER;
            default: return null;
        }
    }

    /** Sol du château de cette moitié de carte. */
    private static byte floorOf(int x) {
        return x < W / 2 ? FLOOR_RED : FLOOR_BLUE;
    }

    /** Pente à l'intérieur d'un château : dessinée comme un escalier. */
    public boolean stairs(int x, int y) {
        if (at(x, y) != SLOPE) return false;
        return isFloor(at(x - 1, y)) || isFloor(at(x + 1, y)) || isFloor(at(x, y - 1)) || isFloor(at(x, y + 1));
    }

    private static boolean isFloor(byte t) {
        return t == FLOOR_RED || t == FLOOR_BLUE;
    }

    private void computeSlopes() {
        for (int t = 0; t < 2; t++) { // le tapis passe aussi sous le roi
            int kx = tileOf(kingHomeX[t]), ky = tileOf(kingHomeY[t]);
            if (carpet[ky * W + kx - 1] && carpet[ky * W + kx + 1]) carpet[ky * W + kx] = true;
        }
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                if (at(x, y) != SLOPE) continue;
                int h = height(x, y);
                for (int d = 0; d < 4; d++) {
                    int nx = x + dirs[d][0], ny = y + dirs[d][1];
                    if (height(nx, ny) == h + 1 && at(nx, ny) != WALL) { slopeDir[y * W + x] = (byte) (d + 1); break; }
                }
            }
    }

    private void computeGates() {
        for (int team = 0; team < 2; team++) {
            float sx = 0, sy = 0;
            int n = 0;
            for (int[] g : gateTiles) if (g[2] == team) { sx += (g[0] + 0.5f) * T; sy += (g[1] + 0.5f) * T; n++; }
            if (n == 0) throw new IllegalArgumentException(id + " : porte manquante pour l'équipe " + team);
            gateX[team] = sx / n;
            gateY[team] = sy / n;
            byte floor = team == 0 ? FLOOR_RED : FLOOR_BLUE;
            float best = Float.MAX_VALUE;
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] g : gateTiles) {
                if (g[2] != team) continue;
                for (int[] d : dirs) {
                    int nx = g[0] + d[0], ny = g[1] + d[1];
                    if (at(nx, ny) != floor) continue;
                    float px = (nx + 0.5f) * T, py = (ny + 0.5f) * T;
                    float dd = (px - gateX[team]) * (px - gateX[team]) + (py - gateY[team]) * (py - gateY[team]);
                    if (dd < best) { best = dd; repairX[team] = px; repairY[team] = py; }
                }
            }
            if (best == Float.MAX_VALUE) { repairX[team] = gateX[team]; repairY[team] = gateY[team]; }
        }
    }

    private void computeLanes() {
        List<Float> lanes = new ArrayList<>();
        int x0 = W / 2 - 1, x1 = W / 2;
        int start = -1;
        for (int y = 0; y <= H; y++) {
            boolean ok = y < H && passableNav(x0, y) && passableNav(x1, y) && canStep(x0, y, x1, y);
            if (ok && start < 0) start = y;
            if (!ok && start >= 0) {
                int len = y - start;
                int parts = len >= 18 ? 3 : len >= 10 ? 2 : 1; // long passage : plusieurs couloirs
                for (int k = 0; k < parts; k++) lanes.add((start + len * (k + 0.5f) / parts) * T);
                start = -1;
            }
        }
        if (lanes.isEmpty()) lanes.add(H / 2f * T);
        laneY = new float[lanes.size()];
        for (int k = 0; k < laneY.length; k++) laneY[k] = lanes.get(k);
    }

    // ------------------------------------------------------------------ requêtes

    public byte at(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return WALL;
        return tiles[ty * W + tx];
    }

    public int height(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return 0;
        return heights[ty * W + tx];
    }

    public static int tileOf(float v) {
        return (int) Math.floor(v / T);
    }

    public int heightAt(float x, float y) {
        return height(tileOf(x), tileOf(y));
    }

    /** Altitude continue du sol (pentes interpolées), en niveaux. */
    public float groundZ(float x, float y) {
        int tx = tileOf(x), ty = tileOf(y);
        int h = height(tx, ty);
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return h;
        int d = slopeDir[ty * W + tx];
        if (d == 0) return h;
        float fx = x / T - tx, fy = y / T - ty;
        switch (d) {
            case 1: return h + fx;
            case 2: return h + 1 - fx;
            case 3: return h + fy;
            default: return h + 1 - fy;
        }
    }

    public static int gateTeam(byte t) {
        if (t == GATE_RED) return 0;
        if (t == GATE_BLUE) return 1;
        return -1;
    }

    public HatStand stand(int team, PlayerClass cls) {
        for (HatStand s : stands) if (s.team == team && s.cls == cls) return s;
        return null;
    }

    /** Peut-on passer directement de la case a à la case voisine b (falaises, pentes) ? */
    public boolean canStep(int ax, int ay, int bx, int by) {
        int ha = height(ax, ay), hb = height(bx, by);
        if (ha == hb) return true;
        if (at(ax, ay) == SLOPE && hb == ha + 1) return true;
        return at(bx, by) == SLOPE && ha == hb + 1;
    }

    /** Une équipe traverse sa propre porte ; la porte adverse bloque tant qu'elle n'est pas détruite. */
    public boolean solidFor(int tx, int ty, int team) {
        byte t = at(tx, ty);
        switch (t) {
            case WALL: case WATER: case TREE: case ORE: case FURNITURE: return true;
            case GATE_RED: return !gateBroken[0] && team != 0;
            case GATE_BLUE: return !gateBroken[1] && team != 1;
            default: return false;
        }
    }

    public boolean blocksShot(int tx, int ty, int team) {
        byte t = at(tx, ty);
        switch (t) {
            case WALL: case TREE: case ORE: return true;
            case GATE_RED: return !gateBroken[0] && team != 0;
            case GATE_BLUE: return !gateBroken[1] && team != 1;
            default: return false;
        }
    }

    /** Niveau de renfort de la porte : 0 bois, 1 ferrée, 2 blindée. */
    public int gateReinforcement(int team) {
        if (gateBroken[team]) return 0;
        return gateHp[team] >= GATE_STEEL_HP ? 2 : gateHp[team] >= GATE_IRON_HP ? 1 : 0;
    }

    /** Navigation des bots : les portes comptent comme franchissables (les bots les cassent). */
    public boolean passableNav(int tx, int ty) {
        byte t = at(tx, ty);
        return t != WALL && t != WATER && t != TREE && t != ORE && t != FURNITURE;
    }

    /** Facteur de vitesse du sol : eau peu profonde et pentes ralentissent. */
    public float speedFactor(int tx, int ty) {
        byte t = at(tx, ty);
        if (t == SHALLOW) return 0.6f;
        if (t == SLOPE) return 0.85f;
        return 1f;
    }

    /** Un cercle (joueur) qui part de la case (fx, fy) est-il bloqué en (x, y) ? */
    public boolean circleBlocked(float x, float y, float r, int team, int fx, int fy) {
        int x0 = tileOf(x - r), x1 = tileOf(x + r);
        int y0 = tileOf(y - r), y1 = tileOf(y + r);
        for (int ty = y0; ty <= y1; ty++)
            for (int tx = x0; tx <= x1; tx++) {
                if (!solidFor(tx, ty, team) && canStep(fx, fy, tx, ty)) continue;
                float cx = Math.max(tx * T, Math.min(x, (tx + 1) * T));
                float cy = Math.max(ty * T, Math.min(y, (ty + 1) * T));
                float dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy < r * r) return true;
            }
        return false;
    }

    /** Vue dégagée ? Murs, arbres, rochers et relief plus haut que les deux points bloquent. */
    public boolean lineOfSight(float x0, float y0, float x1, float y1) {
        int hmax = Math.max(heightAt(x0, y0), heightAt(x1, y1));
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = (int) (len / 12f);
        for (int i = 1; i < steps; i++) {
            float f = i / (float) steps;
            int tx = tileOf(x0 + dx * f), ty = tileOf(y0 + dy * f);
            byte t = at(tx, ty);
            if (t == WALL || t == TREE || t == ORE || height(tx, ty) > hmax) return false;
        }
        return true;
    }

    /** Champ de distances (BFS 4 directions) vers la case (gx, gy). -1 = inaccessible. */
    public int[] flowTo(int gx, int gy) {
        int[] d = new int[W * H];
        Arrays.fill(d, -1);
        if (gx < 0 || gy < 0 || gx >= W || gy >= H) return d;
        int[] q = new int[W * H];
        int head = 0, tail = 0;
        d[gy * W + gx] = 0;
        q[tail++] = gy * W + gx;
        int[] ox = {1, -1, 0, 0}, oy = {0, 0, 1, -1};
        while (head < tail) {
            int c = q[head++];
            int cx = c % W, cy = c / W;
            for (int k = 0; k < 4; k++) {
                int nx = cx + ox[k], ny = cy + oy[k];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H) continue;
                int n = ny * W + nx;
                if (d[n] != -1 || !passableNav(nx, ny) || !canStep(cx, cy, nx, ny)) continue;
                d[n] = d[c] + 1;
                q[tail++] = n;
            }
        }
        return d;
    }

    public void reset() {
        gateHp[0] = GATE_MAX_HP;
        gateHp[1] = GATE_MAX_HP;
        gateBroken[0] = gateBroken[1] = false;
    }
}
