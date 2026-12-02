package dev.anya.stellarmobs.evidence;

import com.google.gson.*;
import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.*;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Generated hosted world only. NaturalSpawner runs normally; this observer never calls
 * finalizeSpawn, rollNew, assign, or a synthetic spawn event. Fixture preset transitions
 * use ConfigStore.apply explicitly as setup, not as new editor evidence. */
public final class LifecycleEvidence {
    private static final String USER="StellarLifecycle";
    private static final String SUBJECT="ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1";
    private static final String LEGACY_SHA="331ce9d68ca4b1358368a825532666a8cf3ca2a0de2f09c953ebe8ba86b58738";
    private static final String NONCE=UUID.randomUUID().toString();
    private static final int BOOT=Integer.getInteger("stellarmobs.evidence.lifecycle.boot",1);
    private static final Path DIR=Path.of("lifecycle-evidence");
    private static final Set<String> TYPES=Set.of("minecraft:zombie","minecraft:skeleton","minecraft:creeper","minecraft:spider");
    private static final JsonArray events=new JsonArray(), checks=new JsonArray(), errors=new JsonArray(), setups=new JsonArray();
    private static final Map<UUID,JsonObject> births=new LinkedHashMap<>();
    private static final List<Pending> pending=new ArrayList<>();
    private static final Map<String,Integer> counts=new TreeMap<>();
    private static final Map<UUID,Mob> retained=new LinkedHashMap<>();
    public static Consumer<String> clientResponse=ignored->{};
    private static ServerPlayer player;
    private static ServerLevel level;
    private static Mob oldControl, selected;
    private static JsonObject metadata, baseline, oldExpected, checkpoint, restartComparison, snapshotNumberControl;
    private static String stage="waiting_login", transition, profile;
    private static boolean legacy, initialized, finished;
    private static long started, stageStart;
    private static int shutdown=-1;
    private record Pending(Mob mob,String stage,long tick) {}
    private LifecycleEvidence() {}

    public static void register(IEventBus bus) {
        bus.addListener(LifecycleEvidence::packets);
        NeoForge.EVENT_BUS.register(new Observer());
    }
    public record Request(String action) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","lifecycle_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.action,64),b->new Request(b.readUtf(64)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Reply(String json) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("stellarmobsevidence","lifecycle_reply"));
        static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,p)->b.writeUtf(p.json,131072),b->new Reply(b.readUtf(131072)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void request(String action){PacketDistributor.sendToServer(new Request(action));}
    private static void packets(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(data,ctx)->ctx.enqueueWork(()->{
            if(!(ctx.player() instanceof ServerPlayer p)||!USER.equals(p.getGameProfile().getName()))return;
            JsonObject reply=new JsonObject();reply.addProperty("action",data.action);
            try {
                scope(p);
                if(data.action.equals("prepare_persistence")) {
                    require(BOOT==1&&stage.equals("ready_active"),"Persistence setup requested out of sequence");
                    preparePersistence();
                } else if(data.action.equals("finish")) {
                    require(stage.equals(BOOT==1?"ready_persisted":"ready_after_restart"),"Finish requested before required observations");
                    verifyOld();
                    if(BOOT==1) saveCheckpoint(); else verifyRestart();
                    finished=true;stage="complete";shutdown=40;writeReport();
                } else require(data.action.equals("status"),"Unknown lifecycle action");
                reply.addProperty("ok",errors.isEmpty());reply.add("state",state());
            } catch(Exception failure){fail(failure);reply.addProperty("ok",false);reply.addProperty("error",failure.toString());}
            PacketDistributor.sendToPlayer(p,new Reply(reply.toString()));
        }));
        registrar.playToClient(Reply.TYPE,Reply.CODEC,(data,ctx)->ctx.enqueueWork(()->clientResponse.accept(data.json)));
    }
    private static void scope(ServerPlayer p) {
        require(Boolean.getBoolean("stellarmobs.evidence.lifecycle")&&"true".equals(System.getenv("GITHUB_ACTIONS")),"Hosted lifecycle property/environment missing");
        require(p.getServer() instanceof DedicatedServer&&p.getServer().getLocalIp().equals("127.0.0.1"),"Expected disposable loopback dedicated server");
        require(Path.of("").toAbsolutePath().getFileName().toString().equals("lifecycle-server"),"Unexpected lifecycle working directory");
        require(USER.equals(p.getGameProfile().getName())&&(BOOT==1||BOOT==2),"Unexpected fixture account or boot");
    }
    private static void login(ServerPlayer p) throws Exception {
        scope(p);require(!initialized,"Unexpected reconnect within one boot");player=p;level=p.serverLevel();
        profile=Objects.toString(System.getenv("STELLAR_LIFECYCLE_PROFILE"),"");
        require(Set.of("standalone","opac033","infernal12113").contains(profile),"Unknown profile");legacy=profile.equals("infernal12113");
        metadata=identity();baseline=config();
        var list=p.getServer().getPlayerList();list.getOps().add(new ServerOpListEntry(p.getGameProfile(),2,false));list.sendPlayerPermissionLevel(p);p.getServer().getCommands().sendCommands(p);
        require(p.hasPermissions(2)&&!p.hasPermissions(3),"Fixture operator is not level 2");
        p.setGameMode(GameType.SURVIVAL);p.getAbilities().invulnerable=true;p.onUpdateAbilities();p.getFoodData().setFoodLevel(20);
        p.connection.teleport(0.5,65,0.5,0,0);
        initialized=true;started=stageStart=level.getGameTime();
        if(BOOT==1) {
            require(!ConfigStore.get().enabled&&ConfigStore.get().revision==0,"First boot did not load the unchanged packaged default");
            require(!Files.exists(DIR.resolve("checkpoint.json")),"First boot fixture was not fresh");
            setupCourt();
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,p.getServer());
            level.setDayTime(18000);level.setWeatherParameters(0,24000,false,false);
            if(legacy){StellarConfig c=ConfigStore.get().copy();c.enabled=true;c.spawnChance=1;setupConfig(c,"legacy_presence_with_stellar_enabled_and_chance_one");stage="legacy";}
            else stage="off";
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true,p.getServer());
        } else {
            require(Files.isRegularFile(DIR.resolve("checkpoint.json")),"Restart checkpoint missing");
            checkpoint=JsonParser.parseString(Files.readString(DIR.resolve("checkpoint.json"))).getAsJsonObject();
            require(!NONCE.equals(checkpoint.get("bootNonce").getAsString())&&ProcessHandle.current().pid()!=checkpoint.get("processId").getAsLong(),"A new server process was not observed");
            require(config().equals(checkpoint.getAsJsonObject("config")),"Persisted config changed across restart");
            require(disk().get("sha256").equals(checkpoint.getAsJsonObject("disk").get("sha256")),"Saved config bytes changed across restart");
            require(!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING),"Checkpoint's paused natural spawning did not persist");
            stage="loading_persisted_entities";
        }
        writeReport();System.out.println("STELLAR_LIFECYCLE_LOGIN boot="+BOOT+" profile="+profile+" phase="+stage+" pid="+ProcessHandle.current().pid());
    }
    private static JsonObject identity() throws Exception {
        JsonObject result=new JsonObject(),versions=new JsonObject();
        ModList.get().getMods().forEach(m->versions.addProperty(m.getModId(),m.getVersion().toString()));result.add("versions",versions);
        for(var pin:Map.of("minecraft","1.21.1","neoforge","21.1.249","stellarmobs","0.1.0-test.2").entrySet())
            require(versions.has(pin.getKey())&&versions.get(pin.getKey()).getAsString().equals(pin.getValue()),"Wrong runtime version: "+pin.getKey());
        require(Runtime.version().feature()==21,"Expected Java 21");
        var artifact=VisualEvidence.productionArtifact();require(artifact.get("matchedWorkflowJar").getAsBoolean()&&SUBJECT.equals(artifact.get("loadedJarSha256").getAsString()),"Not the exact retained test.2 JAR");
        result.add("loadedProductionArtifact",artifact.deepCopy());
        if(!profile.equals("standalone")){require(versions.has("openpartiesandclaims")&&versions.get("openpartiesandclaims").getAsString().equals("0.33.0"),"Expected OPAC 0.33.0");result.add("opacArtifact",artifact("openpartiesandclaims"));}
        else require(!versions.has("openpartiesandclaims"),"Unexpected OPAC in standalone");
        if(legacy){require(versions.has("infernalmobs")&&versions.get("infernalmobs").getAsString().equals("1.21.1.3NF"),"Expected published Infernal Mobs 1.21.1.3NF");var a=artifact("infernalmobs");require(a.get("sha256").getAsString().equals(LEGACY_SHA),"Legacy published binary hash differs");result.add("legacyArtifact",a);}
        else require(!versions.has("infernalmobs"),"Unexpected legacy mod");
        require(!versions.has("infernalirongolems"),"Private/unverified golem binary must not enter this fixture");
        result.addProperty("javaRuntime",System.getProperty("java.runtime.version"));result.addProperty("profile",profile);
        result.addProperty("commit",System.getenv("GITHUB_SHA"));result.addProperty("run",System.getenv("GITHUB_RUN_ID"));result.addProperty("attempt",System.getenv("GITHUB_RUN_ATTEMPT"));
        result.addProperty("processId",ProcessHandle.current().pid());result.addProperty("bootNonce",NONCE);result.addProperty("boot",BOOT);
        result.addProperty("configCodeSource",Objects.toString(ConfigStore.class.getProtectionDomain().getCodeSource().getLocation()));return result;
    }
    private static JsonObject artifact(String id) throws Exception {
        Path p=ModList.get().getModFileById(id).getFile().getFilePath();require(Files.isRegularFile(p),"Dependency was not loaded as a JAR");
        JsonObject result=new JsonObject();result.addProperty("filename",p.getFileName().toString());result.addProperty("bytes",Files.size(p));result.addProperty("sha256",sha(Files.readAllBytes(p)));return result;
    }
    private static void setupCourt() {
        // Empty-air flat world. This real dark platform is 32+ blocks from the real
        // player and inside normal view/simulation distance. NaturalSpawner is not called here.
        for(int x=32;x<96;x++)for(int z=-48;z<48;z++) {
            level.setBlock(new BlockPos(x,64,z),Blocks.STONE.defaultBlockState(),2);
            level.setBlock(new BlockPos(x,68,z),Blocks.STONE.defaultBlockState(),2);
        }
        for(int x=-10;x<=10;x++)for(int z=-10;z<=14;z++) {
            level.setBlock(new BlockPos(x,64,z),((x==3||x==-3)&&z%4==0?Blocks.SEA_LANTERN:Blocks.SMOOTH_QUARTZ).defaultBlockState(),2);
            level.setBlock(new BlockPos(x,72,z),Blocks.PINK_CONCRETE.defaultBlockState(),2);
        }
    }
    private static void setupConfig(StellarConfig next,String reason) throws Exception {
        require(next.blockWhenLegacyInstalled,"Legacy safeguard cannot be disabled");
        String error=ConfigStore.apply(next,ConfigStore.get().revision);require(error==null,"Fixture preset rejected: "+error);
        JsonObject record=new JsonObject();record.addProperty("reason",reason);record.addProperty("fixtureSetupNotEditorEvidence",true);record.add("config",config());record.add("disk",disk());setups.add(record);writeReport();
    }
    private static void advance(String next) throws Exception {
        JsonObject summary=new JsonObject();summary.addProperty("check",stage+"_natural_spawn_rules");summary.addProperty("passed",true);summary.add("counts",StellarConfig.GSON.toJsonTree(counts));summary.addProperty("gameTime",level.getGameTime());checks.add(summary);
        counts.clear();transition=null;stageStart=level.getGameTime();
        if(next.equals("zero")) {StellarConfig c=ConfigStore.get().copy();c.enabled=true;c.spawnChance=0;setupConfig(c,"global_chance_zero");stage=next;}
        else if(next.equals("rules")) {
            StellarConfig c=ConfigStore.get().copy();c.spawnChance=1;
            var zombie=c.rule("minecraft:zombie");zombie.enabled=true;zombie.spawnChance=1;zombie.allow=new TreeSet<>(Set.of("bulwark","regen","poisonous"));zombie.deny=new TreeSet<>(Set.of("poisonous"));c.entities.put("minecraft:zombie",zombie);
            var skeleton=c.rule("minecraft:skeleton");skeleton.enabled=true;skeleton.spawnChance=0;c.entities.put("minecraft:skeleton",skeleton);
            var creeper=c.rule("minecraft:creeper");creeper.enabled=false;c.entities.put("minecraft:creeper",creeper);
            setupConfig(c,"global_one_with_zombie_allow_deny_skeleton_zero_creeper_disabled");stage=next;
        } else {
            require(selected!=null,"No naturally spawned persistence subject");
            selected.moveTo(0.5,65,7.5,180,0);selected.setNoAi(true);selected.setNoGravity(true);selected.setPersistenceRequired();
            if(oldControl!=null){oldControl.moveTo(3.5,65,7.5,180,0);oldExpected=entity(oldControl);}
            stage="ready_active";verifyOld();writeReport();return;
        }
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true,player.getServer());writeReport();
    }
    private static boolean tracked(Mob mob) {
        return initialized&&BOOT==1&&!finished&&mob.level()==level&&mob instanceof Enemy&&TYPES.contains(type(mob))
                &&mob.getX()>=32&&mob.getX()<96&&mob.getZ()>=-48&&mob.getZ()<48&&mob.getY()>=65&&mob.getY()<=69;
    }
    private static void finalizeRecord(FinalizeSpawnEvent event,String moment) throws Exception {
        Mob mob=event.getEntity();if(!tracked(mob)||event.getSpawnType()!=MobSpawnType.NATURAL)return;
        require(events.size()<900,"Natural observation cap exceeded");
        boolean normal=Arrays.stream(Thread.currentThread().getStackTrace()).anyMatch(f->f.getClassName().equals("net.minecraft.world.level.NaturalSpawner"));
        require(normal,"NATURAL reason did not originate from the actual NaturalSpawner stack");
        JsonObject value=entity(mob);value.addProperty("moment",moment);value.addProperty("phase",stage);value.addProperty("gameTime",level.getGameTime());value.addProperty("spawnReason",event.getSpawnType().name());value.addProperty("naturalSpawnerInStack",normal);value.addProperty("canceled",event.isCanceled());
        if(moment.equals("before")){value.addProperty("eligibleBeforeAssignment",StellarEngine.eligibleForNew(mob));births.put(mob.getUUID(),value.deepCopy());}
        events.add(value);append("natural_finalize",value);
    }
    private static void observedJoin(EntityJoinLevelEvent event) throws Exception {
        if(event.getLevel()!=level||!(event.getEntity() instanceof Mob mob)||!births.containsKey(mob.getUUID()))return;
        require(!event.isCanceled(),"Observed natural spawn join was canceled");
        JsonObject birth=births.get(mob.getUUID());String phase=birth.get("phase").getAsString();
        pending.add(new Pending(mob,phase,level.getGameTime()+4));
        JsonObject value=entity(mob);value.addProperty("moment","join");value.addProperty("phase",phase);value.addProperty("gameTime",level.getGameTime());events.add(value);append("natural_join",value);
    }
    private static void assess(Pending p) throws Exception {
        Mob mob=p.mob;String id=type(mob);JsonObject actual=entity(mob);boolean own=actual.get("stellarOwned").getAsBoolean(),checked=actual.get("checked").getAsBoolean();
        if(p.stage.equals("off"))require(!own&&!checked,"Disabled natural rules assigned or processed a mob");
        else if(p.stage.equals("zero"))require(!own&&checked,"Global-zero natural rule did not record exactly one rejected roll");
        else if(p.stage.equals("rules")) {
            if(id.equals("minecraft:zombie"))require(own&&checked&&stringSet(actual.getAsJsonArray("traits")).equals(Set.of("bulwark","regen")),"Natural zombie allow/deny or positive override failed");
            if(id.equals("minecraft:skeleton"))require(!own&&checked,"Per-entity zero did not override global one");
            if(id.equals("minecraft:creeper"))require(!own&&!checked,"Disabled entity was automatically processed");
            if(id.equals("minecraft:spider"))require(own&&checked&&!actual.getAsJsonArray("traits").isEmpty(),"Global-one inherited natural rule did not assign");
        } else if(p.stage.equals("legacy"))require(!own&&!checked&&StellarEngine.legacyPresent()&&ConfigStore.get().blockWhenLegacyInstalled,"Actual legacy presence did not block new Stellar assignment");
        else throw new IllegalStateException("Unexpected birth phase "+p.stage);
        if(p.stage.equals(stage))counts.merge(id,1,Integer::sum);
        actual.addProperty("phase",p.stage);actual.addProperty("passed",true);actual.addProperty("moment","assessed");actual.addProperty("gameTime",level.getGameTime());events.add(actual);append("natural_rule_assertion",actual);
        boolean keep=false;
        if(p.stage.equals("off")&&id.equals("minecraft:zombie")&&oldControl==null){oldControl=mob;keep=true;}
        if(p.stage.equals("rules")&&id.equals("minecraft:zombie")&&selected==null){selected=mob;keep=true;}
        if(p.stage.equals("legacy")) {
            if(oldControl==null){oldControl=mob;keep=true;}
            String marker=mob.getPersistentData().getString("InfernalMobsMod");
            if(selected==null&&mob!=oldControl&&!marker.isBlank()&&!marker.equals("notInfernal")){selected=mob;keep=true;}
        }
        if(keep){mob.setNoAi(true);mob.setNoGravity(true);mob.setPersistenceRequired();retained.put(mob.getUUID(),mob);if(mob==oldControl)oldExpected=entity(mob);}
        else mob.discard(); // Cleanup only after real natural event/rule observations.
        births.remove(mob.getUUID());
    }
    private static void tick(ServerTickEvent.Post event) throws Exception {
        if(!initialized||event.getServer()!=player.getServer())return;
        if(shutdown>=0){if(shutdown--==0){writeReport();System.out.println("STELLAR_LIFECYCLE_NORMAL_STOP boot="+BOOT+" pid="+ProcessHandle.current().pid());event.getServer().halt(false);}return;}
        if(finished||!errors.isEmpty())return;
        require(level.getGameTime()-started<6800,"Lifecycle observation exceeded the bounded boot window");
        if(stage.equals("loading_persisted_entities")) {
            selected=loaded(checkpoint.getAsJsonObject("selected"));oldControl=checkpoint.has("oldControl")?loaded(checkpoint.getAsJsonObject("oldControl")):null;
            if(selected==null||(checkpoint.has("oldControl")&&oldControl==null)){require(level.getGameTime()-stageStart<400,"Persisted UUIDs were not loaded by the normal world path");return;}
            oldExpected=checkpoint.has("oldControl")?checkpoint.getAsJsonObject("oldControl").deepCopy():null;
            verifyRestart();stage="ready_after_restart";writeReport();return;
        }
        if(stage.startsWith("ready"))return;
        for(Iterator<Pending> it=pending.iterator();it.hasNext();) {Pending p=it.next();if(level.getGameTime()>=p.tick){assess(p);it.remove();}}
        if(transition!=null&&pending.isEmpty()){advance(transition);return;}
        if(transition==null) {
            int total=counts.values().stream().mapToInt(Integer::intValue).sum();
            boolean done=switch(stage){
                case "off"->total>=4&&oldControl!=null;
                case "zero"->total>=4;
                case "rules"->TYPES.stream().allMatch(id->counts.getOrDefault(id,0)>=1)&&selected!=null;
                case "legacy"->total>=8&&selected!=null;
                default->false;
            };
            require(level.getGameTime()-stageStart<2600,"Natural spawn phase timed out: "+stage+" "+counts);
            if(done){transition=stage.equals("off")?"zero":stage.equals("zero")?"rules":"ready";level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,event.getServer());}
        }
        if(level.getGameTime()%200==0)System.out.println("STELLAR_LIFECYCLE_PROGRESS boot="+BOOT+" phase="+stage+" counts="+counts);
    }
    private static Mob loaded(JsonObject expected) {
        Entity entity=level.getEntity(UUID.fromString(expected.get("uuid").getAsString()));return entity instanceof Mob mob?mob:null;
    }
    private static void preparePersistence() throws Exception {
        if(!legacy) {
            // Prepare nontrivial persisted state with actual accepted damage events.
            // No MobState field, disabled set, deadline or persistent tag is written here.
            var traits=entity(selected).getAsJsonArray("traits");int index=-1;for(int i=0;i<traits.size();i++)if(traits.get(i).getAsString().equals("regen"))index=i;
            require(index>=0,"Natural persistence subject lacks the controlled regen trait");
            long seed=0;for(;seed<100000;seed++){var r=RandomSource.create(seed);if(r.nextDouble()<0.25&&r.nextInt(traits.size())==index)break;}
            require(seed<100000,"Could not find a fixture damage seed");
            selected.setHealth(selected.getMaxHealth()*0.28f);selected.invulnerableTime=0;selected.getRandom().setSeed(seed);
            require(selected.hurt(player.damageSources().playerAttack(player),0.5f),"Persistence preparation damage was rejected");
            require(stringSet(entity(selected).getAsJsonArray("disabled")).equals(Set.of("regen")),"Actual successful damage hit did not disable regen");
            long failSeed=0;while(RandomSource.create(failSeed).nextDouble()<0.25)failSeed++;
            selected.invulnerableTime=0;selected.getRandom().setSeed(failSeed);
            require(selected.hurt(player.damageSources().playerAttack(player),0.5f),"Second preparation damage was rejected");
            require(selected.getPersistentData().getCompound(MobState.KEY).getLong("nextFade")==level.getGameTime()+600,"Actual failed damage roll did not record its cooldown deadline");
            selected.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            check("nontrivial_state_prepared_by_real_damage_hits",true);
            // A live JsonPrimitive(Float) and its parsed decimal can compare
            // unequal as doubles while representing exactly the same float.
            // Exercise that observer control on the hosted JVM, without
            // changing the entity, to distinguish it from a persistence defect.
            JsonObject live=entity(selected),parsed=JsonParser.parseString(live.toString()).getAsJsonObject();
            snapshotNumberControl=new JsonObject();snapshotNumberControl.addProperty("liveNumberClass",live.get("health").getAsNumber().getClass().getName());snapshotNumberControl.addProperty("parsedNumberClass",parsed.get("health").getAsNumber().getClass().getName());
            snapshotNumberControl.addProperty("liveFloatAsDouble",live.get("health").getAsNumber().doubleValue());snapshotNumberControl.addProperty("parsedDecimalAsDouble",parsed.get("health").getAsNumber().doubleValue());
            snapshotNumberControl.addProperty("legacyUntypedEquality",Objects.equals(live.get("health"),parsed.get("health")));
            snapshotNumberControl.addProperty("liveFloatBits",Float.floatToIntBits(live.get("health").getAsFloat()));snapshotNumberControl.addProperty("parsedFloatBits",Float.floatToIntBits(parsed.get("health").getAsFloat()));
            snapshotNumberControl.addProperty("typedSnapshotEqual",equalPersisted(live,parsed));
            check("snapshot_json_roundtrip_preserves_exact_float_bits",equalPersisted(live,parsed));
        } else check("legacy_owned_subject_from_actual_published_mod",!selected.getPersistentData().getString("InfernalMobsMod").equals("notInfernal")&&!selected.getPersistentData().contains(MobState.KEY));
        stage="ready_persisted";saveCheckpoint();writeReport();
    }
    private static void verifyOld() {
        if(oldControl==null)return;
        JsonObject actual=entity(oldControl);require(oldExpected!=null&&equalPersisted(actual,oldExpected),"Existing natural control was changed or rerolled");
        require(!actual.get("stellarOwned").getAsBoolean(),"Existing unowned control became Stellar");
    }
    private static void saveCheckpoint() throws Exception {
        verifyOld();JsonObject value=new JsonObject();value.addProperty("bootNonce",NONCE);value.addProperty("processId",ProcessHandle.current().pid());value.addProperty("gameTime",level.getGameTime());value.addProperty("profile",profile);
        value.add("config",config());value.add("disk",disk());value.add("selected",entity(selected));if(oldControl!=null)value.add("oldControl",entity(oldControl));
        Files.createDirectories(DIR);Files.writeString(DIR.resolve("checkpoint.json"),StellarConfig.GSON.toJson(value));checkpoint=value;
    }
    private static void verifyRestart() throws Exception {
        require(config().equals(checkpoint.getAsJsonObject("config"))&&disk().get("sha256").equals(checkpoint.getAsJsonObject("disk").get("sha256")),"Config was not retained across the actual restart");
        JsonObject actual=entity(selected);boolean same=equalPersisted(actual,checkpoint.getAsJsonObject("selected"));
        // Retain the compared instant even if a later normal-stop report runs.
        restartComparison=new JsonObject();restartComparison.addProperty("passed",same);restartComparison.addProperty("beforeBoot",checkpoint.get("bootNonce").getAsString());restartComparison.addProperty("afterBoot",NONCE);restartComparison.addProperty("beforePid",checkpoint.get("processId").getAsLong());restartComparison.addProperty("afterPid",ProcessHandle.current().pid());
        restartComparison.add("before",checkpoint.get("selected").deepCopy());restartComparison.add("after",actual);restartComparison.addProperty("configDiskSha256",disk().get("sha256").getAsString());
        require(same,"Selected mob state/health/attributes changed across restart");verifyOld();
        require(level.getGameTime()>=checkpoint.get("gameTime").getAsLong(),"Saved world clock regressed");
        check("real_process_restart_config_uuid_traits_health_attributes_and_deadline",true);
    }
    private static boolean equalPersisted(JsonObject actual,JsonObject expected) {
        for(String key:List.of("uuid","type","persistentData","attributes","stellarOwned","checked","legacyOwned"))
            if(!Objects.equals(actual.get(key),expected.get(key)))return false;
        // Health is a Minecraft float. Compare its exact bits after parsing,
        // with no tolerance and without promoting differently typed Numbers.
        for(String key:List.of("health","maxHealth"))
            if(Float.floatToIntBits(actual.get(key).getAsFloat())!=Float.floatToIntBits(expected.get(key).getAsFloat()))return false;
        return actual.get("alive").getAsBoolean();
    }
    private static JsonObject entity(Mob mob) {
        JsonObject result=new JsonObject();result.addProperty("uuid",mob.getUUID().toString());result.addProperty("entityId",mob.getId());result.addProperty("type",type(mob));result.addProperty("alive",mob.isAlive()&&!mob.isRemoved());
        result.addProperty("health",mob.getHealth());result.addProperty("maxHealth",mob.getMaxHealth());result.addProperty("x",mob.getX());result.addProperty("y",mob.getY());result.addProperty("z",mob.getZ());
        var data=mob.getPersistentData();result.addProperty("persistentData",data.toString());result.addProperty("stellarOwned",data.contains(MobState.KEY));result.addProperty("checked",data.getBoolean("stellarmobs_checked"));result.addProperty("legacyOwned",StellarEngine.legacyOwned(mob));result.addProperty("legacyModifierString",data.getString("InfernalMobsMod"));
        JsonArray traits=new JsonArray(),disabled=new JsonArray();var tag=data.getCompound(MobState.KEY);var t=tag.getList("traits",Tag.TAG_STRING);var d=tag.getList("disabled",Tag.TAG_STRING);for(int i=0;i<t.size();i++)traits.add(t.getString(i));for(int i=0;i<d.size();i++)disabled.add(d.getString(i));result.add("traits",traits);result.add("disabled",disabled);result.addProperty("nextFade",tag.getLong("nextFade"));
        JsonObject attrs=new JsonObject();attrs.addProperty("maxHealth",mob.getAttributeValue(Attributes.MAX_HEALTH));attrs.addProperty("movementSpeed",mob.getAttributeValue(Attributes.MOVEMENT_SPEED));attrs.addProperty("armor",mob.getAttributeValue(Attributes.ARMOR));attrs.addProperty("knockbackResistance",mob.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));if(mob.getAttribute(Attributes.ATTACK_DAMAGE)!=null)attrs.addProperty("attackDamage",mob.getAttributeValue(Attributes.ATTACK_DAMAGE));result.add("attributes",attrs);return result;
    }
    private static String type(Mob mob){return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();}
    private static Set<String> stringSet(JsonArray array){Set<String> values=new TreeSet<>();array.forEach(e->values.add(e.getAsString()));return values;}
    private static JsonObject config(){return StellarConfig.GSON.toJsonTree(ConfigStore.get()).getAsJsonObject();}
    private static JsonObject disk() throws Exception {
        Path path=player.getServer().getWorldPath(LevelResource.ROOT).resolve("serverconfig/stellarmobs.json");byte[] bytes=Files.readAllBytes(path);require(bytes.length<=131072,"Unexpected config size");JsonObject value=new JsonObject();value.addProperty("bytes",bytes.length);value.addProperty("sha256",sha(bytes));value.add("config",JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)));require(value.get("config").equals(config()),"Active and disk config disagree");return value;
    }
    private static String sha(byte[] bytes) throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static void check(String name,boolean pass){require(pass,name);JsonObject c=new JsonObject();c.addProperty("check",name);c.addProperty("passed",true);checks.add(c);}
    private static JsonObject state() throws Exception {
        JsonObject state=new JsonObject();state.addProperty("stage",stage);state.addProperty("boot",BOOT);state.addProperty("legacy",legacy);state.addProperty("bootNonce",NONCE);state.addProperty("gameTime",level==null?-1:level.getGameTime());state.addProperty("profile",profile);
        if(metadata!=null)state.add("metadata",metadata.deepCopy());if(initialized){state.add("config",config());state.add("disk",disk());}
        if(selected!=null)state.add("selected",entity(selected));if(oldControl!=null)state.add("oldControl",entity(oldControl));state.add("counts",StellarConfig.GSON.toJsonTree(counts));state.add("errors",errors.deepCopy());return state;
    }
    private static void append(String kind,JsonObject data) throws Exception {JsonObject record=new JsonObject();record.addProperty("kind",kind);record.add("data",data);Files.createDirectories(DIR);Files.writeString(DIR.resolve("server-"+BOOT+"-events.jsonl"),record+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
    private static void writeReport() throws Exception {
        Files.createDirectories(DIR);JsonObject report=new JsonObject();report.addProperty("status",errors.isEmpty()?(finished?"passed":"running"):"failed");report.addProperty("scope","Actual NaturalSpawner events and a normal save/stop plus separate server JVM; generated fixture preset transitions are not editor tests.");
        report.addProperty("boot",BOOT);report.addProperty("bootNonce",NONCE);report.addProperty("processId",ProcessHandle.current().pid());report.addProperty("profile",profile);report.addProperty("stage",stage);
        if(metadata!=null)report.add("metadata",metadata.deepCopy());if(baseline!=null)report.add("initialConfig",baseline.deepCopy());report.add("fixtureSetups",setups.deepCopy());report.add("checks",checks.deepCopy());report.add("events",events.deepCopy());report.add("errors",errors.deepCopy());if(initialized)report.add("lastState",state());if(checkpoint!=null)report.add("checkpoint",checkpoint.deepCopy());if(restartComparison!=null)report.add("restartComparison",restartComparison.deepCopy());
        if(snapshotNumberControl!=null)report.add("snapshotNumberControl",snapshotNumberControl.deepCopy());
        Files.writeString(DIR.resolve("server-"+BOOT+".json"),StellarConfig.GSON.toJson(report));
    }
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
    private static void fail(Exception e){if(errors.size()<12)errors.add(e.toString());stage="failed";shutdown=160;System.err.println("STELLAR_LIFECYCLE_FAILED "+e);e.printStackTrace(System.err);try{writeReport();}catch(Exception ignored){}}
    public static final class Observer {
        @SubscribeEvent public void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer p&&USER.equals(p.getGameProfile().getName()))try{LifecycleEvidence.login(p);}catch(Exception e){fail(e);}}
        @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true) public void before(FinalizeSpawnEvent event){try{finalizeRecord(event,"before");}catch(Exception e){fail(e);}}
        @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true) public void after(FinalizeSpawnEvent event){try{finalizeRecord(event,"after");}catch(Exception e){fail(e);}}
        @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true) public void join(EntityJoinLevelEvent event){try{observedJoin(event);}catch(Exception e){fail(e);}}
        @SubscribeEvent public void tick(ServerTickEvent.Post event){try{LifecycleEvidence.tick(event);}catch(Exception e){fail(e);}}
    }
}
