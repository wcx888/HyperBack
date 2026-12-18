package dev.hyperback.gestures;

/** Tracks taps on a read-only pointer stream. Zero means no action is ready. */
final class PointerTap {
    private boolean active, valid, second, pending;
    private long downTime, firstUp;
    private long lastStart = -1;
    private long redirectUntil = -1;
    private boolean redirected;
    private int lastDevice;
    private int device, zone, tap, doubleTap, hold, firstZone, firstDevice, firstAction;
    private float x, y, firstX, firstY;

    int start(int device,long time,float x,float y,int zone,int tap,int doubleTap,int hold,
            long doubleTimeout,float doubleSlop) {
        lastDevice = device;
        lastStart = time;
        redirectUntil = -1;
        redirected = false;
        second = pending && firstDevice == device && firstZone == zone
                && time >= firstUp && time-firstUp <= doubleTimeout
                && Math.hypot(x-firstX,y-firstY) <= doubleSlop;
        int ready = second ? 0 : takePending();
        pending = false;
        active = valid = true;
        this.device = device;
        this.downTime = time;
        this.x = x;
        this.y = y;
        this.zone = zone;
        this.tap = tap;
        this.doubleTap = doubleTap;
        this.hold = hold;
        return ready;
    }

    boolean active() { return active; }
    boolean repeatsStart(int device,long time) { return lastDevice == device && time <= lastStart; }
    boolean resumeRedirect(int id,long time,float x,float y,long now) {
        if (id != device || time != downTime || now > redirectUntil || x != this.x || y != this.y) return false;
        redirectUntil = -1;
        redirected = active = true;
        return true;
    }
    boolean matches(int id,long time) { return active && device == id && downTime == time; }
    boolean hasPending() { return pending; }

    void move(float x,float y,float slop) {
        if (Math.hypot(x-this.x,y-this.y) > slop) valid = false;
    }

    int release(long time,long longPressTimeout) {
        active = false;
        if (!valid) return 0;
        if (time-downTime >= longPressTimeout) return hold;
        if (second) return doubleTap;
        if (doubleTap == 0) return tap;
        pending = true;
        firstUp = time;
        firstZone = zone;
        firstDevice = device;
        firstX = x;
        firstY = y;
        firstAction = tap;
        return 0;
    }

    int takePending() {
        if (!pending) return 0;
        pending = false;
        return firstAction;
    }

    void cancelForRedirect(long eventTime,long now) {
        redirectUntil = valid && !redirected && eventTime >= downTime && eventTime-downTime <= 40 ? now+100 : -1;
        active = false;
    }

    void cancel() { active = false; redirectUntil = -1; }
    void clear() { cancel(); pending = false; }
}
