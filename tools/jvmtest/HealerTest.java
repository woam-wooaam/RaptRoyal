import fr.raptroyal.game.*;

/** Le tir automatique du soigneur doit soigner un allié blessé, même avec un ennemi plus proche. */
public class HealerTest {
    public static void main(String[] a) {
        World w = new World(GameMap.load("vallee"));
        Player me = w.addPlayer("Moi", 0, false), ally = w.addPlayer("Allié", 0, false), foe = w.addPlayer("Ennemi", 1, false);
        me.cls = PlayerClass.SOIGNEUR;
        me.x = 25 * 32; me.y = 18 * 32;
        ally.x = me.x - 120; ally.y = me.y; ally.hp = 20;
        foe.x = me.x + 60; foe.y = me.y;
        me.input.fire = true;
        for (int i = 0; i < 30; i++) w.step();
        System.out.println("PV de l'allié : 20 -> " + ally.hp);
        System.exit(ally.hp > 20 ? 0 : 1);
    }
}
