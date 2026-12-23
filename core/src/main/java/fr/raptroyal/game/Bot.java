package fr.raptroyal.game;

/** IA des bots : choix d'objectif par rôle, navigation par champ de distances, combat simple. */
final class Bot {
    static final int ATTACK = 0, DEFEND = 1, WORKER = 2, HEALER = 3;
    static final int MODE_MOVE = 0, MODE_ORE = 1, MODE_REPAIR = 2;
    static final int[] ROLES = {ATTACK, ATTACK, WORKER, ATTACK, DEFEND, HEALER, ATTACK, DEFEND};
    static final PlayerClass[] CLASSES = {PlayerClass.GUERRIER, PlayerClass.ARCHER, PlayerClass.OUVRIER,
            PlayerClass.MAGE, PlayerClass.ARCHER, PlayerClass.SOIGNEUR, PlayerClass.GUERRIER, PlayerClass.MAGE};
    static final int T = GameMap.T;

    private Bot() {}

    static void assignRole(Player p, int idx) {
        int i = idx % ROLES.length;
        p.role = ROLES[i];
        p.wantCls = CLASSES[i];
    }

    static void think(World w, Player p) {
        GameMap m = w.map;
        Input in = p.input;
        King ek = w.kings[1 - p.team];

        p.thinkTimer -= World.DT;
        if (p.thinkTimer <= 0) {
            p.thinkTimer = 0.3f + w.rng.nextFloat() * 0.2f;
            chooseGoal(w, p);
        }

        // ---- Déplacement vers l'objectif
        float mx = 0, my = 0;
        boolean gateBlock = false;
        float gateX = 0, gateY = 0;
        float dGoal = World.dist(p.x, p.y, p.goalX, p.goalY);
        if (dGoal > p.goalRadius) {
            int ptx = tile(p.x), pty = tile(p.y), gtx = tile(p.goalX), gty = tile(p.goalY);
            if (ptx == gtx && pty == gty) {
                mx = p.goalX - p.x;
                my = p.goalY - p.y;
            } else {
                int[] f = w.flow(gtx, gty);
                int cur = f[pty * GameMap.W + ptx];
                int best = -1, bx = 0, by = 0;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0) continue;
                        int nx = ptx + dx, ny = pty + dy;
                        if (nx < 0 || ny < 0 || nx >= GameMap.W || ny >= GameMap.H) continue;
                        int d = f[ny * GameMap.W + nx];
                        if (d < 0) continue;
                        if (!m.canStep(ptx, pty, nx, ny)) continue;
                        if (dx != 0 && dy != 0 && (!m.passableNav(ptx + dx, pty) || !m.passableNav(ptx, pty + dy)
                                || !m.canStep(ptx, pty, ptx + dx, pty) || !m.canStep(ptx, pty, ptx, pty + dy))) continue;
                        if (best < 0 || d < best) { best = d; bx = nx; by = ny; }
                    }
                if (best >= 0 && (cur < 0 || best < cur)) {
                    float tx = (bx + 0.5f) * T, ty = (by + 0.5f) * T;
                    if (m.solidFor(bx, by, p.team) && GameMap.gateTeam(m.at(bx, by)) >= 0) {
                        gateBlock = true;
                        gateX = tx;
                        gateY = ty;
                    }
                    mx = tx - p.x;
                    my = ty - p.y;
                } else {
                    mx = p.goalX - p.x;
                    my = p.goalY - p.y;
                }
            }
        }

        // ---- Combat
        boolean fire = false;
        float ax = 0, ay = 0;
        if (p.carrying < 0) {
            if (p.cls == PlayerClass.SOIGNEUR) {
                Player hurt = null;
                float worst = 0.8f;
                for (Player a : w.players) {
                    if (a == p || !a.alive || a.team != p.team) continue;
                    float frac = a.hp / a.cls.maxHp;
                    if (frac < worst && World.dist(p.x, p.y, a.x, a.y) < 240 && m.lineOfSight(p.x, p.y, a.x, a.y)) {
                        worst = frac;
                        hurt = a;
                    }
                }
                if (hurt != null) { ax = hurt.x - p.x; ay = hurt.y - p.y; fire = true; }
            }
            if (!fire) {
                p.reactTimer -= World.DT;
                p.ignoreTimer -= World.DT;
                Player tgt = null;
                float td = p.cls.melee() ? 200 : 300;
                for (Player e : w.players) {
                    if (!e.alive || e.team == p.team) continue;
                    if (e.id == p.ignoreId && p.ignoreTimer > 0) continue;
                    float d = World.dist(p.x, p.y, e.x, e.y);
                    if (d < td && m.lineOfSight(p.x, p.y, e.x, e.y)) { td = d; tgt = e; }
                }
                if (tgt != null) {
                    if (tgt.id != p.botTarget) {
                        // Temps de réaction : le bot ne frappe pas à l'instant où il vous voit
                        p.botTarget = tgt.id;
                        p.reactTimer = World.BOT_REACT[w.difficulty] + w.rng.nextFloat() * 0.2f;
                        p.chaseTimer = 0;
                    }
                    float range = p.cls.attackRange() * (p.cls.melee() ? 0.85f : 1f);
                    ax = tgt.x - p.x;
                    ay = tgt.y - p.y;
                    if (td < range && p.reactTimer <= 0) fire = true;
                    boolean chase = p.role == DEFEND
                            ? World.dist(tgt.x, tgt.y, w.kings[p.team].x, w.kings[p.team].y) < 420
                            : td < 110;
                    if (p.cls.melee() && chase) {
                        p.chaseTimer += World.DT;
                        if (p.chaseTimer > 2.5f && tgt.carrying < 0) {
                            // Laisse : le bot abandonne la poursuite et retourne à son objectif
                            p.ignoreId = tgt.id;
                            p.ignoreTimer = 3f;
                            p.botTarget = -1;
                        } else {
                            mx = ax;
                            my = ay;
                        }
                    } else if (!p.cls.melee() && td < range * 0.45f) {
                        mx = -ax;
                        my = -ay;
                    }
                } else {
                    p.botTarget = -1;
                }
            }
            if (!fire && gateBlock && World.dist(p.x, p.y, gateX, gateY) < 60) {
                ax = gateX - p.x; ay = gateY - p.y; fire = true; mx = 0; my = 0;
            }
            if (!fire && p.mode == MODE_ORE && dGoal < 48 && !p.ore) {
                ax = p.goalX - p.x; ay = p.goalY - p.y; fire = true; mx = 0; my = 0;
            }
            if (!fire && p.mode == MODE_REPAIR) {
                float gx = m.gateX[p.team], gy = m.gateY[p.team];
                if (World.dist(p.x, p.y, p.goalX, p.goalY) < 20) { ax = gx - p.x; ay = gy - p.y; fire = true; mx = 0; my = 0; }
            }
            if (ek.state != King.CARRIED && World.dist(p.x, p.y, ek.x, ek.y) < World.GRAB_DIST - 4) {
                in.grabSeq++;
            }
        }

        // ---- Anti-blocage
        boolean wantsMove = mx * mx + my * my > 1;
        if (wantsMove) {
            p.stuckTimer += World.DT;
            if (p.stuckTimer > 0.8f) {
                if (World.dist(p.x, p.y, p.lastX, p.lastY) < 10) {
                    double a = w.rng.nextDouble() * Math.PI * 2;
                    p.jitterTimer = 0.45f;
                    p.jitterX = (float) Math.cos(a);
                    p.jitterY = (float) Math.sin(a);
                }
                p.stuckTimer = 0;
                p.lastX = p.x;
                p.lastY = p.y;
            }
        }
        if (p.jitterTimer > 0) {
            p.jitterTimer -= World.DT;
            mx = p.jitterX;
            my = p.jitterY;
        }

        float ml = (float) Math.sqrt(mx * mx + my * my);
        in.mx = ml > 0.5f ? mx / ml : 0;
        in.my = ml > 0.5f ? my / ml : 0;
        float al = (float) Math.sqrt(ax * ax + ay * ay);
        in.ax = al > 0.01f ? ax / al : 0;
        in.ay = al > 0.01f ? ay / al : 0;
        in.fire = fire;
    }

    private static void setGoal(Player p, float x, float y, float r) {
        p.goalX = x;
        p.goalY = y;
        p.goalRadius = r;
    }

    private static int tile(float v) {
        return (int) Math.floor(v / T);
    }

    private static void chooseGoal(World w, Player p) {
        GameMap m = w.map;
        King ek = w.kings[1 - p.team], ok = w.kings[p.team];
        p.mode = MODE_MOVE;

        if (p.carrying >= 0) { setGoal(p, m.throneX[p.team], m.throneY[p.team], 16); return; }

        if (p.wantCls != null && p.cls != p.wantCls) {
            HatStand s = m.stand(p.team, p.wantCls);
            if (s != null) { setGoal(p, s.x, s.y, 4); return; }
        }

        if (ok.state == King.CARRIED) {
            Player c = w.byId(ok.carrier);
            // Seuls les défenseurs et les bots proches poursuivent : les autres continuent d'attaquer
            if (c != null && World.dist(p.x, p.y, c.x, c.y) < (p.role == DEFEND ? 900 : 260)) {
                setGoal(p, c.x, c.y, 8);
                return;
            }
        }
        if (ok.state == King.DROPPED && (p.role == DEFEND || World.dist(p.x, p.y, ok.x, ok.y) < 350)) {
            setGoal(p, ok.x, ok.y, 4);
            return;
        }

        switch (p.role) {
            case WORKER: {
                // Répare d'abord ; une fois le roi blindé, ferre la porte
                if (m.gateHp[p.team] < GameMap.GATE_MAX_HP * 0.8f
                        || ok.armor >= King.MAX_ARMOR && !m.gateBroken[p.team] && m.gateHp[p.team] < GameMap.GATE_IRON_HP + 50) {
                    setGoal(p, m.repairX[p.team], m.repairY[p.team], 6);
                    p.mode = MODE_REPAIR;
                    return;
                }
                if (p.ore) { setGoal(p, m.throneX[p.team], m.throneY[p.team], 20); return; }
                if (ok.armor < King.MAX_ARMOR && p.cls == PlayerClass.OUVRIER) {
                    int[] best = null;
                    float bd = Float.MAX_VALUE;
                    for (int[] o : m.ores) {
                        float d = World.dist(p.x, p.y, (o[0] + 0.5f) * T, (o[1] + 0.5f) * T);
                        if (d < bd) { bd = d; best = o; }
                    }
                    if (best != null) {
                        setGoal(p, (best[0] + 0.5f) * T, (best[1] + 0.5f) * T, 40);
                        p.mode = MODE_ORE;
                        return;
                    }
                }
                break;
            }
            case DEFEND:
                setGoal(p, ok.x + (p.team == 0 ? 70 : -70), ok.y + ((p.id % 3) - 1) * 44, 30);
                return;
            case HEALER: {
                Player buddy = null;
                float bd = Float.MAX_VALUE;
                for (Player a : w.players) {
                    if (a == p || !a.alive || a.team != p.team || !a.bot || a.role != ATTACK) continue;
                    float d = World.dist(p.x, p.y, a.x, a.y);
                    if (d < bd) { bd = d; buddy = a; }
                }
                if (buddy != null) { setGoal(p, buddy.x, buddy.y, 60); return; }
                break;
            }
            default:
                break;
        }

        if (ek.state == King.CARRIED) {
            Player c = w.byId(ek.carrier);
            if (c != null) { setGoal(p, c.x, c.y, 40); return; }
        }
        float mid = GameMap.W / 2f * T;
        boolean ownSide = p.team == 0 ? p.x < mid - T : p.x > mid + T;
        if (ownSide && ek.state == King.HOME) {
            float[] lanes = m.laneY;
            float laneY = lanes[(p.id + w.tick / (30 * 40)) % lanes.length];
            setGoal(p, mid, laneY, 30);
            return;
        }
        setGoal(p, ek.x, ek.y, 6);
    }
}
