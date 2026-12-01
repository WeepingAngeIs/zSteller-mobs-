package dev.anya.stellarmobs.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.network.HudSnapshot;
import dev.anya.stellarmobs.network.StellarNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="stellarmobs",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class StellarClient {
    private static KeyMapping editorKey;
    private static ClientSettings preferences;
    private StellarClient() {}
    public static ClientSettings settings(){if(preferences==null)preferences=ClientSettings.load();return preferences;}
    public static boolean particlesEnabled(){return settings().particles>0;}
    public static int animationMode(){return settings().animation;}
    public static int frame(){var mc=Minecraft.getInstance();long tick=mc.level==null?0:mc.level.getGameTime();return settings().animation==0?0:(int)((tick/(settings().animation==1?20:5))%4);}
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){event.enqueueWork(()->{StellarNetwork.editorHandler=StellarClient::acceptEditor;StellarNetwork.hudHandler=json->{try{StellarHud.update(StellarConfig.GSON.fromJson(json,HudSnapshot.class));}catch(RuntimeException ignored){StellarHud.clear();}};});}
    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event){editorKey=new KeyMapping("key.stellarmobs.editor",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_K,"key.categories.stellarmobs");event.register(editorKey);}
    @SubscribeEvent public static void layers(RegisterGuiLayersEvent event){event.registerAboveAll(ResourceLocation.fromNamespaceAndPath("stellarmobs","focus"),(g,delta)->StellarHud.render(g));}
    private static void acceptEditor(String json){
        Minecraft mc=Minecraft.getInstance();
        try {
            JsonObject envelope=JsonParser.parseString(json).getAsJsonObject();
            if(envelope.has("error")&&!envelope.get("error").isJsonNull()) {
                String error=envelope.get("error").getAsString();
                if(mc.screen instanceof StellarAdminScreen screen)screen.serverMessage(error,false);
                else if(mc.player!=null)mc.player.displayClientMessage(Component.literal("Stellar Mobs: "+error),false);
                return;
            }
            if(!envelope.has("config")||envelope.get("config").isJsonNull())return;
            StellarConfig config=StellarConfig.GSON.fromJson(envelope.get("config"),StellarConfig.class);
            if(config==null||!config.validate().isEmpty())return;
            String message=envelope.has("message")?envelope.get("message").getAsString():"Server rules loaded";
            if(mc.screen instanceof StellarAdminScreen screen)screen.serverAccepted(config,message);
            else mc.setScreen(new StellarAdminScreen(config,message));
        } catch(RuntimeException ex){if(mc.player!=null)mc.player.displayClientMessage(Component.literal("Stellar Mobs: invalid editor response"),false);}
    }
    @EventBusSubscriber(modid="stellarmobs",value=Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent public static void tick(ClientTickEvent.Post event){
            Minecraft mc=Minecraft.getInstance();
            if(mc.level==null)StellarHud.clear();
            if(editorKey!=null)while(editorKey.consumeClick())if(mc.player!=null&&mc.screen==null)StellarNetwork.requestEditor();
        }
        @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){StellarHud.clear();}
    }
}
