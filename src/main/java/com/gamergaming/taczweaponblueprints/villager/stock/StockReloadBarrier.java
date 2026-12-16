package com.gamergaming.taczweaponblueprints.villager.stock;

import java.util.HashSet;
import java.util.Set;

/** Tracks complete reload attempts; an older completion cannot release a newer attempt. */
public final class StockReloadBarrier {
    private final Set<Long> active=new HashSet<>();
    private long generation;
    private boolean pending,failed,ready,retained;
    public enum Outcome { CURRENT, RELOADING, RETAINED, FAILED }
    public synchronized Outcome outcome() {
        if (!active.isEmpty()) return Outcome.RELOADING;
        if (failed) return Outcome.FAILED;
        return retained ? Outcome.RETAINED : Outcome.CURRENT;
    }
    public synchronized long begin() {
        // Failure belongs to one overlapping group. An independent reload can
        // replace even an unrecoverable snapshot, but stays pending until settle.
        if (active.isEmpty()) failed = false;
        long id = ++generation;
        active.add(id);
        pending = true;
        ready = false;
        return id;
    }
    public enum Completion { IGNORED, WAITING, COMMIT, RECOVER }
    /** Only the last successful completion may replace the committed snapshots. */
    public synchronized Completion finish(long id,boolean failure){
        if(!active.remove(id))return Completion.IGNORED;
        failed|=failure;
        if(!active.isEmpty())return Completion.WAITING;
        ready=!failed;
        if (ready) retained=false;
        return failed?Completion.RECOVER:Completion.COMMIT;
    }
    public synchronized long generation(){return generation;}
    public synchronized boolean pending(){return pending;}
    public synchronized void recovered(long id){
        if(failed && id == generation && active.isEmpty()){failed=false;ready=true;retained=true;}
    }
    public synchronized void initialized(){if(active.isEmpty()&&!failed)ready=true;}
    public synchronized void settle(){if(ready&&active.isEmpty()){pending=false;ready=false;}}
    public synchronized void reset(boolean loading){generation++;active.clear();pending=loading;failed=false;ready=false;retained=false;}
}
