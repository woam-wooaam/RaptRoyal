package fr.raptroyal.game;

/** Classes de personnage, obtenues en marchant sur un chapeau dans son château. */
public enum PlayerClass {
    //        libellé      PV   vitesse  recharge dégâts portée(mêlée) projectile
    PAYSAN   ("Paysan",    80,  125f,   0.50f,   12,    34,          Projectile.NONE),
    GUERRIER ("Guerrier",  160, 112f,   0.55f,   28,    40,          Projectile.NONE),
    ARCHER   ("Archer",    90,  122f,   0.60f,   18,    0,           Projectile.ARROW),
    MAGE     ("Mage",      85,  116f,   1.10f,   30,    0,           Projectile.FIREBALL),
    SOIGNEUR ("Soigneur",  95,  122f,   0.70f,   9,     0,           Projectile.HEAL),
    OUVRIER  ("Ouvrier",   105, 128f,   0.50f,   10,    34,          Projectile.NONE);

    public final String label;
    public final int maxHp;
    public final float speed;
    public final float cooldown;
    public final int damage;
    public final int reach;
    public final int projectile;

    PlayerClass(String label, int maxHp, float speed, float cooldown, int damage, int reach, int projectile) {
        this.label = label;
        this.maxHp = maxHp;
        this.speed = speed;
        this.cooldown = cooldown;
        this.damage = damage;
        this.reach = reach;
        this.projectile = projectile;
    }

    public boolean melee() {
        return projectile == Projectile.NONE;
    }

    /** Portée d'attaque utile (pour l'IA). */
    public float attackRange() {
        if (melee()) return reach + World.PR + 6;
        return Projectile.speedOf(projectile) * Projectile.lifeOf(projectile) * 0.9f;
    }

    public static final PlayerClass[] V = values();
}
