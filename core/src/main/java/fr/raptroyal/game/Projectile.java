package fr.raptroyal.game;

public final class Projectile {
    public static final int NONE = 0, ARROW = 1, FIREBALL = 2, HEAL = 3;

    public int type, team, owner, damage;
    /** Niveau d'altitude du tir : le relief plus haut l'arrête. */
    public int z;
    /** Joueur visé (tir assisté) : le projectile s'oriente doucement vers lui. -1 = aucun. */
    public int target = -1;
    public float x, y, vx, vy, life;

    public static float speedOf(int type) {
        switch (type) {
            case ARROW: return 430f;
            case FIREBALL: return 270f;
            case HEAL: return 320f;
            default: return 0f;
        }
    }

    public static float lifeOf(int type) {
        switch (type) {
            case ARROW: return 0.75f;
            case FIREBALL: return 1.0f;
            case HEAL: return 0.8f;
            default: return 0f;
        }
    }
}
