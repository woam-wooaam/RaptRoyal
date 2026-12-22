package fr.raptroyal.game;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Commandes d'un joueur pour un tick : déplacement, visée, attaque, saisie (compteur). */
public final class Input {
    public float mx, my, ax, ay;
    public boolean fire;
    /** Incrémenté à chaque appui sur « Saisir » : robuste au réseau (pas d'appui perdu). */
    public int grabSeq;
    /** Incrémenté à chaque appui sur « Roulade ». */
    public int dashSeq;

    public void set(Input o) {
        mx = o.mx; my = o.my; ax = o.ax; ay = o.ay; fire = o.fire; grabSeq = o.grabSeq; dashSeq = o.dashSeq;
    }

    public void write(DataOutputStream out) throws IOException {
        out.writeFloat(mx); out.writeFloat(my); out.writeFloat(ax); out.writeFloat(ay);
        out.writeBoolean(fire); out.writeInt(grabSeq); out.writeInt(dashSeq);
    }

    public void read(DataInputStream in) throws IOException {
        mx = clamp(in.readFloat()); my = clamp(in.readFloat());
        ax = clamp(in.readFloat()); ay = clamp(in.readFloat());
        fire = in.readBoolean(); grabSeq = in.readInt(); dashSeq = in.readInt();
    }

    private static float clamp(float v) {
        if (Float.isNaN(v)) return 0;
        return Math.max(-1f, Math.min(1f, v));
    }
}
