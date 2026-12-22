package fr.raptroyal.game;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Sérialisation de l'état complet du monde, envoyée de l'hôte aux clients à chaque tick. */
public final class Snapshot {
    private static final int F_ALIVE = 1, F_BOT = 2, F_ORE = 4, F_SWING = 8, F_HURT = 16, F_DASH = 32, F_WINDUP = 64;

    private Snapshot() {}

    public static void write(World w, DataOutputStream o) throws IOException {
        o.writeInt(w.tick);
        o.writeFloat(w.timeLeft);
        o.writeByte(w.phase);
        o.writeFloat(w.phaseTimer);
        o.writeByte(w.winner);
        o.writeByte(w.score[0]);
        o.writeByte(w.score[1]);
        o.writeShort(w.map.gateHp[0]);
        o.writeShort(w.map.gateHp[1]);
        o.writeBoolean(w.map.gateBroken[0]);
        o.writeBoolean(w.map.gateBroken[1]);
        for (King k : w.kings) {
            o.writeFloat(k.x);
            o.writeFloat(k.y);
            o.writeByte(k.state);
            o.writeShort(k.carrier);
            o.writeByte(k.armor);
            o.writeFloat(k.dropTimer);
            o.writeFloat(k.rescue);
        }
        o.writeByte(w.players.size());
        for (Player p : w.players) {
            o.writeShort(p.id);
            o.writeUTF(p.name);
            o.writeByte(p.team);
            o.writeByte(p.cls.ordinal());
            o.writeFloat(p.x);
            o.writeFloat(p.y);
            o.writeFloat(p.angle);
            o.writeShort((int) Math.ceil(Math.max(0, p.hp)));
            int flags = (p.alive ? F_ALIVE : 0) | (p.bot ? F_BOT : 0) | (p.ore ? F_ORE : 0)
                    | (p.swinging() ? F_SWING : 0) | (p.hurtAnim > 0 ? F_HURT : 0)
                    | (p.dashing() ? F_DASH : 0) | (p.windup > 0 ? F_WINDUP : 0);
            o.writeByte(flags);
            o.writeByte(p.carrying);
            o.writeFloat(p.respawn);
            o.writeShort(p.kills);
            o.writeShort(p.deaths);
            o.writeFloat(p.dashCooldown);
            o.writeFloat(p.cooldown);
        }
        o.writeShort(w.projectiles.size());
        for (Projectile pr : w.projectiles) {
            o.writeByte(pr.type);
            o.writeByte(pr.team);
            o.writeFloat(pr.x);
            o.writeFloat(pr.y);
            o.writeFloat(pr.vx);
            o.writeFloat(pr.vy);
        }
        o.writeByte(w.blasts.size());
        for (float[] b : w.blasts) {
            o.writeFloat(b[0]);
            o.writeFloat(b[1]);
            o.writeFloat(b[2]);
        }
        int n = Math.min(w.newEvents.size(), 20);
        o.writeByte(n);
        for (int i = 0; i < n; i++) o.writeUTF(w.newEvents.get(i));
        int nf = Math.min(w.fx.size(), 120);
        o.writeByte(nf);
        for (int i = 0; i < nf; i++) {
            Fx f = w.fx.get(i);
            o.writeByte(f.type);
            o.writeByte(f.team);
            o.writeShort(f.who);
            o.writeFloat(f.x);
            o.writeFloat(f.y);
            o.writeFloat(f.a);
            o.writeFloat(f.v);
        }
    }

    public static void read(World w, DataInputStream in) throws IOException {
        w.tick = in.readInt();
        w.timeLeft = in.readFloat();
        w.phase = in.readByte();
        w.phaseTimer = in.readFloat();
        w.winner = in.readByte();
        w.score[0] = in.readByte();
        w.score[1] = in.readByte();
        w.map.gateHp[0] = in.readShort();
        w.map.gateHp[1] = in.readShort();
        w.map.gateBroken[0] = in.readBoolean();
        w.map.gateBroken[1] = in.readBoolean();
        for (King k : w.kings) {
            k.x = in.readFloat();
            k.y = in.readFloat();
            k.state = in.readByte();
            k.carrier = in.readShort();
            k.armor = in.readByte();
            k.dropTimer = in.readFloat();
            k.rescue = in.readFloat();
        }
        HashMap<Integer, Player> old = new HashMap<>();
        for (Player p : w.players) old.put(p.id, p);
        int np = in.readUnsignedByte();
        List<Player> list = new ArrayList<>(np);
        for (int i = 0; i < np; i++) {
            int id = in.readShort();
            Player p = old.get(id);
            boolean fresh = p == null;
            if (fresh) { p = new Player(); p.id = id; }
            p.name = in.readUTF();
            p.team = in.readByte();
            int c = in.readByte();
            p.cls = PlayerClass.V[Math.max(0, Math.min(PlayerClass.V.length - 1, c))];
            p.x = in.readFloat();
            p.y = in.readFloat();
            p.angle = in.readFloat();
            p.hp = in.readShort();
            int flags = in.readByte();
            p.alive = (flags & F_ALIVE) != 0;
            p.bot = (flags & F_BOT) != 0;
            p.ore = (flags & F_ORE) != 0;
            p.attackAnim = (flags & F_SWING) != 0 ? 0.1f : 0f;
            p.hurtAnim = (flags & F_HURT) != 0 ? 0.1f : 0f;
            p.dashTimer = (flags & F_DASH) != 0 ? 0.1f : 0f;
            p.windup = (flags & F_WINDUP) != 0 ? 0.1f : 0f;
            p.carrying = in.readByte();
            p.respawn = in.readFloat();
            p.kills = in.readShort();
            p.deaths = in.readShort();
            p.dashCooldown = in.readFloat();
            p.cooldown = in.readFloat();
            if (fresh) { p.rx = p.x; p.ry = p.y; }
            list.add(p);
        }
        w.players.clear();
        w.players.addAll(list);

        int nproj = in.readUnsignedShort();
        w.projectiles.clear();
        for (int i = 0; i < nproj; i++) {
            Projectile pr = new Projectile();
            pr.type = in.readByte();
            pr.team = in.readByte();
            pr.x = in.readFloat();
            pr.y = in.readFloat();
            pr.vx = in.readFloat();
            pr.vy = in.readFloat();
            w.projectiles.add(pr);
        }
        int nb = in.readUnsignedByte();
        w.blasts.clear();
        for (int i = 0; i < nb; i++) w.blasts.add(new float[]{in.readFloat(), in.readFloat(), in.readFloat()});
        int ne = in.readUnsignedByte();
        for (int i = 0; i < ne; i++) w.addFeed(in.readUTF());
        int nf = in.readUnsignedByte();
        for (int i = 0; i < nf; i++) {
            Fx f = new Fx();
            f.type = in.readByte();
            f.team = in.readByte();
            f.who = in.readShort();
            f.x = in.readFloat();
            f.y = in.readFloat();
            f.a = in.readFloat();
            f.v = in.readFloat();
            w.fxRender.add(f);
        }
        if (w.fxRender.size() > 400) w.fxRender.subList(0, 200).clear();
        w.renderLag = 0;
    }
}
