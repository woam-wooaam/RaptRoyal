package fr.raptroyal.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Carte symétrique : château rouge à gauche, château bleu à droite, rivière au centre
 * avec trois ponts, arbres et gisements de minerai.
 */
public final class GameMap {
    public static final int T = 32;          // taille d'une tuile (unités monde)
    public static final int W = 64, H = 36;  // tuiles
    public static final byte GRASS = 0, WALL = 1, WATER = 2, TREE = 3, GATE_RED = 4, GATE_BLUE = 5,
            FLOOR_RED = 6, FLOOR_BLUE = 7, BRIDGE = 8, ORE = 9;
    public static final int GATE_MAX_HP = 600;
    public static final int GATE_Y0 = 16, GATE_Y1 = 19;

    public final byte[] tiles = new byte[W * H];
    public final int[] gateHp = {GATE_MAX_HP, GATE_MAX_HP};
    public final int[] gateTx = new int[2];
    /** Porte détruite : reste ouverte tant qu'elle n'est pas réparée à 100 %. */
    public final boolean[] gateBroken = new boolean[2];
    public final List<HatStand> stands = new ArrayList<>();
    public final List<int[]> ores = new ArrayList<>();
    public final float[] throneX = new float[2], throneY = new float[2];
    public final float[] kingHomeX = new float[2], kingHomeY = new float[2];
    public final float[][] spawnX = new float[2][], spawnY = new float[2][];

    public GameMap() {
        Arrays.fill(tiles, GRASS);
        for (int x = 0; x < W; x++) { set(x, 0, WALL); set(x, H - 1, WALL); }
        for (int y = 0; y < H; y++) { set(0, y, WALL); set(W - 1, y, WALL); }

        // Rivière et ponts
        for (int y = 1; y < H - 1; y++) { set(31, y, WATER); set(32, y, WATER); }
        int[][] bridges = {{4, 6}, {16, 19}, {29, 31}};
        for (int[] b : bridges)
            for (int y = b[0]; y <= b[1]; y++) { set(31, y, BRIDGE); set(32, y, BRIDGE); }

        castle(0);
        castle(1);

        int[][] trees = {{19, 4}, {20, 5}, {18, 13}, {22, 12}, {24, 15}, {24, 21}, {22, 24}, {18, 23},
                {21, 30}, {20, 31}, {26, 6}, {26, 30}, {28, 15}, {28, 21}, {17, 3}, {17, 32}};
        for (int[] t : trees) { set(t[0], t[1], TREE); set(W - 1 - t[0], t[1], TREE); }

        int[][] ore = {{25, 3}, {25, 32}, {28, 11}, {28, 24}};
        for (int[] o : ore) {
            set(o[0], o[1], ORE); set(W - 1 - o[0], o[1], ORE);
            ores.add(new int[]{o[0], o[1]});
            ores.add(new int[]{W - 1 - o[0], o[1]});
        }
    }

    private static int mx(int team, int x) {
        return team == 0 ? x : W - 1 - x;
    }

    private void castle(int team) {
        byte floor = team == 0 ? FLOOR_RED : FLOOR_BLUE;
        for (int y = 9; y <= 26; y++)
            for (int x = 2; x <= 15; x++) {
                boolean edge = x == 2 || x == 15 || y == 9 || y == 26;
                set(mx(team, x), y, edge ? WALL : floor);
            }
        // Quelques piliers pour se mettre à couvert
        set(mx(team, 10), 13, WALL);
        set(mx(team, 10), 22, WALL);

        gateTx[team] = mx(team, 15);
        for (int y = GATE_Y0; y <= GATE_Y1; y++) set(gateTx[team], y, team == 0 ? GATE_RED : GATE_BLUE);

        throneX[team] = (mx(team, 4) + 0.5f) * T;
        throneY[team] = 18 * T;
        kingHomeX[team] = (mx(team, 6) + 0.5f) * T;
        kingHomeY[team] = 18 * T;

        PlayerClass[] cl = {PlayerClass.GUERRIER, PlayerClass.ARCHER, PlayerClass.MAGE,
                PlayerClass.SOIGNEUR, PlayerClass.OUVRIER};
        int[][] pos = {{6, 11}, {9, 11}, {12, 11}, {6, 24}, {9, 24}};
        for (int i = 0; i < cl.length; i++)
            stands.add(new HatStand(team, cl[i], (mx(team, pos[i][0]) + 0.5f) * T, (pos[i][1] + 0.5f) * T));

        int[][] sp = {{12, 14}, {13, 16}, {12, 18}, {13, 20}, {11, 22}, {11, 15}};
        spawnX[team] = new float[sp.length];
        spawnY[team] = new float[sp.length];
        for (int i = 0; i < sp.length; i++) {
            spawnX[team][i] = (mx(team, sp[i][0]) + 0.5f) * T;
            spawnY[team][i] = (sp[i][1] + 0.5f) * T;
        }
    }

    private void set(int x, int y, byte t) {
        tiles[y * W + x] = t;
    }

    public byte at(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return WALL;
        return tiles[ty * W + tx];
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

    /** Une équipe traverse sa propre porte ; la porte adverse bloque tant qu'elle tient debout. */
    public boolean solidFor(int tx, int ty, int team) {
        byte t = at(tx, ty);
        switch (t) {
            case WALL: case WATER: case TREE: case ORE: return true;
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

    /** Navigation des bots : les portes comptent comme franchissables (les bots les cassent). */
    public boolean passableNav(int tx, int ty) {
        byte t = at(tx, ty);
        return t != WALL && t != WATER && t != TREE && t != ORE;
    }

    public boolean circleBlocked(float x, float y, float r, int team) {
        int x0 = (int) Math.floor((x - r) / T), x1 = (int) Math.floor((x + r) / T);
        int y0 = (int) Math.floor((y - r) / T), y1 = (int) Math.floor((y + r) / T);
        for (int ty = y0; ty <= y1; ty++)
            for (int tx = x0; tx <= x1; tx++) {
                if (!solidFor(tx, ty, team)) continue;
                float cx = Math.max(tx * T, Math.min(x, (tx + 1) * T));
                float cy = Math.max(ty * T, Math.min(y, (ty + 1) * T));
                float dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy < r * r) return true;
            }
        return false;
    }

    public boolean lineOfSight(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = (int) (len / 12f);
        for (int i = 1; i < steps; i++) {
            float f = i / (float) steps;
            byte t = at((int) Math.floor((x0 + dx * f) / T), (int) Math.floor((y0 + dy * f) / T));
            if (t == WALL || t == TREE || t == ORE) return false;
        }
        return true;
    }

    /** Champ de distances (BFS 4 directions) vers la tuile (gx, gy). -1 = inaccessible. */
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
                if (d[n] != -1 || !passableNav(nx, ny)) continue;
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
