package dev.anya.stellarmobs.client;

import dev.anya.stellarmobs.core.Trait;
import dev.anya.stellarmobs.network.HudSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

/** Exactly one server-selected focus; no per-entity boss bar stack. */
public final class StellarHud {
    private static HudSnapshot focus=new HudSnapshot();
    private static long received;
    private StellarHud() {}
    public static void update(HudSnapshot snapshot){focus=snapshot==null?new HudSnapshot():snapshot;received=System.nanoTime();}
    public static void clear(){focus=new HudSnapshot();received=0;}
    public static void render(GuiGraphics g) {
        Minecraft mc=Minecraft.getInstance();HudSnapshot s=focus;
        if(mc.level==null||mc.player==null||mc.options.hideGui||!StellarClient.settings().hud||s.entityId<0||System.nanoTime()-received>3_000_000_000L)return;
        if(s.traits==null||s.disabled==null)return;
        int w=Math.min(330,mc.getWindow().getGuiScaledWidth()-32),x=(mc.getWindow().getGuiScaledWidth()-w)/2,y=9;
        int accent=color(s.theme),frame=StellarClient.frame();
        g.fill(x-3,y-3,x+w+3,y+44,0xD819182C);
        g.fill(x-2,y-2,x+w+2,y-1,0xFFEDDAED);g.fill(x-2,y+43,x+w+2,y+44,0xFFEDDAED);
        g.drawCenteredString(mc.font,Component.literal(mc.font.plainSubstrByWidth(s.name,w-20)),x+w/2,y,0xFFFFEDF7);
        int bx=x+18,by=y+13,bw=w-36;
        g.fill(bx-1,by-1,bx+bw+1,by+8,0xFFF8EDF9);g.fill(bx,by,bx+bw,by+7,0xFF34344C);
        float ratio=s.maxHealth>0?Math.clamp(s.health/s.maxHealth,0f,1f):0f;
        int fill=(int)(bw*ratio);
        g.fill(bx,by,bx+fill,by+7,accent);g.fill(bx,by,bx+fill,by+2,0x66FFFFFF);
        if(StellarClient.particlesEnabled())ornament(g,x+6,y+15,accent,StellarClient.settings().particles==1?0:frame,s.theme);
        if(StellarClient.settings().particles>1)ornament(g,x+w-9,y+15,accent,frame,s.theme);
        int count=Math.min(12,s.traits.size()),step=18,start=x+(w-count*step)/2;
        for(int i=0;i<count;i++)TraitIcons.draw(g,s.traits.get(i),start+i*step,y+24,1,frame,s.disabled.contains(s.traits.get(i)));
        if(StellarClient.settings().details&&Screen.hasShiftDown()) {
            List<String> labels=new ArrayList<>();for(String id:s.traits)Trait.byId(id).ifPresent(t->labels.add((s.disabled.contains(id)?"[inactive] ":"")+t.title()));
            g.drawWordWrap(mc.font,Component.literal(String.join(" · ",labels)),x,y+49,w,0xFFFFEDF7);
        }
    }
    public static int color(String theme){return switch(Objects.toString(theme,"pink")){case "candy"->0xFFC0A4F2;case "floral"->0xFF9FDEBB;case "elemental"->0xFF8BCFEA;default->0xFFF2A5C8;};}
    private static void ornament(GuiGraphics g,int x,int y,int color,int f,String theme){
        if("floral".equals(theme)){g.fill(x-3,y,x+4,y+2,color);g.fill(x,y-3,x+2,y+4,color);g.fill(x,y,x+2,y+2,0xFFFFF2CF);int d=new int[]{-1,0,1,0}[f];g.fill(x+4+d,y-4,x+5+d,y-3,0xFFF6D7E6);}
        else if("candy".equals(theme)){g.fill(x-3,y-2,x+4,y+3,color);g.fill(x-5,y-3,x-3,y+4,0xFFFFFFFF);g.fill(x+4,y-3,x+6,y+4,0xFFFFFFFF);g.fill(x-1+f%2,y-2,x+1+f%2,y+3,0xFFFFFFFF);}
        else {int d=f==1||f==3?1:0;g.fill(x-4-d,y,x+5+d,y+1,color);g.fill(x,y-4-d,x+1,y+5+d,color);g.fill(x-1,y-1,x+2,y+2,0xFFFFFFFF);}
    }
}
