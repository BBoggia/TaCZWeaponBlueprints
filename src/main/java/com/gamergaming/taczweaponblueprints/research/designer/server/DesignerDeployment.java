package com.gamergaming.taczweaponblueprints.research.designer.server;

import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.network.*;
import com.gamergaming.taczweaponblueprints.research.designer.*;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import com.gamergaming.taczweaponblueprints.research.designer.io.DesignerWorldHistory;
import com.gamergaming.taczweaponblueprints.research.designer.io.DesignerWorldHistory.Version;
import com.gamergaming.taczweaponblueprints.resource.BlueprintDataManager;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import com.gamergaming.taczweaponblueprints.villager.stock.StockPublicationCoordinator;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.resources.ResourceLocation;

/** Server-thread ownership, with detached project parsing and compilation. */
public final class DesignerDeployment {
    private static final Map<UUID,Pending> pending=new HashMap<>();
    private static final Map<UUID,Long> starts=new HashMap<>();
    private static final BlueprintResearchDataManager manager=BlueprintResearchDataManager.INSTANCE;
    private static DesignerWorldHistory history;
    private static String head;
    private static Version active;
    private static BlueprintResearchSnapshot base, loading;
    private static final ThreadPoolExecutor workers=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2),task->{
                var thread=new Thread(task,"Research Designer");
                thread.setDaemon(true);
                return thread;
            });
    static {workers.allowCoreThreadTimeOut(true);}
    private static final class Pending {
        final UUID request,token=UUID.randomUUID();
        final long until=System.nanoTime()+120_000_000_000L;
        Upload upload;
        Plan plan;
        long revision;
        String head;
        boolean reset;
        ResearchDesignerCaptureService.Prepared prepared;
        Future<?> work;
        void cancel(){
            if(work!=null){work.cancel(true);workers.purge();}
        }
        Pending(UUID request){this.request=request;}
    }
    private record Plan(Version version,String restoreId,BlueprintResearchSnapshot snapshot,String summary) {}
    private DesignerDeployment(){}

    public static void start(MinecraftServer server) {
        stop();
        base=manager.snapshot();
        try {
            var store=new DesignerWorldHistory(server.getWorldPath(LevelResource.ROOT));
            String id=store.head();
            history=store; head=id;
            Version version=store.read(id);
            if(version.resources()!=null)manager.publishWorldTree(DesignerWorldTree.merge(base,version.resources()));
            active=version;
        } catch(Exception error) {
            if(manager.snapshot()!=base)manager.publishWorldTree(base);
            TaCZWeaponBlueprints.LOGGER.error("Cannot load Designer history. Using datapacks. Check storage or choose Restore tree → Use datapacks.",error);
        }
    }
    public static void stop(){
        pending.values().forEach(Pending::cancel);
        pending.clear();starts.clear();history=null;head=null;active=null;base=loading=null;
    }
    public static BlueprintResearchSnapshot reload(BlueprintResearchSnapshot raw) {
        if(history==null)return raw;
        loading=raw;
        return active==null || active.resources()==null?raw:DesignerWorldTree.merge(raw,active.resources());
    }
    public static void reloadFinished(boolean success) {
        if(success && loading!=null)base=loading;
        loading=null;
    }
    private static void cancel(UUID id) {
        var state=pending.remove(id);
        if(state!=null)state.cancel();
    }
    public static void logout(UUID id){cancel(id);starts.remove(id);}
    public static void tick(MinecraftServer server){
        pending.entrySet().removeIf(e->{
            var player=server.getPlayerList().getPlayer(e.getKey());
            if(player!=null && player.hasPermissions(2) && System.nanoTime()-e.getValue().until<0)return false;
            e.getValue().cancel();
            return true;
        });
    }
    private static void send(ServerPlayer player,Reply reply){NetworkHandler.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(()->player),new DesignerApplyReplyPacket(reply));}
    private static void fail(ServerPlayer player,UUID request,Throwable error){
        var msg=Objects.toString(error.getMessage(),"Review failed. Try again.");
        send(player,new Reply(request,Status.ERROR,request,msg.substring(0,Math.min(900,msg.length()))));
    }
    private static void ready(ServerPlayer player,boolean reset) {
        if(!player.hasPermissions(2))throw new IllegalStateException("Operator access required.");
        if(history==null || StockPublicationCoordinator.pending() ||
                !reset && ProgressionPolicyAccessService.acquire(ProgressionPolicyAccessService.Mode.CURRENT_ONLY).isEmpty())
            throw new IllegalStateException("Research is unavailable. Check the server log or retry after reload.");
    }
    public static void handle(ServerPlayer player,Request r) {
        var id=player.getUUID();
        var state=pending.get(id);
        try {
            if(r.action()==Action.CANCEL){
                if(state!=null&&state.request.equals(r.id()))cancel(id);
                return;
            }
            if(!player.hasPermissions(2))throw new IllegalStateException("Operator access required.");
            if(r.action()==Action.CONFIRM){
                if(state==null || !state.token.equals(r.id()) || state.plan==null || System.nanoTime()-state.until>=0)
                    throw new IllegalStateException("Review expired. Review again.");
                try {confirm(player,state);}
                catch(Exception error){cancel(id);throw error;}
                return;
            }
            if(r.offset()==0){
                ready(player,r.action()==Action.DATAPACKS);
                long now=System.nanoTime();
                if(pending.size()>=2 || state!=null || now-starts.getOrDefault(id,now-5000000000L)<3000000000L)
                    throw new IllegalStateException("Another review is in progress. Try again shortly.");
                starts.put(id,now);
                state=new Pending(r.id());
                state.reset=r.action()==Action.DATAPACKS;
                pending.put(id,state);
                if(r.action()==Action.UPLOAD)state.upload=new Upload(r);
            }
            if(state==null || state.work!=null || !state.request.equals(r.id()) || System.nanoTime()-state.until>=0)return;
            byte[] bytes=null;
            if(r.action()==Action.UPLOAD){
                if(state.upload==null)return;
                bytes=state.upload.accept(r);
                if(bytes==null)return;
                state.upload=null;
            }
            review(player,state,bytes);
        } catch(Exception error){
            if(state!=null && state.request.equals(r.id()))cancel(id);
            fail(player,r.id(),error);
        }
    }

    private static <T> void submit(ServerPlayer player,Pending state,UUID replyId,Callable<T> task,
                                   Completion<T> complete) {
        var server=player.server;
        var id=player.getUUID();
        try {
            state.work=workers.submit(()->{
                try {
                    var result=task.call();
                    if(Thread.currentThread().isInterrupted())return;
                    server.execute(()->{
                        if(pending.get(id)!=state)return;
                        try {
                            if(server.getPlayerList().getPlayer(id)!=player || System.nanoTime()-state.until>=0)
                                throw new IllegalStateException("Review expired. Try again.");
                            ready(player,state.reset);
                            if(state.revision!=manager.revision() || !state.head.equals(head))
                                throw new IllegalStateException("Research changed. Review again.");
                            complete.accept(result);
                        } catch(Exception error){pending.remove(id,state);fail(player,replyId,error);}
                    });
                } catch(Exception error){
                    server.execute(()->{if(pending.remove(id,state))fail(player,replyId,error);});
                }
            });
        } catch(RejectedExecutionException full){
            pending.remove(id,state);
            throw new IllegalStateException("Designer is busy. Try again shortly.");
        }
    }
    private interface Completion<T>{void accept(T value)throws Exception;}

    private static void review(ServerPlayer player,Pending state,byte[] bytes)throws Exception {
        ready(player,state.reset);
        var raw=base;
        var store=history;
        var before=head;
        var current=active;
        state.revision=manager.revision();
        state.head=before;
        if(state.reset){
            if(DesignerWorldHistory.BASE.equals(before))throw new IllegalStateException("Already using world datapacks.");
            state.plan=new Plan(store.read(DesignerWorldHistory.BASE),DesignerWorldHistory.BASE,raw,
                    "Return to installed datapacks?\nThis removes the Designer override for this world, including any inactive profile. "
                    +"Previous Designer versions will no longer be available from Restore tree. Learned blueprints stay saved.");
            send(player,new Reply(state.request,Status.REVIEW,state.token,state.plan.summary()));
            return;
        }
        if(current==null)throw new IllegalStateException("Saved tree unavailable. Choose Restore tree, then Use datapacks.");
        var prepared=ResearchDesignerCaptureService.prepare(player.server,state.request);
        state.prepared=prepared;
        submit(player,state,state.request,()->plan(raw,store,before,current,prepared.finish(),bytes),result->{
            if(result.snapshot()==null){
                pending.remove(player.getUUID(),state);
                send(player,new Reply(state.request,Status.DONE,state.token,result.summary()));
                return;
            }
            state.plan=result;
            send(player,new Reply(state.request,Status.REVIEW,state.token,result.summary()));
        });
    }

    static Plan plan(BlueprintResearchSnapshot raw,DesignerWorldHistory store,String before,Version current,
                     ResearchDesignerCapture capture,byte[] bytes)throws Exception {
        var context=new DesignerCapturedContext(capture);
        var profile=context.profile();
        if(current.resources()!=null && !current.resources().getAsJsonObject("research_profiles").has(profile.toString()))
            throw new IllegalStateException("Switch back to the previously edited profile before restoring or replacing it.");
        Version version;
        String restore=null;
        String warnings="", changes="";
        if(bytes==null){
            if(before.equals(DesignerWorldHistory.BASE))throw new IllegalStateException("No earlier Designer tree to restore.");
            restore=current.previous();
            version=store.read(restore);
            changes=version.resources()==null?"\nReturn control to installed datapacks.":current.restoreChanges();
        } else {
            var project=ResearchDesignerProject.open(bytes).editable().orElseThrow(()->new IllegalArgumentException("Unsupported project."));
            var origin=project.json().getAsJsonObject("origin");
            if(!origin.has("content_fingerprint") || !origin.get("content_fingerprint").getAsString().equals(capture.fingerprint()))
                throw new IllegalStateException("The tree or its settings changed. Copy the current tree and review your edits.");
            var result=ResearchDesignerCompiler.compile(project,context.catalog(),Optional.of(capture));
            var candidate=result.candidate().orElseThrow(()->new IllegalArgumentException(result.diagnostics().stream()
                    .filter(d->d.severity()==ResearchDesignerCompiler.Severity.ERROR)
                    .map(ResearchDesignerCompiler.Diagnostic::cause).findFirst().orElse("Fix project issues before applying.")));
            var baseline=ResearchDesignerConversion.createCustom(capture,project.namespace(),project.title()).project();
            changes=DesignerChanges.describe(baseline,project);
            if(changes.isEmpty())return new Plan(null,null,null,"No changes to apply.");
            var issues=result.diagnostics().stream().filter(d->d.severity()==ResearchDesignerCompiler.Severity.WARNING).toList();
            if(!issues.isEmpty())warnings="\nWarnings ("+issues.size()+") • "+issues.get(0).cause();
            version=new Version(before,project.title(),DesignerWorldTree.prepare(candidate,profile),
                    current.resources()==null?"":DesignerChanges.describe(project,baseline));
        }
        var snapshot=version.resources()==null?raw:DesignerWorldTree.merge(raw,version.resources());
        ResearchTechTreeCatalogValidator.validate(snapshot,context.catalog());
        var summary="Current • "+current.title()+"\n"+(bytes==null?"Restore ":"Apply ")+version.title()+"\nProfile • "+profile
                +changes+"\nResearch projects • "+count(context.source(),profile)+" → "+count(snapshot,profile)
                +"\nBlueprint rules • "+rules(context.source(),profile)+" → "+rules(snapshot,profile)
                +"\nAffects everyone in this world. Learned blueprints stay saved."+warnings;
        return new Plan(version,restore,snapshot,summary.substring(0,Math.min(950,summary.length())));
    }
    private static long count(BlueprintResearchSnapshot snapshot,ResourceLocation profile){
        return snapshot.definitions().projects().values().stream().filter(n->profile.equals(n.identity().profile())).count();
    }
    private static long rules(BlueprintResearchSnapshot snapshot,ResourceLocation profile){
        return snapshot.rules().values().stream().filter(n->profile.equals(n.profile())).count();
    }
    private static void publish(BlueprintResearchSnapshot snapshot){
        manager.publishWorldTree(snapshot);
        if(!BlueprintDataManager.SERVER.rebuildDerivedPublicationsFromRetainedCatalog() ||
                 ProgressionPolicyAccessService.acquire(ProgressionPolicyAccessService.Mode.CURRENT_ONLY).isEmpty())
            throw new IllegalStateException("The server could not validate the research rules. Check the server log.");
    }
    private static void confirm(ServerPlayer player,Pending state) {
        ready(player,state.reset);
        var server=player.server;
        var store=history;
        var plan=state.plan;
        state.plan=null; // Consume the confirmation token before scheduling any disk work.
        submit(player,state,state.token,()->{
            if(!store.head().equals(state.head))throw new IllegalStateException("World tree changed. Review again.");
            if(plan.restoreId()==null)return store.stage(plan.version());
            store.read(plan.restoreId());
            return plan.restoreId();
        },next->{
            pending.remove(player.getUUID(),state);
            if(!store.head().equals(state.head) || (!state.reset && !state.prepared.current(server)))
                throw new IllegalStateException("Research changed since review. Copy the current tree and try again.");
            if(active==null && state.reset){
                store.activateVerified(state.head,next);
                head=next;
                active=plan.version();
                send(player,new Reply(state.request,Status.DONE,state.token,"Using installed datapacks."));
                return;
            }
            commit(server,plan,next);
            refresh(player,state);
        });
    }

    private static void commit(MinecraftServer server,Plan plan,String next)throws Exception {
        var prior=manager.snapshot();
        try {
            publish(plan.snapshot());
            StockPublicationCoordinator.designerChanged(server);
            history.activateVerified(head,next);
        } catch(Exception failure){
            try {
                publish(prior);
                StockPublicationCoordinator.designerChanged(server);
            } catch(Exception rollback){
                TaCZWeaponBlueprints.LOGGER.error("Designer rollback failed. Restart to load the previous tree.",rollback);
                throw new IllegalStateException("Rollback failed. Restart the server to recover the previous tree.");
            }
            throw failure;
        }
        head=next;active=plan.version();
    }

    private static void refresh(ServerPlayer player,Pending state) {
        var server=player.server;
        TaCZWeaponBlueprints.LOGGER.info("Research Designer: {} activated revision {}",player.getUUID(),head);
        boolean failed=false;
        for(var online:server.getPlayerList().getPlayers()){
            try {
                if(online.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu ||
                        online.containerMenu instanceof com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu ||
                        online.containerMenu instanceof com.gamergaming.taczweaponblueprints.menu.BlueprintRecyclerMenu)
                    online.closeContainer();
                // Designer retains the item catalog. Refresh recipes and all research data only.
                NetworkHandler.syncPlayerRecipeData(online);
                com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService.syncHelp(online);
            }catch(RuntimeException e){
                failed=true;
                TaCZWeaponBlueprints.LOGGER.error("Could not synchronize applied tree for {}",online.getUUID(),e);
            }
        }
        send(player,new Reply(state.request,Status.DONE,state.token,failed
                ?"Tree changed. Some players must reconnect to refresh."
                :"Tree updated. Copy the current tree before making further changes."));
    }
}
