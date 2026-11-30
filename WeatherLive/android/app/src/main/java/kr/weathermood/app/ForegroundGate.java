package kr.weathermood.app;

import java.util.HashSet;
import java.util.Set;

/* loaded from: classes.dex */
public final class ForegroundGate {
    private boolean sleeping;
    private boolean wakeConfirmed;
    private final Set<String> homePackages = new HashSet();
    private String activePackage = "";
    private String activeClass = "";
    private String pausedHome = "";
    private String sleepHome = "";
    private long lastStamp = -1;
    private long homeSince = Long.MAX_VALUE;
    private long pausedAt = -1;
    private long wakeAt = -1;
    private long firstWakeQuery = -1;
    private long sleepAt = -1;
    private int lastType = -1;
    private String lastPkg = "";
    private String lastCls = "";

    public synchronized void setHomePackages(Set<String> set) {
        this.homePackages.clear();
        this.homePackages.addAll(set);
        if (!this.homePackages.contains(this.activePackage)) {
            clearActive();
        }
        if (!this.homePackages.contains(this.sleepHome)) {
            this.sleepHome = "";
        }
        if (!this.homePackages.contains(this.pausedHome)) {
            this.pausedHome = "";
        }
    }

    private void clearActive() {
        this.activePackage = "";
        this.activeClass = "";
        this.homeSince = Long.MAX_VALUE;
    }

    public synchronized void clear() {
        clearActive();
        this.sleepHome = "";
        this.pausedHome = "";
        this.sleepAt = -1L;
        this.firstWakeQuery = -1L;
        this.wakeAt = -1L;
        this.lastStamp = -1L;
        this.pausedAt = -1L;
        this.wakeConfirmed = false;
        this.sleeping = false;
        this.lastType = -1;
        this.lastCls = "";
        this.lastPkg = "";
    }

    public synchronized void screenOff(long j) {
        if (!this.sleeping) {
            this.sleepAt = j;
            this.sleepHome = this.homePackages.contains(this.activePackage) ? this.activePackage : (!this.homePackages.contains(this.pausedHome) || j < this.pausedAt || j - this.pausedAt > 1500) ? (this.wakeConfirmed && this.homePackages.contains(this.sleepHome)) ? this.sleepHome : "" : this.pausedHome;
        }
        this.sleeping = true;
        this.wakeConfirmed = false;
        this.firstWakeQuery = -1L;
        this.wakeAt = -1L;
        clearActive();
    }

    public synchronized void screenOn(long j) {
        if (this.sleeping) {
            if (this.sleepAt < 0 || j < this.sleepAt || j - this.sleepAt > 86400000) {
                this.sleepHome = "";
            }
            this.sleeping = false;
            this.wakeAt = j;
            this.firstWakeQuery = -1L;
            this.wakeConfirmed = false;
        }
    }

    public synchronized void queryConfirmed(long j) {
        if (!this.sleeping && this.wakeAt >= 0 && j >= this.wakeAt) {
            if (this.firstWakeQuery < 0) {
                this.firstWakeQuery = j;
            }
            if (j - this.firstWakeQuery >= 350) {
                this.wakeConfirmed = true;
            }
        }
    }

    public synchronized boolean confirmingWake(long j) {
        if (!this.sleeping && !this.sleepHome.isEmpty() && !this.wakeConfirmed && this.wakeAt >= 0 && j >= this.wakeAt) {
            if (j - this.wakeAt < FrostPolicy.GROWTH_MS) {
                return true;
            }
        }
        return false;
    }

    public synchronized void queryFailed() {
        clearActive();
        this.pausedHome = "";
        this.pausedAt = -1L;
        this.firstWakeQuery = -1L;
        this.wakeConfirmed = false;
    }

    public synchronized void event(int i, String str, String str2, long j) {
        if (str == null || j < this.lastStamp) {
            return;
        }
        String cls = str2 == null ? "" : str2;
        if (j == this.lastStamp && i == this.lastType && str.equals(this.lastPkg) && cls.equals(this.lastCls)) {
            return;
        }
        boolean tracked = i == 1 || i == 2 || i == 23;
        if (tracked) {
            this.lastType = i;
            this.lastPkg = str;
            this.lastCls = cls;
        }
        if (i == 1) {
            boolean same = this.activePackage.equals(str) && this.activeClass.equals(cls);
            this.activePackage = str;
            this.activeClass = cls;
            this.lastStamp = j;
            this.pausedHome = "";
            this.pausedAt = -1L;
            if (!this.homePackages.contains(str)) {
                this.homeSince = Long.MAX_VALUE;
            } else if (!same) {
                this.homeSince = j;
            }
            this.sleepHome = "";
        } else if (i == 2 || i == 23) {
            if (this.activePackage.equals(str) && (str2 == null || str2.equals(this.activeClass))) {
                if (this.homePackages.contains(str)) {
                    this.pausedHome = str;
                    this.pausedAt = j;
                }
                clearActive();
                this.lastStamp = j;
            }
            if (!this.sleeping && this.wakeAt >= 0 && j >= this.wakeAt && this.homePackages.contains(str)) {
                this.sleepHome = "";
            }
        }
        if (tracked) {
            this.lastStamp = j;
        }
    }

    public synchronized boolean visible(long j, boolean z, boolean z2, boolean z3) {
        boolean z4;
        if (z3 && z && !z2) {
            if (!this.sleeping) {
                boolean z5 = this.homePackages.contains(this.activePackage) && j >= this.homeSince && j - this.homeSince >= 350;
                if (this.activePackage.isEmpty() && this.homePackages.contains(this.sleepHome) && this.wakeConfirmed && this.wakeAt >= 0) {
                    if (j - this.wakeAt >= 350) {
                        z4 = true;
                        return !z5 || z4;
                    }
                }
                z4 = false;
                if (z5) {
                }
            }
        }
        return false;
    }
}
