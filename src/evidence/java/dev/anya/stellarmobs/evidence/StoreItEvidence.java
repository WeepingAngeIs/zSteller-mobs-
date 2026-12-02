package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import dev.anya.stellarmobs.disarm.DisarmService;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Exact external item, native public Container API and ordinary client attack
 * packets. This fixture never calls DisarmService or manufactures attack events. */
public final class StoreItEvidence {
    private static final String USER="StellarStoreIt",NONCE=UUID.randomUUID().toString();
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.storeit.boot",1);
    private static final Path DIR=Path.of("store-it-evidence");
    private static final JsonArray checks=new JsonArray(),events=new JsonArray(),errors=new JsonArray();
    public static Consumer<String> clientResponse=ignored->{};
    private static ServerPlayer player;private static ServerLevel level;private static Mob subject;
    private static ItemStack bag,expected,offhand,attackStack;private static Container nativeBag;
    private static JsonObject metadata,checkpoint,restart;private static JsonArray beforeFull;
    private static String stage="waiting_login";private static long start,stageTick;
    private static int attacks,hits,baseAttacks,baseHits,logoutCount,shutdown=-1;
    private static boolean initialized,finished;
    private StoreItEvidence(){}
    public static void register(IEventBus bus){bus.addListener(StoreItEvidence::packets);NeoForge.EVENT_BUS.register(new Observer());}
    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","store_it_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.action,64),b->new Request(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","store_it_reply"));
        static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.json,131072),b->new Reply(b.readUtf(131072)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void request(String action){PacketDistributor.sendToServer(new Request(action));}
    private static void packets(RegisterPayloadHandlersEvent e){
        var r=e.registrar("1");r.playToServer(Request.TYPE,Request.CODEC,(d,c)->c.enqueueWork(()->{
            if(!(c.player() instanceof ServerPlayer p)||!USER.equals(p.getGameProfile().getName()))return;
            JsonObject reply=new JsonObject();reply.addProperty("action",d.action);
            try{scope(p);action(d.action);reply.addProperty("ok",errors.isEmpty());reply.add("state",state());}
            catch(Exception x){fail(x);reply.addProperty("ok",false);reply.addProperty("error",x.toString());}
            PacketDistributor.sendToPlayer(p,new Reply(reply.toString()));
        }));r.playToClient(Reply.TYPE,Reply.CODEC,(d,c)->c.enqueueWork(()->clientResponse.accept(d.json)));
    }
    private static void scope(ServerPlayer p){
        require("true".equals(System.getenv("GITHUB_ACTIONS"))&&"github-hosted".equals(System.getenv("RUNNER_ENVIRONMENT")),"Free hosted runner required");
        require("WeepingAngeIs/zSteller-mobs-".equals(System.getenv("GITHUB_REPOSITORY"))&&"refs/heads/codex/stellar-mobs-20261130".equals(System.getenv("GITHUB_REF")),"Unexpected repository/branch");
        require(Boolean.getBoolean("stellarmobs.evidence.storeit")&&p.getServer() instanceof DedicatedServer&&p.getServer().getLocalIp().equals("127.0.0.1"),"Disposable loopback dedicated server required");
        require(Path.of("").toAbsolutePath().getFileName().toString().equals("store-it-server")&&USER.equals(p.getGameProfile().getName())&&(BOOT==1||BOOT==2),"Unexpected fixture path/user/boot");
    }
    public static JsonObject dependencyIdentity(){
        try{
            var info=ModList.get().getModFileById("anyastorage");require(info!=null,"Exact Store It dependency missing");
            Path path=info.getFile().getFilePath();byte[] bytes=Files.readAllBytes(path);String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            require(path.getFileName().toString().equals("anya-storage-plus-0.3.0-beta.9-camera.jar")&&bytes.length==9138204&&sha.equals("7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912"),"Wrong Store It bytes");
            JsonObject j=new JsonObject();j.addProperty("file",path.getFileName().toString());j.addProperty("bytes",bytes.length);j.addProperty("sha256",sha);j.addProperty("sourceCommit","5a8c11702aacf920d67b5e5e0720e229b06c42a3");j.addProperty("sourceRun","46172436835");return j;
        }catch(Exception x){throw new IllegalStateException("Cannot verify Store It loaded JAR",x);}
    }
    private static JsonObject identity(){
        JsonObject m=new JsonObject(),versions=new JsonObject();ModList.get().getMods().forEach(v->versions.addProperty(v.getModId(),v.getVersion().toString()));m.add("versions",versions);
        for(var pin:Map.of("minecraft","1.21.1","neoforge","21.1.249","stellarmobs","0.1.0-test.3","anyastorage","0.3.0-beta.9-camera").entrySet())require(versions.has(pin.getKey())&&pin.getValue().equals(versions.get(pin.getKey()).getAsString()),"Wrong runtime "+pin.getKey());
        require(Runtime.version().feature()==21,"Java 21 required");
        for(String missing:List.of("infernalmobs","infernalirongolems","bettercombat","accessories","sophisticatedbackpacks","openpartiesandclaims"))require(!versions.has(missing),"Unapproved/unneeded input in fixture: "+missing);
        var artifact=VisualEvidence.productionArtifact();require(artifact.get("matchedWorkflowJar").getAsBoolean(),"Missing workflow hash");m.add("loadedProductionArtifact",artifact.deepCopy());m.add("storeIt",dependencyIdentity());
        m.addProperty("javaRuntime",System.getProperty("java.runtime.version"));m.addProperty("commit",System.getenv("GITHUB_SHA"));m.addProperty("run",System.getenv("GITHUB_RUN_ID"));m.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));m.addProperty("pid",ProcessHandle.current().pid());m.addProperty("nonce",NONCE);m.addProperty("boot",BOOT);return m;
    }
    private static void login(ServerPlayer p)throws Exception{
        scope(p);require(!initialized,"Unexpected reconnect in same process");player=p;level=p.serverLevel();metadata=identity();
        p.setGameMode(GameType.SURVIVAL);require(!p.hasPermissions(2)&&!p.getAbilities().invulnerable,"Ordinary non-op vulnerable player required");p.getFoodData().setFoodLevel(20);
        p.connection.teleport(.5,65,.5,0,0);initialized=true;start=stageTick=level.getGameTime();
        if(BOOT==1){
            require(!Files.exists(DIR.resolve("checkpoint.json")),"Fixture must start clean");check("packaged_legacy_guard_preserved",ConfigStore.get().blockWhenLegacyInstalled&&!ConfigStore.get().enabled);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.getServer());level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.getServer());level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,p.getServer());
            for(int x=-8;x<=8;x++)for(int z=-6;z<=10;z++){level.setBlock(new BlockPos(x,64,z),(x%4==0&&z%4==0?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ).defaultBlockState(),2);level.setBlock(new BlockPos(x,72,z),Blocks.PINK_CONCRETE.defaultBlockState(),2);}
            level.setBlock(new BlockPos(4,65,0),Blocks.BARREL.defaultBlockState(),2);
            StellarConfig c=ConfigStore.get().copy();c.trait(Trait.DISARM).enabled=true;c.trait(Trait.DISARM).chance=1;c.trait(Trait.DISARM).cooldownTicks=20;
            require(ConfigStore.apply(c,ConfigStore.get().revision)==null,"Fixture Disarm settings rejected");transition("ready_prepare");
        }else{
            checkpoint=JsonParser.parseString(Files.readString(DIR.resolve("checkpoint.json"))).getAsJsonObject();
            require(!NONCE.equals(checkpoint.get("nonce").getAsString())&&ProcessHandle.current().pid()!=checkpoint.get("pid").getAsLong(),"Not a separate server process");
            check("restart_exact_saved_player_inventory",inventory().equals(checkpoint.get("inventory")));
            check("restart_exact_config",StellarConfig.GSON.toJsonTree(ConfigStore.get()).equals(checkpoint.get("config")));
            bag=p.getMainHandItem();expected=bag.copy();offhand=p.getOffhandItem().copy();
            check("restart_exact_bag_components_and_identity",stack(bag).equals(checkpoint.get("bag"))&&bag.getCount()==1);
            nativeBag=openNative(0);check("restart_native_container_valid_and_full",nativeBag.stillValid(p)&&full(nativeBag)&&nativeBag.getContainerSize()==checkpoint.get("capacity").getAsInt());
            restart=new JsonObject();restart.addProperty("beforePid",checkpoint.get("pid").getAsLong());restart.addProperty("afterPid",ProcessHandle.current().pid());restart.addProperty("beforeNonce",checkpoint.get("nonce").getAsString());restart.addProperty("afterNonce",NONCE);restart.addProperty("inventoryAndComponentsEqual",true);
            transition("loading_saved_subject");
        }
        write();
    }
    private static Container openNative(int slot)throws Exception{return (Container)Class.forName("dev.anya.storage.BagInventory").getConstructor(ServerPlayer.class,int.class).newInstance(player,slot);}
    private static boolean full(Container c){for(int n=0;n<c.getContainerSize();n++)if(c.getItem(n).isEmpty())return false;return true;}
    private static void prepare()throws Exception{
        require(stage.equals("ready_prepare"),"Preparation out of sequence");player.getInventory().clearContent();player.getInventory().selected=0;
        Item item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("anyastorage","backpack"));require(item!=Items.AIR,"Actual backpack registry item absent");bag=new ItemStack(item);bag.set(DataComponents.CUSTOM_NAME,Component.literal("Conservation Backpack"));player.setItemInHand(InteractionHand.MAIN_HAND,bag);
        nativeBag=openNative(0);int size=nativeBag.getContainerSize();check("native_capacity_bounded",size>=9&&size<=216);
        check("native_api_rejects_nested_bag_and_out_of_range",!nativeBag.canPlaceItem(0,new ItemStack(item))&&!nativeBag.canPlaceItem(-1,new ItemStack(Items.DIAMOND))&&!nativeBag.canPlaceItem(size,new ItemStack(Items.DIAMOND)));
        for(int i=0;i<size;i++)nativeBag.setItem(i,new ItemStack(Items.AMETHYST_SHARD,i%8+1));
        ItemStack named=new ItemStack(Items.DIAMOND,7);named.set(DataComponents.CUSTOM_NAME,Component.literal("Seven saved stars"));nativeBag.setItem(0,named);
        ItemStack potion=new ItemStack(Items.POTION);potion.set(DataComponents.POTION_CONTENTS,new PotionContents(Potions.REGENERATION));nativeBag.setItem(1,potion);
        ItemStack tool=new ItemStack(Items.DIAMOND_PICKAXE);tool.setDamageValue(321);CompoundTag payload=new CompoundTag();payload.putString("fixture","component-conservation");payload.putIntArray("sentinel",new int[]{7,31,211});tool.set(DataComponents.CUSTOM_DATA,CustomData.of(payload));nativeBag.setItem(2,tool);
        require(nativeBag.stillValid(player)&&full(nativeBag),"Native contents did not commit to live backpack");
        expected=bag.copy();offhand=new ItemStack(Items.SHIELD);offhand.set(DataComponents.CUSTOM_NAME,Component.literal("Untouched offhand control"));player.setItemInHand(InteractionHand.OFF_HAND,offhand);offhand=offhand.copy();
        check("native_worn_api_reports_no_unverified_accessory",((List<?>)Class.forName("dev.anya.storage.BackpackAccess").getMethod("equipped",ServerPlayer.class).invoke(null,player)).isEmpty());
        check("unavailable_fallbacks_remain_disabled",!DisarmService.VERIFIED_WORN_BACKPACK_ADAPTER&&!DisarmService.DURABLE_PROTECTED_DROP_AVAILABLE);
        subject=EntityType.ZOMBIE.create(level);require(subject!=null,"Cannot create subject");subject.moveTo(.5,65,2.5,180,0);subject.setNoAi(true);subject.setNoGravity(true);subject.setPersistenceRequired();subject.setSilent(true);subject.setCustomName(Component.literal("Conservation Warden"));require(level.addFreshEntity(subject)&&StellarEngine.assign(subject,List.of(Trait.DISARM)),"Disarm subject rejected");subject.setTarget(player);
        require(StellarEngine.canAffect(subject,player,Trait.DISARM,false),"Actual target/protection guard refused fixture");sync();transition("ready_first");
    }
    private static void action(String a)throws Exception{
        if(a.equals("status"))return;
        if(a.equals("prepare")){prepare();}
        else if(a.equals("arm_first")||a.equals("arm_full")||a.equals("arm_retry")){
            String expectedStage=a.equals("arm_first")?"ready_first":a.equals("arm_full")?"ready_full":"ready_retry";require(stage.equals(expectedStage),"Attack arm out of sequence");require(player.containerMenu==player.inventoryMenu,"Native bag menu must close before attacking");
            require(player.getMainHandItem()==bag&&ItemStack.matches(bag,expected),"Attacking item changed before normal client attack");require(StellarEngine.canAffect(subject,player,Trait.DISARM,false),"Target/protection guard refused attack");
            baseAttacks=attacks;baseHits=hits;attackStack=null;beforeFull=inventory();transition(a.equals("arm_first")?"await_first":a.equals("arm_full")?"await_full":"await_retry");
        }else if(a.equals("prepare_full")){
            require(stage.equals("moved_first")&&player.getInventory().getItem(9)==bag&&player.getMainHandItem().isEmpty(),"First transfer not observed");
            player.getInventory().setItem(9,ItemStack.EMPTY);player.setItemInHand(InteractionHand.MAIN_HAND,bag);for(int i=1;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
            nativeBag=openNative(0);check("native_contents_survive_relocation_and_reopen",nativeBag.stillValid(player)&&full(nativeBag)&&ItemStack.matches(bag,expected));sync();settleSubject();transition("ready_full");
        }else if(a.equals("free_retry_slot")){
            require(stage.equals("ready_after_restart"),"Retry preparation out of sequence");check("restart_no_drop_and_one_exact_bag",conserved());
            // Explicit fixture preparation preserves the filler in a saved barrel.
            ItemStack filler=player.getInventory().getItem(9);Container escrow=(Container)level.getBlockEntity(new BlockPos(4,65,0));require(escrow!=null&&escrow.getItem(0).isEmpty(),"Fixture barrel occupied");escrow.setItem(0,filler);player.getInventory().setItem(9,ItemStack.EMPTY);require(escrow.getItem(0)==filler,"Filler was not preserved");
            JsonObject edit=new JsonObject();edit.addProperty("kind","fixture_freed_slot_without_deleting_filler");edit.addProperty("from",9);edit.addProperty("to","fixture barrel slot 0");events.add(edit);sync();settleSubject();transition("ready_retry");
        }else if(a.equals("finish")){
            require(stage.equals(BOOT==1?"held_full":"moved_retry"),"Finish before observed conservation");check("final_one_bag_all_components_offhand_and_no_drop",conserved());
            if(BOOT==1){checkpoint=new JsonObject();checkpoint.addProperty("pid",ProcessHandle.current().pid());checkpoint.addProperty("nonce",NONCE);checkpoint.addProperty("subject",subject.getUUID().toString());checkpoint.add("inventory",inventory());checkpoint.add("bag",stack(bag));checkpoint.addProperty("capacity",nativeBag.getContainerSize());checkpoint.add("config",StellarConfig.GSON.toJsonTree(ConfigStore.get()));Files.createDirectories(DIR);Files.writeString(DIR.resolve("checkpoint.json"),StellarConfig.GSON.toJson(checkpoint));}
            stage="complete";finished=true;shutdown=80;write();
        }else throw new IllegalArgumentException("Unknown action "+a);
        write();
    }
    private static void settleSubject(){subject.moveTo(.5,65,2.5,180,0);subject.setDeltaMovement(Vec3.ZERO);subject.setTarget(player);}
    private static void sync(){player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();}
    private static void transition(String next){stage=next;stageTick=level.getGameTime();}
    private static void tick(ServerTickEvent.Post e)throws Exception{
        if(!initialized||e.getServer()!=player.getServer())return;
        if(shutdown>=0){if(shutdown--==0){if(errors.isEmpty())check("normal_client_logout_observed",logoutCount==1);write();System.out.println("STELLAR_STORE_IT_NORMAL_STOP boot="+BOOT);e.getServer().halt(false);}return;}
        if(finished||!errors.isEmpty())return;require(level.getGameTime()-start<4800,"Bounded fixture window expired: "+stage);
        if(stage.equals("loading_saved_subject")){
            Entity found=level.getEntity(UUID.fromString(checkpoint.get("subject").getAsString()));if(found instanceof Mob m){subject=m;require(StellarEngine.state(m)!=null&&StellarEngine.state(m).active(Trait.DISARM),"Saved subject state lost");settleSubject();transition("ready_after_restart");write();}else require(level.getGameTime()-stageTick<400,"Saved subject failed to load");
        }else if(stage.startsWith("await_")&&hits>baseHits&&level.getGameTime()-stageTick>=25){
            require(attacks==baseAttacks+1&&hits==baseHits+1,"Expected exactly one actual client attack and accepted hit");check("actual_attack_"+stage,attackStack==bag);
            if(stage.equals("await_full")){check("full_inventory_exact_hand_and_all_slots_unchanged",player.getMainHandItem()==bag&&inventory().equals(beforeFull)&&conserved());transition("held_full");}
            else{
                check(stage.equals("await_first")?"first_attack_moves_exact_stack_to_ordinary_slot":"retry_after_restart_moves_exact_stack",player.getMainHandItem().isEmpty()&&player.getInventory().getItem(9)==bag&&conserved());
                check("old_native_handle_invalid_after_transfer_"+BOOT,!nativeBag.stillValid(player));nativeBag=openNative(9);check("new_native_handle_reads_unchanged_contents_"+BOOT,nativeBag.stillValid(player)&&full(nativeBag)&&ItemStack.matches(bag,expected));transition(stage.equals("await_first")?"moved_first":"moved_retry");
            }
            settleSubject();write();
        }
    }
    private static boolean conserved(){
        int copies=0;for(int i=0;i<player.getInventory().getContainerSize();i++)if(player.getInventory().getItem(i).is(bag.getItem())){if(!ItemStack.matches(player.getInventory().getItem(i),expected))return false;copies+=player.getInventory().getItem(i).getCount();}
        return copies==1&&ItemStack.matches(bag,expected)&&ItemStack.matches(player.getOffhandItem(),offhand)&&level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(32)).isEmpty();
    }
    private static JsonElement stack(ItemStack s){return s.isEmpty()?JsonNull.INSTANCE:new JsonPrimitive(s.save(player.registryAccess()).toString());}
    private static JsonArray inventory(){JsonArray a=new JsonArray();for(int i=0;i<player.getInventory().getContainerSize();i++)a.add(stack(player.getInventory().getItem(i)));return a;}
    private static JsonObject state(){JsonObject j=new JsonObject();j.addProperty("stage",stage);j.addProperty("boot",BOOT);j.addProperty("gameTime",level==null?-1:level.getGameTime());j.addProperty("attacks",attacks);j.addProperty("acceptedHits",hits);j.addProperty("logoutCount",logoutCount);if(metadata!=null)j.add("metadata",metadata.deepCopy());if(player!=null){j.add("inventory",inventory());j.add("mainHand",stack(player.getMainHandItem()));j.addProperty("openMenu",player.containerMenu.getClass().getName());}if(bag!=null){j.add("bag",stack(bag));j.addProperty("conserved",conserved());j.addProperty("capacity",nativeBag.getContainerSize());}if(subject!=null){j.addProperty("subjectId",subject.getId());j.addProperty("subjectHealth",subject.getHealth());}j.add("errors",errors.deepCopy());return j;}
    private static void write()throws Exception{JsonObject j=new JsonObject();j.addProperty("status",errors.isEmpty()?(finished?"passed":"running"):"failed");j.addProperty("boot",BOOT);j.addProperty("scope","Actual vanilla client attack packets, real native Store It public Container controls, normal logout/save/new JVM. Controlled inventory/subject preparation. No worn-backpack insertion, protected-drop, Better Combat, Rust or full-pack claim.");j.add("checks",checks.deepCopy());j.add("events",events.deepCopy());j.add("errors",errors.deepCopy());j.add("lastState",state());if(metadata!=null)j.add("metadata",metadata.deepCopy());if(restart!=null)j.add("restartComparison",restart.deepCopy());Files.createDirectories(DIR);Files.writeString(DIR.resolve("server-"+BOOT+".json"),StellarConfig.GSON.toJson(j));}
    private static void check(String name,boolean passed){require(passed,name);JsonObject j=new JsonObject();j.addProperty("check",name);j.addProperty("passed",true);checks.add(j);System.out.println("STELLAR_STORE_IT_CHECK "+name);}
    private static void require(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    private static void fail(Exception x){if(errors.size()<8)errors.add(x.toString());stage="failed";shutdown=100;System.err.println("STELLAR_STORE_IT_FAILED "+x);x.printStackTrace(System.err);try{write();}catch(Exception ignored){}}
    public static final class Observer{
        @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p&&USER.equals(p.getGameProfile().getName()))try{StoreItEvidence.login(p);}catch(Exception x){fail(x);}}
        @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity()==player){logoutCount++;try{write();}catch(Exception x){fail(x);}}}
        @SubscribeEvent public void tick(ServerTickEvent.Post e){try{StoreItEvidence.tick(e);}catch(Exception x){fail(x);}}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public void attack(AttackEntityEvent e){if(e.getEntity()==player&&e.getTarget()==subject){attacks++;attackStack=player.getMainHandItem();JsonObject j=new JsonObject();j.addProperty("kind","actual_server_attack_entity_event");j.addProperty("tick",level.getGameTime());j.add("attackingHand",stack(attackStack));events.add(j);}}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void hurt(LivingDamageEvent.Post e){if(e.getEntity()==subject&&e.getSource().getDirectEntity()==player&&e.getNewDamage()>0){hits++;JsonObject j=new JsonObject();j.addProperty("kind","actual_accepted_player_damage");j.addProperty("amount",e.getNewDamage());j.addProperty("tick",level.getGameTime());j.add("afterInventory",inventory());events.add(j);}}
    }
}
