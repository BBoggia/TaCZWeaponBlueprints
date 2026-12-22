package com.gamergaming.taczweaponblueprints.client.designer;

import com.gamergaming.taczweaponblueprints.network.*;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.UUID;
import static com.gamergaming.taczweaponblueprints.client.designer.DesignerText.tr;

/** One pinned draft, one server review, one explicit confirmation. */
public final class DesignerApplyScreen extends Screen {
    private final ResearchDesignerWorkspaceScreen host;
    private final Screen parent;
    private final UUID request=UUID.randomUUID();
    private UUID token;
    private byte[] bytes;
    private int offset;
    private boolean started,closed,committing,choosing;
    private long deadline;
    private String message=tr("apply.checking");
    private Status result;
    private int scroll;
    DesignerApplyScreen(ResearchDesignerWorkspaceScreen host,Screen parent) {
        super(Component.literal(tr(host==null?"apply.restore":label())));
        this.host=host;
        this.parent=parent;
    }
    static String label(){return Minecraft.getInstance().hasSingleplayerServer()?"apply.world":"apply.server";}
    static boolean allowed(){
        var mc=Minecraft.getInstance();
        return mc.player!=null && mc.player.hasPermissions(2) && mc.getConnection()!=null;
    }
    private static void send(Request value){NetworkHandler.INSTANCE.sendToServer(new DesignerApplyRequestPacket(value));}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        if(!started){
            started=true;
            deadline=System.nanoTime()+120_000_000_000L;
            if(!allowed())fail(tr("apply.permission"));
            else if(host==null){choosing=true;message=tr("apply.choose");}
            else if(!host.editingSession().pendingInputs().isEmpty())fail(tr("library.pending"));
            else bytes=host.editingSession().project().bytes();
        }
        int x=width/2;
        if(choosing){
            addRenderableWidget(Button.builder(Component.literal(tr("apply.previous")),b->startRestore(Action.RESTORE))
                    .bounds(x-136,height-68,132,20).build());
            addRenderableWidget(Button.builder(Component.literal(tr("apply.datapacks")),b->startRestore(Action.DATAPACKS))
                    .bounds(x+4,height-68,132,20).build());
        }
        if(result==Status.REVIEW){
            addRenderableWidget(Button.builder(Component.literal(tr("apply.confirm")),b->{
                if(!allowed()){fail(tr("apply.permission"));rebuildWidgets();return;}
                committing=true;
                result=null;
                scroll=0;
                message=tr("apply.applying");
                deadline=System.nanoTime()+120_000_000_000L;
                send(new Request(token,Action.CONFIRM));
                rebuildWidgets();
            }).bounds(x+4,height-36,132,20).build());
        }
        addRenderableWidget(Button.builder(Component.literal(tr(result==Status.REVIEW?"library.cancel":"back")),
                b->onClose()).bounds(result==Status.REVIEW?x-136:x-66,height-36,132,20).build()).active=!committing;
    }
    private void startRestore(Action action){
        choosing=false;
        if(!allowed())fail(tr("apply.permission"));
        else {
            deadline=System.nanoTime()+120_000_000_000L;
            message=tr("apply.checking");
            send(new Request(request,action));
        }
        rebuildWidgets();
    }
    private void fail(String text){message=text;bytes=null;committing=false;result=Status.ERROR;scroll=0;}
    @Override public void tick(){
        if(closed || choosing || result==Status.DONE || result==Status.ERROR)return;
        if(!allowed() || System.nanoTime()-deadline>=0){
            if(allowed()&&!committing)send(new Request(request,Action.CANCEL));
            fail(tr(committing?"apply.unknown":allowed()?"apply.expired":"apply.permission"));
            rebuildWidgets();return;
        }
        if(bytes!=null){
            for(int i=0;i<4 && offset<bytes.length;i++){
                int end=Math.min(bytes.length,offset+DesignerApply.CHUNK);
                send(new Request(request,Action.UPLOAD,offset,bytes.length,Arrays.copyOfRange(bytes,offset,end)));
                offset=end;
            }
            if(offset==bytes.length)bytes=null;
        }
    }
    public static void accept(Reply reply){
        var screen=Minecraft.getInstance().screen;
        var view=screen instanceof ResearchDesignerWorkspaceScreen workspace?workspace.applyScreen():screen;
        if(view instanceof DesignerApplyScreen dialog && !dialog.closed &&
                (dialog.request.equals(reply.id()) || reply.id().equals(dialog.token))){
            dialog.bytes=null;
            dialog.token=reply.token();
            dialog.result=reply.status();
            dialog.committing=false;
            dialog.message=reply.message();
            dialog.scroll=0;
            dialog.rebuildWidgets();
        }
    }
    @Override public void removed(){
        if(!closed && !choosing && !committing && result!=Status.DONE && allowed())send(new Request(request,Action.CANCEL));
        closed=true;
        super.removed();
    }
    @Override public void onClose(){
        if(committing)return;
        if(host!=null)host.closeDetail();else minecraft.setScreen(parent);
    }
    @Override public boolean mouseScrolled(double x,double y,double delta){
        scroll=Math.max(0,scroll-(int)Math.signum(delta)*2);
        return true;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        g.fill(0,0,width,height,0xFF0C141D);
        super.render(g,mx,my,dt);
        g.drawCenteredString(font,title,width/2,22,0xFFE4ECEF);
        int w=Math.min(400,width-36),x=(width-w)/2;
        g.fill(x-6,43,x+w+6,height-54,0xFF172633);
        var lines=font.split(Component.literal(message),w);
        int rows=Math.max(1,(height-108)/13);
        scroll=Math.min(scroll,Math.max(0,lines.size()-rows));
        for(int i=0;i<rows && i+scroll<lines.size();i++)
            g.drawString(font,lines.get(i+scroll),x,50+i*13,result==Status.ERROR?0xFFFFAD95:0xFFE4ECEF,false);
        if(lines.size()>rows)g.drawCenteredString(font,tr("apply.scroll"),width/2,height-51,0xFF9BBAC8);
    }
}
