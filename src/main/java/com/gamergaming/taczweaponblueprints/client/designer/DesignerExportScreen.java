package com.gamergaming.taczweaponblueprints.client.designer;

import java.nio.file.*;
import java.util.*;
import com.gamergaming.taczweaponblueprints.client.designer.DesignerExportReview.Section;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.gamergaming.taczweaponblueprints.research.designer.*;
import com.gamergaming.taczweaponblueprints.research.designer.io.*;

/** Reviewed local export/import. It never targets a world directory or changes server settings. */
final class DesignerExportScreen extends Screen {
    private final ResearchDesignerWorkspaceScreen host;private final Screen parent;
    private DesignerExportReview review;
    private Section expanded;
    private String summary = "";
    private boolean copied, commandCopied;
    private String reviewedFilename="",reviewedDigest="";
    private ResearchDesignerExport.Prepared prepared;private Path output;private String filename="",error="";
    private List<String> lines=List.of();private int token,offset,x,w;private boolean busy,started,closed;
    private EditBox name;
    DesignerExportScreen(ResearchDesignerWorkspaceScreen host){super(Component.literal(DesignerText.tr("export.text_0")));this.host=host;parent=null;filename=host.editingSession().project().namespace().replace('.','-')+"-"+host.editingSession().project().digest().substring(0,8);}
    DesignerExportScreen(Screen parent){super(Component.literal(DesignerText.tr("export.text_1")));this.parent=parent;host=null;lines=List.of(DesignerText.tr("export.text_15"),DesignerText.tr("export.text_16"),DesignerText.tr("export.text_17"),DesignerText.tr("export.text_18"),DesignerText.tr("export.text_19"));}
    private boolean current(){return !closed&&(host!=null?host.isDetail(this):minecraft.screen==this);}
    private Path game(){return minecraft.gameDirectory.toPath();}
    private Button button(int px,int y,int width,String label,Runnable action){return addRenderableWidget(Button.builder(Component.literal(label),b->{if(!busy)try{action.run();}catch(RuntimeException e){error=Objects.toString(e.getMessage(),"Operation unavailable");}}).bounds(px,y,width,20).build());}
    private <T> void work(java.util.concurrent.Callable<T> call,java.util.function.Consumer<T> success){busy=true;error="";int request=++token;rebuildWidgets();DesignerClientWork.submit(call,result->{if(request!=token||!current())return;busy=false;try{success.accept(result);}catch(RuntimeException e){error=Objects.toString(e.getMessage(),"Operation failed");}if(current())rebuildWidgets();},e->{if(request!=token||!current())return;busy=false;error=Objects.toString(e.getMessage(),"Operation failed");rebuildWidgets();});}
    @Override protected void init(){x=Math.max(10,width/2-230);w=Math.min(460,width-20);
        if (output == null) {
            name=addRenderableWidget(new EditBox(font,x,48,w,20,Component.literal(host==null?DesignerText.tr("export.text_2"):DesignerText.tr("export.text_3"))));
            name.setMaxLength(host==null?132:64);
            name.setValue(filename);
            name.setResponder(v->filename=v);
            name.setEditable(!busy);
            name.setTooltip(Tooltip.create(name.getMessage()));
        } else {
            name=null;
            addRenderableWidget(new ReportRow(x,48,w,prepared.guide().profile()));
        }
        showPage();
        button(x,height-26,72,DesignerText.tr("export.text_6"),this::onClose);
        button(x+76,height-26,120,DesignerText.tr("export.text_7"),()->{Path directory=game();Path exported=output;work(()->exported!=null?exported:ResearchDesignerExport.localFolder(directory,host==null),p->Util.getPlatform().openFile(p.toFile()));});
        if(host==null){button(x,height-48,140,DesignerText.tr("export.text_8"),()->{String chosen=filename;Path directory=game();work(()->ResearchDesignerExport.reviewImport(directory,chosen),value->{reviewedFilename=chosen;reviewedDigest=value.bundleDigest();lines=List.of("Ready to import: "+value.checkpoint().project().title(),"Nodes: "+value.checkpoint().project().draft().nodes().size(),"Namespace: "+value.checkpoint().project().namespace(),"Captured context included: "+value.capture().isPresent(),"Creates a new local project. Stable content IDs are retained.","Current checkpoint is retained. Session Undo history is not shared.");offset=0;});});button(x+w-140,height-48,140,DesignerText.tr("export.text_9"),()->{if(!filename.equals(reviewedFilename))throw new IllegalStateException("Review this bundle before importing it");String chosen=filename,expected=reviewedDigest;Path directory=game();work(()->{var session=ResearchDesignerExport.importProject(directory,chosen,expected);return new ImportedSession(session,new ResearchDesignerCaptureStore(directory).load(session.project()));},value->minecraft.setScreen(new ResearchDesignerWorkspaceScreen(parent,value.session(),value.capture(),false)));});}

        else {
            button(x,height-48,Math.min(148,w-144),DesignerText.tr(copied?"export.copied":"export.copy"),()->{
                minecraft.keyboardHandler.setClipboard(prepared.guide().profile());
                copied=true;
                commandCopied=false;
                rebuildWidgets();
            }).active=prepared!=null&&!busy;
            if (output == null) {
                button(x+w-140,height-48,140,DesignerText.tr("export.text_10"),this::publish).active=prepared!=null&&!busy;
            } else {
                String command = prepared.guide().checkCommand();
                String label = prepared.guide().needsProfileList() ? "export.list" : "export.check";
                var check=button(x+w-140,height-48,140,DesignerText.tr(commandCopied?"export.check_done":label),()->{
                    minecraft.keyboardHandler.setClipboard(command);
                    commandCopied=true;
                    copied=false;
                    rebuildWidgets();
                });
                check.setTooltip(Tooltip.create(Component.literal(command)));
            }
        }
        if(!started && host!=null) {
            started=true;
            var checkpoint=host.editingSession().checkpoint();
            var capture=host.editingCapture();
            work(()->ResearchDesignerExport.prepare(checkpoint,capture),this::showReview);
        }
    }

    // Keep a step together across GUI scales. Only unusually long IDs can span more than a page.
    private void showPage() {
        if (output == null && review != null) {
            showSections();
            return;
        }
        int space=Math.max(22,height-154);
        if (output == null) {
            int perPage=space/22;
            int total=Math.max(1,(lines.size()+perPage-1)/perPage);
            offset=Math.min(offset,total-1);
            int first=offset*perPage;
            for (int i=first;i<Math.min(first+perPage,lines.size());i++)
                addRenderableWidget(new ReportRow(x,76+(i-first)*22,w,lines.get(i)));
            pagination(total);
            return;
        }
        var pages=new ArrayList<List<ReportRow>>();
        List<ReportRow> rows=new ArrayList<>();
        int used=0;
        for (String line : lines) {
            List<String> parts = font.getSplitter().splitLines(line,w-14,net.minecraft.network.chat.Style.EMPTY).stream()
                            .map(net.minecraft.network.chat.FormattedText::getString).toList();
            int capacity=1+(space-22)/(font.lineHeight+2);
            for (int start=0;start<parts.size();start+=capacity) {
                var chunk=parts.subList(start,Math.min(parts.size(),start+capacity));
                int rowHeight=20+(chunk.size()-1)*(font.lineHeight+2);
                if (used+rowHeight+2>space) {
                    pages.add(rows);
                    rows=new ArrayList<>();
                    used=0;
                }
                rows.add(new ReportRow(x,76+used,w,line,chunk,rowHeight));
                used+=rowHeight+2;
            }
        }
        pages.add(rows);
        offset=Math.max(0, Math.min(offset,pages.size()-1));
        pages.get(offset).forEach(this::addRenderableWidget);
        pagination(pages.size());
    }

    private void pagination(int total) {
        if (total>1) {
            button(x,height-70,72,DesignerText.tr("export.text_4"),()->{offset--;rebuildWidgets();}).active=offset>0&&!busy;
            button(x+76,height-70,72,DesignerText.tr("export.text_5"),()->{offset++;rebuildWidgets();}).active=offset+1<total&&!busy;
            button(x+152,height-70,70,(offset+1)+" / "+total,()->{}).active=false;
        }
    }

    private void publish() {
        var value=Objects.requireNonNull(prepared);
        if (!value.projectDigest().equals(host.editingSession().project().digest()))
            throw new IllegalStateException("Project changed. Reopen export review.");
        String chosen=filename;
        Path directory=game();
        work(()->ResearchDesignerExport.publish(directory,chosen,value),path->{
            output=path;
            var items=new ArrayList<String>();
            for (var step : value.guide().steps()) {
                items.add(Component.translatableWithFallback(step.key(),step.fallback(),step.profile(),step.tree()).getString());
            }
            items.add(DesignerText.tr("export.files"));
            items.add(DesignerText.tr("export.folder",path.getFileName().toString()));
            lines=List.copyOf(items);
            offset=0;
        });
    }

    private void showReview(ResearchDesignerExport.Prepared value) {
        var report = DesignerJson.parse(value.review(), DesignerArchive.MAX_ENTRY);
        var draft = host.editingSession().project().draft();
        int blueprints = draft.nodes().size();
        String count = draft.projects().isEmpty()
                ? DesignerText.tr(blueprints == 1 ? "export.entry" : "export.entries", blueprints)
                : DesignerText.tr("export.mixed", blueprints, draft.projects().size());
        summary = DesignerText.tr("export.summary", count);
        review = new DesignerExportReview(report);
        prepared = value;
    }

    private Button sectionButton(Section section, int y) {
        boolean open = expanded == section;
        String title = DesignerText.tr(section.key);
        var toggle = button(x, y, w, (open ? "− " : "+ ") + title, () -> {
            expanded = open ? null : section;
            offset = 0;
            rebuildWidgets();
            setFocused(sectionButtons.get(section));
        });
        toggle.active = !busy;
        toggle.setTooltip(Tooltip.create(Component.literal(DesignerText.tr(
                open ? "export.collapse" : "export.expand", title))));
        sectionButtons.put(section, toggle);
        return toggle;
    }

    private final Map<Section, Button> sectionButtons = new EnumMap<>(Section.class);

    private void showSections() {
        sectionButtons.clear();
        if (expanded == null) {
            addRenderableWidget(new ReportRow(x, 76, w, summary));
            addRenderableWidget(new ReportRow(x, 98, w, DesignerText.tr("export.profile", prepared.guide().profile())));
            int y = 120;
            for (var section : Section.values()) {
                sectionButton(section, y);
                y += 22;
            }
            return;
        }

        // Leave the collapse button in reach on every page, even for large captured packs.
        sectionButton(expanded, 76);
        var entries = review.lines(expanded);
        int perPage = Math.max(1, (height - 170) / 22);
        int pages = (entries.size() + perPage - 1) / perPage;
        offset = Math.max(0, Math.min(offset, pages - 1));
        int first = offset * perPage;
        for (int i = first; i < Math.min(first + perPage, entries.size()); i++) {
            addRenderableWidget(new ReportRow(x, 98 + (i - first) * 22, w, entries.get(i)));
        }
        pagination(pages);
    }

    /** Focusable evidence rows expose full text through keyboard narration and hover. */
    private final class ReportRow extends AbstractWidget {
        private final List<String> parts;
        ReportRow(int x,int y,int width,String text){this(x,y,width,text,List.of(text),20);}
        ReportRow(int x,int y,int width,String text,List<String> parts,int height){
            super(x,y,width,height,Component.literal(text));
            this.parts=parts;
            if (parts.size()==1 && font.width(text)>width-12) setTooltip(Tooltip.create(getMessage()));
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float delta){
            g.fill(getX(),getY(),getX()+width,getY()+height,isHoveredOrFocused()?0xFF253D4D:0xFF172B39);
            int y=getY()+6;
            for (String line : parts) {
                String visible=font.width(line)>width-12 ? font.plainSubstrByWidth(line,width-12-font.width("…"))+"…" : line;
                g.drawString(font,visible,getX()+6,y,getY()==48 ? 0x70D8CD : 0xCDD9E0,false);
                y+=font.lineHeight+2;
            }
        }
        @Override protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output){output.add(net.minecraft.client.gui.narration.NarratedElementType.TITLE,getMessage());}
    }
    private record ImportedSession(ResearchDesignerSession session,Optional<ResearchDesignerCapture> capture){}
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 256 && output == null && expanded != null && !busy) {
            Section previous = expanded;
            expanded = null;
            offset = 0;
            rebuildWidgets();
            setFocused(sectionButtons.get(previous));
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void tick(){}
    @Override public void onClose(){closed=true;token++;if(host!=null)host.closeDetail();else minecraft.setScreen(parent);}
    @Override public void removed(){closed=true;token++;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float delta){g.fill(0,0,width,height,0xFF101C27);g.drawString(font,font.plainSubstrByWidth(getTitle().getString(),w),x,12,0x70D8CD,false);g.drawString(font,font.plainSubstrByWidth(busy?DesignerText.tr("export.text_12"):output!=null?DesignerText.tr("export.required"):host==null?DesignerText.tr("export.text_13"):DesignerText.tr("export.text_21"),w),x,30,0x9BACB9,false);}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){super.render(g,mx,my,delta);if(!error.isEmpty()){g.drawString(font,font.plainSubstrByWidth(error,w-200),x+200,height-20,0xFFCA88,false);if(my>height-38)g.renderTooltip(font,font.split(Component.literal(error),w-12),mx,my);}}
}
