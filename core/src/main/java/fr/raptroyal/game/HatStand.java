package fr.raptroyal.game;

/** Présentoir à chapeau : marcher dessus donne la classe correspondante. */
public final class HatStand {
    public final int team;
    public final PlayerClass cls;
    public final float x, y;

    public HatStand(int team, PlayerClass cls, float x, float y) {
        this.team = team;
        this.cls = cls;
        this.x = x;
        this.y = y;
    }
}
