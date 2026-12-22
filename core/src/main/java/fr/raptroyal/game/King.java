package fr.raptroyal.game;

/** Le Roi Patate d'une équipe : à protéger chez soi, à enlever chez l'adversaire. */
public final class King {
    public static final int HOME = 0, CARRIED = 1, DROPPED = 2;
    public static final int MAX_ARMOR = 6;

    public final int team;
    public float x, y, rx, ry, homeX, homeY, dropTimer;
    /** Secondes de sauvetage accumulées quand le roi est au sol. */
    public float rescue;
    public int state = HOME, carrier = -1, armor;

    public King(int team) {
        this.team = team;
    }

    public void goHome() {
        state = HOME;
        carrier = -1;
        x = homeX;
        y = homeY;
        dropTimer = 0;
        rescue = 0;
    }
}
