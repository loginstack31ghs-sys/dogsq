package me.peri;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 28x28 alanda (yaricap 12 + salinim) sonsuz donen iki peri:
 *  0 = Buz Kizi, 1 = Ates Erkegi
 * Modeller tamamen BlockDisplay parcalarindan olusur (hicbir mob kullanilmaz).
 */
final class PeriShow {

    static final String TAG = "peri_model";

    // ---- AYARLAR ----
    static final double RADIUS = 12.0;        // halka yaricapi (28x28 alanin icinde kalir)
    static final int UPD = 2;                 // kac tickte bir guncellensin
    static final double W = 0.021 * UPD;      // temel acisal hiz (rad / guncelleme)  -> hizi buradan ayarla
    static final boolean SHOW_PATH = true;    // yolu hafif parcaciklarla goster
    static final int CLASH_TICKS = 70;        // kapisma suresi
    static final int BOOST_TICKS = 50;        // kapismadan sonra kacan perinin hiz patlamasi
    static final float K = 1.0f;              // model boyut carpani (1.0 = yaklasik 0.85 blok boy)

    private enum State { CHASE, CLASH }

    private final JavaPlugin plugin;
    private final World world;
    private final double cx, cy, cz;
    private final Fairy[] fairies = new Fairy[2];
    private final double[] ang = new double[2];

    private int leader = 0;           // onde giden
    private State state = State.CHASE;
    private int t = 0;
    private int clashTimer = 0;
    private int boost = 0;
    private double mid = 0, spin = 0;
    private BukkitTask task;

    PeriShow(JavaPlugin plugin, Location center) {
        this.plugin = plugin;
        this.world = center.getWorld();
        this.cx = center.getX();
        this.cy = center.getY();
        this.cz = center.getZ();
    }

    // =====================================================================
    //  Baslat / durdur
    // =====================================================================
    void start() {
        ang[0] = 1.3; // buz kizi onde
        ang[1] = 0.0; // ates erkegi kovalar
        buildFairies();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, UPD);
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        for (Fairy f : fairies) if (f != null) f.remove();
    }

    private void buildFairies() {
        double base = cy + 1.3;
        for (int i = 0; i < 2; i++) {
            if (fairies[i] != null) fairies[i].remove();
            Vector p = ring(ang[i], RADIUS, base);
            fairies[i] = new Fairy(i == 0 ? iceModel() : fireModel(), p);
            fairies[i].spawn(world);
        }
    }

    private Vector ring(double a, double r, double y) {
        return new Vector(cx + Math.cos(a) * r, y, cz + Math.sin(a) * r);
    }

    private static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    // =====================================================================
    //  Ana dongu
    // =====================================================================
    private void tick() {
        t += UPD;

        if (t % 20 == 0) {
            for (Fairy f : fairies) {
                if (!f.valid()) { buildFairies(); break; }
            }
        }

        if (SHOW_PATH && t % 20 == 0) {
            for (int k = 0; k < 96; k++) {
                double a = k * 2 * Math.PI / 96.0;
                world.spawnParticle(Particle.END_ROD, cx + Math.cos(a) * RADIUS, cy + 1.0,
                        cz + Math.sin(a) * RADIUS, 1, 0, 0, 0, 0);
            }
        }

        double base = cy + 1.3;
        Vector[] target = new Vector[2];
        boolean clash = state == State.CLASH;

        if (!clash) {
            int ch = 1 - leader;
            double sl = W * (1.0 + 0.9 * Math.max(0, boost) / BOOST_TICKS);
            if (boost > 0) boost -= UPD;
            ang[leader] += sl;
            ang[ch] += W * 1.35;

            for (int i = 0; i < 2; i++) {
                double rOff = 1.0 * Math.sin(t * 0.035 + i * 2.1);
                double hOff = 0.45 * Math.sin(t * 0.05 + i * 1.3) + (i == leader ? 0.15 : 0);
                target[i] = ring(ang[i], RADIUS + rOff, base + hOff);
            }

            double gap = wrap(ang[leader] - ang[ch]);
            if (gap < 0.22 && boost <= 0) startClash(ang[ch] + gap / 2.0);
        } else {
            mid += W * 0.8;
            spin += 0.4;
            Vector m = ring(mid, RADIUS, base + 0.2);
            Vector tan = new Vector(-Math.sin(mid), 0, Math.cos(mid));
            Vector off = tan.multiply(Math.cos(spin) * 0.5).add(new Vector(0, Math.sin(spin) * 0.4, 0));
            target[0] = m.clone().add(off);
            target[1] = m.clone().subtract(off);

            clashTimer -= UPD;
            if (clashTimer % 10 == 0 && clashTimer > 0) burst(m, false);
            if (clashTimer <= 0) endClash();
        }

        for (int i = 0; i < 2; i++) {
            Fairy f = fairies[i];
            Vector prev = f.pos.clone();
            f.pos.add(target[i].clone().subtract(f.pos).multiply(0.5));
            Vector vel = f.pos.clone().subtract(prev);

            double desired = f.yaw;
            if (clash) {
                Vector o = fairies[1 - i].pos;
                desired = Math.atan2(o.getX() - f.pos.getX(), o.getZ() - f.pos.getZ());
            } else if (vel.lengthSquared() > 1e-6) {
                desired = Math.atan2(vel.getX(), vel.getZ());
            }
            f.yaw += wrap(desired - f.yaw) * 0.4;

            f.render(world, pose(i, clash));
            trail(i, f);
        }
    }

    private void startClash(double midAngle) {
        state = State.CLASH;
        mid = midAngle;
        spin = 0;
        clashTimer = CLASH_TICKS;
        burst(ring(mid, RADIUS, cy + 1.5), true);
    }

    private void endClash() {
        leader = 1 - leader;              // kovalayan artik onde gider
        int ch = 1 - leader;
        ang[leader] = mid + 0.12;
        ang[ch] = mid - 0.12;
        boost = BOOST_TICKS;
        state = State.CHASE;
    }

    private void burst(Vector v, boolean big) {
        Location l = v.toLocation(world);
        int n = big ? 30 : 12;
        world.spawnParticle(Particle.FLAME, l, n, 0.3, 0.3, 0.3, 0.05);
        world.spawnParticle(Particle.SNOWFLAKE, l, n, 0.3, 0.3, 0.3, 0.05);
        world.spawnParticle(Particle.CLOUD, l, big ? 12 : 4, 0.25, 0.25, 0.25, 0.02);
        world.spawnParticle(Particle.ELECTRIC_SPARK, l, big ? 20 : 8, 0.35, 0.35, 0.35, 0.1);
        world.playSound(l, Sound.BLOCK_GLASS_BREAK, big ? 0.6f : 0.3f, 1.6f);
        world.playSound(l, Sound.ITEM_FIRECHARGE_USE, big ? 0.6f : 0.3f, 1.3f);
        if (big) world.playSound(l, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
    }

    private void trail(int i, Fairy f) {
        Vector back = new Vector(-Math.sin(f.yaw), 0, -Math.cos(f.yaw)).multiply(0.15);
        Location tl = f.pos.toLocation(world).add(back).add(0, 0.3, 0);
        if (i == 0) {
            world.spawnParticle(Particle.SNOWFLAKE, tl, 1, 0.06, 0.06, 0.06, 0.0);
            if (t % 8 == 0) world.spawnParticle(Particle.END_ROD, tl, 1, 0.05, 0.05, 0.05, 0.0);
        } else {
            world.spawnParticle(Particle.FLAME, tl, 1, 0.05, 0.05, 0.05, 0.005);
            if (t % 8 == 0) world.spawnParticle(Particle.SMALL_FLAME, tl, 2, 0.06, 0.06, 0.06, 0.01);
        }
    }

    // =====================================================================
    //  Animasyon (poz)
    // =====================================================================
    private static final class Pose {
        float armP, armN, rollP, rollN, legP, legN, wing, lean, tail;

        Quaternionf quat(String key) {
            Quaternionf q = new Quaternionf();
            if (key == null) return q;
            switch (key) {
                case "armP": return q.rotationZ(rollP).rotateX(armP);
                case "armN": return q.rotationZ(rollN).rotateX(armN);
                case "legP": return q.rotationX(legP);
                case "legN": return q.rotationX(legN);
                case "wingP": return q.rotationY(wing);
                case "wingN": return q.rotationY(-wing);
                case "tail": return q.rotationX(tail);
                default: return q;
            }
        }
    }

    private Pose pose(int i, boolean clash) {
        Pose p = new Pose();
        double s = t * 0.1 + i * 1.7;
        p.wing = (float) (0.45 + 0.45 * Math.sin(t * 0.5 + i));
        if (!clash) {
            p.armP = (float) (-0.55 + 0.2 * Math.sin(s * 1.3));
            p.armN = (float) (-0.35 + 0.2 * Math.sin(s * 1.1 + 2));
            p.rollP = 0.3f;
            p.rollN = -0.3f;
            p.legP = (float) (0.55 + 0.15 * Math.sin(s * 1.2));
            p.legN = (float) (0.55 + 0.15 * Math.sin(s * 1.2 + 1.7));
            p.lean = 0.3f;
            p.tail = (float) (0.5 + 0.25 * Math.sin(s * 1.5));
        } else {
            double a = t * 0.45 + i * Math.PI;
            p.armP = (float) (-1.3 + 0.9 * Math.sin(a));
            p.armN = (float) (-1.0 + 0.5 * Math.sin(a + 1.5));
            p.rollP = 0.12f;
            p.rollN = -0.5f;
            p.legP = (float) (0.3 + 0.35 * Math.sin(a));
            p.legN = (float) (0.3 + 0.35 * Math.sin(a + Math.PI));
            p.lean = 0.12f;
            p.tail = (float) (0.3 + 0.2 * Math.sin(a));
        }
        return p;
    }

    // =====================================================================
    //  Parca + Peri siniflari
    // =====================================================================
    private static final class Part {
        final Material mat;
        final Vector3f c, s, p;
        final Quaternionf rest;
        final String key;
        BlockDisplay e;

        Part(Material mat, float cx, float cy, float cz, float sx, float sy, float sz,
             String key, float px, float py, float pz, Quaternionf rest) {
            this.mat = mat;
            this.c = new Vector3f(cx, cy, cz).mul(K);
            this.s = new Vector3f(sx, sy, sz).mul(K);
            this.p = new Vector3f(px, py, pz).mul(K);
            this.key = key;
            this.rest = rest;
        }
    }

    private static final class Fairy {
        final List<Part> parts;
        final Vector pos;
        double yaw = 0;

        Fairy(List<Part> parts, Vector pos) {
            this.parts = parts;
            this.pos = pos;
        }

        void spawn(World w) {
            Location loc = pos.toLocation(w);
            for (Part part : parts) {
                part.e = w.spawn(loc, BlockDisplay.class, d -> {
                    d.setBlock(part.mat.createBlockData());
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.addScoreboardTag(TAG);
                    d.setTeleportDuration(UPD);
                    d.setInterpolationDuration(UPD);
                    d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                            new Vector3f(part.s), new Quaternionf()));
                });
            }
        }

        boolean valid() {
            for (Part part : parts) if (part.e == null || !part.e.isValid()) return false;
            return true;
        }

        void remove() {
            for (Part part : parts) if (part.e != null) part.e.remove();
        }

        void render(World w, Pose pose) {
            Quaternionf yawQ = new Quaternionf().rotationY((float) yaw);
            Quaternionf qg = new Quaternionf().rotationX(pose.lean);
            Vector3f gp = new Vector3f(0, 0.35f * K, 0);
            Location loc = pos.toLocation(w);

            for (Part part : parts) {
                Quaternionf qa = pose.quat(part.key);

                Vector3f c = new Vector3f(part.c).sub(part.p);
                qa.transform(c);
                c.add(part.p);

                c.sub(gp);
                qg.transform(c);
                c.add(gp);

                yawQ.transform(c);

                Quaternionf r = new Quaternionf(yawQ).mul(qg).mul(qa).mul(part.rest);
                Vector3f half = new Vector3f(part.s).mul(0.5f);
                r.transform(half);
                Vector3f t = c.sub(half);

                part.e.setTransformation(new Transformation(t, r, new Vector3f(part.s), new Quaternionf()));
                part.e.setInterpolationDelay(0);
                part.e.teleport(loc);
            }
        }
    }

    // =====================================================================
    //  Model yardimcilari
    // =====================================================================
    private static Quaternionf id() { return new Quaternionf(); }

    private static void part(List<Part> l, Material m, float cx, float cy, float cz,
                             float sx, float sy, float sz,
                             String key, float px, float py, float pz, Quaternionf rest) {
        l.add(new Part(m, cx, cy, cz, sx, sy, sz, key, px, py, pz, rest));
    }

    private static void box(List<Part> l, Material m, float cx, float cy, float cz,
                            float sx, float sy, float sz) {
        part(l, m, cx, cy, cz, sx, sy, sz, null, 0, 0, 0, id());
    }

    /** x ekseninde simetrik cift (P = +x, N = -x). restZ: z ekseninde duran egim. */
    private static void pair(List<Part> l, Material m, float cx, float cy, float cz,
                             float sx, float sy, float sz,
                             String keyP, String keyN, float px, float py, float pz, float restZ) {
        part(l, m, cx, cy, cz, sx, sy, sz, keyP, px, py, pz, new Quaternionf().rotationZ(restZ));
        part(l, m, -cx, cy, cz, sx, sy, sz, keyN, -px, py, pz, new Quaternionf().rotationZ(-restZ));
    }

    /** Saca/alev dikeni: govde + ucunda parlak uc. */
    private static void spike(List<Part> l, Material base, Material tip,
                              float bx, float by, float bz, Quaternionf tilt, float w, float h) {
        part(l, base, bx, by, bz, w, h, w, null, 0, 0, 0, new Quaternionf(tilt));
        float th = h * 0.55f;
        Vector3f up = new Vector3f(0, h / 2f + th / 2f - 0.005f, 0);
        tilt.transform(up);
        part(l, tip, bx + up.x, by + up.y, bz + up.z, w * 0.65f, th, w * 0.65f,
                null, 0, 0, 0, new Quaternionf(tilt));
    }

    // =====================================================================
    //  BUZ KIZI
    // =====================================================================
    private static List<Part> iceModel() {
        List<Part> l = new ArrayList<>();
        Material LB = Material.LIGHT_BLUE_CONCRETE, WH = Material.WHITE_CONCRETE;
        Material SN = Material.SNOW_BLOCK, BI = Material.BLUE_ICE, DI = Material.DIAMOND_BLOCK;

        // bacaklar + botlar
        pair(l, SN, .04f, .085f, 0f, .05f, .17f, .05f, "legP", "legN", .04f, .17f, 0f, 0f);
        pair(l, LB, .04f, .02f, .012f, .065f, .04f, .085f, "legP", "legN", .04f, .17f, 0f, 0f);

        // etek (katmanli)
        box(l, WH, 0, .19f, 0, .30f, .04f, .24f);
        box(l, LB, 0, .235f, 0, .25f, .05f, .20f);
        box(l, LB, 0, .29f, 0, .20f, .06f, .15f);
        box(l, BI, 0, .335f, 0, .175f, .03f, .115f);

        // govde + elmas tas
        box(l, LB, 0, .425f, 0, .16f, .12f, .10f);
        box(l, DI, 0, .45f, .055f, .05f, .05f, .02f);

        // bas, goz, yanak
        box(l, SN, 0, .62f, 0, .20f, .20f, .20f);
        pair(l, Material.BLUE_CONCRETE, .05f, .625f, .103f, .04f, .045f, .012f, null, null, 0, 0, 0, 0f);
        pair(l, Material.PINK_CONCRETE, .07f, .575f, .103f, .035f, .02f, .012f, null, null, 0, 0, 0, 0f);

        // sac
        box(l, LB, 0, .735f, 0, .23f, .06f, .23f);
        box(l, LB, 0, .60f, -.12f, .23f, .28f, .05f);
        pair(l, LB, .115f, .60f, 0f, .04f, .22f, .21f, null, null, 0, 0, 0, 0f);
        box(l, LB, 0, .705f, .108f, .22f, .05f, .04f);
        part(l, WH, 0, .40f, -.13f, .07f, .24f, .07f, "tail", 0, .54f, -.12f, id());

        // buz tacı
        part(l, BI, 0, .83f, 0, .04f, .10f, .04f, null, 0, 0, 0, id());
        pair(l, BI, .07f, .815f, 0f, .035f, .075f, .035f, null, null, 0, 0, 0, -.3f);

        // kollar + kolluk
        pair(l, SN, .105f, .405f, 0f, .045f, .19f, .045f, "armP", "armN", .105f, .50f, 0f, 0f);
        pair(l, LB, .105f, .465f, 0f, .06f, .07f, .06f, "armP", "armN", .105f, .50f, 0f, 0f);

        // buz asasi (+x elde)
        part(l, WH, .105f, .34f, .045f, .022f, .24f, .022f, "armP", .105f, .50f, 0f, id());
        part(l, DI, .105f, .475f, .045f, .06f, .06f, .06f, "armP", .105f, .50f, 0f,
                new Quaternionf().rotationY(.785f).rotateX(.6f));

        // kanatlar (cam)
        pair(l, Material.LIGHT_BLUE_STAINED_GLASS, .18f, .56f, -.085f, .26f, .26f, .015f,
                "wingP", "wingN", .05f, .45f, -.08f, 0f);
        pair(l, Material.WHITE_STAINED_GLASS, .15f, .565f, -.097f, .14f, .14f, .015f,
                "wingP", "wingN", .05f, .45f, -.08f, 0f);
        pair(l, Material.LIGHT_BLUE_STAINED_GLASS, .14f, .40f, -.09f, .18f, .17f, .015f,
                "wingP", "wingN", .05f, .45f, -.08f, 0f);
        return l;
    }

    // =====================================================================
    //  ATES ERKEGI
    // =====================================================================
    private static List<Part> fireModel() {
        List<Part> l = new ArrayList<>();
        Material RD = Material.RED_CONCRETE, OR = Material.ORANGE_CONCRETE, YE = Material.YELLOW_CONCRETE;
        Material BK = Material.BLACK_CONCRETE, SK = Material.ORANGE_TERRACOTTA;
        Material MG = Material.MAGMA_BLOCK, GD = Material.GOLD_BLOCK;

        // bacaklar + botlar
        pair(l, Material.NETHER_BRICKS, .04f, .085f, 0f, .055f, .17f, .055f, "legP", "legN", .04f, .17f, 0f, 0f);
        pair(l, BK, .04f, .022f, .014f, .068f, .045f, .09f, "legP", "legN", .04f, .17f, 0f, 0f);

        // tunik, kemer, govde
        box(l, OR, 0, .20f, 0, .20f, .03f, .13f);
        box(l, RD, 0, .235f, 0, .18f, .05f, .12f);
        box(l, YE, 0, .27f, 0, .18f, .035f, .115f);
        box(l, GD, 0, .27f, .062f, .05f, .05f, .02f);
        box(l, RD, 0, .38f, 0, .17f, .16f, .11f);
        box(l, MG, 0, .39f, .06f, .06f, .06f, .02f);

        // bas, goz, kas, agiz
        box(l, SK, 0, .565f, 0, .20f, .20f, .20f);
        pair(l, YE, .05f, .575f, .103f, .04f, .045f, .012f, null, null, 0, 0, 0, 0f);
        pair(l, BK, .05f, .612f, .104f, .065f, .015f, .012f, null, null, 0, 0, 0, .3f);
        box(l, Material.WHITE_CONCRETE, 0, .515f, .103f, .07f, .015f, .012f);

        // sac + alev dikenleri
        box(l, RD, 0, .685f, 0, .22f, .05f, .22f);
        box(l, RD, 0, .65f, .108f, .22f, .04f, .03f);
        box(l, RD, 0, .60f, -.11f, .22f, .12f, .04f);
        spike(l, OR, YE, 0f, .74f, 0f, id(), .06f, .13f);
        spike(l, OR, YE, .075f, .735f, .01f, new Quaternionf().rotationZ(-.4f), .055f, .12f);
        spike(l, OR, YE, -.075f, .735f, .01f, new Quaternionf().rotationZ(.4f), .055f, .12f);
        spike(l, OR, YE, 0f, .73f, -.07f, new Quaternionf().rotationX(-.55f), .055f, .12f);
        spike(l, OR, YE, 0f, .73f, .075f, new Quaternionf().rotationX(.5f), .05f, .10f);

        // alevli at kuyrugu
        part(l, OR, 0, .50f, -.13f, .06f, .20f, .06f, "tail", 0, .62f, -.11f, id());
        part(l, YE, 0, .36f, -.13f, .04f, .08f, .04f, "tail", 0, .62f, -.11f, id());

        // kollar + omuz
        pair(l, SK, .115f, .36f, 0f, .05f, .18f, .05f, "armP", "armN", .115f, .45f, 0f, 0f);
        pair(l, OR, .115f, .45f, 0f, .075f, .05f, .075f, "armP", "armN", .115f, .45f, 0f, 0f);

        // ates kilici (+x elde)
        part(l, BK, .115f, .28f, .05f, .024f, .07f, .024f, "armP", .115f, .45f, 0f, id());
        part(l, GD, .115f, .325f, .05f, .10f, .02f, .03f, "armP", .115f, .45f, 0f, id());
        part(l, OR, .115f, .45f, .05f, .035f, .24f, .012f, "armP", .115f, .45f, 0f, id());
        part(l, YE, .115f, .45f, .05f, .016f, .22f, .016f, "armP", .115f, .45f, 0f, id());

        // kanatlar (cam)
        pair(l, Material.ORANGE_STAINED_GLASS, .19f, .52f, -.085f, .28f, .24f, .015f,
                "wingP", "wingN", .05f, .42f, -.08f, 0f);
        pair(l, Material.YELLOW_STAINED_GLASS, .15f, .53f, -.097f, .15f, .12f, .015f,
                "wingP", "wingN", .05f, .42f, -.08f, 0f);
        pair(l, Material.RED_STAINED_GLASS, .14f, .36f, -.09f, .18f, .16f, .015f,
                "wingP", "wingN", .05f, .42f, -.08f, 0f);
        return l;
    }
}
