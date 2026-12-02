package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.*;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Disposable loopback fixture. Production EntityTickEvent drives recovery, actual
 * hurt drives fade, and normal world saves carry both spent and unused state. */
public final class OneUpEvidence {
    private static final String USER="StellarOneUp",NONCE=UUID.randomUUID().toString();
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.oneup.boot",1);
    private static final Path DIR=Path.of("one-up-evidence");
    private static final JsonArray checks=new JsonArray(),events=new JsonArray(),errors=new JsonArray();
    private static final Map<String,Mob> subjects=new LinkedHashMap<>();
    private static final Map<UUID,Integer> heals=new HashMap<>(),hits=new HashMap<>();
    public static Consumer<String> clientResponse=ignored->{};
    private static ServerPlayer player;
    private static ServerLevel level;
    private static JsonObject metadata,baseline,checkpoint,restart;
    private static String stage="waiting_login",selected="used";
    private static long start,stageTick;
    private static boolean initialized,finished;
    private static int shutdown=-1;
    private OneUpEvidence(){}
    public static void register(IEventBus bus){bus.addListener(OneUpEvidence::packets);NeoForge.EVENT_BUS.register(new Observer());}
    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","one_up_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.action,64),b->new Request(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","one_up_reply"));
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
        require(Boolean.getBoolean("stellarmobs.evidence.oneup")&&p.getServer() instanceof DedicatedServer&&p.getServer().getLocalIp().equals("127.0.0.1"),"Disposable loopback dedicated server required");
        require(Path.of("").toAbsolutePath().getFileName().toString().equals("one-up-server")&&USER.equals(p.getGameProfile().getName())&&(BOOT==1||BOOT==2),"Unexpected fixture path/user/boot");
    }
    private static void login(ServerPlayer p)throws Exception{
        scope(p);require(!initialized,"Unexpected reconnect");player=p;level=p.serverLevel();metadata=identity();baseline=config();
        var list=p.getServer().getPlayerList();list.getOps().add(new ServerOpListEntry(p.getGameProfile(),2,false));list.sendPlayerPermissionLevel(p);p.getServer().getCommands().sendCommands(p);
        require(p.hasPermissions(2)&&!p.hasPermissions(3),"Expected exact op level 2");
        p.setGameMode(GameType.SURVIVAL);p.getAbilities().invulnerable=true;p.onUpdateAbilities();p.getFoodData().setFoodLevel(20);
        p.connection.teleport(.5,65,.5,0,0);initialized=true;start=stageTick=level.getGameTime();
        if(BOOT==1){
            check("packaged_default_does_not_enable_new_trait",!ConfigStore.get().enabled&&!ConfigStore.get().trait(Trait.ONE_UP).enabled&&ConfigStore.get().blockWhenLegacyInstalled);
            require(!Files.exists(DIR.resolve("checkpoint.json")),"Fixture must start clean");
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,p.getServer());
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.getServer());level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,p.getServer());level.setWeatherParameters(0,24000,false,false);
            for(int x=-10;x<=10;x++)for(int z=-8;z<=14;z++){
                level.setBlock(new BlockPos(x,64,z),(x%4==0&&z%4==0?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ).defaultBlockState(),2);
                level.setBlock(new BlockPos(x,72,z),Blocks.PINK_CONCRETE.defaultBlockState(),2);
            }
            StellarConfig c=ConfigStore.get().copy();c.traits.remove("one_up");
            String error=ConfigStore.apply(c,ConfigStore.get().revision);require(error==null,"Missing-rule import fixture rejected: "+error);
            JsonObject setup=new JsonObject();setup.addProperty("kind","fixture_import_with_new_trait_omitted");setup.add("config",config());events.add(setup);
            spawn("old",8.5,10.5,false,"Existing ordinary control");mob("old").setHealth(4);
            check("omitted_rule_cannot_implicitly_assign",!ConfigStore.get().trait(Trait.ONE_UP).enabled&&!StellarEngine.assign(mob("old"),List.of(Trait.ONE_UP))&&!mob("old").getPersistentData().contains(MobState.KEY));
            stage="ready_missing_rule";
        }else{
            require(Files.isRegularFile(DIR.resolve("checkpoint.json")),"Missing normal-save checkpoint");
            checkpoint=JsonParser.parseString(Files.readString(DIR.resolve("checkpoint.json"))).getAsJsonObject();
            require(!NONCE.equals(checkpoint.get("nonce").getAsString())&&ProcessHandle.current().pid()!=checkpoint.get("pid").getAsLong(),"Not a separate server process");
            require(config().equals(checkpoint.getAsJsonObject("config"))&&disk().get("sha256").equals(checkpoint.getAsJsonObject("disk").get("sha256")),"Saved opt-in configuration changed across restart");
            selected="faded";stage="loading_saved_entities";
        }
        write();System.out.println("STELLAR_ONE_UP_LOGIN boot="+BOOT+" pid="+ProcessHandle.current().pid()+" stage="+stage);
    }
    private static JsonObject identity(){
        JsonObject m=new JsonObject(),versions=new JsonObject();ModList.get().getMods().forEach(v->versions.addProperty(v.getModId(),v.getVersion().toString()));m.add("versions",versions);
        for(var pin:Map.of("minecraft","1.21.1","neoforge","21.1.249","stellarmobs","0.1.0-test.3").entrySet())require(versions.has(pin.getKey())&&pin.getValue().equals(versions.get(pin.getKey()).getAsString()),"Wrong runtime "+pin.getKey());
        require(Runtime.version().feature()==21,"Java 21 required");
        for(String missing:List.of("infernalmobs","infernalirongolems","bettercombat","sophisticatedbackpacks","anya_storage_plus"))require(!versions.has(missing),"Unapproved/unneeded input in fixture: "+missing);
        var artifact=VisualEvidence.productionArtifact();require(artifact.get("matchedWorkflowJar").getAsBoolean(),"Workflow hash is missing");
        m.add("loadedProductionArtifact",artifact.deepCopy());m.addProperty("javaRuntime",System.getProperty("java.runtime.version"));
        m.addProperty("commit",System.getenv("GITHUB_SHA"));m.addProperty("run",System.getenv("GITHUB_RUN_ID"));m.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));
        m.addProperty("pid",ProcessHandle.current().pid());m.addProperty("nonce",NONCE);m.addProperty("boot",BOOT);return m;
    }
    private static void spawn(String key,double x,double z,boolean assign,String title){
        Mob m=EntityType.ZOMBIE.create(level);require(m!=null,"Cannot create subject");m.moveTo(x,65,z,180,0);
        m.setNoAi(true);m.setNoGravity(true);m.setPersistenceRequired();m.setSilent(true);m.setCustomName(Component.literal(title));
        require(level.addFreshEntity(m),"Subject could not join");if(assign)require(StellarEngine.assign(m,List.of(Trait.ONE_UP)),"Explicit 1UP assignment refused");subjects.put(key,m);
    }
    private static Mob mob(String key){return Objects.requireNonNull(subjects.get(key),"Missing subject "+key);}
    private static int healCount(String key){return heals.getOrDefault(mob(key).getUUID(),0);}
    private static void action(String a)throws Exception{
        if(a.equals("status"))return;
        if(a.equals("editor_opt_in_saved")){
            require(BOOT==1&&stage.equals("ready_missing_rule"),"Opt-in observation out of sequence");
            require(ConfigStore.get().revision==2&&ConfigStore.get().traits.containsKey("one_up")&&ConfigStore.get().trait(Trait.ONE_UP).enabled,"Real op-2 Apply did not explicitly enable omitted rule");
            JsonObject expected=baseline.deepCopy();expected.addProperty("revision",2);expected.getAsJsonObject("traits").getAsJsonObject("one_up").addProperty("enabled",true);
            check("real_editor_opt_in_only_changes_new_trait_and_revision",config().equals(expected)&&disk().get("config").equals(expected));
            spawn("used",.5,6.5,true,"Candy Warden");spawn("faded",6.5,6.5,true,"Fading Warden");spawn("armed",-6.5,6.5,true,"Garden Warden");
            mob("used").setHealth(mob("used").getMaxHealth()*.25f);transition("ready_active");
        }else if(a.equals("below_threshold")){
            require(BOOT==1&&stage.equals("ready_active"),"Recovery request out of sequence");
            check("normal_ticks_hold_exact_quarter_boundary",level.getGameTime()-stageTick>=20&&mob("used").getHealth()==mob("used").getMaxHealth()*.25f&&healCount("used")==0&&!StellarEngine.state(mob("used")).tag().getBoolean("oneUpSpent"));
            mob("used").setHealth(mob("used").getMaxHealth()*.2f);transition("awaiting_recovery");
        }else if(a.equals("fade_before_use")){
            require(BOOT==1&&stage.equals("ready_spent"),"Fade request out of sequence");
            mob("used").setHealth(4);focus("faded");Mob m=mob("faded");long seed=0;while(seed<100000&&RandomSource.create(seed).nextDouble()>=.25)seed++;
            require(seed<100000,"No fade seed");m.setHealth(m.getMaxHealth()*.28f);m.invulnerableTime=0;m.getRandom().setSeed(seed);
            boolean accepted=m.hurt(player.damageSources().playerAttack(player),.5f);m.setDeltaMovement(Vec3.ZERO);
            check("actual_accepted_hit_fades_unused_trait",accepted&&hits.getOrDefault(m.getUUID(),0)==1&&StellarEngine.state(m).disabled.contains(Trait.ONE_UP)&&!StellarEngine.state(m).tag().getBoolean("oneUpSpent"));
            JsonObject e=new JsonObject();e.addProperty("kind","accepted_damage_preparation");e.addProperty("seed",seed);e.addProperty("realDamageEntry",true);e.addProperty("syntheticFixtureAttack",true);e.addProperty("manuallyWroteDisabledState",false);e.add("after",entity(m));events.add(e);
            m.setHealth(4);transition("awaiting_fade_suppression");
        }else if(a.equals("exercise_saved_charges")){
            require(BOOT==2&&stage.equals("ready_after_restart"),"Saved-charge exercise out of sequence");
            mob("used").setHealth(3);mob("faded").setHealth(3);mob("armed").setHealth(4);focus("armed");transition("awaiting_saved_charge_exercise");
        }else if(a.equals("finish")){
            require(stage.equals(BOOT==1?"ready_faded":"ready_reused"),"Finish before observations completed");
            check("ordinary_control_not_assigned",!mob("old").getPersistentData().contains(MobState.KEY)&&mob("old").getHealth()==4);
            if(BOOT==1)saveCheckpoint();stage="complete";finished=true;shutdown=40;write();
        }else throw new IllegalArgumentException("Unknown action "+a);
        write();
    }
    private static void transition(String next){stage=next;stageTick=level.getGameTime();}
    private static void focus(String key){
        int n=0;for(var e:subjects.entrySet())if(!e.getKey().equals("old")){e.getValue().moveTo(e.getKey().equals(key)?.5:-6.5+n*3,65,e.getKey().equals(key)?6.5:11.5,180,0);e.getValue().setDeltaMovement(Vec3.ZERO);n++;}selected=key;
    }
    private static void tick(ServerTickEvent.Post e)throws Exception{
        if(!initialized||e.getServer()!=player.getServer())return;
        if(shutdown>=0){if(shutdown--==0){write();System.out.println("STELLAR_ONE_UP_NORMAL_STOP boot="+BOOT+" pid="+ProcessHandle.current().pid());e.getServer().halt(false);}return;}
        if(finished||!errors.isEmpty())return;
        require(level.getGameTime()-start<5200,"Bounded fixture window expired: "+stage);
        if(stage.equals("loading_saved_entities")){
            for(var entry:checkpoint.getAsJsonObject("subjects").entrySet()){
                UUID uuid=UUID.fromString(entry.getValue().getAsJsonObject().get("uuid").getAsString());Entity found=level.getEntity(uuid);
                if(found instanceof Mob m)subjects.put(entry.getKey(),m);
            }
            if(subjects.size()!=4){require(level.getGameTime()-stageTick<400,"Saved entity UUIDs failed to load normally");return;}
            restart=new JsonObject();restart.addProperty("beforePid",checkpoint.get("pid").getAsLong());restart.addProperty("afterPid",ProcessHandle.current().pid());restart.addProperty("beforeNonce",checkpoint.get("nonce").getAsString());restart.addProperty("afterNonce",NONCE);
            restart.add("before",checkpoint.get("subjects").deepCopy());restart.add("after",entities());
            for(var entry:checkpoint.getAsJsonObject("subjects").entrySet())check("restart_exact_"+entry.getKey(),same(entity(mob(entry.getKey())),entry.getValue().getAsJsonObject()));
            check("restart_spent_faded_and_unused_states",StellarEngine.state(mob("used")).tag().getBoolean("oneUpSpent")&&!StellarEngine.state(mob("used")).active(Trait.ONE_UP)&&!StellarEngine.state(mob("faded")).tag().getBoolean("oneUpSpent")&&!StellarEngine.state(mob("faded")).active(Trait.ONE_UP)&&!StellarEngine.state(mob("armed")).tag().getBoolean("oneUpSpent")&&StellarEngine.state(mob("armed")).active(Trait.ONE_UP));
            restart.addProperty("passed",true);transition("ready_after_restart");write();
        }else if(level.getGameTime()-stageTick>=10){
            if(stage.equals("awaiting_recovery")){
                check("normal_entity_ticks_consume_one_charge",healCount("used")==1&&mob("used").getHealth()==mob("used").getMaxHealth()&&StellarEngine.state(mob("used")).tag().getBoolean("oneUpSpent")&&!StellarEngine.state(mob("used")).active(Trait.ONE_UP));
                transition("ready_spent");write();
            }else if(stage.equals("awaiting_fade_suppression")){
                check("normal_ticks_keep_faded_unused_charge_inactive",mob("faded").getHealth()==4&&healCount("faded")==0&&!StellarEngine.state(mob("faded")).tag().getBoolean("oneUpSpent"));
                check("normal_ticks_do_not_recover_spent_subject_again",mob("used").getHealth()==4&&healCount("used")==1);transition("ready_faded");write();
            }else if(stage.equals("awaiting_saved_charge_exercise")){
                check("spent_and_faded_charges_do_not_reset_on_process_restart",mob("used").getHealth()==3&&mob("faded").getHealth()==3&&healCount("used")==0&&healCount("faded")==0);
                check("unused_saved_charge_activates_once_after_restart",mob("armed").getHealth()==mob("armed").getMaxHealth()&&healCount("armed")==1&&StellarEngine.state(mob("armed")).tag().getBoolean("oneUpSpent"));
                transition("ready_reused");write();
            }
        }
    }
    private static JsonObject entity(Mob m){
        JsonObject j=new JsonObject();j.addProperty("uuid",m.getUUID().toString());j.addProperty("entityId",m.getId());j.addProperty("health",m.getHealth());j.addProperty("maxHealth",m.getMaxHealth());j.addProperty("alive",m.isAlive());
        j.addProperty("persistentData",m.getPersistentData().toString());j.addProperty("stellarOwned",m.getPersistentData().contains(MobState.KEY));j.addProperty("legacyOwned",StellarEngine.legacyOwned(m));
        JsonObject attributes=new JsonObject();attributes.addProperty("maxHealth",m.getAttributeValue(Attributes.MAX_HEALTH));attributes.addProperty("armor",m.getAttributeValue(Attributes.ARMOR));attributes.addProperty("speed",m.getAttributeValue(Attributes.MOVEMENT_SPEED));j.add("attributes",attributes);
        var s=StellarEngine.state(m);j.add("traits",StellarConfig.GSON.toJsonTree(s==null?List.of():s.traits.stream().map(Trait::id).toList()));j.add("disabled",StellarConfig.GSON.toJsonTree(s==null?List.of():s.disabled.stream().map(Trait::id).toList()));
        j.addProperty("oneUpSpent",s!=null&&s.tag().getBoolean("oneUpSpent"));j.addProperty("healingEventsThisProcess",heals.getOrDefault(m.getUUID(),0));j.addProperty("acceptedHitsThisProcess",hits.getOrDefault(m.getUUID(),0));return j;
    }
    private static boolean same(JsonObject actual,JsonObject expected){
        for(String key:List.of("uuid","persistentData","stellarOwned","legacyOwned","traits","disabled","oneUpSpent","attributes"))if(!Objects.equals(actual.get(key),expected.get(key)))return false;
        for(String key:List.of("health","maxHealth"))if(Float.floatToIntBits(actual.get(key).getAsFloat())!=Float.floatToIntBits(expected.get(key).getAsFloat()))return false;
        return actual.get("alive").getAsBoolean();
    }
    private static JsonObject entities(){JsonObject j=new JsonObject();subjects.forEach((key,m)->j.add(key,entity(m)));return j;}
    private static JsonObject config(){return StellarConfig.GSON.toJsonTree(ConfigStore.get()).getAsJsonObject();}
    private static JsonObject disk()throws Exception{
        Path file=player.getServer().getWorldPath(LevelResource.ROOT).resolve("serverconfig/stellarmobs.json");byte[] data=Files.readAllBytes(file);JsonObject j=new JsonObject();
        j.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)));j.add("config",JsonParser.parseString(new String(data,java.nio.charset.StandardCharsets.UTF_8)));require(j.get("config").equals(config()),"Disk and active config differ");return j;
    }
    private static JsonObject state()throws Exception{
        JsonObject j=new JsonObject();j.addProperty("stage",stage);j.addProperty("boot",BOOT);j.addProperty("nonce",NONCE);j.addProperty("gameTime",level==null?-1:level.getGameTime());j.addProperty("selectedKey",selected);
        if(metadata!=null)j.add("metadata",metadata.deepCopy());if(initialized){j.add("config",config());j.add("disk",disk());j.add("subjects",entities());if(subjects.containsKey(selected))j.add("selected",entity(mob(selected)));}j.add("errors",errors.deepCopy());return j;
    }
    private static void saveCheckpoint()throws Exception{
        checkpoint=new JsonObject();checkpoint.addProperty("pid",ProcessHandle.current().pid());checkpoint.addProperty("nonce",NONCE);checkpoint.add("config",config());checkpoint.add("disk",disk());checkpoint.add("subjects",entities());Files.createDirectories(DIR);Files.writeString(DIR.resolve("checkpoint.json"),StellarConfig.GSON.toJson(checkpoint));
    }
    private static void write()throws Exception{
        JsonObject j=new JsonObject();j.addProperty("status",errors.isEmpty()?(finished?"passed":"running"):"failed");j.addProperty("scope","Normal entity ticks and accepted damage in a disposable dedicated server, then normal save/stop and a new JVM. Controlled health/seed/assignment are fixture preparation, not natural-spawn or human-combat coverage.");
        j.addProperty("boot",BOOT);j.addProperty("stage",stage);j.add("checks",checks.deepCopy());j.add("events",events.deepCopy());j.add("errors",errors.deepCopy());if(metadata!=null)j.add("metadata",metadata.deepCopy());if(baseline!=null)j.add("initialConfig",baseline.deepCopy());
        if(initialized)j.add("lastState",state());if(checkpoint!=null)j.add("checkpoint",checkpoint.deepCopy());if(restart!=null)j.add("restartComparison",restart.deepCopy());Files.createDirectories(DIR);Files.writeString(DIR.resolve("server-"+BOOT+".json"),StellarConfig.GSON.toJson(j));
    }
    private static void check(String name,boolean passed){require(passed,name);JsonObject j=new JsonObject();j.addProperty("check",name);j.addProperty("passed",true);checks.add(j);System.out.println("STELLAR_ONE_UP_CHECK "+name);}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
    private static void fail(Exception x){if(errors.size()<8)errors.add(x.toString());stage="failed";shutdown=120;System.err.println("STELLAR_ONE_UP_FAILED "+x);x.printStackTrace(System.err);try{write();}catch(Exception ignored){}}
    public static final class Observer{
        @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p&&USER.equals(p.getGameProfile().getName()))try{OneUpEvidence.login(p);}catch(Exception x){fail(x);}}
        @SubscribeEvent public void tick(ServerTickEvent.Post e){try{OneUpEvidence.tick(e);}catch(Exception x){fail(x);}}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void heal(LivingHealEvent e){if(e.getEntity() instanceof Mob m&&subjects.containsValue(m)){heals.merge(m.getUUID(),1,Integer::sum);JsonObject j=new JsonObject();j.addProperty("kind","actual_living_heal_event");j.addProperty("amount",e.getAmount());j.addProperty("gameTime",m.level().getGameTime());j.add("subject",entity(m));events.add(j);}}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void hurt(LivingDamageEvent.Post e){if(e.getEntity() instanceof Mob m&&subjects.containsValue(m)&&e.getNewDamage()>0)hits.merge(m.getUUID(),1,Integer::sum);}
    }
}
