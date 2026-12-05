import fr.raptroyal.game.*;

/** Vérifie chaque carte : lecture, symétrie, objectifs accessibles par la navigation des bots. */
public class MapTest {
    static int fails = 0;
    static void check(boolean ok, String what) {
        if (!ok) { fails++; System.out.println("  ÉCHEC " + what); }
    }
    static int t(float v) { return GameMap.tileOf(v); }

    public static void main(String[] a) {
        for (String id : GameMap.BUILT_IN) {
            GameMap m = GameMap.load(id);
            System.out.println(id + " : « " + m.name + " », couloirs=" + m.laneY.length
                    + ", minerai=" + m.ores.size() + ", chapeaux=" + m.stands.size());
            check(m.stands.size() == 10, id + " : 10 chapeaux");
            for (int y = 0; y < GameMap.H; y++)
                for (int x = 0; x < GameMap.W; x++)
                    check(m.height(x, y) == m.height(GameMap.W - 1 - x, y), id + " symétrie hauteur " + x + "," + y);
            for (int y = 0; y < GameMap.H; y++)
                for (int x = 0; x < GameMap.W; x++)
                    if (m.at(x, y) == GameMap.SLOPE)
                        check(m.slopeDir[y * GameMap.W + x] != 0, id + " pente sans sommet en " + x + "," + y);
            for (int team = 0; team < 2; team++) {
                int[] toEnemyKing = m.flowTo(t(m.kingHomeX[1 - team]), t(m.kingHomeY[1 - team]));
                int[] toThrone = m.flowTo(t(m.throneX[team]), t(m.throneY[team]));
                for (int i = 0; i < m.spawnX[team].length; i++) {
                    int s = t(m.spawnY[team][i]) * GameMap.W + t(m.spawnX[team][i]);
                    check(toEnemyKing[s] > 0, id + " équipe " + team + " : apparition " + i + " -> roi ennemi");
                    check(toThrone[s] > 0, id + " équipe " + team + " : apparition " + i + " -> trône");
                }
                for (HatStand st : m.stands) if (st.team == team) {
                    int s = t(st.y) * GameMap.W + t(st.x);
                    check(toThrone[s] >= 0, id + " chapeau " + st.cls + " accessible");
                }
                int ok = 0;
                for (int[] o : m.ores) {
                    int[] f = m.flowTo(o[0], o[1]);
                    if (f[t(m.throneY[team]) * GameMap.W + t(m.throneX[team])] > 0) ok++;
                }
                check(ok == m.ores.size(), id + " minerai accessible " + ok + "/" + m.ores.size());
                int r = t(m.repairY[team]) * GameMap.W + t(m.repairX[team]);
                check(toThrone[r] >= 0, id + " point de réparation accessible");
            }
            for (float ly : m.laneY) {
                int[] f = m.flowTo(GameMap.W / 2, t(ly));
                int s = t(m.spawnY[0][0]) * GameMap.W + t(m.spawnX[0][0]);
                check(f[s] > 0, id + " couloir y=" + (int) (ly / 32) + " accessible");
            }
        }
        System.out.println(fails == 0 ? "CARTES OK" : fails + " ÉCHEC(S)");
        System.exit(fails == 0 ? 0 : 1);
    }
}
