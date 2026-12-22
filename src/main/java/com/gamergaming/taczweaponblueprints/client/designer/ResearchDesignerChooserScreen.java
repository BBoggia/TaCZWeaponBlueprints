package com.gamergaming.taczweaponblueprints.client.designer;

import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static com.gamergaming.taczweaponblueprints.client.designer.DesignerText.tr;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.gamergaming.taczweaponblueprints.research.designer.*;
import com.gamergaming.taczweaponblueprints.research.designer.io.*;

/** Local project browser. A server capture is a template, never a live editor. */
public final class ResearchDesignerChooserScreen extends Screen {
    private enum Page { LIST, RENAME, DUPLICATE, DELETE, RESUME }
    private record Entry(UUID id, String title, String fingerprint, String source, int count, long modified,
                         boolean draft, boolean editable, Optional<String> saved, Optional<String> backup) {}
    private final Screen parent;
    private Page page = Page.LIST;
    private List<Entry> entries = List.of();
    private Entry selected;
    private EditBox namespace, titleBox, name;
    private int offset;
    private boolean busy, capturing, emptyCapture, needsRefresh = true;
    private String status = "";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    public ResearchDesignerChooserScreen(Screen parent) {
        super(Component.translatable("gui.taczweaponblueprints.designer.open"));
        this.parent = parent;
    }
    private String sourceKey(){
        var local=minecraft.getSingleplayerServer();
        var remote=minecraft.getCurrentServer();
        String value=local!=null?"world:"+local.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize()
                :remote!=null?"server:"+remote.ip.strip().toLowerCase(Locale.ROOT):null;
        return value==null?"":DesignerJson.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private Path game() { return minecraft.gameDirectory.toPath(); }
    private void show(Page next) {
        page = next;
        name = null;
        rebuildWidgets();
    }
    private EditBox field(int x, int y, int w, String label, String value, int limit) {
        var box = addRenderableWidget(new EditBox(font,x,y,w,20,Component.literal(tr(label))));
        box.setMaxLength(limit);
        box.setValue(value);
        return box;
    }
    private Button button(int x,int y,int w,String text,Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text),b -> {
            if (!busy && !capturing) action.run();
        }).bounds(x,y,w,20).build());
    }
    @Override protected void init() {
        int w = Math.min(420,width-16), x = (width-w)/2;
        if (needsRefresh) selected=null;
        if (page != Page.LIST) {
            int y = height/2;
            if (page == Page.RENAME || page == Page.DUPLICATE) {
                String initial = page == Page.RENAME ? selected.title : unique(selected.title);
                name = field(x,y-8,w,"title_field",name == null ? initial : name.getValue(),80);
                setInitialFocus(name);
                button(x,y+22,w/2-2,tr(action()),this::manage);
            } else if (page == Page.DELETE) {
                button(x,y+22,w/2-2,tr(action()),this::manage);
            } else {
                button(x,y+22,w/2-2,tr("library.resume"),this::open);
                button(x+w/2+2,y+22,w/2-2,tr("library.new_copy"),()->create(true));
            }
            button(page == Page.RESUME ? x+w/4 : x+w/2+2,y+(page == Page.RESUME ? 46 : 22),
                    w/2-2,tr("library.cancel"),()->show(Page.LIST));
            return;
        }
        namespace = field(x,36,w/2-2,"namespace_field",namespace==null?"custom_research":namespace.getValue(),48);
        titleBox = field(x+w/2+2,36,w/2-2,"title_field",titleBox==null?"":titleBox.getValue(),80);
        titleBox.setHint(Component.literal(tr("library.auto")));
        boolean operator = minecraft.player!=null && minecraft.player.hasPermissions(2);
        for (int i=0;i<2;i++) {
            boolean empty = i==1;
            var b = button(x+i*(w/2+2),60,w/2-2,tr(empty?"build.empty_server":"build.customize_server"),()->{
                emptyCapture=empty;
                ClientDesignerCapture.request();
                capturing=true;
                status=tr("requesting");
            });
            b.active=operator;
            String hint = minecraft.player == null ? "build.join_hint"
                    : !operator ? "build.operator_hint"
                    : empty ? "build.create_hint" : "build.edit_hint";
            b.setTooltip(Tooltip.create(Component.literal(tr(hint))));
        }
        if(operator)button(x+w-84,1,84,tr("apply.restore"),()->minecraft.setScreen(new DesignerApplyScreen(null,this)));
        int rows=Math.max(1,(height-166)/22);
        offset=Math.min(offset,Math.max(0,entries.size()-1)/rows*rows);
        for (int i=0; i<rows && offset+i<entries.size(); i++) {
            var e=entries.get(offset+i);
            String suffix=e.draft ? tr("recovery_suffix") : "";
            String details=e.count<0 ? "" : tr("library.details",e.count,DATE.format(Instant.ofEpochMilli(e.modified)));
            if (font.width(suffix+details)>w-136) details="  ·  "+DATE.format(Instant.ofEpochMilli(e.modified));
            String prefix=e==selected ? "> " : "";
            String label=prefix+font.plainSubstrByWidth(e.title,Math.max(1,w-20-font.width(prefix+suffix+details)))+suffix+details;
            var row=button(x,98+i*22,w,label,()->{selected=e;rebuildWidgets();});
            row.setTooltip(Tooltip.create(Component.literal(e.title+suffix+details+"\n"+e.id.toString().substring(0,8))));
        }
        boolean edit=selected!=null && selected.editable;
        int cell=w/4, y=height-66;
        button(x,y,cell-2,tr(edit&&selected.draft?"library.resume":"library.open"),this::open).active=edit;
        var rename=button(x+cell,y,cell-2,tr("library.rename"),()->show(Page.RENAME));
        rename.active=edit&&!selected.draft;
        if(edit && selected.draft) rename.setTooltip(Tooltip.create(Component.literal(tr("library.rename_hint"))));
        button(x+2*cell,y,cell-2,tr("library.duplicate"),()->show(Page.DUPLICATE)).active=edit;
        button(x+3*cell,y,w-3*cell,tr("library.delete"),()->show(Page.DELETE)).active=edit;
        button(x,y+24,56,tr("back"),this::onClose);
        button(x+60,y+24,66,tr("build.blank_button"),()->create(false)).setTooltip(Tooltip.create(Component.literal(tr("build.blank_offline"))));
        button(x+130,y+24,Math.min(110,w-196),tr("export.import_project"),()->minecraft.setScreen(new DesignerExportScreen(this)));
        button(x+w-60,y+24,28,"<",()->{offset=Math.max(0,offset-rows);selected=null;rebuildWidgets();}).active=offset>0;
        button(x+w-28,y+24,28,">",()->{offset+=rows;selected=null;rebuildWidgets();}).active=offset+rows<entries.size();
        if(needsRefresh&&!busy) refresh();
    }

    private String action() { return "library."+page.name().toLowerCase(Locale.ROOT); }
    private void refresh() {
        needsRefresh=false;
        selected=null;
        busy=true;
        status=tr("loading");
        Path game=game();
        DesignerClientWork.submit(()->{
            var store=new ResearchDesignerProjectStore(game);
            var captures=new ResearchDesignerCaptureStore(game);
            var root=game.resolve("taczweaponblueprints/designer/projects");
            var result=new ArrayList<Entry>();
            try(var paths=Files.list(root)) {
                for(var path:paths.filter(p->Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                    UUID id;
                    try{id=UUID.fromString(path.getFileName().toString());}catch(IllegalArgumentException invalid){continue;}
                    if (!id.toString().equals(path.getFileName().toString())) continue;
                    try {
                        var loaded=store.load(id);
                        var project=loaded.session(loaded.hasDraft()).project();
                        var origin=project.json().getAsJsonObject("origin");
                        var fp=origin.has("content_fingerprint")?origin.get("content_fingerprint").getAsString():"";
                        var file=path.resolve(loaded.hasDraft()?"recovery.json":"project.json");
                        var modified=Files.getLastModifiedTime(Files.exists(file,LinkOption.NOFOLLOW_LINKS)?file:path,LinkOption.NOFOLLOW_LINKS).toMillis();
                        result.add(new Entry(id,project.title(),fp,captures.source(origin),project.draft().nodes().size(),modified,
                                loaded.hasDraft(),!loaded.readOnly(),loaded.savedDigest(),loaded.recoveryDigest()));
                    } catch(Exception invalid) {
                        result.add(new Entry(id,tr("unreadable_prefix")+id.toString().substring(0,8),"","",-1,0,false,false,Optional.empty(),Optional.empty()));
                    }
                }
            }
            result.sort(Comparator.comparingLong(Entry::modified).reversed());
            return List.copyOf(result);
        },result->{
            busy=false; entries=result;
            status=tr("help_local");
            if(minecraft.screen==this)rebuildWidgets();
        },this::failed);
    }

    private String unique(String base) {
        Set<String> titles=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(var entry:entries) titles.add(entry.title);
        String value=shortTitle(base,80);
        String candidate=value;
        for(int i=2;titles.contains(candidate);i++) {
            var suffix=" ("+i+")";
            candidate=shortTitle(value,80-suffix.length())+suffix;
        }
        return candidate;
    }
    private static String shortTitle(String value, int limit) {
        int end=Math.min(value.length(),limit);
        if(end>0 && Character.isHighSurrogate(value.charAt(end-1)))end--;
        return value.substring(0,end).strip();
    }
    private void manage() {
        Entry target=selected;
        Path game=game();
        Page operation=page;
        String title=name==null?"":name.getValue().strip();
        if(operation!=Page.DELETE && (title.isEmpty() || entries.stream().anyMatch(e ->
                (operation!=Page.RENAME || e!=target) && e.title.equalsIgnoreCase(title)))) {
            status=tr("library.name_error");return;
        }
        busy=true;
        DesignerClientWork.submit(()->{
            var store=new ResearchDesignerProjectStore(game);
            var loaded=store.unchanged(target.id,target.saved,target.backup);
            var session=loaded.session(target.draft);
            if(operation==Page.DELETE) store.trash(session.checkpoint());
            else {
                session.execute("Rename",ResearchDesignerEdits.title(title));
                if(operation==Page.RENAME) store.save(session);
                else store.saveAs(session);
            }
            return true;
        },ignored->{busy=false;offset=0;needsRefresh=true;page=Page.LIST;if(minecraft.screen==this)rebuildWidgets();},this::failed);
    }
    private void create(boolean captured) {
        var source=captured?ClientDesignerCapture.captured():Optional.<ResearchDesignerCapture>empty();
        if(captured&&source.isEmpty()){status=tr("capture_unavailable");return;}
        String ns=namespace.getValue().trim();
        String base=titleBox.getValue().strip();
        if(base.isEmpty() && source.isPresent()) {
            String profile=source.get().json().get("profile_id").getAsString();
            String label=profile.substring(profile.indexOf(':')+1).replace('_',' ');
            String world=minecraft.getSingleplayerServer()!=null
                    ? minecraft.getSingleplayerServer().getWorldData().getLevelName()
                    : minecraft.getCurrentServer()!=null ? minecraft.getCurrentServer().name : "";
            // Keep connection addresses out of project metadata and exported bundles.
            if(minecraft.getCurrentServer()!=null && world.equals(minecraft.getCurrentServer().ip)) world="";
            world=world.replaceAll("\\p{Cntrl}","").strip();
            base=(world.isEmpty()?"":shortTitle(world,32)+" · ")+shortTitle(label,32)+" "+tr(emptyCapture?"library.blank":"library.copy");
        }
        if(base.isEmpty()) base=tr("default_title");
        String title=unique(base);
        busy=true;
        boolean startEmpty=captured&&emptyCapture;
        DesignerClientWork.submit(()->{
            var project=source.isPresent()?ResearchDesignerConversion.createCustom(source.get(),ns,title).project():ResearchDesignerProject.create(ns,title);
            if(startEmpty)project=ResearchDesignerStructure.reset(project).result();
            return new ResearchDesignerSession(project);
        },session->{
            busy=false;
            if(minecraft.screen==this){
                page=Page.LIST;
                var workspace=new ResearchDesignerWorkspaceScreen(this,session,source,false);
                if(source.isPresent())workspace.captureSource=sourceKey();
                minecraft.setScreen(workspace);
            }
        },this::failed);
    }
    private void open() {
        var target=selected;
        busy=true;
        Path game=game();
        DesignerClientWork.submit(()->new ResearchDesignerProjectStore(game)
                .unchanged(target.id,target.saved,target.backup).session(target.draft),session->{
            DesignerClientWork.submit(()->new ResearchDesignerCaptureStore(game).load(session.project()),capture->{
                busy=false;
                if(minecraft.screen==this){
                    page=Page.LIST;
                    minecraft.setScreen(new ResearchDesignerWorkspaceScreen(this,session,capture,target.draft));
                }
            },this::failed);
        },this::failed);
    }
    private void failed(Exception error) {
        busy=false;
        status=tr("library.failed",Objects.toString(error.getMessage(),error.getClass().getSimpleName()));
    }
    @Override public void tick() {
        super.tick();
        for(var child:children()) if(child instanceof EditBox box) box.tick();
        if(!capturing)return;
        var capture=ClientDesignerCapture.captured();
        if(capture.isPresent()){
            capturing=false;
            status=tr("help_local");
            String source=sourceKey();
            String fingerprint=capture.get().fingerprint();
            var match=entries.stream().filter(e->e.editable && !source.isEmpty()
                    && source.equals(e.source) && e.fingerprint.equals(fingerprint)).findFirst();
            if(!emptyCapture && match.isPresent()){
                selected=match.get();
                show(Page.RESUME);
            } else create(true);
        } else if(!ClientDesignerCapture.pending()){
            capturing=false;
            status=tr("capture_prefix")+ClientDesignerCapture.status().map(Enum::name).orElse(tr("cancelled"))+tr("capture_requirement");
        }
    }
    private void background(GuiGraphics g) {
        g.fill(0,0,width,height,0xFF0C141D);
        int w=Math.min(420,width-16), x=(width-w)/2;
        if(page==Page.LIST) {
            g.drawString(font,font.plainSubstrByWidth(getTitle().getString(),w-90),x,7,0xFFE4ECEF);
            g.drawString(font,tr("namespace"),x,24,0xFFA4BAC7);
            g.drawString(font,tr("title"),x+w/2+2,24,0xFFA4BAC7);
            g.drawString(font,tr("saved_projects"),x,86,0xFFE4ECEF);
            if(entries.isEmpty()&&!busy)g.drawCenteredString(font,tr("no_projects"),width/2,106,0xFFA4BAC7);
        } else {
            g.drawCenteredString(font,tr(action()),width/2,height/2-64,0xFFE4ECEF);
            String stamp=DATE.format(Instant.ofEpochMilli(selected.modified));
            String row=font.plainSubstrByWidth(selected.title,w-font.width(stamp)-20)+" · "+stamp;
            g.drawCenteredString(font,row,width/2,height/2-46,0xFFFFFFFF);
            if(page==Page.DELETE || page==Page.RESUME)
                g.drawWordWrap(font,Component.literal(tr(action()+"_hint")),x,height/2-24,w,0xFFA4BAC7);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        background(g);
        super.render(g,mx,my,partial);
        g.drawString(font,font.plainSubstrByWidth(status,width-16),8,height-14,0xFFA4BAC7);
        if(my>=height-18)g.renderTooltip(font,font.split(Component.literal(status),width-20),mx,my);
    }
    @Override public void removed(){needsRefresh=true;page=Page.LIST;ClientDesignerCapture.cancel();capturing=false;super.removed();}
    @Override public void onClose(){
        if(page!=Page.LIST&&!busy){status=tr("help_local");show(Page.LIST);return;}
        ClientDesignerCapture.cancel();
        minecraft.setScreen(parent instanceof ResearchDesignerWorkspaceScreen?null:parent);
    }
    @Override public boolean isPauseScreen(){return false;}
}
