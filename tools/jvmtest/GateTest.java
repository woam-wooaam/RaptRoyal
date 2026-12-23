import fr.raptroyal.game.*;

/** Un ouvrier renforce sa porte jusqu'au maximum ; un ennemi la détruit ensuite par étapes. */
public class GateTest {
    public static void main(String[] a) {
        GameMap m = GameMap.load("vallee");
        World w = new World(m);
        Player p = w.addPlayer("Ouvrier", 0, false);
        p.cls = PlayerClass.OUVRIER;
        p.input.fire = true;
        p.input.ax = 1;
        int[] seen = new int[3];
        float t = 0;
        while (m.gateHp[0] < GameMap.GATE_TOP_HP && t < 200) {
            p.x = m.repairX[0]; p.y = m.repairY[0];
            w.step(); t += World.DT;
            seen[m.gateReinforcement(0)]++;
        }
        System.out.printf("renfort complet en %.0f s, niveaux vus : %d/%d/%d%n", t, seen[0], seen[1], seen[2]);
        boolean ok = m.gateHp[0] == GameMap.GATE_TOP_HP && seen[1] > 0 && seen[2] > 0;
        Player e = w.addPlayer("Ennemi", 1, false);
        e.cls = PlayerClass.OUVRIER;
        e.input.fire = true;
        e.input.ax = -1;
        p.input.fire = false;
        float d = 0;
        while (!m.gateBroken[0] && d < 200) {
            p.x = 100; p.y = 100;
            e.x = m.gateX[0] + 32; e.y = m.gateY[0];
            w.step(); d += World.DT;
        }
        System.out.printf("porte blindée détruite en %.0f s%n", d);
        System.exit(ok && m.gateBroken[0] ? 0 : 1);
    }
}
