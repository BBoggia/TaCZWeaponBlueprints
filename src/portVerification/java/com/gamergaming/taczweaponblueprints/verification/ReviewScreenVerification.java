package com.gamergaming.taczweaponblueprints.verification;

import com.gamergaming.taczweaponblueprints.client.designer.ResearchDesignerChooserScreen;
import com.gamergaming.taczweaponblueprints.client.designer.ResearchDesignerWorkspaceScreen;

import com.gamergaming.taczweaponblueprints.client.BlueprintJournalScreen;
import com.gamergaming.taczweaponblueprints.research.designer.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Real rendered screens and local exports in the isolated verification installation. */
@EventBusSubscriber(modid="wrb_core_verification",value=Dist.CLIENT)
public final class ReviewScreenVerification {
    private static final String[] NAMES = {"journal", "chooser", "build", "editing", "properties", "export", "import"};
    private static final List<String> checks = new ArrayList<>();
    private static int phase=-1, ticks, frames, backgrounds;
    private static String failure;
    private static boolean done, exported;
    private static Screen active;
    private static ResearchDesignerWorkspaceScreen workspace;
    private static boolean enabled(){return Boolean.getBoolean("wrb.verifyReviewFixes") && !done;}
    @SubscribeEvent public static void before(ScreenEvent.Render.Pre event){if(enabled() && event.getScreen()==active)backgrounds=0;}
    @SubscribeEvent public static void background(ScreenEvent.BackgroundRendered event){if(enabled() && phase>=0)backgrounds++;}
    @SubscribeEvent public static void after(ScreenEvent.Render.Post event){
        if(!enabled() || phase<0 || event.getScreen()!=active)return;
        frames++;
        int expected=phase==0?1:0;
        if(backgrounds!=expected)failure=NAMES[phase]+" default background count: "+backgrounds+", expected "+expected;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!enabled())return;
        var mc=Minecraft.getInstance();
        try {
            if(failure!=null)throw new IllegalStateException(failure);
            if(mc.getOverlay()!=null)return;
            if(phase<0){if(mc.screen instanceof TitleScreen && ++ticks>=30)open(mc,0);return;}
            if(mc.screen!=active)throw new IllegalStateException("Unexpected screen during "+NAMES[phase]);
            if(++ticks<40)return;
            if(frames<1)throw new IllegalStateException("No rendered frames for "+NAMES[phase]);
            if(phase==1){
                for(var label:List.of("Edit Current Tree","Create New Tree")){
                    if(active.children().stream().noneMatch(widget -> widget instanceof net.minecraft.client.gui.components.Button button
                            && button.getMessage().getString().equals(label) && !button.active && button.getTooltip()!=null))
                        throw new IllegalStateException("Missing offline Designer action or tooltip: "+label);
                }
                checks.add("Designer offers separate edit and create actions with offline guidance");
            }
            if(phase==2)verifyLibraryScrolling();
            if(phase==5){
                var editorField=ResearchDesignerWorkspaceScreen.class.getDeclaredField("editor");editorField.setAccessible(true);
                var editor=editorField.get(workspace);
                var busy=editor.getClass().getDeclaredField("busy");busy.setAccessible(true);
                if(busy.getBoolean(editor) && ticks<400)return;
                var prepared=editor.getClass().getDeclaredField("prepared");prepared.setAccessible(true);
                if(prepared.get(editor)==null)throw new IllegalStateException("Export screen failed to prepare captured project");
                var lines=editor.getClass().getDeclaredField("lines");lines.setAccessible(true);
                var detail = (Screen)editor;
                if (!exported) {
                    detail.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                            .map(net.minecraft.client.gui.components.Button.class::cast)
                            .filter(w -> w.active && w.getMessage().getString().equals("+ Compatibility details"))
                            .findFirst().orElseThrow().onPress();
                    if(detail.children().stream().noneMatch(widget -> widget instanceof net.minecraft.client.gui.components.AbstractWidget row
                            && row.getMessage().getString().equals("Minecraft 1.21.1 · Datapack format 48")))
                        throw new IllegalStateException("Export screen shows incorrect target version");
                    checks.add("export screen prepares captured server project and displays 1.21.1 format 48");
                    detail.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                            .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow()
                            .setValue("verification-" + UUID.randomUUID());
                    detail.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                            .map(net.minecraft.client.gui.components.Button.class::cast)
                            .filter(w -> w.getMessage().getString().equals("Export files")).findFirst().orElseThrow().onPress();
                    exported = true;
                    ticks = 0;
                    return;
                }
                var value = (com.gamergaming.taczweaponblueprints.research.designer.io.ResearchDesignerExport.Prepared)prepared.get(editor);
                var guide = value.guide();
                var widgets = detail.children().stream().filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
                        .map(net.minecraft.client.gui.components.AbstractWidget.class::cast).toList();
                if (!((List<?>)lines.get(editor)).containsAll(guide.steps().stream().map(s -> s.english()).toList())
                        || widgets.stream().noneMatch(w -> w.getMessage().getString().equals(guide.profile()))
                        || widgets.stream().noneMatch(w -> w.active && w.getMessage().getString().equals("Copy profile ID"))
                        || widgets.stream().noneMatch(w -> w.active && w.getMessage().getString().equals("Copy status command")))
                    throw new IllegalStateException("Export lost its checklist, profile or copy action");
                checks.add("completed export keeps the exact profile, copy actions and installation steps");
                detail.resize(mc, 320, 240);
                int pages = 0;
                do {
                    var compact = detail.children().stream().filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance)
                            .map(net.minecraft.client.gui.components.AbstractWidget.class::cast).toList();
                    if (++pages > 32 || compact.stream().anyMatch(w -> w.getX() < 0 || w.getY() < 0
                            || w.getX()+w.getWidth()>320 || w.getY()+w.getHeight()>240)
                            || compact.stream().noneMatch(w -> w.getMessage().getString().equals(guide.profile())))
                        throw new IllegalStateException("Bad compact export page");
                    var next = compact.stream().filter(w -> w.active && w.getMessage().getString().equals("Next")).findFirst();
                    if (next.isEmpty()) break;
                    ((net.minecraft.client.gui.components.Button)next.get()).onPress();
                } while (true);
                if (pages < 2) throw new IllegalStateException("Missing compact checklist pages");
                checks.add("compact export keeps the profile visible on all checklist pages");
            }
            if(phase==6){
                var lines=active.getClass().getDeclaredField("lines");lines.setAccessible(true);
                var first=((List<?>)lines.get(active)).getFirst();
                if(active.children().stream().noneMatch(widget -> widget instanceof net.minecraft.client.gui.components.AbstractWidget row
                        && row.getMessage().getString().equals(first)))
                    throw new IllegalStateException("Import instructions are absent on first open");
                checks.add("import instructions visible on first open without refresh");
            }
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(Path.of("review-"+NAMES[phase]+".png"));}
            checks.add(NAMES[phase]+" rendered with correct background count; screenshot saved");
            if(phase+1<NAMES.length)open(mc,phase+1);else finish(mc,null);
        }catch(Throwable error){finish(mc,error);}
    }
    private static void verifyLibraryScrolling() throws ReflectiveOperationException {
        var buildField=ResearchDesignerWorkspaceScreen.class.getDeclaredField("build");buildField.setAccessible(true);
        var build=buildField.get(workspace);
        var offset=build.getClass().getDeclaredField("libraryOffset");offset.setAccessible(true);
        if(!workspace.mouseScrolled(20,120,0,-1) || offset.getInt(build)!=3)
            throw new IllegalStateException("Designer library must scroll down three rows");
        for(double horizontal:new double[]{-1,0,1}) {
            if(workspace.mouseScrolled(20,120,horizontal,0) || offset.getInt(build)!=3)
                throw new IllegalStateException("Horizontal/zero input moved or consumed Designer library scroll");
        }
        if(!workspace.mouseScrolled(20,120,1,1) || offset.getInt(build)!=0)
            throw new IllegalStateException("Diagonal input must use vertical scroll direction");
        workspace.mouseScrolled(20,120,0,1);
        if(offset.getInt(build)!=0)throw new IllegalStateException("Designer library scrolled above its first row");
        checks.add("Designer library ignores horizontal/zero scroll and preserves vertical, diagonal and boundary behavior");
    }
    private static void open(Minecraft mc,int next) throws Exception {
        phase=next;ticks=0;frames=0;backgrounds=0;
        switch(phase){
            case 0 -> mc.setScreen(new BlueprintJournalScreen());
            case 1 -> mc.setScreen(new ResearchDesignerChooserScreen(new TitleScreen()));
            case 2 -> {
                var bundle=java.nio.file.Path.of(System.getProperty("wrb.reviewServerDirectory", mc.gameDirectory.toPath().toRealPath().getParent().resolve("verification-server").toString())).resolve("review-project.zip");
                var report=com.google.gson.JsonParser.parseString(Files.readString(bundle.resolveSibling("core-verification.json"))).getAsJsonObject();
                if(!report.get("passed").getAsBoolean() || !"review-regressions".equals(report.get("suite").getAsString()))
                    throw new IllegalStateException("Run the server review checks successfully before the client checks");
                var imported=com.gamergaming.taczweaponblueprints.research.designer.io.ResearchDesignerExport.readProject(Files.readAllBytes(bundle));
                workspace=new ResearchDesignerWorkspaceScreen(new TitleScreen(),new ResearchDesignerSession(
                        imported.checkpoint().project().copyAs(UUID.randomUUID())),imported.capture(),false);
                mc.setScreen(workspace);
            }
            case 3 -> openDetail("openEditing");
            case 4 -> openDetail("openProperties");
            case 5 -> openDetail("openExport");
            case 6 -> {
                var constructor=Class.forName("com.gamergaming.taczweaponblueprints.client.designer.DesignerExportScreen").getDeclaredConstructor(Screen.class);
                constructor.setAccessible(true);mc.setScreen((Screen)constructor.newInstance(new TitleScreen()));
            }
        }
        active=mc.screen;
    }
    private static void openDetail(String name) throws ReflectiveOperationException {
        var method=ResearchDesignerWorkspaceScreen.class.getDeclaredMethod(name);
        method.setAccessible(true);method.invoke(workspace);
    }
    private static void finish(Minecraft mc,Throwable error){
        done=true;
        try{
            var report=new com.google.gson.JsonObject();RuntimeIdentity.addTo(report);report.addProperty("passed",error==null);report.addProperty("suite","review-regressions");
            report.add("checks",new com.google.gson.Gson().toJsonTree(checks));
            if(error!=null){report.addProperty("error",error.toString());com.mojang.logging.LogUtils.getLogger().error("WRB_REVIEW CLIENT FAILURE",error);}
            Files.writeString(Path.of("core-verification.json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(Exception writeError){throw new IllegalStateException(writeError);}finally{mc.stop();}
    }
}
