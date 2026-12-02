package dev.anya.stellarmobs.network;

import com.google.gson.JsonObject;
import dev.anya.stellarmobs.config.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.function.Consumer;
import java.util.*;

public final class StellarNetwork {
    public static Consumer<String> editorHandler=s->{};
    public static Consumer<String> hudHandler=s->{};
    // Save-attempt deadlines only; opening or reloading the editor never consumes this budget.
    private static final Map<UUID,Long> requests=new HashMap<>();
    public record AdminRequest(String json) implements CustomPacketPayload {
        public static final Type<AdminRequest> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobs","admin_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,AdminRequest> CODEC=StreamCodec.of((b,v)->b.writeUtf(v.json,32767),b->new AdminRequest(b.readUtf(32767)));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record EditorReply(String json) implements CustomPacketPayload {
        public static final Type<EditorReply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobs","editor_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf,EditorReply> CODEC=StreamCodec.of((b,v)->b.writeUtf(v.json,131072),b->new EditorReply(b.readUtf(131072)));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record HudReply(String json) implements CustomPacketPayload {
        public static final Type<HudReply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobs","hud"));
        public static final StreamCodec<RegistryFriendlyByteBuf,HudReply> CODEC=StreamCodec.of((b,v)->b.writeUtf(v.json,8192),b->new HudReply(b.readUtf(8192)));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        var r=event.registrar("1");
        r.playToServer(AdminRequest.TYPE,AdminRequest.CODEC,(data,ctx)->ctx.enqueueWork(()->{
            if(!(ctx.player() instanceof ServerPlayer p))return;
            if(!p.hasPermissions(2)){reply(p,null,"Operator permission level 2 is required.",null);return;}
            if(data.json.isEmpty()){open(p);return;}
            long tick=p.serverLevel().getGameTime();
            if(tick<requests.getOrDefault(p.getUUID(),-1L)){
                reply(p,null,"Save requested too quickly. Wait briefly, then press Apply again. Changes were not saved.",null);
                return;
            }
            requests.put(p.getUUID(),tick+5);
            try{var cfg=StellarConfig.GSON.fromJson(data.json,StellarConfig.class);String error=ConfigStore.apply(cfg,cfg.revision);reply(p,ConfigStore.get(),error,error==null?"Saved. Spawn/stat changes apply to new assignments; trait tuning and safety limits are live.":null);}
            catch(RuntimeException ex){reply(p,null,"Invalid preset payload.",null);}
        }));
        r.playToClient(EditorReply.TYPE,EditorReply.CODEC,(data,ctx)->ctx.enqueueWork(()->editorHandler.accept(data.json)));
        r.playToClient(HudReply.TYPE,HudReply.CODEC,(data,ctx)->ctx.enqueueWork(()->hudHandler.accept(data.json)));
    }
    public static void requestEditor(){PacketDistributor.sendToServer(new AdminRequest(""));}
    public static void saveConfig(StellarConfig config){String json=StellarConfig.GSON.toJson(config);if(json.length()>32767)throw new IllegalArgumentException("Preset too large for editor; use the server preset file.");PacketDistributor.sendToServer(new AdminRequest(json));}
    public static void open(ServerPlayer p){if(p.hasPermissions(2))reply(p,ConfigStore.get(),null,null);}
    private static void reply(ServerPlayer p,StellarConfig cfg,String error,String message){JsonObject o=new JsonObject();if(cfg!=null)o.add("config",StellarConfig.GSON.toJsonTree(cfg));if(error!=null)o.addProperty("error",error);if(message!=null)o.addProperty("message",message);PacketDistributor.sendToPlayer(p,new EditorReply(o.toString()));}
    public static void hud(ServerPlayer p,HudSnapshot s){PacketDistributor.sendToPlayer(p,new HudReply(StellarConfig.GSON.toJson(s)));}
    public static void forget(UUID id){requests.remove(id);}
    public static void reset(){requests.clear();}
}
