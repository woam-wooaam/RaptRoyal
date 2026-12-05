package fr.raptroyal.game;

public final class Player {
    public int id;
    public String name = "";
    public int team;
    public PlayerClass cls = PlayerClass.PAYSAN;
    public float x, y, rx, ry, angle;
    public float hp = PlayerClass.PAYSAN.maxHp;
    public boolean alive = true;
    public float respawn;
    public float cooldown, attackAnim, hurtAnim;
    public boolean bot;
    /** Équipe du roi porté, ou -1. */
    public int carrying = -1;
    public boolean ore;
    public int mineHits;
    public int kills, deaths;
    public final Input input = new Input();
    public int lastGrabSeq;
    public float standTimer;
    public HatStand standOn;

    // --- État de l'IA (bots uniquement, jamais transmis) ---
    public int role, mode;
    public PlayerClass wantCls;
    public float thinkTimer, stuckTimer, jitterTimer, jitterX, jitterY, lastX, lastY;
    public float goalX, goalY, goalRadius = 10;

    public boolean swinging() {
        return attackAnim > 0;
    }
}
