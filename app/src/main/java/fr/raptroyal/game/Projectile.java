package fr.raptroyal.game;

public final class Projectile {
    public static final int NONE = 0, ARROW = 1, FIREBALL = 2, HEAL = 3;

    public int type, team, owner, damage;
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
