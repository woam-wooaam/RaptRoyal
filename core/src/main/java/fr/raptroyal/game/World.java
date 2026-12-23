package fr.raptroyal.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

/**
 * Simulation complète d'une partie. Sur l'hôte (ou en solo) {@link #step()} fait avancer le jeu ;
 * côté client, l'état est rempli par {@link Snapshot#read} et seul {@link #smooth(float)} est appelé.
 */
public final class World {
    public static final float DT = 1f / 30f;
    public static final float MATCH_TIME = 8 * 60f;
    public static final int WIN_SCORE = 3;
    public static final int PLAYING = 0, ENDED = 1;
    public static final float PR = 12f;
    public static final float GRAB_DIST = 34f, CAPTURE_DIST = 52f, DROP_RETURN_TIME = 30f, RESPAWN_TIME = 7f,
            RESCUE_TIME = 2.5f, CONTEST_DIST = 70f;
    public static final String[] TEAM = {"Rouge", "Bleu"};
    public static final String[] ADJ = {"rouge", "bleu"};
    static final String[] BOT_NAMES = {"Gaston", "Bertille", "Fernand", "Odile", "Marcel", "Huguette", "Lucien",
            "Josette", "Raymond", "Simone", "Albert", "Yvette", "Gustave", "Paulette", "Émile", "Ginette",
            "Firmin", "Mauricette", "Hector", "Lucienne"};

    public final GameMap map;
    public final List<Player> players = new ArrayList<>();
    public final List<Projectile> projectiles = new ArrayList<>();
    /** Explosions visuelles : {x, y, tempsRestant}. */
    public final List<float[]> blasts = new ArrayList<>();
    public final King[] kings = {new King(0), new King(1)};
    public final int[] score = new int[2];
    public float timeLeft = MATCH_TIME;
    public int phase = PLAYING;
    public float phaseTimer;
    public int winner = -1;
    public int tick;
    public int teamSize = 4;
    /** Temps écoulé depuis le dernier tick/snapshot (extrapolation des projectiles au rendu). */
    public float renderLag;
    /** Événements produits pendant le dernier tick (envoyés aux clients). */
    public final List<String> newEvents = new ArrayList<>();
    public final List<FeedLine> feed = new ArrayList<>();
    /** Effets visuels du dernier tick (envoyés aux clients). */
    public final List<Fx> fx = new ArrayList<>();
    /** Effets visuels à jouer par le rendu local (vidé par le rendu). */
    public final List<Fx> fxRender = new ArrayList<>();
    /** 0 facile, 1 normal, 2 difficile : agressivité et dégâts des bots contre les humains. */
    public int difficulty = 1;
    static final float[] BOT_DMG = {0.45f, 0.7f, 1f}, BOT_REACT = {0.6f, 0.38f, 0.2f}, BOT_COOL = {1.6f, 1.25f, 1f};
    public static final float DASH_TIME = 0.24f, DASH_SPEED = 430f, DASH_COOLDOWN = 2.2f;

    final Random rng = new Random();
    private int nextId = 1;
    private int botNameIdx;
    private final HashMap<Integer, int[]> flowCache = new HashMap<>();
    private int flowCacheTick;

    public World(GameMap map) {
        this.map = map;
        for (int t = 0; t < 2; t++) {
            kings[t].homeX = map.kingHomeX[t];
            kings[t].homeY = map.kingHomeY[t];
            kings[t].goHome();
            kings[t].rx = kings[t].x;
            kings[t].ry = kings[t].y;
        }
        botNameIdx = rng.nextInt(BOT_NAMES.length);
    }

    // ------------------------------------------------------------------ joueurs

    public Player byId(int id) {
        for (int i = 0; i < players.size(); i++) if (players.get(i).id == id) return players.get(i);
        return null;
    }

    public int count(int team) {
        int n = 0;
        for (Player p : players) if (p.team == team) n++;
        return n;
    }

    public int countHumans(int team) {
        int n = 0;
        for (Player p : players) if (p.team == team && !p.bot) n++;
        return n;
    }

    public Player addPlayer(String name, int team, boolean bot) {
        Player p = new Player();
        p.id = nextId++;
        p.name = name;
        p.team = team;
        p.bot = bot;
        players.add(p);
        spawn(p);
        return p;
    }

    public Player addHuman(String name) {
        int h0 = countHumans(0), h1 = countHumans(1);
        int team = h0 <= h1 ? 0 : 1;
        Player p = addPlayer(name, team, false);
        balance();
        event(name + " rejoint l'équipe " + TEAM[team]);
        return p;
    }

    public void removePlayer(int id) {
        Player p = byId(id);
        if (p == null) return;
        dropKing(p);
        players.remove(p);
        if (!p.bot) event(p.name + " a quitté la partie");
        balance();
    }

    /** Complète chaque équipe avec des bots jusqu'à teamSize (les humains remplacent les bots). */
    public void balance() {
        for (int t = 0; t < 2; t++) {
            int target = Math.max(teamSize, countHumans(t));
            while (count(t) > target) {
                Player b = null;
                for (Player p : players) if (p.team == t && p.bot) b = p;
                if (b == null) break;
                dropKing(b);
                players.remove(b);
            }
            while (count(t) < target) addPlayer(nextBotName(), t, true);
        }
        for (int t = 0; t < 2; t++) {
            int i = 0;
            for (Player p : players) if (p.team == t && p.bot) Bot.assignRole(p, i++);
        }
    }

    private String nextBotName() {
        String n = BOT_NAMES[botNameIdx % BOT_NAMES.length];
        botNameIdx++;
        return n;
    }

    void spawn(Player p) {
        float[] sx = map.spawnX[p.team], sy = map.spawnY[p.team];
        int i = rng.nextInt(sx.length);
        p.x = sx[i] + rng.nextFloat() * 8 - 4;
        p.y = sy[i] + rng.nextFloat() * 8 - 4;
        p.rx = p.x;
        p.ry = p.y;
        p.alive = true;
        p.hp = p.cls.maxHp;
        p.carrying = -1;
        p.ore = false;
        p.mineHits = 0;
        p.cooldown = 0.3f;
        p.respawn = 0;
        p.windup = 0;
        p.dashTimer = 0;
        p.knockTimer = 0;
        p.angle = p.team == 0 ? 0f : (float) Math.PI;
    }

    // ------------------------------------------------------------------ boucle

    public void step() {
        tick++;
        renderLag = 0;
        for (int i = blasts.size() - 1; i >= 0; i--) {
            float[] b = blasts.get(i);
            b[2] -= DT;
            if (b[2] <= 0) blasts.remove(i);
        }
        if (phase == ENDED) {
            phaseTimer -= DT;
            if (phaseTimer <= 0) resetMatch();
            return;
        }
        timeLeft -= DT;
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (!p.alive) {
                p.respawn -= DT;
                if (p.respawn <= 0) spawn(p);
                continue;
            }
            if (p.bot) Bot.think(this, p);
            control(p);
        }
        updateProjectiles();
        updateKings();
        if (phase == PLAYING && timeLeft <= 0) {
            timeLeft = 0;
            endMatch(score[0] > score[1] ? 0 : score[1] > score[0] ? 1 : -1);
        }
    }

    public static float carrySpeedFactor(int armor) {
        return Math.max(0.6f, 0.95f - 0.05f * armor);
    }

    private void control(Player p) {
        Input in = p.input;
        p.cooldown -= DT;
        p.attackAnim -= DT;
        p.hurtAnim -= DT;
        p.dashCooldown -= DT;

        // Recul après un coup : prioritaire sur les commandes
        if (p.knockTimer > 0) {
            p.knockTimer -= DT;
            move(p, p.knockX * DT, p.knockY * DT);
        }
        // Roulade
        if (in.dashSeq != p.lastDashSeq) {
            p.lastDashSeq = in.dashSeq;
            if (p.dashCooldown <= 0 && p.carrying < 0 && p.knockTimer <= 0) {
                float dx = in.mx, dy = in.my, l = (float) Math.sqrt(dx * dx + dy * dy);
                if (l < 0.2f) { dx = (float) Math.cos(p.angle); dy = (float) Math.sin(p.angle); l = 1; }
                p.dashX = dx / l;
                p.dashY = dy / l;
                p.dashTimer = DASH_TIME;
                p.dashCooldown = DASH_COOLDOWN;
                p.windup = 0;
                emit(new Fx(Fx.DASH, p.team, p.id, p.x, p.y, (float) Math.atan2(p.dashY, p.dashX), 0));
            }
        }
        if (p.dashTimer > 0) {
            p.dashTimer -= DT;
            move(p, p.dashX * DASH_SPEED * DT, p.dashY * DASH_SPEED * DT);
            p.angle = (float) Math.atan2(p.dashY, p.dashX);
            return;
        }
        // Coup en préparation : il part à la fin du décompte
        if (p.windup > 0) {
            p.windup -= DT;
            if (p.windup <= 0) releaseAttack(p);
        }

        float mx = in.mx, my = in.my;
        float len = (float) Math.sqrt(mx * mx + my * my);
        if (len > 1) { mx /= len; my /= len; len = 1; }
        float speed = p.cls.speed * map.speedFactor(GameMap.tileOf(p.x), GameMap.tileOf(p.y));
        if (p.carrying >= 0) speed *= carrySpeedFactor(kings[p.carrying].armor);
        if (p.windup > 0 && p.cls.melee()) speed *= 0.45f;
        if (p.knockTimer > 0) speed *= 0.3f;
        if (len > 0.05f) move(p, mx * speed * DT, my * speed * DT);

        float alen = (float) Math.sqrt(in.ax * in.ax + in.ay * in.ay);
        if (p.windup > 0) {
            // garde la direction du coup en préparation
        } else if (alen > 0.1f) {
            p.angle = (float) Math.atan2(in.ay, in.ax);
        } else if (len > 0.05f) {
            p.angle = (float) Math.atan2(my, mx);
        }

        if (in.grabSeq != p.lastGrabSeq) {
            p.lastGrabSeq = in.grabSeq;
            grab(p);
        }
        if (in.fire && p.cooldown <= 0 && p.carrying < 0 && p.windup <= 0) startAttack(p, alen > 0.1f);

        if (p.carrying >= 0) {
            King k = kings[p.carrying];
            k.x = p.x;
            k.y = p.y;
            if (dist(p.x, p.y, map.throneX[p.team], map.throneY[p.team]) < CAPTURE_DIST) capture(p, k);
        }
        if (p.ore && dist(p.x, p.y, map.throneX[p.team], map.throneY[p.team]) < CAPTURE_DIST + 10) {
            p.ore = false;
            King own = kings[p.team];
            if (own.armor < King.MAX_ARMOR) {
                own.armor++;
                emit(new Fx(Fx.ARMOR, p.team, p.id, own.x, own.y, 0, own.armor));
                event(p.name + " renforce l'armure du Roi " + ADJ[p.team] + " (" + own.armor + "/" + King.MAX_ARMOR + ")");
            }
        }

        HatStand on = null;
        for (HatStand s : map.stands)
            if (s.team == p.team && dist(p.x, p.y, s.x, s.y) < 22) { on = s; break; }
        if (on != null && on.cls != p.cls) {
            if (p.standOn != on) { p.standOn = on; p.standTimer = 0; }
            p.standTimer += DT;
            if (p.standTimer >= 0.5f) {
                p.cls = on.cls;
                p.hp = p.cls.maxHp;
                emit(new Fx(Fx.CLASS, p.team, p.id, p.x, p.y, 0, p.cls.ordinal()));
                if (p.cls != PlayerClass.OUVRIER) p.ore = false;
                p.standOn = null;
                p.standTimer = 0;
            }
        } else {
            p.standOn = null;
            p.standTimer = 0;
        }
    }

    private void move(Player p, float dx, float dy) {
        int fx = GameMap.tileOf(p.x), fy = GameMap.tileOf(p.y);
        boolean stuck = map.circleBlocked(p.x, p.y, PR, p.team, fx, fy); // ex : porte reconstruite sur soi
        float nx = p.x + dx;
        if (stuck || !map.circleBlocked(nx, p.y, PR, p.team, fx, fy)) p.x = nx;
        fx = GameMap.tileOf(p.x);
        float ny = p.y + dy;
        if (stuck || !map.circleBlocked(p.x, ny, PR, p.team, fx, fy)) p.y = ny;
        p.x = Math.max(PR, Math.min(GameMap.W * GameMap.T - PR, p.x));
        p.y = Math.max(PR, Math.min(GameMap.H * GameMap.T - PR, p.y));
    }

    Player nearestEnemy(Player p, float max) {
        Player best = null;
        float bd = max * max;
        for (Player e : players) {
            if (!e.alive || e.team == p.team) continue;
            float d = dist2(p.x, p.y, e.x, e.y);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    /** Cible que viserait une attaque maintenant (affichée par le rendu). */
    public Player previewTarget(Player p, boolean manual) {
        if (p == null || !p.alive || p.carrying >= 0) return null;
        return aimAssist(p, manual);
    }

    /** Visée assistée : choisit la cible la plus pertinente devant le joueur. */
    Player aimAssist(Player p, boolean manual) {
        float range = p.cls.attackRange() * 1.15f + (p.cls.melee() ? 10 : 0);
        float cone = manual ? 0.55f : 3.2f; // demi-angle en radians (manuel : ~30°, auto : tout autour)
        Player best = null;
        float bestScore = Float.MAX_VALUE;
        if (p.cls == PlayerClass.SOIGNEUR) {
            // Le soigneur vise d'abord l'allié le plus blessé, un ennemi seulement à défaut
            for (int i = 0; i < players.size(); i++) {
                Player a = players.get(i);
                if (a == p || !a.alive || a.team != p.team) continue;
                float frac = a.hp / a.cls.maxHp;
                if (frac > 0.95f || dist(p.x, p.y, a.x, a.y) > range) continue;
                float dir = (float) Math.atan2(a.y - p.y, a.x - p.x);
                if (Math.abs(angleDiff(dir, p.angle)) > cone || !map.lineOfSight(p.x, p.y, a.x, a.y)) continue;
                if (frac < bestScore) { bestScore = frac; best = a; }
            }
            if (best != null) return best;
        }
        for (int i = 0; i < players.size(); i++) {
            Player e = players.get(i);
            if (!e.alive || e.team == p.team) continue;
            float dx = e.x - p.x, dy = e.y - p.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > range) continue;
            float diff = Math.abs(angleDiff((float) Math.atan2(dy, dx), p.angle));
            if (diff > cone) continue;
            if (!p.cls.melee() && !map.lineOfSight(p.x, p.y, e.x, e.y)) continue;
            float score = d + diff * 120f + (e.carrying >= 0 ? -150f : 0f); // priorité au voleur de roi
            if (score < bestScore) { bestScore = score; best = e; }
        }
        return best;
    }

    static float angleDiff(float a, float b) {
        float d = a - b;
        while (d > Math.PI) d -= 2 * Math.PI;
        while (d < -Math.PI) d += 2 * Math.PI;
        return d;
    }

    private void startAttack(Player p, boolean manualAim) {
        PlayerClass c = p.cls;
        Player t = aimAssist(p, manualAim);
        if (t != null) p.angle = (float) Math.atan2(t.y - p.y, t.x - p.x);
        p.aimTarget = t != null ? t.id : -1;
        p.attackAngle = p.angle;
        float cool = c.cooldown;
        if (p.bot) cool *= BOT_COOL[difficulty];
        p.cooldown = cool;
        // Préparation visible : on voit le coup venir et on peut l'esquiver
        p.windup = c.melee() ? (p.bot ? 0.26f : 0.16f) : 0.12f;
        p.attackAnim = p.windup + 0.25f;
        emit(new Fx(c.melee() ? Fx.SWING : Fx.SHOOT, p.team, p.id, p.x, p.y, p.attackAngle, c.ordinal()));
    }

    private void releaseAttack(Player p) {
        PlayerClass c = p.cls;
        p.angle = p.attackAngle;
        float dx = (float) Math.cos(p.angle), dy = (float) Math.sin(p.angle);
        if (c.melee()) {
            for (int i = 0; i < players.size(); i++) {
                Player e = players.get(i);
                if (!e.alive || e.team == p.team) continue;
                float ex = e.x - p.x, ey = e.y - p.y;
                float d = (float) Math.sqrt(ex * ex + ey * ey);
                if (d > c.reach + PR) continue;
                if (d > 1 && (ex * dx + ey * dy) / d < 0.3f) continue;
                if (Math.abs(map.heightAt(e.x, e.y) - map.heightAt(p.x, p.y)) > 1) continue; // falaise
                if (damage(e, c.damage, p)) knock(e, ex, ey, c == PlayerClass.GUERRIER ? 300f : 220f);
            }
            float reach = PR + c.reach * 0.6f;
            int tx = (int) Math.floor((p.x + dx * reach) / GameMap.T);
            int ty = (int) Math.floor((p.y + dy * reach) / GameMap.T);
            byte t = map.at(tx, ty);
            int gt = GameMap.gateTeam(t);
            if (gt >= 0) {
                if (gt != p.team && !map.gateBroken[gt]) {
                    hitGate(gt, c == PlayerClass.OUVRIER ? 45 : c.damage / 2 + 4);
                    emit(new Fx(Fx.GATE, gt, p.id, (tx + 0.5f) * GameMap.T, (ty + 0.5f) * GameMap.T, 0, -1));
                } else if (gt == p.team && c == PlayerClass.OUVRIER && map.gateHp[gt] < GameMap.GATE_TOP_HP) {
                    // Réparer est rapide, renforcer une porte intacte l'est moins
                    repairGate(gt, map.gateHp[gt] < GameMap.GATE_MAX_HP ? 14 : 10);
                    emit(new Fx(Fx.GATE, gt, p.id, (tx + 0.5f) * GameMap.T, (ty + 0.5f) * GameMap.T, 0, 1));
                }
            } else if (t == GameMap.ORE && c == PlayerClass.OUVRIER && !p.ore) {
                emit(new Fx(Fx.MINE, p.team, p.id, (tx + 0.5f) * GameMap.T, (ty + 0.5f) * GameMap.T, 0, p.mineHits + 1));
                if (++p.mineHits >= 4) { p.ore = true; p.mineHits = 0; }
            }
        } else {
            Projectile pr = new Projectile();
            pr.type = c.projectile;
            pr.team = p.team;
            pr.owner = p.id;
            pr.damage = c.damage;
            pr.target = p.aimTarget;
            float sp = Projectile.speedOf(pr.type);
            pr.x = p.x + dx * (PR + 4);
            pr.y = p.y + dy * (PR + 4);
            pr.vx = dx * sp;
            pr.vy = dy * sp;
            pr.z = map.heightAt(p.x, p.y);
            // Tirer depuis les hauteurs porte plus loin
            pr.life = Projectile.lifeOf(pr.type) * (1f + 0.15f * pr.z);
            projectiles.add(pr);
        }
    }

    private void knock(Player e, float dx, float dy, float speed) {
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 0.01f) return;
        e.knockX = dx / l * speed;
        e.knockY = dy / l * speed;
        e.knockTimer = 0.16f;
        e.windup = 0; // un coup reçu interrompt la préparation
    }

    private void hitGate(int team, int dmg) {
        int before = map.gateHp[team];
        map.gateHp[team] = Math.max(0, before - dmg);
        if (before > 0 && map.gateHp[team] == 0) {
            map.gateBroken[team] = true;
            event("La porte " + (team == 0 ? "rouge" : "bleue") + " est détruite !");
        }
    }

    private void repairGate(int team, int amount) {
        int level = map.gateReinforcement(team);
        map.gateHp[team] = Math.min(GameMap.GATE_TOP_HP, map.gateHp[team] + amount);
        String gate = "La porte " + (team == 0 ? "rouge" : "bleue");
        if (map.gateBroken[team] && map.gateHp[team] >= GameMap.GATE_MAX_HP) {
            map.gateBroken[team] = false;
            event(gate + " est reconstruite");
        }
        int now = map.gateReinforcement(team);
        if (now > level) event(gate + (now == 1 ? " est ferrée !" : " est blindée !"));
    }

    private boolean damage(Player e, float amount, Player src) {
        if (!e.alive || e.dashing()) return false;
        if (src != null && src.bot && !e.bot) amount *= BOT_DMG[difficulty];
        e.hp -= amount;
        e.hurtAnim = 0.2f;
        emit(new Fx(Fx.HIT, e.team, e.id, e.x, e.y, 0, amount));
        if (e.hp <= 0) kill(e, src);
        return true;
    }

    private void heal(Player e, float amount) {
        if (!e.alive) return;
        float before = e.hp;
        e.hp = Math.min(e.cls.maxHp, e.hp + amount);
        if (e.hp > before) emit(new Fx(Fx.HEAL, e.team, e.id, e.x, e.y, 0, e.hp - before));
    }

    private void kill(Player e, Player src) {
        e.alive = false;
        e.hp = 0;
        e.respawn = RESPAWN_TIME;
        e.deaths++;
        dropKing(e);
        e.ore = false;
        e.windup = 0;
        e.dashTimer = 0;
        e.knockTimer = 0;
        emit(new Fx(Fx.KO, e.team, e.id, e.x, e.y, 0, 0));
        if (src != null) {
            src.kills++;
            event(src.name + " a battu " + e.name);
        }
    }

    private void dropKing(Player p) {
        if (p.carrying < 0) return;
        King k = kings[p.carrying];
        k.state = King.DROPPED;
        k.carrier = -1;
        k.x = p.x;
        k.y = p.y;
        k.dropTimer = DROP_RETURN_TIME;
        k.rescue = 0;
        p.carrying = -1;
    }

    private void grab(Player p) {
        if (p.carrying >= 0) { dropKing(p); return; }
        King k = kings[1 - p.team];
        if (k.state != King.CARRIED && dist(p.x, p.y, k.x, k.y) < GRAB_DIST) {
            k.state = King.CARRIED;
            k.carrier = p.id;
            p.carrying = k.team;
            p.windup = 0;
            emit(new Fx(Fx.GRAB, p.team, p.id, p.x, p.y, 0, k.team));
            event(p.name + " enlève le Roi Patate " + ADJ[k.team] + " !");
        }
    }

    private void capture(Player p, King k) {
        score[p.team]++;
        p.carrying = -1;
        emit(new Fx(Fx.CAPTURE, p.team, p.id, p.x, p.y, 0, 0));
        k.goHome();
        event(p.name + " livre le Roi " + ADJ[k.team] + " au trône ! (" + score[0] + " - " + score[1] + ")");
        if (score[p.team] >= WIN_SCORE) endMatch(p.team);
    }

    private void endMatch(int w) {
        phase = ENDED;
        phaseTimer = 10f;
        winner = w;
        for (Player p : players) dropKing(p);
        event(w < 0 ? "Égalité !" : "L'équipe " + TEAM[w] + " remporte la manche !");
    }

    public void resetMatch() {
        score[0] = score[1] = 0;
        timeLeft = MATCH_TIME;
        phase = PLAYING;
        winner = -1;
        map.reset();
        for (King k : kings) { k.armor = 0; k.goHome(); }
        projectiles.clear();
        blasts.clear();
        for (Player p : players) {
            p.kills = 0;
            p.deaths = 0;
            spawn(p);
        }
        event("Nouvelle manche !");
    }

    private void updateProjectiles() {
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            Projectile pr = projectiles.get(i);
            pr.life -= DT;
            if (pr.target >= 0) {
                Player t = byId(pr.target);
                if (t != null && t.alive) {
                    // Tête chercheuse douce : corrige la trajectoire vers la cible visée
                    float want = (float) Math.atan2(t.y - pr.y, t.x - pr.x);
                    float cur = (float) Math.atan2(pr.vy, pr.vx);
                    float d = angleDiff(want, cur);
                    float maxTurn = 4.5f * DT;
                    cur += Math.max(-maxTurn, Math.min(maxTurn, d));
                    float sp = (float) Math.sqrt(pr.vx * pr.vx + pr.vy * pr.vy);
                    pr.vx = (float) Math.cos(cur) * sp;
                    pr.vy = (float) Math.sin(cur) * sp;
                }
            }
            float nx = pr.x + pr.vx * DT, ny = pr.y + pr.vy * DT;
            boolean dead = pr.life <= 0;
            boolean exploded = false;
            int tx = (int) Math.floor(nx / GameMap.T), ty = (int) Math.floor(ny / GameMap.T);
            if (!dead && (map.blocksShot(tx, ty, pr.team) || map.height(tx, ty) > pr.z)) {
                int gt = GameMap.gateTeam(map.at(tx, ty));
                if (gt >= 0 && gt != pr.team && pr.type != Projectile.HEAL) {
                    hitGate(gt, pr.type == Projectile.FIREBALL ? pr.damage + 10 : pr.damage);
                    emit(new Fx(Fx.GATE, gt, pr.owner, (tx + 0.5f) * GameMap.T, (ty + 0.5f) * GameMap.T, 0, -1));
                }
                dead = true;
            }
            if (!dead) {
                for (int j = 0; j < players.size(); j++) {
                    Player e = players.get(j);
                    if (!e.alive || e.id == pr.owner) continue;
                    if (dist2(e.x, e.y, nx, ny) > (PR + 5) * (PR + 5)) continue;
                    if (pr.type == Projectile.HEAL) {
                        if (e.team == pr.team) heal(e, 22);
                        else damage(e, pr.damage, byId(pr.owner));
                        dead = true;
                        break;
                    }
                    if (e.team == pr.team) continue;
                    if (pr.type == Projectile.FIREBALL) { explode(pr, nx, ny); exploded = true; }
                    else if (damage(e, pr.damage, byId(pr.owner))) knock(e, pr.vx, pr.vy, 140f);
                    dead = true;
                    break;
                }
            }
            if (dead) {
                if (pr.type == Projectile.FIREBALL && !exploded) explode(pr, nx, ny);
                projectiles.remove(i);
            } else {
                pr.x = nx;
                pr.y = ny;
            }
        }
    }

    private void explode(Projectile pr, float x, float y) {
        Player owner = byId(pr.owner);
        for (int j = 0; j < players.size(); j++) {
            Player e = players.get(j);
            if (!e.alive || e.team == pr.team) continue;
            float d = dist(e.x, e.y, x, y);
            if (d < 52 && damage(e, pr.damage * (1f - d / 90f), owner)) knock(e, e.x - x, e.y - y, 260f);
        }
        blasts.add(new float[]{x, y, 0.35f});
    }

    private void updateKings() {
        for (King k : kings) {
            if (k.state == King.CARRIED) {
                Player c = byId(k.carrier);
                if (c == null || !c.alive || c.carrying != k.team) {
                    k.state = King.DROPPED;
                    k.carrier = -1;
                    k.dropTimer = DROP_RETURN_TIME;
                }
            } else if (k.state == King.DROPPED) {
                k.dropTimer -= DT;
                if (k.dropTimer <= 0) {
                    k.goHome();
                    event("Le Roi " + ADJ[k.team] + " rentre seul au château");
                    continue;
                }
                // Sauvetage : un allié doit rester près du roi, sans ennemi autour
                Player saver = null;
                boolean contested = false;
                for (Player p : players) {
                    if (!p.alive) continue;
                    float d = dist(p.x, p.y, k.x, k.y);
                    if (p.team == k.team && d < GRAB_DIST) saver = p;
                    if (p.team != k.team && d < CONTEST_DIST) contested = true;
                }
                if (saver == null) k.rescue = Math.max(0, k.rescue - DT);
                else if (!contested) k.rescue += DT;
                if (k.rescue >= RESCUE_TIME) {
                    k.goHome();
                    event(saver.name + " ramène le Roi " + ADJ[k.team] + " à la maison");
                }
            }
        }
    }

    // ------------------------------------------------------------------ utilitaires

    public void emit(Fx f) {
        fx.add(f);
        fxRender.add(f);
        if (fxRender.size() > 400) fxRender.subList(0, 200).clear();
    }

    public void event(String s) {
        newEvents.add(s);
        addFeed(s);
    }

    public void addFeed(String s) {
        feed.add(new FeedLine(s));
        while (feed.size() > 5) feed.remove(0);
    }

    public void updateFeed(float dt) {
        for (int i = feed.size() - 1; i >= 0; i--) {
            FeedLine f = feed.get(i);
            f.t -= dt;
            if (f.t <= 0) feed.remove(i);
        }
    }

    /** Lissage visuel des positions (rendu à 60 i/s d'une simulation à 30 Hz). */
    public void smooth(float dt) {
        renderLag = Math.min(renderLag + dt, 0.1f);
        float k = 1f - (float) Math.exp(-dt * 20f);
        for (Player p : players) {
            float dx = p.x - p.rx, dy = p.y - p.ry;
            if (dx * dx + dy * dy > 160 * 160) { p.rx = p.x; p.ry = p.y; }
            else { p.rx += dx * k; p.ry += dy * k; }
        }
        for (King kg : kings) {
            float dx = kg.x - kg.rx, dy = kg.y - kg.ry;
            if (dx * dx + dy * dy > 160 * 160) { kg.rx = kg.x; kg.ry = kg.y; }
            else { kg.rx += dx * k; kg.ry += dy * k; }
        }
    }

    int[] flow(int gx, int gy) {
        if (tick - flowCacheTick > 45 || flowCache.size() > 96) {
            flowCache.clear();
            flowCacheTick = tick;
        }
        int key = gy * GameMap.W + gx;
        int[] f = flowCache.get(key);
        if (f == null) {
            f = map.flowTo(gx, gy);
            flowCache.put(key, f);
        }
        return f;
    }

    public static float dist(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    public static float dist2(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        return dx * dx + dy * dy;
    }
}
