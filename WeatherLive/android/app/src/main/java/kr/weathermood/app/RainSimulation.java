package kr.weathermood.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Random;

/* loaded from: classes.dex */
public final class RainSimulation {
    public static final int MAX = 20;
    private static final int MAX_BEADS = 210;
    public static final int MIN = 6;
    public static final double SIZE_SCALE = 2.1d;
    private static final double SPLASH_SETTLE = 0.18d;
    public static final double TRACK_DIAMETERS = 5.0d;
    public static final double TRACK_WIDTH = 0.9d;
    public static final int W = 360;
    public final int H;
    private final Random beadRandom;
    final ArrayList<Bead> beads;
    public final ArrayList<Drop> drops;
    public final float[] field;
    public final float[] film;
    private final float[] filmArc;
    private final float[] filmAt;
    private final int[] filmOwner;
    private final float[] filmRadius;
    double impactAt;
    public int impacts;
    public double maxMergeError;
    public int merges;
    private int nextId;
    private final int[] ownerTags;
    private final double[] ownerTravel;
    public final byte[] pixels;
    double refillAt;
    public int resumes;
    final Random rng;
    public int stops;
    public int target;
    public double time;

    public static final class Drop {
        double attachX;
        double attachY;
        double born;
        int id;
        boolean moving;
        double mr;
        double mx;
        double my;
        double phase;
        double r;
        double shape;
        double shownV;
        double speed;
        int state;
        double travel;
        double until;
        double v;
        double x;
        double y;
        double mergeT = -99.0d;
        double releaseT = -99.0d;
        double impactT = -99.0d;

        Drop(double d, double d2, double d3, boolean z, double d4, double d5) {
            this.x = d;
            this.y = d2;
            this.r = d3;
            this.v = d3 * d3 * d3;
            this.shownV = this.v;
            this.moving = z;
            this.state = z ? 1 : 0;
            this.phase = d4;
            this.born = d5;
        }
    }

    static final class Bead {
        final double born;
        final double dx;
        final double dy;
        final double radius;
        final double x;
        final double y;

        Bead(double d, double d2, double d3, double d4, double d5, double d6) {
            this.x = d;
            this.y = d2;
            this.dx = d3;
            this.dy = d4;
            this.radius = d5;
            this.born = d6;
        }

        double progress(double d) {
            double clamp = 1.0d - RainSimulation.clamp((d - this.born) / RainSimulation.SPLASH_SETTLE, 0.0d, 1.0d);
            return 1.0d - (clamp * clamp);
        }
    }

    private void splash(Drop drop) {
        double pow;
        double d = 2.0d;
        double d2 = drop.r * 2.0d;
        int clamp = (int) clamp(Math.round((0.35d * d2) + 26.0d), 32.0d, 44.0d);
        int size = (this.beads.size() + clamp) - 210;
        int i = 0;
        if (size > 0) {
            this.beads.subList(0, size).clear();
        }
        while (i < clamp) {
            double nextDouble = (((i + this.beadRandom.nextDouble()) * d) * 3.141592653589793d) / clamp;
            double nextDouble2 = ((this.beadRandom.nextDouble() * 0.95d) + 0.54d) * d2;
            double clamp2 = clamp(drop.x + (Math.cos(nextDouble) * nextDouble2), 2.0d, 358.0d) - drop.x;
            double clamp3 = clamp(drop.y + (nextDouble2 * Math.sin(nextDouble)), 2.0d, this.H - 2) - drop.y;
            if (i == 0) {
                pow = 3.8d;
            } else if (i == 1) {
                pow = 3.1d;
            } else {
                pow = i == 2 ? 2.7d : (Math.pow(this.beadRandom.nextDouble(), 1.8d) * 1.74d) + 0.72d;
            }
            this.beads.add(new Bead(drop.x, drop.y, clamp2, clamp3, pow, this.time));
            i++;
            d = 2.0d;
        }
    }

    private void absorbBeads(Drop drop, double d) {
        double d2;
        double cbrt = Math.cbrt(drop.v);
        int size = this.beads.size() - 1;
        while (size >= 0) {
            Bead bead = this.beads.get(size);
            if (this.time - bead.born < SPLASH_SETTLE) {
                d2 = cbrt;
            } else {
                double d3 = bead.x + bead.dx;
                double d4 = bead.y + bead.dy;
                double d5 = drop.x - d3;
                double clamp = (clamp(d4, d, drop.y) - d4) / 1.12d;
                double d6 = bead.radius + cbrt;
                if ((d5 * d5) + (clamp * clamp) >= d6 * d6) {
                    d2 = cbrt;
                } else {
                    double d7 = bead.radius * bead.radius * bead.radius;
                    double d8 = drop.v;
                    drop.v += d7;
                    d2 = cbrt;
                    this.maxMergeError = Math.max(this.maxMergeError, Math.abs((drop.v - d8) - d7));
                    drop.mergeT = this.time;
                    drop.mx = d3;
                    drop.my = d4;
                    drop.mr = bead.radius;
                    this.beads.remove(size);
                    this.merges++;
                }
            }
            size--;
            cbrt = d2;
        }
    }

    public RainSimulation() {
        this(640);
    }

    public RainSimulation(int i) {
        this.beads = new ArrayList<>(MAX_BEADS);
        this.beadRandom = new Random(4184L);
        this.drops = new ArrayList<>();
        this.ownerTags = new int[256];
        this.ownerTravel = new double[256];
        this.target = 4;
        this.rng = new Random(6711L);
        this.refillAt = 0.0d;
        this.impactAt = 0.0d;
        this.H = Math.max(180, Math.min(1200, i));
        int i2 = this.H * W;
        this.film = new float[i2];
        this.field = new float[i2];
        this.pixels = new byte[i2];
        this.filmAt = new float[i2];
        this.filmArc = new float[i2];
        this.filmRadius = new float[i2];
        this.filmOwner = new int[i2];
        reset(4);
    }

    private Drop create(double d, double d2, double d3, boolean z, double d4, double d5) {
        Drop drop = new Drop(d, d2, d3, z, d4, d5);
        int i = this.nextId + 1;
        this.nextId = i;
        drop.id = i;
        this.ownerTags[drop.id % 256] = drop.id;
        this.ownerTravel[drop.id % 256] = 0.0d;
        drop.until = this.time + 0.6d + (this.rng.nextDouble() * 2.8d);
        return drop;
    }

    public void reset(int i) {
        this.target = Math.max(2, Math.min(5, i));
        double d = 0.0d;
        this.time = 0.0d;
        this.merges = 0;
        this.impacts = 0;
        this.stops = 0;
        this.resumes = 0;
        this.maxMergeError = 0.0d;
        this.refillAt = 0.65d;
        this.impactAt = 0.85d;
        Arrays.fill(this.film, 0.0f);
        Arrays.fill(this.ownerTags, 0);
        this.drops.clear();
        this.nextId = 0;
        this.rng.setSeed(6711L);
        this.beads.clear();
        this.beadRandom.setSeed(4184L);
        int min = Math.min(105, Math.round(this.H * 0.14f));
        int i2 = 0;
        while (i2 < min) {
            this.beads.add(new Bead((this.beadRandom.nextDouble() * 354.0d) + 3.0d, (this.beadRandom.nextDouble() * (this.H - 2)) + 3.0d, 0.0d, 0.0d, (Math.pow(this.beadRandom.nextDouble(), 2.2d) * 2.4d) + 0.75d, -2.0d));
            i2++;
            d = 0.0d;
        }
        double[][] dArr = {new double[]{77.0d, 65.0d, 5.7d, 1.0d}, new double[]{222.0d, 115.0d, 5.2d, 0.0d}, new double[]{302.0d, 190.0d, 4.5d, 0.0d}, new double[]{80.0d, 188.0d, 3.8d, 0.0d}, new double[]{146.0d, 280.0d, 3.1d, 0.0d}, new double[]{225.0d, 290.0d, 3.8d, 0.0d}, new double[]{65.0d, 430.0d, 4.2d, 0.0d}, new double[]{284.0d, 443.0d, 3.4d, 0.0d}, new double[]{162.0d, 550.0d, 3.7d, 0.0d}};
        int i3 = 0;
        while (i3 < Math.min(this.target, 9)) {
            double d2 = dArr[i3][0];
            double d3 = (dArr[i3][1] * this.H) / 640.0d;
            double d4 = dArr[i3][2] * 2.1d;
            boolean z = dArr[i3][3] > d;
            int i4 = i3;
            Drop create = create(d2, d3, d4, z, i3 * 1.4d, -2.0d);
            create.until = i4 == 0 ? 2.4d : (this.rng.nextDouble() * 5.4d) + 0.8d;
            this.drops.add(create);
            i3 = i4 + 1;
            d = 0.0d;
        }
        while (this.drops.size() < this.target) {
            spawn(false);
        }
        this.impacts = 0;
    }

    public void setTarget(int i) {
        this.target = Math.max(2, Math.min(5, (i + 3) >> 2));
        while (this.drops.size() > this.target) {
            this.drops.remove(this.drops.size() - 1);
        }
        while (this.drops.size() < 2) {
            spawn(false);
        }
    }

    public void tap(double d, double d2) {
        if (this.drops.size() >= this.target) {
            this.drops.remove(this.drops.size() - 1);
        }
        Drop create = create(clamp(d, 20.0d, 340.0d), clamp(d2, 20.0d, this.H - 20), 10.5d, true, this.rng.nextDouble() * 6.0d, this.time);
        this.drops.add(create);
        splash(create);
        this.impacts++;
    }

    private void spawn(boolean z) {
        double d;
        double d2;
        double nextDouble = (this.rng.nextDouble() * 310.0d) + 25.0d;
        double nextDouble2 = (this.rng.nextDouble() * (this.H - 60)) + 25.0d;
        if (z && !this.drops.isEmpty() && this.rng.nextDouble() < 0.55d) {
            Drop drop = this.drops.get(this.rng.nextInt(this.drops.size()));
            d = clamp(drop.x + ((this.rng.nextDouble() - 0.5d) * 24.0d), 25.0d, 335.0d);
            d2 = clamp(drop.y + 40.0d + (this.rng.nextDouble() * 80.0d), 25.0d, this.H - 25);
        } else {
            d = nextDouble;
            d2 = nextDouble2;
        }
        this.drops.add(create(d, d2, ((Math.pow(this.rng.nextDouble(), 1.4d) * 3.5d) + 1.3d) * 2.1d, false, this.rng.nextDouble() * 6.0d, this.time));
        this.impacts++;
    }

    public void step(double d) {
        int r15;
        double d2;
        double clamp = clamp(d, 0.0d, 0.05d);
        long j = 0;
        if (clamp == 0.0d) {
            return;
        }
        this.time += clamp;
        float exp = (float) Math.exp((-clamp) / 3.2d);
        int i = 0;
        while (i < this.film.length) {
            long j2 = j;
            if (this.film[i] > 0.0f) {
                int i2 = this.filmOwner[i];
                int i3 = i2 % 256;
                double d3 = this.ownerTravel[i3] - this.filmArc[i];
                if (this.ownerTags[i3] != i2 || this.time - this.filmAt[i] > 6.0d || d3 > this.filmRadius[i] * 10.0d) {
                    this.film[i] = 0.0f;
                } else {
                    float[] fArr = this.film;
                    fArr[i] = fArr[i] * exp;
                }
            }
            i++;
            j = j2;
        }
        Iterator<Drop> it = this.drops.iterator();
        while (it.hasNext()) {
            int i4 = 2;
            Drop next = it.next();
            next.shownV += (next.v - next.shownV) * Math.min(1.0d, 9.0d * clamp);
            next.r = Math.cbrt(next.shownV);
            double cbrt = Math.cbrt(next.v) / 2.1d;
            boolean z = cbrt >= 4.8d || next.mergeT >= 0.0d;
            if (z || this.time >= next.until) {
                int i5 = next.state;
                if (!z) {
                    i4 = (i5 == 0 || this.rng.nextDouble() > 0.32d) ? 1 : 0;
                }
                next.state = i4;
                if (!z) {
                    next.until = this.time + 1.2d + (this.rng.nextDouble() * 3.0d);
                }
                if (i5 != 0 && next.state == 0) {
                    this.stops++;
                }
                if (i5 == 0 && next.state != 0) {
                    this.resumes++;
                    next.attachX = next.x;
                    next.attachY = next.y;
                    next.releaseT = this.time;
                }
            }
            next.moving = next.state != 0;
            next.speed += ((next.state == 0 ? 0.0d : Math.min(225.0d, ((next.state == 1 ? 30 : 110) * Math.pow(cbrt / 4.5d, 1.45d)) * ((Math.sin((this.time * ((Math.sin(next.phase) * 0.1d) + 0.63d)) + next.phase) * 0.2d) + 0.8d))) - next.speed) * Math.min(1.0d, (next.state == 0 ? 14 : 4) * clamp);
            if (next.speed < 0.05d) {
                d2 = 0.0d;
                next.speed = 0.0d;
            } else {
                d2 = 0.0d;
            }
            if (next.speed != d2) {
                double d4 = next.x;
                double d5 = next.y;
                double sin = (Math.sin((next.y * 0.024d) + next.phase) * 0.029d) + (Math.sin((next.y * 0.061d) - (next.phase * 0.7d)) * 0.015d);
                Iterator<Drop> it2 = this.drops.iterator();
                double d6 = 0.0d;
                while (it2.hasNext()) {
                    Drop drop = next;
                    Drop next2 = it2.next();
                    double d7 = d5;
                    double d8 = d4;
                    double d9 = next2.y - drop.y;
                    double d10 = sin;
                    double d11 = next2.x - drop.x;
                    if (next2 != drop && d9 > 0.0d && d9 < 80.0d && Math.abs(d11) < 38.0d) {
                        d6 += (d11 / 38.0d) * 0.2d * (1.0d - (d9 / 80.0d));
                    }
                    next = drop;
                    d5 = d7;
                    d4 = d8;
                    sin = d10;
                }
                next.x = clamp(next.x + ((sin + d6) * next.speed * clamp), 18.0d, 342.0d);
                next.y += next.speed * clamp;
                double hypot = Math.hypot(next.x - d4, next.y - d5);
                next.travel += hypot;
                this.ownerTravel[next.id % 256] = next.travel;
                next.shape += 0.013d * hypot;
                double d12 = d5;
                deposit(next, d4, d12, next.x, next.y, hypot);
                absorbBeads(next, d12);
            }
        }
        if (this.time < this.impactAt || this.drops.isEmpty()) {
            r15 = 1;
        } else {
            r15 = 1;
            Drop create = create((this.rng.nextDouble() * 290.0d) + 35.0d, (this.rng.nextDouble() * this.H * 0.6d) + 28.0d, (this.rng.nextDouble() * 4.2d) + 9.8d, true, this.rng.nextDouble() * 6.0d, this.time);
            if (this.drops.size() >= this.target) {
                for (int size = this.drops.size() - 1; size >= 0; size--) {
                    if (this.drops.get(size).y > this.H * 0.85d || this.drops.get(size).state == 0) {
                        this.drops.remove(size);
                        break;
                    }
                }
            }
            if (this.drops.size() < this.target) {
                this.drops.add(create);
                splash(create);
            } else {
                Drop drop2 = this.drops.get(this.rng.nextInt(this.drops.size()));
                drop2.impactT = this.time;
                splash(drop2);
            }
            this.impacts++;
            this.impactAt = this.time + 0.9d + (this.rng.nextDouble() * 1.6d);
        }
        int i6 = 0;
        while (i6 < this.drops.size()) {
            Drop drop3 = this.drops.get(i6);
            if (drop3.speed >= 0.1d) {
                for (int size2 = this.drops.size() - r15; size2 >= 0; size2--) {
                    if (i6 != size2) {
                        Drop drop4 = this.drops.get(size2);
                        double cbrt2 = Math.cbrt(drop3.v);
                        double cbrt3 = Math.cbrt(drop4.v);
                        double d13 = drop3.x - drop4.x;
                        double d14 = (drop3.y - drop4.y) / 1.08d;
                        double d15 = cbrt2 + cbrt3;
                        if ((d13 * d13) + (d14 * d14) < d15 * d15 * 0.9d) {
                            if (drop4.speed <= 0.1d || (drop4.v <= drop3.v && (drop4.v != drop3.v || size2 >= i6))) {
                                double d16 = drop3.v;
                                double d17 = drop4.v;
                                drop3.v += d17;
                                drop3.mergeT = this.time;
                                drop3.mx = drop4.x;
                                drop3.my = drop4.y;
                                drop3.mr = cbrt3;
                                drop3.state = 2;
                                drop3.moving = true;
                                drop3.until = this.time + 0.6d + (this.rng.nextDouble() * 0.8d);
                                drop3.impactT = this.time;
                                this.maxMergeError = Math.max(this.maxMergeError, Math.abs((drop3.v - d16) - d17));
                                this.drops.remove(size2);
                                if (size2 < i6) {
                                    i6--;
                                }
                                this.merges += r15;
                                this.refillAt = Math.max(this.refillAt, this.time + 1.8d);
                            }
                        }
                    }
                }
            }
            i6 += r15;
        }
        for (int size3 = this.drops.size() - r15; size3 >= 0; size3--) {
            if (this.drops.get(size3).y > this.H + 40) {
                this.drops.remove(size3);
                this.refillAt = Math.min(this.refillAt, this.time + 0.4d);
            }
        }
        while (true) {
            if (this.drops.size() < 2 || (this.time > this.refillAt && this.drops.size() < this.target)) {
                spawn(true);
                this.refillAt = this.time + 0.9d;
            } else {
                return;
            }
        }
    }

    void deposit(Drop drop, double d, double d2, double d3, double d4, double d5) {
        int i;
        double d6;
        double d7;
        Drop drop2 = drop;
        int max = Math.max(2, (int) Math.ceil(1.5d * d5));
        double d8 = d5 > 0.0d ? (d3 - d) / d5 : 0.0d;
        double d9 = d5 > 0.0d ? (d4 - d2) / d5 : 1.0d;
        int i2 = 0;
        while (i2 <= max) {
            double d10 = i2 / max;
            double d11 = d + ((d3 - d) * d10);
            double d12 = d2 + ((d4 - d2) * d10);
            double d13 = drop2.r * 0.9d;
            int ceil = (int) Math.ceil(d13 + 3.0d);
            int i3 = (int) d11;
            int max2 = Math.max(0, i3 - ceil);
            int min = Math.min(359, i3 + ceil);
            int i4 = max;
            double d14 = d12;
            int i5 = (int) d14;
            int max3 = Math.max(0, i5 - ceil);
            int min2 = Math.min(this.H - 1, i5 + ceil);
            while (max3 <= min2) {
                int i6 = max2;
                while (i6 <= min) {
                    int i7 = i2;
                    int i8 = min;
                    double d15 = i6 - d11;
                    double d16 = d11;
                    double d17 = max3 - d14;
                    int i9 = max3;
                    double d18 = (((-d9) * d15) + (d8 * d17)) / d13;
                    double d19 = ((d15 * d8) + (d17 * d9)) / 2.0d;
                    double d20 = (d18 * d18) + (d19 * d19);
                    if (d20 < 1.0d) {
                        i = i9;
                        int i10 = (i * W) + i6;
                        float pow = (float) (Math.pow(1.0d - d20, 0.85d) * 0.25d);
                        if (pow > this.film[i10] * 0.8f) {
                            this.film[i10] = Math.max(this.film[i10], pow);
                            this.filmAt[i10] = (float) this.time;
                            d6 = d14;
                            d7 = d8;
                            this.filmArc[i10] = (float) (drop.travel - ((1.0d - d10) * d5));
                            this.filmRadius[i10] = (float) drop.r;
                            this.filmOwner[i10] = drop.id;
                            i6++;
                            d14 = d6;
                            max3 = i;
                            i2 = i7;
                            min = i8;
                            d11 = d16;
                            d8 = d7;
                        } else {
                            d6 = d14;
                            d7 = d8;
                        }
                    } else {
                        i = i9;
                        d6 = d14;
                        d7 = d8;
                    }
                    i6++;
                    d14 = d6;
                    max3 = i;
                    i2 = i7;
                    min = i8;
                    d11 = d16;
                    d8 = d7;
                }
                max3++;
            }
            i2++;
            drop2 = drop;
            max = i4;
        }
    }

    void cap(double d, double d2, double d3, double d4, double d5, double d6) {
        double d7 = d3 * 1.3d;
        int max = Math.max(0, (int) (d - d7));
        int min = Math.min(359, (int) (d + d7));
        double d8 = d3 * d4;
        double d9 = 1.3d * d8;
        int min2 = Math.min(this.H - 1, (int) (d2 + d9));
        for (int max2 = Math.max(0, (int) (d2 - d9)); max2 <= min2; max2++) {
            for (int i = max; i <= min; i++) {
                double d10 = (i - d) / d3;
                double d11 = (max2 - d2) / d8;
                double atan2 = Math.atan2(d11, d10);
                double sin = (Math.sin((3.0d * atan2) + d5) * 0.012d) + 1.0d + (Math.cos((atan2 * 5.0d) - d5) * 0.008d);
                double d12 = ((d10 * d10) + (d11 * d11)) / (sin * sin);
                if (d12 < 1.0d) {
                    float pow = (float) (Math.pow(1.0d - d12, 0.62d) * d6);
                    int i2 = (max2 * W) + i;
                    float f = this.field[i2];
                    float max3 = Math.max(0.09f - Math.abs(f - pow), 0.0f) / 0.09f;
                    this.field[i2] = Math.min(1.0f, Math.max(f, pow) + (max3 * max3 * 0.09f * 0.25f));
                }
            }
        }
    }

    public byte[] raster() {
        double d;
        double d2;
        int i = 0;
        while (true) {
            d = 10.0d;
            d2 = 0.0d;
            if (i >= this.film.length) {
                break;
            }
            double clamp = this.filmRadius[i] > 0.0f ? clamp(1.0d - (Math.max(0.0d, this.ownerTravel[this.filmOwner[i] % 256] - this.filmArc[i]) / (this.filmRadius[i] * 10.0d)), 0.0d, 1.0d) : 0.0d;
            this.field[i] = (float) (this.film[i] * clamp * clamp * (3.0d - (clamp * 2.0d)));
            i++;
        }
        Iterator<Bead> it = this.beads.iterator();
        while (it.hasNext()) {
            Bead next = it.next();
            double progress = next.progress(this.time);
            cap(next.x + (next.dx * progress), next.y + (next.dy * progress), next.radius * ((progress * 0.35d) + 0.65d), 0.95d, 0.045d * next.x, 0.66d);
            d2 = 0.0d;
            d = 10.0d;
        }
        Iterator<Drop> it2 = this.drops.iterator();
        while (it2.hasNext()) {
            Drop next2 = it2.next();
            double d3 = this.time - next2.born;
            double d4 = this.time - next2.impactT;
            double sin = d3 < 0.6d ? Math.sin(31.0d * d3) * Math.exp((-d3) * 9.0d) * 0.085d : d2;
            if (d4 >= d2 && d4 < 0.5d) {
                sin += Math.sin(30.0d * d4) * Math.exp((-d4) * d) * 0.055d;
            }
            double min = (Math.min(0.24d, next2.speed / 570.0d) + 1.0d) - sin;
            double d5 = next2.r * ((sin * 0.55d) + 1.0d);
            if (d3 < 0.09d) {
                d5 *= (clamp(d3 / 0.09d, 0.0d, 1.0d) * 0.55d) + 0.45d;
            }
            double d6 = d5;
            cap(next2.x, next2.y, d6, min, next2.phase + next2.shape, 0.78d);
            double clamp2 = clamp(next2.speed / 115.0d, 0.0d, 1.0d);
            if (clamp2 > 0.05d) {
                cap(next2.x, next2.y - (0.53d * d6), d6 * 0.7d, 1.28d, next2.phase, clamp2 * 0.7d);
                cap(next2.x, next2.y - (0.95d * d6), 0.46d * d6, 1.62d, next2.phase, clamp2 * 0.52d);
            }
            double d7 = this.time - next2.releaseT;
            double hypot = Math.hypot(next2.x - next2.attachX, next2.y - next2.attachY);
            if (d7 >= 0.0d && d7 < 0.25d && hypot < next2.r * 1.2d) {
                double d8 = (1.0d - (d7 / 0.25d)) * 0.42d;
                cap(next2.attachX, next2.attachY - (next2.r * 0.15d), next2.r * ((0.3d * d8) + 0.4d), 1.0d, next2.phase, 0.48d * d8);
            }
            double d9 = (this.time - next2.mergeT) / 0.25d;
            if (d9 >= 0.0d && d9 < 1.0d) {
                for (int i2 = 0; i2 <= 5; i2++) {
                    double d10 = i2 / 5.0d;
                    double d11 = 1.0d - d10;
                    cap((next2.mx * d11) + (next2.x * d10), (next2.y * d10) + (next2.my * d11), next2.mr * (1.0d - (0.8d * d9)) * ((d10 * 0.25d) + 0.75d), 1.0d, next2.phase, (1.0d - d9) * 0.7d);
                }
            }
            d2 = 0.0d;
            d = 10.0d;
        }
        for (int i3 = 0; i3 < this.field.length; i3++) {
            this.pixels[i3] = (byte) Math.round(Math.min(1.0f, this.field[i3]) * 255.0f);
        }
        return this.pixels;
    }

    static double clamp(double d, double d2, double d3) {
        return Math.max(d2, Math.min(d3, d));
    }
}
