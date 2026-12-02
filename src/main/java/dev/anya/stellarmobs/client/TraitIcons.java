package dev.anya.stellarmobs.client;

import dev.anya.stellarmobs.core.Trait;
import net.minecraft.client.gui.GuiGraphics;
import java.util.*;

/** Original pixel artwork, authored as tiny masks. Four cached frames per trait, no external assets. */
public final class TraitIcons {
    private static final Map<String,int[][][]> FRAMES=new HashMap<>();
    static {for(Trait t:Trait.values()){int[][][] f=new int[4][][];for(int i=0;i<4;i++)f[i]=make(t.id(),i);FRAMES.put(t.id(),f);}}
    private TraitIcons() {}
    public static void draw(GuiGraphics g,String id,int x,int y,int scale,int frame,boolean disabled) {
        int[][][] frames=FRAMES.get(id);
        if(frames==null)return;
        int[][] cells=frames[Math.floorMod(frame,4)];
        int edge=disabled?0xFFC4C6CE:0xFFFFFFFF;
        for(int v=0;v<16;v++)for(int u=0;u<16;u++) {
            if(cells[v][u]!=0)continue;
            boolean adjacent=false;
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
                int a=u+dx,b=v+dy;if(a>=0&&a<16&&b>=0&&b<16&&cells[b][a]!=0)adjacent=true;
            }
            if(adjacent)g.fill(x+u*scale,y+v*scale,x+(u+1)*scale,y+(v+1)*scale,edge);
        }
        for(int v=0;v<16;v++)for(int u=0;u<16;u++)if(cells[v][u]!=0) {
            int color=disabled?(cells[v][u]==1?0xFF656976:0xFF9397A3):(cells[v][u]==1?0xFF30273E:cells[v][u]==2?0xFFF9A6D3:0xFF9BE7DF);
            g.fill(x+u*scale,y+v*scale,x+(u+1)*scale,y+(v+1)*scale,color);
        }
    }
    private static int[][] make(String id,int f) {
        int[][] a=new int[16][16];
        int bob=new int[]{0,1,0,-1}[f];
        switch(id) {
            case "alchemist" -> {
                rect(a,6,2,4,2,1);rect(a,7,4,2,3,1);line(a,6,7,3,10,1);line(a,9,7,12,10,1);
                rect(a,3,10,10,3,1);rect(a,4,13,8,1,1);rect(a,4,9+bob,8,3-bob,2);
                rect(a,6,10,2,1,3);dot(a,10-f%3,5-f%2,3);dot(a,4+f,2,2);
            }
            case "yoink" -> {
                // The belly leads toward the left; head, arms and legs trail to the right.
                int d=f%2;rect(a,10-d,3,3,3,1);line(a,10-d,6,7-d,8,1);rect(a,6-d,7,4,3,1);
                line(a,9-d,7,13,7+bob,1);line(a,8-d,10,11,12,1);line(a,10,12,13,11+bob,1);
                line(a,4,8,7-d,8,2);arrow(a,2,8,-1,0,2);dot(a,13,2+f,3);
            }
            case "blast_off" -> {
                person(a,8,7+bob,1);arrow(a,8,2,0,-1,2);line(a,3,12-f%2,3,14,3);line(a,12,11-f%2,12,14,2);
            }
            case "push" -> {
                person(a,10+f%2,7,1);arrow(a,5,8,1,0,2);line(a,2,4,4,4,3);line(a,2,12,4,12,3);
            }
            case "sidestep_left", "sidestep_right" -> {
                boolean left=id.endsWith("left");person(a,8+bob,7,1);arrow(a,left?3:12,11,left?-1:1,0,2);
                dot(a,left?12:3,4+f,3);
            }
            case "disarm" -> {rect(a,8,2+bob,2,7,1);rect(a,5,8+bob,7,2,2);rect(a,8,10+bob,2,3,1);arrow(a,3,5,-1,0,3);}
            case "berserk" -> {line(a,3,3,12,12,1);line(a,12,3,3,12,1);rect(a,2,2,3,3,2);rect(a,10,2,3,3,2);dot(a,8,1+f%2,3);}
            case "bulwark" -> {rect(a,4,3,8,7,1);line(a,4,9,8,13,1);line(a,11,9,8,13,1);rect(a,7,4,2,7,2);line(a,5,7+bob,10,7+bob,3);}
            case "unyielding" -> {
                // A planted boot with a broad ground anchor, distinct from Bulwark's shield.
                rect(a,5,3,4,7,1);rect(a,5,9,8,3,1);rect(a,5,5,4,2,2);
                line(a,3,12,13,12,1);rect(a,4,13,2,1,3);rect(a,11,13,2,1,3);
                arrow(a,2,10,0,1,3);dot(a,7+f,14,2);
            }
            case "cloaking" -> {line(a,8,2,3,12,1);line(a,8,2,12,12,1);rect(a,3,11,10,2,1);rect(a,6,5,4,2,2);dot(a,2+f,3,3);}
            case "darkness" -> {rect(a,3,4,10,7,1);rect(a,4,5,8,5,2);rect(a,5,5,2,2,1);rect(a,10,5,2,2,1);line(a,5,12,11,12,3);dot(a,3+f,2,2);}
            case "exhaust" -> {rect(a,5,3,6,10,1);rect(a,7,1,2,2,1);rect(a,6,9-f%3,4,3,2);line(a,2,5,3,7,3);line(a,12,5,13,7,3);}
            case "sapper" -> {
                // A hunger drumstick: round meat and a split bone, never a second battery icon.
                rect(a,7,4+bob,5,5,1);rect(a,8,3+bob,3,1,1);rect(a,12,5+bob,1,3,1);
                rect(a,8,5+bob,3,3,2);line(a,8,8+bob,4,12,1);
                rect(a,2,10,3,2,3);rect(a,4,12,2,2,3);dot(a,13,10+f%3,2);
            }
            case "fiery" -> {line(a,8,2,4,9,1);line(a,8,2,9,7,1);line(a,11,5,12,11,1);rect(a,4,9,8,4,1);rect(a,6,8+bob,4,5-bob,2);dot(a,11,2+f%2,3);}
            case "gravity" -> {rect(a,5,2,6,3,1);line(a,8,5,8,9,1);arrow(a,8,12,0,1,2);line(a,2,13,4,13,3);line(a,12,13,14,13,3);}
            case "lifesteal" -> {heart(a,8,7,1);rect(a,7,7,2,4,2);arrow(a,2,8,1,0,3);dot(a,12,2+f%3,2);}
            case "poisonous" -> {
                // A toxin droplet with two dark fangs and a moving glint.
                line(a,8,2,4,8,1);line(a,8,2,12,8,1);rect(a,4,8,9,3,1);
                rect(a,5,11,7,2,1);rect(a,7,13,3,1,1);rect(a,6,7,5,5,3);
                rect(a,6,9,1,3,1);rect(a,10,9,1,3,1);dot(a,8,6+f%3,2);
            }
            case "wither" -> {
                // Three skulls joined to a narrow spine, distinct from Poisonous and Ghastly.
                int d=f%2;rect(a,6,3,4,5,1);rect(a,2,5+d,3,4,1);rect(a,11,5-d,3,4,1);
                dot(a,7,5,3);dot(a,9,5,3);dot(a,3,6+d,2);dot(a,12,6-d,2);
                line(a,3,9+d,7,10,1);line(a,12,9-d,8,10,1);rect(a,7,8,2,6,1);
                line(a,5,11,10,11,2);dot(a,10+f%3,13,3);
            }
            case "quicksand" -> {line(a,3,2,12,2,1);line(a,3,13,12,13,1);line(a,4,3,11,12,1);line(a,11,3,4,12,1);rect(a,6,9,4,3,2);dot(a,7,5+f,3);}
            case "regen" -> {heart(a,8,8,1);rect(a,7,5,2,6,2);rect(a,5,7,6,2,2);dot(a,2+f,3,3);}
            case "sprint" -> {line(a,5,4,7,9,1);rect(a,6,9,7,3,1);rect(a,3,11,10,2,2);line(a,1,5+f%2,4,5+f%2,3);line(a,2,8,4,8,3);}
            case "storm" -> {line(a,8,2,4,8,1);line(a,4,8,10,7,1);line(a,10,7,7,13,1);line(a,8,3,6,7,2);dot(a,2+f,4,3);dot(a,12,10-f,3);}
            case "vengeance" -> {line(a,3,5,7,3,1);line(a,7,3,12,7,1);line(a,12,7,10,12,1);line(a,10,12,5,12,1);arrow(a,3,10,0,-1,2);dot(a,8,6+f%2,3);}
            case "weakness" -> {line(a,4,3,7,7,1);line(a,9,9,12,12,1);line(a,3,5,5,3,2);line(a,10,13,13,10,2);line(a,6,9,9,6,3);dot(a,2+f,11,2);}
            case "webber" -> {line(a,2,2,13,13,1);line(a,13,2,2,13,1);line(a,2,8,13,8,1);line(a,8,2,8,13,1);rect(a,5,5,6,1,2);rect(a,5,10,6,1,2);dot(a,5+f,7,3);}
            case "ender" -> {rect(a,3,4,10,8,1);rect(a,5,6,2,2,2);rect(a,10,6,2,2,2);dot(a,2+f,2,3);dot(a,12-f,13,3);}
            case "ghastly" -> {rect(a,4,3,8,7,1);rect(a,5,5,2,2,2);rect(a,9,5,2,2,2);line(a,4,10,4+bob,13,3);line(a,8,10,8-bob,13,3);line(a,11,10,11+bob,13,3);}
            case "ninja" -> {rect(a,4,3,8,9,1);rect(a,3,6,10,2,2);rect(a,6,6,1,1,3);rect(a,10,6,1,1,3);line(a,12,7,14,9+bob,2);}
            case "rust" -> {line(a,5,3,11,11,1);rect(a,3,3,5,3,1);line(a,9,11,12,13,2);dot(a,3+f,10,2);dot(a,12,3+f,3);}
            case "one_up" -> {
                // A recovery heart and rising arrow; an original four-frame loop.
                rect(a,3,7,3,3,1);rect(a,7,7,3,3,1);rect(a,4,9,5,3,2);
                line(a,4,11,6,13,1);line(a,8,11,6,13,1);dot(a,4,8,3);
                arrow(a,11,3+bob,0,-1,3);line(a,11,5+bob,11,10,1);
            }
            case "choke" -> {rect(a,5,3,6,10,1);rect(a,6,5,4,5,3);line(a,2,12,13,2,2);dot(a,12,10-f,3);}
            default -> {heart(a,8,8,1);dot(a,3+f,2,2);}
        }
        // A four-step tiny glint closes each authored loop, including frames whose pose repeats.
        dot(a,2+f,1,3);
        return a;
    }
    private static void person(int[][] a,int x,int y,int color){rect(a,x-1,y-5,3,3,color);rect(a,x-1,y-2,3,5,color);line(a,x-1,y,x-4,y+2,color);line(a,x+1,y,x+4,y+2,color);line(a,x,y+3,x-3,y+6,color);line(a,x+1,y+3,x+3,y+6,color);}
    private static void heart(int[][] a,int x,int y,int color){rect(a,x-5,y-3,4,4,color);rect(a,x+1,y-3,4,4,color);rect(a,x-4,y,8,3,color);line(a,x-3,y+3,x,y+6,color);line(a,x+3,y+3,x,y+6,color);}
    private static void arrow(int[][] a,int x,int y,int dx,int dy,int c){line(a,x-dx*3,y-dy*3,x,y,c);line(a,x,y,x-dx*2+dy*2,y-dy*2-dx*2,c);line(a,x,y,x-dx*2-dy*2,y-dy*2+dx*2,c);}
    private static void rect(int[][] a,int x,int y,int w,int h,int c){for(int v=y;v<y+h;v++)for(int u=x;u<x+w;u++)dot(a,u,v,c);}
    private static void dot(int[][] a,int x,int y,int c){if(x>=1&&x<15&&y>=1&&y<15)a[y][x]=c;}
    private static void line(int[][] a,int x1,int y1,int x2,int y2,int c){int n=Math.max(Math.abs(x2-x1),Math.abs(y2-y1));for(int i=0;i<=n;i++){float t=n==0?0:(float)i/n;dot(a,Math.round(x1+(x2-x1)*t),Math.round(y1+(y2-y1)*t),c);}}
}
