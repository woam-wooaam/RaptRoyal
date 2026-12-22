package fr.raptroyal.game;

/** Événement visuel (coup, tir, soin, K.O....) produit par la simulation, joué par le rendu. */
public final class Fx {
    public static final byte SWING = 1, SHOOT = 2, HIT = 3, HEAL = 4, KO = 5, GATE = 6, DASH = 7,
            GRAB = 8, CAPTURE = 9, CLASS = 10, MINE = 11, ARMOR = 12;

    public byte type, team;
    /** Joueur concerné (auteur du coup, joueur touché...), ou -1. */
    public short who = -1;
    public float x, y, a, v;

    public Fx() {
    }

    public Fx(byte type, int team, int who, float x, float y, float a, float v) {
        this.type = type;
        this.team = (byte) team;
        this.who = (short) who;
        this.x = x;
        this.y = y;
        this.a = a;
        this.v = v;
    }
}
