import fr.raptroyal.game.*;

/** Un humain poursuivi au corps à corps doit pouvoir s'échapper (roulade + laisse des bots). */
public class EscapeTest {
    public static void main(String[] a) {
        int ok = 0, runs = 20;
        for (int r = 0; r < runs; r++) {
            World w = new World(GameMap.load("vallee"));
            w.teamSize = 1;
            Player me = w.addHuman("Moi");
            w.balance();
            Player bot = null;
            for (Player p : w.players) if (p.bot && p.team != me.team) bot = p;
            for (Player p : w.players) if (p.bot && p.team == me.team) { p.x = 100; p.y = 100; } // allié hors jeu
            bot.cls = PlayerClass.GUERRIER; bot.wantCls = PlayerClass.GUERRIER; bot.hp = bot.cls.maxHp;
            // Face à face au milieu de la carte
            me.x = 27 * 32; me.y = 18 * 32;
            bot.x = me.x + 40; bot.y = me.y;
            float hp0 = me.hp;
            int steps = (int) (6 / World.DT);
            for (int i = 0; i < steps; i++) {
                me.input.mx = -1; me.input.my = 0;         // on fuit vers l'ouest
                if (i % 70 == 5) me.input.dashSeq++;        // roulade dès qu'elle est prête
                w.step();
                w.fx.clear(); w.newEvents.clear();
            }
            float d = World.dist(me.x, me.y, bot.x, bot.y);
            boolean escaped = me.alive && d > 150;
            if (escaped) ok++;
            if (r < 3) System.out.printf("  essai %d : distance finale %.0f, PV %.0f -> %.0f, vivant=%s%n", r, d, hp0, me.hp, me.alive);
        }
        System.out.println("fuites réussies : " + ok + "/" + runs);
        System.exit(ok >= runs * 0.8 ? 0 : 1);
    }
}
