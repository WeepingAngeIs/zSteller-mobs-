package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import dev.anya.stellarmobs.disarm.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.*;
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

/** Disposable controlled setup; transfers are triggered only by real client
 * attacks and production damage handling, never a direct DisarmService call. */
public final class WornBackpackEvidence {
    private static final String USER="StellarWornBag",NONCE=UUID.randomUUID().toString();
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.wornbackpack.boot",1);
    private static final Path DIR=Path.of("worn-backpack-evidence");
    private static final JsonArray checks=new JsonArray(),events=new JsonArray(),errors=new JsonArray();
    public static Consumer<String> clientResponse=ignored->{};
    private static ServerPlayer player;private static ServerLevel level;private static Mob subject;
    private static ItemStack bag,held,expected,offhand,attackStack;private static Container nativeBag;
    private static JsonObject metadata,checkpoint,restart;private static JsonArray beforeInventory;
    private static JsonElement beforeBag;private static int destination;
    private static ItemStack beforeOuter;private static ItemStack[] beforeNative;
    private static String stage="waiting_login";private static long start,stageTick;
    private static int attacks,hits,baseAttacks,baseHits,logoutCount,shutdown=-1;
    private static boolean initialized,finished;
    private WornBackpackEvidence(){}
    public static void register(IEventBus bus){bus.addListener(WornBackpackEvidence::packets);NeoForge.EVENT_BUS.register(new Observer());}
    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","worn_backpack_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.action,64),b->new Request(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","worn_backpack_reply"));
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
        require(Boolean.getBoolean("stellarmobs.evidence.wornbackpack")&&p.getServer() instanceof DedicatedServer&&p.getServer().getLocalIp().equals("127.0.0.1"),"Disposable loopback dedicated server required");
        require(Path.of("").toAbsolutePath().getFileName().toString().equals("worn-backpack-server")&&USER.equals(p.getGameProfile().getName())&&(BOOT==1||BOOT==2),"Unexpected fixture path/user/boot");
    }
    public static JsonObject dependencies(){
        try{
            JsonObject all=new JsonObject();
            for(var pin:Map.of("anyastorage","7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912","accessories","10017a3da78ea63e9ece27a1ca32f8cf490362f348778cf8cb759e7282f3beb0","owo","de6ed336bd80154b7241a7b3276694befc1c94550add8bcdfe7f82e5172fd13d").entrySet()){
                var info=ModList.get().getModFileById(pin.getKey());require(info!=null,"Exact dependency missing: "+pin.getKey());
                Path path=info.getFile().getFilePath();byte[] bytes=Files.readAllBytes(path);String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));require(sha.equals(pin.getValue()),"Wrong loaded dependency bytes: "+pin.getKey());
                JsonObject j=new JsonObject();j.addProperty("file",path.getFileName().toString());j.addProperty("bytes",bytes.length);j.addProperty("sha256",sha);all.add(pin.getKey(),j);
            }return all;
        }catch(Exception x){throw new IllegalStateException("Cannot verify exact loaded dependencies",x);}
    }
    private static JsonObject identity(){
        JsonObject m=new JsonObject(),versions=new JsonObject();ModList.get().getMods().forEach(v->versions.addProperty(v.getModId(),v.getVersion().toString()));m.add("versions",versions);
        for(var pin:Map.of("minecraft","1.21.1","neoforge","21.1.249","stellarmobs","0.1.0-test.4","anyastorage","0.3.0-beta.9-camera","accessories","1.1.0-beta.53+1.21.1","owo","0.12.15.5-beta.1+1.21").entrySet())require(versions.has(pin.getKey())&&pin.getValue().equals(versions.get(pin.getKey()).getAsString()),"Wrong runtime "+pin.getKey());
        require(Runtime.version().feature()==21,"Java 21 required");
        for(String missing:List.of("infernalmobs","infernalirongolems","bettercombat","sophisticatedbackpacks","openpartiesandclaims","accessories_compat_layer"))require(!versions.has(missing),"Unapproved/unneeded input in fixture: "+missing);
        var artifact=VisualEvidence.productionArtifact();require(artifact.get("matchedWorkflowJar").getAsBoolean(),"Missing workflow hash");m.add("loadedProductionArtifact",artifact.deepCopy());m.add("dependencies",dependencies());
        m.addProperty("javaRuntime",System.getProperty("java.runtime.version"));m.addProperty("commit",System.getenv("GITHUB_SHA"));m.addProperty("run",System.getenv("GITHUB_RUN_ID"));m.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));m.addProperty("pid",ProcessHandle.current().pid());m.addProperty("nonce",NONCE);m.addProperty("boot",BOOT);return m;
    }
    private static void login(ServerPlayer p)throws Exception{
        scope(p);require(!initialized,"Unexpected reconnect in same process");player=p;level=p.serverLevel();metadata=identity();
        p.setGameMode(GameType.SURVIVAL);require(!p.hasPermissions(2)&&!p.getAbilities().invulnerable,"Ordinary non-op vulnerable player required");p.getFoodData().setFoodLevel(20);
        p.connection.teleport(.5,65,.5,0,0);initialized=true;start=stageTick=level.getGameTime();
        require(StoreItBackpackAdapter.availability().startsWith("Exact Store It"),"Production adapter unavailable: "+StoreItBackpackAdapter.availability());
        if(BOOT==1){
            require(!Files.exists(DIR.resolve("checkpoint.json")),"Fixture must start clean");check("legacy_guard_and_global_spawn_defaults_preserved",ConfigStore.get().blockWhenLegacyInstalled&&!ConfigStore.get().enabled);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.getServer());level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.getServer());level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,p.getServer());
            for(int x=-8;x<=8;x++)for(int z=-6;z<=10;z++){level.setBlock(new BlockPos(x,64,z),(x%4==0&&z%4==0?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ).defaultBlockState(),2);level.setBlock(new BlockPos(x,72,z),Blocks.PINK_CONCRETE.defaultBlockState(),2);}
            level.setBlock(new BlockPos(4,65,0),Blocks.BARREL.defaultBlockState(),2);
            StellarConfig c=ConfigStore.get().copy();c.trait(Trait.DISARM).enabled=true;c.trait(Trait.DISARM).chance=1;c.trait(Trait.DISARM).cooldownTicks=20;
            require(ConfigStore.apply(c,ConfigStore.get().revision)==null,"Fixture Disarm settings rejected");transition("ready_prepare");
        }else{
            checkpoint=JsonParser.parseString(Files.readString(DIR.resolve("checkpoint.json"))).getAsJsonObject();
            require(!NONCE.equals(checkpoint.get("nonce").getAsString())&&ProcessHandle.current().pid()!=checkpoint.get("pid").getAsLong(),"Not a separate server process");
            check("restart_exact_saved_player_inventory",inventory().equals(checkpoint.get("inventory")));
            check("restart_exact_stellar_config",StellarConfig.GSON.toJsonTree(ConfigStore.get()).equals(checkpoint.get("config")));
            resolveWorn();destination=checkpoint.get("destination").getAsInt();expected=nativeBag.getItem(destination).copy();offhand=player.getOffhandItem().copy();
            check("restart_exact_worn_bag_identity_and_every_component",stack(bag).equals(checkpoint.get("bag"))&&nativeBag.stillValid(player));
            check("restart_exact_transferred_stack",stack(expected).equals(checkpoint.get("transferredStack"))&&expected.getCount()==7&&player.getMainHandItem().isEmpty());
            check("restart_native_slot_preference_persisted",protectedSlots()==checkpoint.get("protectedSlots").getAsLong()&&!protectedSlot());
            check("restart_fixture_capacity_filler_preserved",stack(escrow().getItem(0)).equals(checkpoint.get("escrow")));
            check("restart_one_stack_no_drop_no_duplicate",conserved());
            restart=new JsonObject();restart.addProperty("beforePid",checkpoint.get("pid").getAsLong());restart.addProperty("afterPid",ProcessHandle.current().pid());restart.addProperty("beforeNonce",checkpoint.get("nonce").getAsString());restart.addProperty("afterNonce",NONCE);restart.addProperty("inventoryAndComponentsEqual",true);transition("ready_after_restart");
        }write();
    }
    private static Object profile()throws Exception{return Class.forName("dev.anya.storage.Profiles").getMethod("of",ServerPlayer.class).invoke(null,player);}
    private static boolean protectedSlot()throws Exception{Object p=profile();return (boolean)p.getClass().getMethod("protectedSlot",int.class).invoke(p,player.getInventory().selected);}
    private static long protectedSlots()throws Exception{Object p=profile();return p.getClass().getField("protectedSlots").getLong(p);}
    private static void resolveWorn()throws Exception{
        List<?> worn=(List<?>)Class.forName("dev.anya.storage.BackpackAccess").getMethod("equipped",ServerPlayer.class).invoke(null,player);require(worn.size()==1,"One native worn bag required");Object source=worn.getFirst();
        require((int)source.getClass().getMethod("playerSlot").invoke(source)==-1,"Resolver did not return physical worn storage");bag=(ItemStack)source.getClass().getMethod("stack").invoke(source);nativeBag=(Container)source.getClass().getMethod("open",ServerPlayer.class).invoke(source,player);
        require(nativeBag.stillValid(player)&&bag.getCount()==1,"Native worn bag invalid");
    }
    private static void prepare()throws Exception{
        require(stage.equals("ready_prepare"),"Preparation out of sequence");player.getInventory().clearContent();player.getInventory().selected=0;
        Item item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("anyastorage","backpack"));require(item!=Items.AIR,"Actual backpack registry item absent");bag=new ItemStack(item);bag.set(DataComponents.CUSTOM_NAME,Component.literal("Worn Conservation Backpack"));
        Class.forName("dev.anya.storage.BagInventory").getMethod("initialize",ItemStack.class).invoke(null,bag);
        Class<?> capClass=Class.forName("io.wispforest.accessories.api.AccessoriesCapability");Object cap=capClass.getMethod("get",LivingEntity.class).invoke(null,player);require(cap!=null,"Native Accessories capability missing");
        Map<?,?> containers=(Map<?,?>)capClass.getMethod("getContainers").invoke(cap);Object back=containers.get("back");require(back!=null,"Native back slot missing");
        Class<?> containerClass=Class.forName("io.wispforest.accessories.api.AccessoriesContainer");Container worn=(Container)containerClass.getMethod("getAccessories").invoke(back);require(worn.getContainerSize()==1&&worn.getItem(0).isEmpty(),"Expected empty native back slot");worn.setItem(0,bag);worn.setChanged();
        events.add(new JsonPrimitive("Synthetic fixture equips one native bag through the public Accessories back-slot Container; no equip-input coverage claimed"));
        resolveWorn();destination=nativeBag.getContainerSize()-1;check("native_worn_capacity_bounded",destination>=8&&destination<216);
        for(int i=0;i<destination;i++)nativeBag.setItem(i,new ItemStack(Items.AMETHYST_SHARD,i%8+1));
        escrow().setItem(0,new ItemStack(Items.COBBLESTONE,32));
        held=new ItemStack(Items.DIAMOND,7);held.set(DataComponents.CUSTOM_NAME,Component.literal("Seven conserved stars"));held.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        CompoundTag payload=new CompoundTag();payload.putString("fixture","native-worn-transfer");payload.putIntArray("sentinel",new int[]{7,31,211});held.set(DataComponents.CUSTOM_DATA,CustomData.of(payload));held.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("Exact components survive save and reload"))));expected=held.copy();player.setItemInHand(InteractionHand.MAIN_HAND,held);
        for(int i=1;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        offhand=new ItemStack(Items.SHIELD);offhand.set(DataComponents.CUSTOM_NAME,Component.literal("Untouched offhand control"));player.setItemInHand(InteractionHand.OFF_HAND,offhand);offhand=offhand.copy();
        check("native_hotbar_protection_default_preserved",protectedSlots()==511L&&protectedSlot());
        check("real_native_bag_has_one_whole_stack_destination",nativeBag.canPlaceItem(destination,held)&&nativeBag.getItem(destination).isEmpty()&&nativeBag.getMaxStackSize()>=held.getCount());
        check("protected_drop_stays_unavailable",!DisarmService.DURABLE_PROTECTED_DROP_AVAILABLE);
        subject=EntityType.ZOMBIE.create(level);require(subject!=null,"Cannot create subject");subject.moveTo(.5,65,2.5,180,0);subject.setNoAi(true);subject.setNoGravity(true);subject.setPersistenceRequired();subject.setSilent(true);subject.setCustomName(Component.literal("Worn Bag Warden"));require(level.addFreshEntity(subject)&&StellarEngine.assign(subject,List.of(Trait.DISARM)),"Disarm subject rejected");subject.setTarget(player);
        require(StellarEngine.canAffect(subject,player,Trait.DISARM,false),"Actual target/protection guard refused fixture");sync();transition("ready_protected");
    }
    private static Container escrow(){Container c=(Container)level.getBlockEntity(new BlockPos(4,65,0));require(c!=null,"Fixture barrel absent");return c;}
    private static void fixtureMove(Container from,int slot,Container to,int target)throws Exception{
        require(to.getItem(target).isEmpty(),"Fixture destination occupied");Class<?> planClass=Class.forName("dev.anya.storage.Transactions$Plan");Object plan=planClass.getConstructor(Collection.class,BooleanSupplier.class).newInstance(List.of(from,to),(BooleanSupplier)()->nativeBag.stillValid(player));
        ItemStack[] source=(ItemStack[])planClass.getMethod("work",Container.class).invoke(plan,from),dest=(ItemStack[])planClass.getMethod("work",Container.class).invoke(plan,to);dest[target]=source[slot];source[slot]=ItemStack.EMPTY;
        require(((String)planClass.getMethod("commit",net.minecraft.server.MinecraftServer.class).invoke(plan,player.getServer())).isEmpty(),"Fixture capacity preparation transaction refused");
        events.add(new JsonPrimitive("Synthetic setup moves the same 32-block capacity filler between native bag and saved fixture barrel using Store It Transactions.Plan"));
    }
    private static void action(String a)throws Exception{
        if(a.equals("status"))return;
        if(a.equals("prepare")){prepare();}
        else if(a.startsWith("arm_")){
            String kind=a.substring(4);require(List.of("protected","capacity","transfer").contains(kind)&&stage.equals("ready_"+kind),"Attack arm out of sequence");require(player.containerMenu==player.inventoryMenu,"Native bag menu must close before attacking");
            require(player.getMainHandItem()==held&&ItemStack.matches(held,expected),"Attacking hand changed before normal input");require(StellarEngine.canAffect(subject,player,Trait.DISARM,false),"Target/protection guard refused attack");
            if(kind.equals("protected"))require(protectedSlot(),"Missing native protected-slot guard");else require(!protectedSlot(),"Explicit fixture slot opt-in absent");
            baseAttacks=attacks;baseHits=hits;attackStack=null;beforeInventory=inventory();beforeBag=stack(bag);beforeOuter=bag.copy();beforeNative=new ItemStack[nativeBag.getContainerSize()];for(int i=0;i<beforeNative.length;i++)beforeNative[i]=nativeBag.getItem(i).copy();transition("await_"+kind);
        }else if(a.equals("prepare_capacity")){
            require(stage.equals("held_protected"),"Capacity control out of sequence");Object profile=profile();profile.getClass().getField("protectedSlots").setLong(profile,protectedSlots()&~1L);Class.forName("dev.anya.storage.Profiles").getMethod("changed",ServerPlayer.class).invoke(null,player);
            events.add(new JsonPrimitive("Explicit synthetic fixture preference change unprotects only selected hotbar slot 0; production never changes this preference"));fixtureMove(escrow(),0,nativeBag,destination);check("capacity_control_full_native_bag_and_unprotected_source",!protectedSlot()&&!nativeBag.getItem(destination).isEmpty());sync();settleSubject();transition("ready_capacity");
        }else if(a.equals("prepare_transfer")){
            require(stage.equals("held_capacity"),"Transfer preparation out of sequence");fixtureMove(nativeBag,destination,escrow(),0);check("capacity_filler_retained_and_exact_destination_freed",escrow().getItem(0).getCount()==32&&nativeBag.getItem(destination).isEmpty());sync();settleSubject();transition("ready_transfer");
        }else if(a.equals("open_bag")){
            require(stage.equals("transferred")||stage.equals("ready_after_restart"),"Native screen out of sequence");require(player.containerMenu==player.inventoryMenu,"Expected closed menu");resolveWorn();Class.forName("dev.anya.storage.StorageItem").getMethod("openFirst",ServerPlayer.class).invoke(null,player);require(player.containerMenu.getClass().getName().equals("dev.anya.storage.StoreMenu"),"Native backpack screen did not open");events.add(new JsonPrimitive("Fixture requests public native StorageItem.openFirst for the owner; original screen rendering only, no native hotkey-input claim"));
        }else if(a.equals("finish")){
            require(stage.equals(BOOT==1?"transferred":"ready_after_restart")&&player.containerMenu==player.inventoryMenu,"Finish before transfer/reload or while menu open");check("final_one_stack_all_components_offhand_and_no_drop",conserved());
            if(BOOT==1){checkpoint=new JsonObject();checkpoint.addProperty("pid",ProcessHandle.current().pid());checkpoint.addProperty("nonce",NONCE);checkpoint.add("inventory",inventory());checkpoint.add("bag",stack(bag));checkpoint.add("transferredStack",stack(nativeBag.getItem(destination)));checkpoint.addProperty("destination",destination);checkpoint.addProperty("protectedSlots",protectedSlots());checkpoint.add("escrow",stack(escrow().getItem(0)));checkpoint.add("config",StellarConfig.GSON.toJsonTree(ConfigStore.get()));Files.createDirectories(DIR);Files.writeString(DIR.resolve("checkpoint.json"),StellarConfig.GSON.toJson(checkpoint));}
            stage="complete";finished=true;shutdown=80;write();
        }else throw new IllegalArgumentException("Unknown action "+a);write();
    }
    private static void settleSubject(){subject.moveTo(.5,65,2.5,180,0);subject.setDeltaMovement(Vec3.ZERO);subject.setTarget(player);}
    private static void sync(){player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();}
    private static void transition(String next){stage=next;stageTick=level.getGameTime();}
    private static void tick(ServerTickEvent.Post e)throws Exception{
        if(!initialized||e.getServer()!=player.getServer())return;
        if(shutdown>=0){if(shutdown--==0){if(errors.isEmpty())check("normal_client_logout_observed",logoutCount==1);write();System.out.println("STELLAR_WORN_BACKPACK_NORMAL_STOP boot="+BOOT);e.getServer().halt(false);}return;}
        if(finished||!errors.isEmpty())return;require(level.getGameTime()-start<4800,"Bounded fixture window expired: "+stage);
        if(stage.startsWith("await_")&&hits>baseHits&&level.getGameTime()-stageTick>=25){
            require(attacks==baseAttacks+1&&hits==baseHits+1,"Expected exactly one actual client attack and accepted hit");check("actual_attack_"+stage,attackStack==held);
            if(stage.equals("await_protected")||stage.equals("await_capacity")){
                check(stage.equals("await_protected")?"native_protected_slot_refuses_without_mutation":"full_worn_bag_refuses_without_mutation",player.getMainHandItem()==held&&inventory().equals(beforeInventory)&&stack(bag).equals(beforeBag)&&conserved());transition(stage.equals("await_protected")?"held_protected":"held_capacity");
            }else{
                check("old_native_view_detects_external_commit",!nativeBag.stillValid(player));resolveWorn();
                check("whole_stack_reaches_only_eligible_worn_slot",player.getMainHandItem().isEmpty()&&ItemStack.matches(nativeBag.getItem(destination),expected)&&conserved());
                JsonArray expectedInventory=beforeInventory.deepCopy();expectedInventory.set(0,JsonNull.INSTANCE);check("all_other_player_slots_unchanged",inventory().equals(expectedInventory));
                for(int i=0;i<beforeNative.length;i++)if(i!=destination)require(ItemStack.matches(nativeBag.getItem(i),beforeNative[i]),"An unrelated native bag slot changed");
                ItemStack outerNow=bag.copy();outerNow.remove(DataComponents.CONTAINER);beforeOuter.remove(DataComponents.CONTAINER);check("all_other_bag_slots_and_outer_components_unchanged",ItemStack.matches(outerNow,beforeOuter));
                // Re-open through the native resolver; do not rely on a stale copied handler.
                resolveWorn();check("fresh_native_handle_reads_seven_exact_components",nativeBag.stillValid(player)&&ItemStack.matches(nativeBag.getItem(destination),expected)&&nativeBag.getItem(destination).getCount()==7);transition("transferred");
            }settleSubject();write();
        }
    }
    private static boolean conserved(){
        if(expected==null||nativeBag==null)return false;int count=0;
        for(int i=0;i<player.getInventory().getContainerSize();i++){ItemStack s=player.getInventory().getItem(i);if(s.is(Items.DIAMOND)){if(!ItemStack.isSameItemSameComponents(s,expected))return false;count+=s.getCount();}}
        for(int i=0;i<nativeBag.getContainerSize();i++){ItemStack s=nativeBag.getItem(i);if(s.is(Items.DIAMOND)){if(!ItemStack.isSameItemSameComponents(s,expected))return false;count+=s.getCount();}}
        return count==7&&bag.getCount()==1&&ItemStack.matches(player.getOffhandItem(),offhand)&&level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(32)).isEmpty();
    }
    private static JsonElement stack(ItemStack s){return s.isEmpty()?JsonNull.INSTANCE:new JsonPrimitive(s.save(player.registryAccess()).toString());}
    private static JsonArray inventory(){JsonArray a=new JsonArray();for(int i=0;i<player.getInventory().getContainerSize();i++)a.add(stack(player.getInventory().getItem(i)));return a;}
    private static JsonObject state(){JsonObject j=new JsonObject();j.addProperty("stage",stage);j.addProperty("boot",BOOT);j.addProperty("gameTime",level==null?-1:level.getGameTime());j.addProperty("attacks",attacks);j.addProperty("acceptedHits",hits);j.addProperty("logoutCount",logoutCount);if(metadata!=null)j.add("metadata",metadata.deepCopy());if(player!=null){j.add("inventory",inventory());j.add("mainHand",stack(player.getMainHandItem()));j.addProperty("openMenu",player.containerMenu.getClass().getName());}if(nativeBag!=null){j.add("wornBag",stack(bag));j.addProperty("conserved",conserved());j.addProperty("capacity",nativeBag.getContainerSize());j.addProperty("destination",destination);}if(subject!=null){j.addProperty("subjectId",subject.getId());j.addProperty("subjectHealth",subject.getHealth());}j.add("errors",errors.deepCopy());return j;}
    private static void write()throws Exception{JsonObject j=new JsonObject();j.addProperty("status",errors.isEmpty()?(finished?"passed":"running"):"failed");j.addProperty("boot",BOOT);j.addProperty("scope","Real vanilla client attacks with exact native worn bag, protected/full controls, one transfer, normal logout/save/new JVM. Synthetic equipment/preferences/capacity setup and native UI opening. No loaded-bag/1UP rerun, generic backpacks, protected drops, Better Combat, full pack or crash-injection claim.");j.add("checks",checks.deepCopy());j.add("events",events.deepCopy());j.add("errors",errors.deepCopy());j.add("lastState",state());if(metadata!=null)j.add("metadata",metadata.deepCopy());if(restart!=null)j.add("restartComparison",restart.deepCopy());Files.createDirectories(DIR);Files.writeString(DIR.resolve("server-"+BOOT+".json"),StellarConfig.GSON.toJson(j));}
    private static void check(String name,boolean passed){require(passed,name);JsonObject j=new JsonObject();j.addProperty("check",name);j.addProperty("passed",true);checks.add(j);System.out.println("STELLAR_WORN_BACKPACK_CHECK "+name);}
    private static void require(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    private static void fail(Exception x){if(errors.size()<8)errors.add(x.toString());stage="failed";shutdown=100;System.err.println("STELLAR_WORN_BACKPACK_FAILED "+x);x.printStackTrace(System.err);try{write();}catch(Exception ignored){}}
    public static final class Observer{
        @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p&&USER.equals(p.getGameProfile().getName()))try{WornBackpackEvidence.login(p);}catch(Exception x){fail(x);}}
        @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity()==player){logoutCount++;try{write();}catch(Exception x){fail(x);}}}
        @SubscribeEvent public void tick(ServerTickEvent.Post e){try{WornBackpackEvidence.tick(e);}catch(Exception x){fail(x);}}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public void attack(AttackEntityEvent e){if(e.getEntity()==player&&e.getTarget()==subject){attacks++;attackStack=player.getMainHandItem();JsonObject j=new JsonObject();j.addProperty("kind","actual_server_attack_entity_event");j.addProperty("tick",level.getGameTime());j.add("attackingHand",stack(attackStack));events.add(j);}}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void hurt(LivingDamageEvent.Post e){if(e.getEntity()==subject&&e.getSource().getDirectEntity()==player&&e.getNewDamage()>0){hits++;JsonObject j=new JsonObject();j.addProperty("kind","actual_accepted_player_damage");j.addProperty("amount",e.getNewDamage());j.addProperty("tick",level.getGameTime());j.add("afterInventory",inventory());events.add(j);}}
    }
}
