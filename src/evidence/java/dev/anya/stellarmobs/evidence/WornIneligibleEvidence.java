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

/** Exact test.4 refusal for ambiguous native bag identity. The fixture creates
 * two distinct bags and contents, then deliberately conflicts their IDs. Real
 * client attacks and the native bag hotkey exercise the unchanged production paths. */
public final class WornIneligibleEvidence {
    private static final String USER="StellarBadBag",NONCE=UUID.randomUUID().toString();
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.wornineligible.boot",1);
    private static final Path DIR=Path.of("worn-ineligible-evidence");
    private static final JsonArray checks=new JsonArray(),events=new JsonArray(),errors=new JsonArray();
    public static Consumer<String> clientResponse=ignored->{};
    private static ServerPlayer player;private static ServerLevel level;private static Mob subject;
    private static ItemStack bag,carried,held,expected,offhand,attackStack;private static Container nativeBag;
    private static JsonObject metadata,checkpoint,restart,guard;
    private static JsonArray expectedInventory;private static JsonElement expectedWorn,expectedCarried;
    private static String stage="waiting_login";private static long start,stageTick,attackTick,damageTick,beforeCooldown;
    private static int attacks,hits,logoutCount,shutdown=-1;
    private static boolean initialized,finished;
    private WornIneligibleEvidence(){}
    public static void register(IEventBus bus){bus.addListener(WornIneligibleEvidence::packets);NeoForge.EVENT_BUS.register(new Observer());}
    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","worn_ineligible_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.action,64),b->new Request(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","worn_ineligible_reply"));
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
        require(Boolean.getBoolean("stellarmobs.evidence.wornineligible")&&p.getServer() instanceof DedicatedServer&&p.getServer().getLocalIp().equals("127.0.0.1"),"Disposable loopback dedicated server required");
        require(Path.of("").toAbsolutePath().getFileName().toString().equals("worn-ineligible-server")&&USER.equals(p.getGameProfile().getName())&&(BOOT==1||BOOT==2),"Unexpected fixture path/user/boot");
    }
    public static JsonObject dependencies(){return WornBackpackEvidence.dependencies();}
    private static JsonObject identity(){
        JsonObject m=new JsonObject(),versions=new JsonObject();ModList.get().getMods().forEach(v->versions.addProperty(v.getModId(),v.getVersion().toString()));m.add("versions",versions);
        for(var pin:Map.of("minecraft","1.21.1","neoforge","21.1.249","stellarmobs","0.1.0-test.4","anyastorage","0.3.0-beta.9-camera","accessories","1.1.0-beta.53+1.21.1","owo","0.12.15.5-beta.1+1.21").entrySet())require(versions.has(pin.getKey())&&pin.getValue().equals(versions.get(pin.getKey()).getAsString()),"Wrong runtime "+pin.getKey());
        require(Runtime.version().feature()==21,"Java 21 required");
        for(String missing:List.of("infernalmobs","infernalirongolems","bettercombat","sophisticatedbackpacks","openpartiesandclaims","accessories_compat_layer"))require(!versions.has(missing),"Unapproved/unneeded input in fixture: "+missing);
        var artifact=VisualEvidence.productionArtifact();require(artifact.get("matchedWorkflowJar").getAsBoolean(),"Missing workflow hash");m.add("loadedProductionArtifact",artifact.deepCopy());m.add("dependencies",dependencies());
        m.addProperty("candidateSourceCommit","d4d997b595397fa78e60774780c349df4d2c43cc");m.addProperty("productionRebuilt",false);m.addProperty("javaRuntime",System.getProperty("java.runtime.version"));m.addProperty("commit",System.getenv("GITHUB_SHA"));m.addProperty("run",System.getenv("GITHUB_RUN_ID"));m.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));m.addProperty("pid",ProcessHandle.current().pid());m.addProperty("nonce",NONCE);m.addProperty("boot",BOOT);return m;
    }
    private static void login(ServerPlayer p)throws Exception{
        scope(p);require(!initialized,"Unexpected reconnect in same process");player=p;level=p.serverLevel();metadata=identity();
        p.setGameMode(GameType.SURVIVAL);require(!p.hasPermissions(2)&&!p.getAbilities().invulnerable,"Ordinary non-op vulnerable player required");p.getFoodData().setFoodLevel(20);
        p.connection.teleport(.5,65,.5,0,0);initialized=true;start=stageTick=level.getGameTime();
        require(StoreItBackpackAdapter.availability().startsWith("Exact Store It"),"Production adapter unavailable: "+StoreItBackpackAdapter.availability());
        if(BOOT==1){
            require(!Files.exists(DIR.resolve("checkpoint.json")),"Fixture must start clean");require(ConfigStore.get().blockWhenLegacyInstalled&&!ConfigStore.get().enabled,"Legacy/global default changed");
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.getServer());level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.getServer());level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,p.getServer());
            for(int x=-8;x<=8;x++)for(int z=-6;z<=10;z++){level.setBlock(new BlockPos(x,64,z),(x%4==0&&z%4==0?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ).defaultBlockState(),2);level.setBlock(new BlockPos(x,72,z),Blocks.PINK_CONCRETE.defaultBlockState(),2);}
            StellarConfig c=ConfigStore.get().copy();c.trait(Trait.DISARM).enabled=true;c.trait(Trait.DISARM).chance=1;c.trait(Trait.DISARM).cooldownTicks=20;
            require(ConfigStore.apply(c,ConfigStore.get().revision)==null,"Fixture Disarm settings rejected");transition("ready_prepare");
        }else{
            checkpoint=JsonParser.parseString(Files.readString(DIR.resolve("checkpoint.json"))).getAsJsonObject();
            require(!NONCE.equals(checkpoint.get("nonce").getAsString())&&ProcessHandle.current().pid()!=checkpoint.get("pid").getAsLong(),"Not a new server JVM");
            expectedInventory=checkpoint.getAsJsonArray("inventory").deepCopy();expectedWorn=checkpoint.get("wornBag").deepCopy();expectedCarried=checkpoint.get("carriedBag").deepCopy();
            check("reload_complete_player_inventory_and_carried_bag_equal",inventory().equals(expectedInventory));
            check("reload_stellar_config_equal",StellarConfig.GSON.toJsonTree(ConfigStore.get()).equals(checkpoint.get("config")));
            resolveWorn();carried=player.getInventory().getItem(9);held=player.getMainHandItem();expected=held.copy();offhand=player.getOffhandItem().copy();
            check("reload_both_bags_every_component_and_identity_equal",stack(bag).equals(expectedWorn)&&stack(carried).equals(expectedCarried));
            check("reload_attacking_hand_seven_original_components",stack(held).equals(checkpoint.get("attackingStack"))&&held.getCount()==7);
            check("reload_native_preference_retained",protectedSlots()==checkpoint.get("protectedSlots").getAsLong()&&!protectedSlot());
            check("reload_duplicate_identity_not_repaired_or_copied",sameBagId()&&!unique(bag)&&conserved());
            restart=new JsonObject();restart.addProperty("beforePid",checkpoint.get("pid").getAsLong());restart.addProperty("afterPid",ProcessHandle.current().pid());restart.addProperty("beforeNonce",checkpoint.get("nonce").getAsString());restart.addProperty("afterNonce",NONCE);restart.addProperty("completeInventoryAndBothBagsEqual",true);
            transition("loading_saved_subject");
        }write();
    }
    private static Object profile()throws Exception{return Class.forName("dev.anya.storage.Profiles").getMethod("of",ServerPlayer.class).invoke(null,player);}
    private static boolean protectedSlot()throws Exception{Object p=profile();return (boolean)p.getClass().getMethod("protectedSlot",int.class).invoke(p,player.getInventory().selected);}
    private static long protectedSlots()throws Exception{Object p=profile();return p.getClass().getField("protectedSlots").getLong(p);}
    private static CompoundTag bagData(ItemStack stack)throws Exception{return (CompoundTag)Class.forName("dev.anya.storage.BagInventory").getMethod("data",ItemStack.class).invoke(null,stack);}
    private static boolean unique(ItemStack stack)throws Exception{return (boolean)Class.forName("dev.anya.storage.BackpackAccess").getMethod("unique",ServerPlayer.class,ItemStack.class).invoke(null,player,stack);}
    private static boolean sameBagId()throws Exception{var a=bagData(bag);var b=bagData(carried);return a.hasUUID("BagId")&&b.hasUUID("BagId")&&a.getUUID("BagId").equals(b.getUUID("BagId"));}
    private static void resolveWorn()throws Exception{
        List<?> worn=(List<?>)Class.forName("dev.anya.storage.BackpackAccess").getMethod("equipped",ServerPlayer.class).invoke(null,player);require(worn.size()==1,"Exactly one physical worn source required");Object source=worn.getFirst();
        require((int)source.getClass().getMethod("playerSlot").invoke(source)==-1,"Expected native worn source");bag=(ItemStack)source.getClass().getMethod("stack").invoke(source);
        JsonElement before=stack(bag);nativeBag=(Container)source.getClass().getMethod("open",ServerPlayer.class).invoke(source,player);
        require(stack(bag).equals(before),"Read-only native handle query initialized or changed the bag");
    }
    private static void prepare()throws Exception{
        require(stage.equals("ready_prepare"),"Preparation out of sequence");player.getInventory().clearContent();player.getInventory().selected=0;
        Item item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("anyastorage","backpack"));require(item!=Items.AIR,"Native backpack absent");
        bag=new ItemStack(item);bag.set(DataComponents.CUSTOM_NAME,Component.literal("Worn identity sentinel"));Class.forName("dev.anya.storage.BagInventory").getMethod("initialize",ItemStack.class).invoke(null,bag);
        Class<?> capClass=Class.forName("io.wispforest.accessories.api.AccessoriesCapability");Object cap=capClass.getMethod("get",LivingEntity.class).invoke(null,player);require(cap!=null,"Native capability absent");
        Object back=((Map<?,?>)capClass.getMethod("getContainers").invoke(cap)).get("back");require(back!=null,"Native back slot absent");
        Container worn=(Container)Class.forName("io.wispforest.accessories.api.AccessoriesContainer").getMethod("getAccessories").invoke(back);require(worn.getContainerSize()==1&&worn.getItem(0).isEmpty(),"Expected empty native back slot");worn.setItem(0,bag);worn.setChanged();resolveWorn();require(nativeBag.stillValid(player),"Fresh worn source invalid before fixture conflict");
        ItemStack amethyst=new ItemStack(Items.AMETHYST_SHARD,5);amethyst.set(DataComponents.CUSTOM_NAME,Component.literal("Five worn sentinels"));nativeBag.setItem(0,amethyst);
        carried=new ItemStack(item);carried.set(DataComponents.CUSTOM_NAME,Component.literal("Carried identity sentinel"));player.getInventory().setItem(9,carried);
        Container carriedView=(Container)Class.forName("dev.anya.storage.BagInventory").getConstructor(ServerPlayer.class,int.class).newInstance(player,9);ItemStack gold=new ItemStack(Items.GOLD_INGOT,3);gold.set(DataComponents.CUSTOM_NAME,Component.literal("Three carried sentinels"));carriedView.setItem(0,gold);
        require(unique(bag)&&unique(carried)&&!sameBagId(),"Fixture bags must begin as distinct valid items");
        // Deliberate identity conflict in a disposable fixture, with different
        // independently created contents. No contents are cloned or removed.
        CompoundTag data=bagData(carried);data.putUUID("BagId",bagData(bag).getUUID("BagId"));Class.forName("dev.anya.storage.BagInventory").getMethod("data",ItemStack.class,CompoundTag.class).invoke(null,carried,data);
        events.add(new JsonPrimitive("Synthetic setup gives two distinct fixture bags the same native BagId, preserving their different five-amethyst/three-gold contents. This is an invalid-identity test, not a production repair or migration."));
        held=new ItemStack(Items.DIAMOND,7);held.set(DataComponents.CUSTOM_NAME,Component.literal("Seven refused stars"));held.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);CompoundTag marker=new CompoundTag();marker.putString("fixture","worn-identity-refusal");marker.putIntArray("sentinel",new int[]{7,31,211});held.set(DataComponents.CUSTOM_DATA,CustomData.of(marker));held.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("Remain in hand when worn identity is ambiguous"))));expected=held.copy();player.setItemInHand(InteractionHand.MAIN_HAND,held);
        for(int i=1;i<36;i++)if(i!=9)player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        offhand=new ItemStack(Items.SHIELD);offhand.set(DataComponents.CUSTOM_NAME,Component.literal("Untouched offhand control"));player.setItemInHand(InteractionHand.OFF_HAND,offhand);offhand=offhand.copy();
        Object profile=profile();require(protectedSlots()==511L,"Unexpected native default preference");profile.getClass().getField("protectedSlots").setLong(profile,510L);Class.forName("dev.anya.storage.Profiles").getMethod("changed",ServerPlayer.class).invoke(null,player);
        events.add(new JsonPrimitive("Synthetic setup unprotects only selected slot zero, so this case isolates bag identity rejection instead of repeating the passing protected-slot test."));
        subject=EntityType.ZOMBIE.create(level);require(subject!=null,"Cannot create subject");subject.moveTo(.5,65,2.5,180,0);subject.setNoAi(true);subject.setNoGravity(true);subject.setPersistenceRequired();subject.setSilent(true);subject.setCustomName(Component.literal("Identity Warden"));require(level.addFreshEntity(subject)&&StellarEngine.assign(subject,List.of(Trait.DISARM)),"Disarm subject rejected");subject.setTarget(player);
        expectedInventory=inventory();expectedWorn=stack(bag);expectedCarried=stack(carried);sync();transition("ready_invalid");
    }
    private static void observeGuard()throws Exception{
        require(player.containerMenu==player.inventoryMenu&&player.getInventory().selected==0&&player.getMainHandItem()==held&&ItemStack.matches(held,expected),"Wrong attacking source");
        require(held.getItem().getClass()==Item.class&&!held.isDamageableItem()&&held.getOrDefault(DataComponents.ENCHANTMENTS,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty(),"Item outside exact adapter scope");
        for(int i=0;i<36;i++)require(!player.getInventory().getItem(i).isEmpty(),"An ordinary destination would bypass backpack fallback");
        require(!protectedSlot()&&player.inventoryMenu.getSlot(36).mayPickup(player),"Source removal/protected-slot rule would mask native identity refusal");
        Object config=Class.forName("dev.anya.storage.Config").getMethod("get").invoke(null);require(config.getClass().getField("backpacks").getBoolean(config),"Native backpacks disabled");
        var tag=bagData(bag);require(tag.hasUUID("BagId")&&tag.contains("Tier",Tag.TAG_STRING)&&tag.contains("Capacity",Tag.TAG_INT)&&bag.getCount()==1&&tag.getInt("Capacity")>=9&&tag.getInt("Capacity")<=216,"Other native identity/capacity validation would mask this guard");
        require(StellarEngine.canAffect(subject,player,Trait.DISARM,false)&&StellarEngine.state(subject).active(Trait.DISARM),"Production target/protection or trait gate refused this fixture");
        int free=0;for(int i=0;i<nativeBag.getContainerSize();i++)if(nativeBag.getItem(i).isEmpty()&&nativeBag.canPlaceItem(i,held)&&nativeBag.getMaxStackSize()>=held.getCount())free++;
        check("eligible_hand_and_free_native_capacity_isolate_identity_guard",free>0&&conserved());
        check("native_unique_false_and_both_ids_equal",sameBagId()&&!unique(bag)&&!unique(carried));
        check("native_view_invalid_without_item_mutation",!nativeBag.stillValid(player)&&unchanged());
        guard=new JsonObject();guard.addProperty("productionGuard","StoreItBackpackAdapter.move: BackpackAccess.unique(owner, wornStack) == false");guard.addProperty("nativeUnique",false);guard.addProperty("sameNativeBagId",true);guard.addProperty("equippedSources",1);guard.addProperty("eligibleEmptyBagSlots",free);guard.addProperty("sourceProtected",false);guard.addProperty("ordinaryInventoryFull",true);guard.addProperty("nativeBackpacksEnabled",true);guard.addProperty("nativeConfigRevision",config.getClass().getField("revision").getLong(config));guard.addProperty("productionOutcomeInferredFromGuardAndUnchangedState","BACKPACK_RULE; no transaction initiated");
        events.add(guard.deepCopy());System.out.println("STELLAR_WORN_INELIGIBLE_GUARD "+guard);
    }
    private static void action(String a)throws Exception{
        if(a.equals("status"))return;
        if(a.equals("prepare")){prepare();}
        else if(a.equals("arm")){
            require(stage.equals("ready_invalid")&&attacks==0&&hits==0,"Arm out of sequence");observeGuard();beforeCooldown=StellarEngine.state(subject).cooldowns.getOrDefault(Trait.DISARM,0L);attackStack=null;transition("await_refusal");
        }else if(a.equals("verify_native_denial")){
            require(stage.equals("refused"),"Native denial before observed attack");check("native_bag_key_keeps_menu_closed",player.containerMenu==player.inventoryMenu);check("native_bag_key_preserves_every_stack",unchanged()&&conserved());transition("verified_native_denial");
        }else if(a.equals("finish")){
            require(stage.equals("verified_native_denial")&&player.containerMenu==player.inventoryMenu,"Finish out of sequence");check("final_seven_stars_two_bags_and_all_contents_unchanged",unchanged()&&conserved());
            if(BOOT==1){checkpoint=new JsonObject();checkpoint.addProperty("pid",ProcessHandle.current().pid());checkpoint.addProperty("nonce",NONCE);checkpoint.addProperty("subject",subject.getUUID().toString());checkpoint.add("inventory",inventory());checkpoint.add("wornBag",stack(bag));checkpoint.add("carriedBag",stack(carried));checkpoint.add("attackingStack",stack(held));checkpoint.addProperty("protectedSlots",protectedSlots());checkpoint.add("config",StellarConfig.GSON.toJsonTree(ConfigStore.get()));Files.createDirectories(DIR);Files.writeString(DIR.resolve("checkpoint.json"),StellarConfig.GSON.toJson(checkpoint));}
            stage="complete";finished=true;shutdown=80;
        }else throw new IllegalArgumentException("Unknown action "+a);write();
    }
    private static void settleSubject(){subject.moveTo(.5,65,2.5,180,0);subject.setDeltaMovement(Vec3.ZERO);subject.setTarget(player);}
    private static void sync(){player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();}
    private static void transition(String next){stage=next;stageTick=level.getGameTime();}
    private static void tick(ServerTickEvent.Post e)throws Exception{
        if(!initialized||e.getServer()!=player.getServer())return;
        if(shutdown>=0){if(shutdown--==0){if(errors.isEmpty())check("normal_client_logout_observed",logoutCount==1);write();System.out.println("STELLAR_WORN_INELIGIBLE_NORMAL_STOP boot="+BOOT);e.getServer().halt(false);}return;}
        if(finished||!errors.isEmpty())return;require(level.getGameTime()-start<4800,"Bounded fixture window expired: "+stage);
        if(stage.equals("loading_saved_subject")){
            Entity found=level.getEntity(UUID.fromString(checkpoint.get("subject").getAsString()));if(found instanceof Mob m){subject=m;require(StellarEngine.state(m)!=null&&StellarEngine.state(m).active(Trait.DISARM),"Saved subject state lost");settleSubject();transition("ready_invalid");write();}else require(level.getGameTime()-stageTick<400,"Saved subject failed to load");
        }else if(stage.equals("await_refusal")&&hits>0&&level.getGameTime()-stageTick>=25){
            check("one_actual_client_attack_one_accepted_hit",attacks==1&&hits==1&&attackStack==held&&attackTick==damageTick);
            long cooldown=StellarEngine.state(subject).cooldowns.getOrDefault(Trait.DISARM,0L);check("production_disarm_activation_and_cooldown_observed",cooldown>beforeCooldown&&cooldown==damageTick+20);
            check("ineligible_worn_bag_retains_exact_attacking_reference",player.getMainHandItem()==held&&ItemStack.matches(held,expected));
            check("all_player_slots_and_both_bags_every_component_unchanged",unchanged());
            check("seven_stars_two_bags_distinct_contents_no_item_drop",conserved());
            check("duplicate_native_identity_remains_rejected",sameBagId()&&!unique(bag)&&!nativeBag.stillValid(player));
            settleSubject();transition("refused");write();
        }
    }
    private static boolean unchanged(){return expectedInventory!=null&&inventory().equals(expectedInventory)&&stack(bag).equals(expectedWorn)&&stack(carried).equals(expectedCarried);}
    private static boolean conserved(){
        if(expected==null||nativeBag==null||carried==null)return false;int diamonds=0,bags=0,amethysts=0,gold=0;
        List<ItemStack> roots=new ArrayList<>();for(int i=0;i<player.getInventory().getContainerSize();i++)roots.add(player.getInventory().getItem(i));roots.add(bag);
        for(ItemStack root:roots){if(root.is(bag.getItem()))bags+=root.getCount();List<ItemStack> contents=new ArrayList<>();contents.add(root);root.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).stream().forEach(contents::add);
            for(ItemStack s:contents){if(s.is(Items.DIAMOND)){if(!ItemStack.isSameItemSameComponents(s,expected))return false;diamonds+=s.getCount();}if(s.is(Items.AMETHYST_SHARD))amethysts+=s.getCount();if(s.is(Items.GOLD_INGOT))gold+=s.getCount();}}
        return diamonds==7&&bags==2&&amethysts==5&&gold==3&&ItemStack.matches(player.getOffhandItem(),offhand)&&level.getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(32)).isEmpty();
    }
    private static JsonElement stack(ItemStack s){return s.isEmpty()?JsonNull.INSTANCE:new JsonPrimitive(s.save(player.registryAccess()).toString());}
    private static JsonArray inventory(){JsonArray a=new JsonArray();for(int i=0;i<player.getInventory().getContainerSize();i++)a.add(stack(player.getInventory().getItem(i)));return a;}
    private static JsonObject state(){JsonObject j=new JsonObject();j.addProperty("stage",stage);j.addProperty("boot",BOOT);j.addProperty("gameTime",level==null?-1:level.getGameTime());j.addProperty("attacks",attacks);j.addProperty("acceptedHits",hits);j.addProperty("logoutCount",logoutCount);if(metadata!=null)j.add("metadata",metadata.deepCopy());if(player!=null){j.add("inventory",inventory());j.add("mainHand",stack(player.getMainHandItem()));j.addProperty("openMenu",player.containerMenu.getClass().getName());}if(nativeBag!=null){j.add("wornBag",stack(bag));if(carried!=null)j.add("carriedBag",stack(carried));j.addProperty("conserved",conserved());j.addProperty("unchanged",unchanged());j.addProperty("capacity",nativeBag.getContainerSize());}if(subject!=null){j.addProperty("subjectId",subject.getId());j.addProperty("subjectHealth",subject.getHealth());}if(guard!=null)j.add("observedGuard",guard.deepCopy());j.add("errors",errors.deepCopy());return j;}
    private static void write()throws Exception{JsonObject j=new JsonObject();j.addProperty("status",errors.isEmpty()?(finished?"passed":"running"):"failed");j.addProperty("boot",BOOT);j.addProperty("scope","Exact retained test.4 with one ineligible native worn identity. Real client attacks and native backpack hotkey, full snapshot/component conservation, normal logout/new JVM. Synthetic bag identity/equipment/profile setup; no rerun of passing capacity/transfer/1UP checks. No crash injection, concurrent-player stress or broad backpack coverage.");j.add("checks",checks.deepCopy());j.add("events",events.deepCopy());j.add("errors",errors.deepCopy());j.add("lastState",state());if(metadata!=null)j.add("metadata",metadata.deepCopy());if(restart!=null)j.add("restartComparison",restart.deepCopy());Files.createDirectories(DIR);Files.writeString(DIR.resolve("server-"+BOOT+".json"),StellarConfig.GSON.toJson(j));}
    private static void check(String name,boolean passed){require(passed,name);JsonObject j=new JsonObject();j.addProperty("check",name);j.addProperty("passed",true);checks.add(j);System.out.println("STELLAR_WORN_INELIGIBLE_CHECK "+name);}
    private static void require(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    private static void fail(Exception x){if(errors.size()<8)errors.add(x.toString());stage="failed";shutdown=100;System.err.println("STELLAR_WORN_INELIGIBLE_FAILED "+x);x.printStackTrace(System.err);try{write();}catch(Exception ignored){}}
    public static final class Observer{
        @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p&&USER.equals(p.getGameProfile().getName()))try{WornIneligibleEvidence.login(p);}catch(Exception x){fail(x);}}
        @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity()==player){logoutCount++;try{write();}catch(Exception x){fail(x);}}}
        @SubscribeEvent public void tick(ServerTickEvent.Post e){try{WornIneligibleEvidence.tick(e);}catch(Exception x){fail(x);}}
        @SubscribeEvent(priority=EventPriority.HIGHEST) public void attack(AttackEntityEvent e){if(e.getEntity()==player&&e.getTarget()==subject){attacks++;attackTick=level.getGameTime();attackStack=player.getMainHandItem();JsonObject j=new JsonObject();j.addProperty("kind","actual_server_attack_entity_event");j.addProperty("tick",level.getGameTime());j.add("attackingHand",stack(attackStack));events.add(j);}}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void hurt(LivingDamageEvent.Post e){if(e.getEntity()==subject&&e.getSource().getDirectEntity()==player&&e.getNewDamage()>0){hits++;damageTick=level.getGameTime();JsonObject j=new JsonObject();j.addProperty("kind","actual_accepted_player_damage");j.addProperty("amount",e.getNewDamage());j.addProperty("tick",level.getGameTime());j.addProperty("completeInventoryAndBothBagsUnchanged",unchanged());events.add(j);}}
    }
}
