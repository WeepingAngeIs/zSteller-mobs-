package dev.anya.stellarmobs.evidence;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.MobState;
import dev.anya.stellarmobs.core.StellarEngine;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One native base trait-count maximum and matched natural control, exact test.7.
 * Reads production decisions; never writes config, ownership or checked tags,
 * invokes a spawn/roll/finalize method, or posts a synthetic spawn event. */
public final class TraitCountEvidence {
    public static final String TYPE = "minecraft:zombie";
    private static final Path DIR = Path.of("stellar-editor-evidence");
    private static final Map<UUID, JsonObject> births = new LinkedHashMap<>(), afters = new LinkedHashMap<>();
    private static final List<Pending> pending = new ArrayList<>();
    private static final JsonArray events = new JsonArray(), errors = new JsonArray();
    private static ServerPlayer player;
    private static ServerLevel level;
    private static Field engineStates;
    private static JsonObject baseline, boundedConfig, boundedProof, controlProof;
    private static Mob bounded, control;
    private static String phase = "uninitialized";
    private static long phaseStart;
    private static int assessed, countedZombies;
    private static final JsonObject histogram = new JsonObject();
    private record Pending(Mob mob, long tick) {}
    private TraitCountEvidence() {}
    public static boolean enabled() { return Boolean.getBoolean("stellarmobs.evidence.traitCount"); }
    public static void register() { NeoForge.EVENT_BUS.register(new Observer()); }

    public static void initialize(ServerPlayer p) throws Exception {
        require(player == null && !OperatorNaturalEvidence.enabled() && !OperatorPersistenceEvidence.enabled() && !EntityExclusionEvidence.enabled(), "Wrong or repeated fixture mode");
        require(OperatorNaturalEvidence.SHA.equals(VisualEvidence.productionArtifact().get("loadedJarSha256").getAsString()), "Not exact packaged test.7");
        player = p; level = p.serverLevel(); baseline = config();
        require(!ConfigStore.get().enabled && ConfigStore.get().revision == 0 && ConfigStore.get().entities.containsKey(TYPE)
                && ConfigStore.get().rule(TYPE).enabled && ConfigStore.get().rule(TYPE).spawnChance == -1, "Packaged zombie defaults differ");
        engineStates = StellarEngine.class.getDeclaredField("states"); engineStates.setAccessible(true);
        require(active() == 0, "Fresh world contains Stellar mobs");
        // Retained synthetic natural-spawn arena, >24 blocks from the real player.
        for (int x = 32; x < 96; x++) for (int z = -48; z < 48; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 64, z), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, 68, z), Blocks.STONE.defaultBlockState());
        }
        level.setDayTime(18000);
        p.setGameMode(GameType.SURVIVAL); p.getAbilities().invulnerable = true; p.onUpdateAbilities();
        phase = "awaiting_operator"; write();
    }

    public static void action(String action) throws Exception {
        require(player != null && errors.isEmpty(), "Trait-count observer unavailable: " + errors);
        switch (action) {
            case "count:start_bounded" -> {
                require(phase.equals("awaiting_operator"), "Wrong bounded transition");
                rules(2, 1); boundedConfig = config();
                phase = "bounded"; phaseStart = level.getGameTime(); spawn(true);
            }
            case "count:start_control" -> {
                require(phase.equals("bounded_ready") && pending.isEmpty(), "Maximum-two result incomplete");
                rules(3, 2);
                JsonObject a = boundedConfig.deepCopy(), b = config();
                for (String key : List.of("maxTraits", "revision")) { a.remove(key); b.remove(key); }
                require(a.equals(b), "Matched control changed more than maximum traits and revision");
                require(owned(bounded) && checked(bounded) && traitCount(bounded) == 2, "Existing bounded subject changed after Apply");
                phase = "control"; phaseStart = level.getGameTime(); spawn(true);
            }
            case "count:finish" -> {
                require(phase.equals("control_ready") && pending.isEmpty() && boundedProof != null && controlProof != null, "Matched count result incomplete");
                rules(3, 2);
                require(owned(bounded) && owned(control) && checked(bounded) && checked(control)
                        && traitCount(bounded) == 2 && traitCount(control) == 3, "Final pair changed unexpectedly");
                require(!bounded.getUUID().equals(control.getUUID()), "Matched control reused the same mob");
                phase = "passed";
            }
            default -> throw new IllegalArgumentException("Unknown trait-count action");
        }
        write();
    }

    /** Only native fixed global setup, nested-tier isolation, max and revision may differ. */
    public static boolean unrelatedEqual(JsonObject before, JsonObject after) {
        JsonObject a = before.deepCopy(), b = after.deepCopy();
        for (String key : List.of("enabled", "spawnChance", "ultraChance", "infernalChance", "maxTraits", "revision")) { a.remove(key); b.remove(key); }
        return a.equals(b);
    }
    private static JsonObject config() { return StellarConfig.GSON.toJsonTree(ConfigStore.get()).getAsJsonObject(); }
    private static void rules(int maximum, long revision) {
        StellarConfig c = ConfigStore.get();
        require(c.enabled && c.spawnChance == 1 && c.revision == revision && c.minTraits == 2 && c.maxTraits == maximum
                && c.ultraChance == 0 && c.infernalChance == 0 && c.rule(TYPE).enabled && c.rule(TYPE).spawnChance == -1
                && unrelatedEqual(baseline, config()), "Native maximum or fixed control rules differ");
        require(c.validate().isEmpty() && c.blockWhenLegacyInstalled && !StellarEngine.legacyPresent(), "Safeguard or dependency differs");
    }
    private static void spawn(boolean value) { level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(value, level.getServer()); }
    private static int active() throws Exception {
        Object value = engineStates.get(null); require(value instanceof Map<?, ?>, "Unexpected production active collection");
        int count = 0;
        for (Object key : ((Map<?, ?>) value).keySet()) if (key instanceof Mob mob && !mob.isRemoved() && mob.level() == level) count++;
        return count;
    }

    private static void finalized(FinalizeSpawnEvent event, boolean before) throws Exception {
        Mob mob = event.getEntity();
        if (player == null || !errors.isEmpty() || mob.level() != level || !(mob instanceof Enemy)
                || (!phase.equals("bounded") && !phase.equals("control")) || event.getSpawnType() != MobSpawnType.NATURAL) return;
        require(mob.getX() >= 32 && mob.getX() < 96 && mob.getZ() >= -48 && mob.getZ() < 48
                && mob.getY() >= 65 && mob.getY() <= 70, "Natural hostile outside bounded arena");
        boolean natural = Arrays.stream(Thread.currentThread().getStackTrace()).anyMatch(f -> f.getClassName().equals("net.minecraft.world.level.NaturalSpawner"));
        require(natural && !event.isCanceled() && births.size() < 256, "Natural provenance, cancellation or observation bound failed");
        JsonObject r = entity(mob);
        r.addProperty("phase", phase); r.addProperty("moment", before ? "finalize_before" : "finalize_after");
        r.addProperty("spawnReason", event.getSpawnType().name()); r.addProperty("naturalSpawnerInStack", natural); r.addProperty("eventCanceled", event.isCanceled());
        var c = ConfigStore.get(); var rule = c.rule(type(mob));
        r.addProperty("globalEnabled", c.enabled); r.addProperty("globalChance", c.spawnChance); r.addProperty("revision", c.revision);
        r.addProperty("entityEnabled", rule.enabled); r.addProperty("entityChance", rule.spawnChance);
        r.addProperty("effectiveChance", rule.spawnChance >= 0 ? rule.spawnChance : c.spawnChance);
        r.addProperty("activeCount", active()); r.addProperty("activeCap", c.maxActivePerLevel);
        r.addProperty("minTraits", c.minTraits); r.addProperty("maxTraits", c.maxTraits);
        r.addProperty("ultraChance", c.ultraChance); r.addProperty("infernalChance", c.infernalChance);
        if (before) {
            require(!births.containsKey(mob.getUUID()), "Duplicate finalization cannot be another subject");
            if (mob.getType() == EntityType.ZOMBIE) {
                rules(phase.equals("bounded") ? 2 : 3, phase.equals("bounded") ? 1 : 2);
                require(!owned(mob) && !checked(mob) && !StellarEngine.legacyOwned(mob) && StellarEngine.eligibleForNew(mob), "Unexpected ineligible natural zombie");
                require(active() < c.maxActivePerLevel && rule.enabled && rule.spawnChance == -1 && c.spawnChance == 1, "Chance or full cap confounds trait count");
                r.addProperty("eligibleBeforeAssignment", true);
            }
            births.put(mob.getUUID(), r.deepCopy());
        } else { require(births.containsKey(mob.getUUID()), "Missing before-finalize record"); afters.put(mob.getUUID(), r.deepCopy()); }
        record(r);
    }

    private static void joined(EntityJoinLevelEvent event) throws Exception {
        if (player == null || event.getLevel() != level || !(event.getEntity() instanceof Mob mob) || !births.containsKey(mob.getUUID())) return;
        require(!event.isCanceled() && afters.containsKey(mob.getUUID()), "Natural finalization/join incomplete");
        JsonObject r = entity(mob); r.addProperty("phase", phase); r.addProperty("moment", "join"); r.addProperty("eventCanceled", false); record(r);
        pending.add(new Pending(mob, level.getGameTime() + 4));
        // Freeze only after normal finalization/join; never used as a spawn source.
        mob.setNoAi(true); mob.setNoGravity(true); mob.setPersistenceRequired();
        if (mob.getType() == EntityType.ZOMBIE && owned(mob) && traitCount(mob) == ConfigStore.get().maxTraits) spawn(false);
    }
    private static void assess(Pending p) throws Exception {
        Mob mob = p.mob; JsonObject before = births.get(mob.getUUID()), after = afters.get(mob.getUUID());
        require(mob.isAlive() && !mob.isRemoved() && level.getEntity(mob.getUUID()) == mob, "Natural subject missing before assessment");
        JsonObject r = entity(mob); r.addProperty("phase", before.get("phase").getAsString()); r.addProperty("moment", "assessed");
        r.add("before", before.deepCopy()); r.add("after", after.deepCopy());
        if (mob.getType() == EntityType.ZOMBIE) {
            int maximum = before.get("maxTraits").getAsInt(), count = traitCount(mob);
            rules(maximum, maximum == 2 ? 1 : 2);
            require(owned(mob) && checked(mob) && after.get("owned").getAsBoolean() && after.get("checked").getAsBoolean(), "Eligible 100% natural zombie was not assigned");
            require(count >= before.get("minTraits").getAsInt() && count <= maximum
                    && after.get("traitCount").getAsInt() == count, "Configured base trait maximum exceeded or assignment changed");
            require(r.getAsJsonArray("traits").equals(after.getAsJsonArray("traits")), "Traits changed between finalization and assessment");
            String bin = "maximum_" + maximum + "_count_" + count;
            histogram.addProperty(bin, histogram.has(bin) ? histogram.get(bin).getAsInt() + 1 : 1); countedZombies++;
            r.addProperty("authoritativeCause", "eligible natural assignment with configured base maximum " + maximum + "; minimum 2 and both nested-tier chances 0; active-cap headroom");
            if (maximum == 2 && count == 2 && bounded == null) { bounded = mob; boundedProof = r.deepCopy(); }
            else if (maximum == 3 && count == 3 && control == null) { control = mob; controlProof = r.deepCopy(); }
            else mob.discard();
        } else mob.discard(); // Generated background spawns are not extra rule trials.
        r.addProperty("passed", true); assessed++; record(r);
    }
    private static void tick(ServerTickEvent.Post event) throws Exception {
        if (player == null || event.getServer() != level.getServer() || !errors.isEmpty() || (!phase.equals("bounded") && !phase.equals("control"))) return;
        require(level.getGameTime() - phaseStart < 3600, "No matching natural zombie within bounded three-minute phase");
        for (var it = pending.iterator(); it.hasNext();) { Pending p = it.next(); if (level.getGameTime() >= p.tick) { assess(p); it.remove(); } }
        if (pending.isEmpty() && !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            if (phase.equals("bounded")) { require(bounded != null, "Maximum-two subject missing"); display(bounded, 0.5, "Maximum 2"); phase = "bounded_ready"; }
            else { require(control != null, "Maximum-three subject missing"); display(bounded, -2.5, "Maximum 2"); display(control, 0.5, "Maximum 3"); phase = "control_ready"; }
            write();
        }
    }
    private static void display(Mob mob, double x, String name) { mob.teleportTo(x, 65, 6.5); mob.setYRot(180); mob.setYHeadRot(180); mob.setCustomName(Component.literal(name)); mob.setCustomNameVisible(true); }
    private static String type(Mob mob) { return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString(); }
    private static boolean owned(Mob mob) { return mob.getPersistentData().contains(MobState.KEY); }
    private static int traitCount(Mob mob) { return mob.getPersistentData().getCompound(MobState.KEY).getList("traits", Tag.TAG_STRING).size(); }
    private static boolean checked(Mob mob) { return mob.getPersistentData().getBoolean("stellarmobs_checked"); }
    private static JsonObject entity(Mob mob) {
        JsonObject r = new JsonObject(); r.addProperty("uuid", mob.getUUID().toString()); r.addProperty("entityId", mob.getId()); r.addProperty("entityType", type(mob));
        r.addProperty("gameTime", level.getGameTime()); r.addProperty("x", mob.getX()); r.addProperty("y", mob.getY()); r.addProperty("z", mob.getZ());
        r.addProperty("health", mob.getHealth()); r.addProperty("maxHealth", mob.getMaxHealth()); r.addProperty("owned", owned(mob)); r.addProperty("checked", checked(mob));
        r.addProperty("legacyOwned", StellarEngine.legacyOwned(mob));
        JsonArray traits = new JsonArray(); var list = mob.getPersistentData().getCompound(MobState.KEY).getList("traits", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) traits.add(list.getString(i)); r.add("traits", traits); r.addProperty("traitCount", traits.size()); return r;
    }
    public static JsonObject summary() throws Exception {
        JsonObject r = new JsonObject(); r.addProperty("phase", phase); r.addProperty("matchedEntityType", TYPE); r.addProperty("assessedNaturalSpawns", assessed); r.addProperty("countedNaturalZombies", countedZombies); r.add("traitCountHistogram", histogram.deepCopy());
        r.addProperty("activeCount", player == null ? 0 : active()); r.add("errors", errors.deepCopy());
        if (boundedProof != null) r.add("bounded", boundedProof.deepCopy()); if (controlProof != null) r.add("control", controlProof.deepCopy());
        if (bounded != null) r.add("boundedCurrent", entity(bounded)); return r;
    }
    private static void record(JsonObject r) throws Exception {
        require(events.size() < 1100, "Event bound reached"); events.add(r.deepCopy()); Files.createDirectories(DIR);
        Files.writeString(DIR.resolve("count-events.jsonl"), r + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
    private static void write() throws Exception {
        JsonObject r = summary(); r.add("events", events.deepCopy()); r.add("productionArtifact", VisualEvidence.productionArtifact());
        r.addProperty("scope", "Native base Maximum traits 2 versus 3 on matched natural zombies; minimum 2, nested-tier chances 0, global policy and entity rules fixed. No total-count claim with tier bonuses, restart, UI matrix or parity claim.");
        Files.createDirectories(DIR); Files.writeString(DIR.resolve("count-server.json"), StellarConfig.GSON.toJson(r));
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private static void fail(Exception e) {
        if (errors.size() < 12) errors.add(e.toString()); phase = "failed"; if (level != null) spawn(false);
        System.err.println("STELLAR_TRAIT_COUNT_FAILED " + e); e.printStackTrace(System.err); try { write(); } catch (Exception ignored) {}
    }
    public static final class Observer {
        @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true) public void before(FinalizeSpawnEvent e) { try { finalized(e, true); } catch (Exception x) { fail(x); } }
        @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true) public void after(FinalizeSpawnEvent e) { try { finalized(e, false); } catch (Exception x) { fail(x); } }
        @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true) public void join(EntityJoinLevelEvent e) { try { joined(e); } catch (Exception x) { fail(x); } }
        @SubscribeEvent public void post(ServerTickEvent.Post e) { try { tick(e); } catch (Exception x) { fail(x); } }
    }
}
