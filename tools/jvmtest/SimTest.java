import fr.raptroyal.game.*;

/** Simulation sans écran : vérifie que les bots jouent vraiment (enlèvements, captures, manches). */
public class SimTest {
    public static void main(String[] a) {
        World w = new World(GameMap.load(a.length > 2 ? a[2] : "vallee"));
        w.teamSize = Integer.parseInt(a.length > 0 ? a[0] : "4");
        w.balance();
        int minutes = a.length > 1 ? Integer.parseInt(a[1]) : 20;
        int steps = (int) (minutes * 60 / World.DT);
        int grabs = 0, captures = 0, kills = 0, gates = 0, armor = 0, rounds = 0, classChanges = 0;
        long t0 = System.nanoTime();
        for (int i = 0; i < steps; i++) {
            w.step();
            for (String e : w.newEvents) {
                if (e.contains("enlève")) grabs++;
                if (e.contains("au trône")) captures++;
                if (e.contains("a battu")) kills++;
                if (e.contains("détruite")) gates++;
                if (e.contains("armure")) armor++;
                if (e.contains("remporte") || e.contains("Égalité")) { rounds++; System.out.println("  [" + (i * World.DT / 60f) + " min] " + e); }
            }
            w.newEvents.clear();
            if (i == 30 * 20) {
                for (Player p : w.players) if (p.cls != PlayerClass.PAYSAN) classChanges++;
            }
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        System.out.printf("%d min simulées en %.0f ms (%.3f ms/tick)%n", minutes, ms, ms / steps);
        System.out.println("classes prises après 20 s : " + classChanges + "/" + w.players.size());
        System.out.println("enlèvements=" + grabs + " captures=" + captures + " éliminations=" + kills
                + " portes détruites=" + gates + " armures=" + armor + " manches finies=" + rounds);
        if (grabs == 0 || kills == 0 || classChanges < w.players.size() / 2) { System.out.println("ÉCHEC"); System.exit(1); }
        System.out.println("OK");
    }
}
