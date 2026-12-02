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

/** Evidence-only observer. The normal operator editor is the only config writer.
 * NaturalSpawner is never invoked by the fixture, nor are spawn events posted,
 * mobs finalized, or Stellar ownership/rolls/state written by the fixture. */
public final class OperatorNaturalEvidence {
    public static final String SHA = "79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b";
    private static final Path DIR = Path.of("stellar-editor-evidence");
    private static final Map<UUID, JsonObject> births = new LinkedHashMap<>();
    private static final Map<UUID, JsonObject> afters = new LinkedHashMap<>();
    private static final List<Pending> pending = new ArrayList<>();
    private static final JsonArray records = new JsonArray(), checks = new JsonArray(), errors = new JsonArray();
    private static ServerPlayer player;
    private static ServerLevel level;
    private static Field engineStates;
    private static Mob positive, capControl, disabledControl;
    private static JsonObject positiveProof, capProof, disabledProof;
    private static String phase = "uninitialized", matchedType;
    private static long phaseStart;
    private static int assessed, maximumActive, capRefusals;
    private record Pending(Mob mob, JsonObject birth, long tick) {}
    private OperatorNaturalEvidence() {}
    public static boolean enabled() { return Boolean.getBoolean("stellarmobs.evidence.operatorNatural"); }
    public static void register() { NeoForge.EVENT_BUS.register(new Observer()); }

    /** Called only after EditorFlowEvidence verifies its hosted loopback scope. */
    public static void initialize(ServerPlayer p) throws Exception {
        require(player == null, "Unexpected second natural fixture login");
        player = p; level = p.serverLevel();
        require(SHA.equals(VisualEvidence.productionArtifact().get("loadedJarSha256").getAsString()), "Not exact packaged test.7");
        require(!ConfigStore.get().enabled && ConfigStore.get().revision == 0, "Fresh packaged default was not preserved");
        engineStates = StellarEngine.class.getDeclaredField("states"); engineStates.setAccessible(true);
        require(active() == 0, "Fresh fixture contains active Stellar mobs");
        // Same naturally ticking arena used by the retained lifecycle evidence.
        // Its entire spawning floor is >24 blocks from the real observing player.
        for (int x = 32; x < 96; x++) for (int z = -48; z < 48; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 64, z), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, 68, z), Blocks.STONE.defaultBlockState());
        }
        level.setDayTime(18000);
        p.setGameMode(GameType.SURVIVAL); p.getAbilities().invulnerable = true; p.onUpdateAbilities();
        phase = "awaiting_operator"; phaseStart = level.getGameTime();
        write();
    }

    public static void action(String action) throws Exception {
        require(player != null && errors.isEmpty(), "Natural observer unavailable: " + errors);
        switch (action) {
            case "natural:start_allowed" -> {
                require(phase.equals("awaiting_operator"), "Wrong allowed-phase transition");
                rules(true, 1); require(active() == 0, "Allowed trial did not start with cap headroom");
                phase = "allowed"; phaseStart = level.getGameTime(); spawn(true);
            }
            case "natural:clear_allowed" -> {
                require(phase.equals("allowed_ready") && pending.isEmpty(), "Allowed/cap evidence incomplete");
                positive.discard(); capControl.discard();
                require(active() == 0, "Active cap was not empty before disabled trial");
                check("removed_only_generated_subjects_before_disabled_control", true);
                phase = "awaiting_disabled_operator";
            }
            case "natural:start_disabled" -> {
                require(phase.equals("awaiting_disabled_operator"), "Wrong disabled-phase transition");
                rules(false, 2); require(active() == 0, "Disabled trial has no active-cap headroom");
                phase = "disabled"; phaseStart = level.getGameTime(); spawn(true);
            }
            case "natural:finish" -> {
                require(phase.equals("disabled_ready") && pending.isEmpty(), "Matched disabled trial incomplete");
                rules(false, 2); require(active() == 0 && maximumActive == 1, "Active cap result incorrect");
                require(positiveProof != null && capProof != null && disabledProof != null, "Missing natural proof");
                require(type(disabledControl).equals(matchedType), "Disabled control type mismatch");
                check("operator_rules_to_real_natural_results", true);
                phase = "passed";
            }
            default -> throw new IllegalArgumentException("Unknown natural action");
        }
        write();
    }

    private static void rules(boolean enabled, long revision) {
        StellarConfig c = ConfigStore.get();
        require(c.enabled == enabled && c.spawnChance == 1 && c.revision == revision,
                "Native operator settings/revision not active at phase boundary");
        require(c.maxActivePerLevel == 1 && c.maxHealth == 24, "Native operator caps differ");
        require(c.validate().isEmpty() && c.blockWhenLegacyInstalled && !StellarEngine.legacyPresent(), "Unexpected safeguard/dependency state");
        // Preserve the actual packaged preset, including its per-entity health
        // and modifier rules. Each observed subject below must inherit chance.
    }

    private static void spawn(boolean value) {
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(value, level.getServer());
    }

    /** Read the exact collection/count used by rollNew, without state(mob) or writes. */
    private static int active() throws Exception {
        Object value = engineStates.get(null);
        require(value instanceof Map<?, ?>, "Unexpected active-state collection");
        int count = 0;
        for (Object key : ((Map<?, ?>) value).keySet())
            if (key instanceof Mob mob && !mob.isRemoved() && mob.level() == level) count++;
        maximumActive = Math.max(maximumActive, count);
        require(count <= ConfigStore.get().maxActivePerLevel, "Production active-mob cap exceeded");
        return count;
    }

    private static void finalized(FinalizeSpawnEvent event, boolean before) throws Exception {
        Mob mob = event.getEntity();
        if (player == null || !errors.isEmpty() || mob.level() != level || !(mob instanceof Enemy)) return;
        if (!phase.equals("allowed") && !phase.equals("disabled")) return;
        // Incidental passengers/reinforcements cannot substitute for NATURAL.
        if (event.getSpawnType() != MobSpawnType.NATURAL) return;
        require(mob.getX() >= 32 && mob.getX() < 96 && mob.getZ() >= -48 && mob.getZ() < 48
                && mob.getY() >= 65 && mob.getY() <= 70, "Natural hostile outside bounded arena");
        boolean fromSpawner = Arrays.stream(Thread.currentThread().getStackTrace())
                .anyMatch(f -> f.getClassName().equals("net.minecraft.world.level.NaturalSpawner"));
        require(fromSpawner && !event.isCanceled(), "Natural provenance or cancellation check failed");
        require(births.size() < 256, "Bounded natural observation limit reached");
        JsonObject record = entity(mob);
        record.addProperty("phase", phase); record.addProperty("moment", before ? "finalize_before" : "finalize_after");
        record.addProperty("spawnReason", event.getSpawnType().name());
        record.addProperty("naturalSpawnerInStack", fromSpawner); record.addProperty("eventCanceled", event.isCanceled());
        record.addProperty("enabled", ConfigStore.get().enabled); record.addProperty("globalChance", ConfigStore.get().spawnChance);
        record.addProperty("revision", ConfigStore.get().revision); record.addProperty("activeCount", active());
        record.addProperty("activeCap", ConfigStore.get().maxActivePerLevel); record.addProperty("healthCap", ConfigStore.get().maxHealth);
        var rule = ConfigStore.get().rule(type(mob));
        require(rule.enabled && rule.spawnChance == -1, "Observed subject does not inherit the operator global chance");
        record.addProperty("entityChance", rule.spawnChance);
        record.addProperty("effectiveChance", rule.spawnChance >= 0 ? rule.spawnChance : ConfigStore.get().spawnChance);
        record.addProperty("configuredBaseHealth", rule.baseHealth);
        record.addProperty("entityHealthMultiplier", rule.healthMultiplier);
        record.addProperty("traitHealthFactor", ConfigStore.get().healthFactor);
        if (before) {
            require(!births.containsKey(mob.getUUID()), "Repeated finalize is not another spawn");
            require(StellarEngine.eligibleForNew(mob), "Unexpected ineligible natural hostile in global trial");
            record.addProperty("eligibleBeforeAssignment", true);
            births.put(mob.getUUID(), record.deepCopy());
        } else {
            require(births.containsKey(mob.getUUID()), "Missing before-finalize observation");
            afters.put(mob.getUUID(), record.deepCopy());
        }
        record(record);
    }

    private static void joined(EntityJoinLevelEvent event) throws Exception {
        if (player == null || event.getLevel() != level || !(event.getEntity() instanceof Mob mob)
                || !births.containsKey(mob.getUUID())) return;
        require(!event.isCanceled() && afters.containsKey(mob.getUUID()), "Natural subject did not complete finalize/join");
        JsonObject record = entity(mob); record.addProperty("moment", "join"); record.addProperty("eventCanceled", false);
        record.addProperty("phase", phase); record(record);
        pending.add(new Pending(mob, births.get(mob.getUUID()), level.getGameTime() + 4));
        // Isolation only after normal finalization/join; never a spawn substitute.
        mob.setNoAi(true); mob.setNoGravity(true); mob.setPersistenceRequired();
    }

    private static void assess(Pending p) throws Exception {
        Mob mob = p.mob; JsonObject birth = p.birth, after = afters.get(mob.getUUID());
        require(mob.isAlive() && !mob.isRemoved(), "Natural subject lost before assessment");
        require(level.getEntity(mob.getUUID()) == mob, "Natural subject not present in authoritative level");
        JsonObject actual = entity(mob); actual.addProperty("moment", "assessed");
        actual.addProperty("phase", birth.get("phase").getAsString());
        actual.add("before", birth.deepCopy()); actual.add("after", after.deepCopy());
        boolean owned = actual.get("owned").getAsBoolean(), checked = actual.get("checked").getAsBoolean();
        if (birth.get("enabled").getAsBoolean()) {
            rules(true, 1);
            if (birth.get("activeCount").getAsInt() == 0) {
                require(owned && checked && positive == null, "Eligible 100% natural spawn was not the single assigned subject");
                int traits = actual.getAsJsonArray("traits").size();
                require(traits >= ConfigStore.get().minTraits && traits <= 12, "Assigned trait count exceeds bounds");
                double configuredBase = birth.get("configuredBaseHealth").getAsDouble();
                double healthBase = configuredBase > 0 ? configuredBase : birth.get("maxHealth").getAsDouble();
                double uncapped = healthBase * traits * birth.get("traitHealthFactor").getAsDouble()
                        * birth.get("entityHealthMultiplier").getAsDouble();
                require(uncapped > 24 && Math.abs(mob.getMaxHealth() - 24) < 1e-6, "Health cap was not exercised and respected");
                actual.addProperty("uncappedDesiredHealth", uncapped);
                actual.addProperty("authoritativeCause", "eligible inherited global chance 1.0 with active-count 0 below cap 1");
                positive = mob; matchedType = type(mob); positiveProof = actual.deepCopy();
                check("allowed_natural_spawn_at_operator_100_percent", true);
                check("health_cap_24_actually_clamped", true);
            } else {
                require(birth.get("activeCount").getAsInt() == 1 && !owned && checked,
                        "Full-cap eligible natural spawn was assigned or never evaluated");
                actual.addProperty("authoritativeCause", "active-count 1 meets configured cap 1; enabled and effective chance remain 1.0");
                capRefusals++;
                if (capControl == null && matchedType != null && type(mob).equals(matchedType)) {
                    capControl = mob; capProof = actual.deepCopy(); check("matched_natural_spawn_refused_at_active_cap", true);
                } else mob.discard();
            }
        } else {
            rules(false, 2);
            require(birth.get("activeCount").getAsInt() == 0 && active() == 0 && !owned && !checked,
                    "Disabled natural control was processed, assigned, or confounded by a full cap");
            actual.addProperty("authoritativeCause", "operator disabled new spawn rules; eligible natural mob, effective chance 1.0, cap headroom 0/1");
            if (disabledControl == null && type(mob).equals(matchedType)) {
                disabledControl = mob; disabledProof = actual.deepCopy(); check("matched_disabled_natural_control_with_cap_headroom", true);
            } else mob.discard();
        }
        actual.addProperty("passed", true); assessed++; record(actual);
    }

    private static void tick(ServerTickEvent.Post event) throws Exception {
        if (player == null || event.getServer() != level.getServer() || !errors.isEmpty()) return;
        active();
        if (!phase.equals("allowed") && !phase.equals("disabled")) return;
        require(level.getGameTime() - phaseStart < 3600, "No matched natural-spawn result within bounded three-minute phase");
        for (var iterator = pending.iterator(); iterator.hasNext();) {
            Pending p = iterator.next(); if (level.getGameTime() < p.tick) continue;
            assess(p); iterator.remove();
        }
        if (phase.equals("allowed") && positive != null && capControl != null) spawn(false);
        if (phase.equals("disabled") && disabledControl != null) spawn(false);
        if (pending.isEmpty() && !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
            if (phase.equals("allowed")) {
                display(positive, 0.5, "Natural 100%: assigned");
                display(capControl, -2.5, "Natural cap control: unassigned");
                require(active() == 1, "Active positive disappeared before capture"); phase = "allowed_ready";
            } else {
                display(disabledControl, 0.5, "Natural disabled control: unassigned"); phase = "disabled_ready";
            }
            write();
        }
    }

    private static void display(Mob mob, double x, String name) {
        // Record natural coordinates before moving the generated subject for a
        // readable original framebuffer; movement is never presented as birth.
        mob.teleportTo(x, 65, 6.5); mob.setYRot(180); mob.setYHeadRot(180);
        mob.setCustomName(Component.literal(name)); mob.setCustomNameVisible(true);
    }
    private static String type(Mob mob) { return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString(); }
    private static JsonObject entity(Mob mob) {
        JsonObject r = new JsonObject(); r.addProperty("uuid", mob.getUUID().toString()); r.addProperty("entityId", mob.getId());
        r.addProperty("entityType", type(mob)); r.addProperty("gameTime", level.getGameTime());
        r.addProperty("x", mob.getX()); r.addProperty("y", mob.getY()); r.addProperty("z", mob.getZ());
        r.addProperty("health", mob.getHealth()); r.addProperty("maxHealth", mob.getMaxHealth());
        r.addProperty("owned", mob.getPersistentData().contains(MobState.KEY));
        r.addProperty("checked", mob.getPersistentData().getBoolean("stellarmobs_checked"));
        r.addProperty("legacyOwned", StellarEngine.legacyOwned(mob));
        JsonArray traits = new JsonArray(); var list = mob.getPersistentData().getCompound(MobState.KEY).getList("traits", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) traits.add(list.getString(i)); r.add("traits", traits); return r;
    }
    public static JsonObject summary() throws Exception {
        JsonObject r = new JsonObject(); r.addProperty("phase", phase); r.addProperty("assessedNaturalSpawns", assessed);
        r.addProperty("activeCount", player == null ? 0 : active()); r.addProperty("maximumActiveCount", maximumActive);
        r.addProperty("capRefusals", capRefusals); r.addProperty("matchedEntityType", matchedType);
        r.add("checks", checks.deepCopy()); r.add("errors", errors.deepCopy());
        if (positiveProof != null) r.add("positive", positiveProof.deepCopy());
        if (capProof != null) r.add("capControl", capProof.deepCopy());
        if (disabledProof != null) r.add("disabledControl", disabledProof.deepCopy());
        return r;
    }
    private static void check(String name, boolean passed) { JsonObject c = new JsonObject(); c.addProperty("check", name); c.addProperty("passed", passed); checks.add(c); }
    private static void record(JsonObject r) throws Exception {
        require(records.size() < 1100, "Natural record bound reached"); records.add(r.deepCopy());
        Files.createDirectories(DIR); Files.writeString(DIR.resolve("natural-events.jsonl"), r + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
    private static void write() throws Exception {
        JsonObject r = summary(); r.add("events", records.deepCopy()); r.add("productionArtifact", VisualEvidence.productionArtifact());
        r.addProperty("scope", "One uninterrupted hosted standalone session; native operator input, true NATURAL event/stack/join provenance, active and health caps. No restart, pack parity, combat or UI matrix claim.");
        Files.createDirectories(DIR); Files.writeString(DIR.resolve("natural-server.json"), StellarConfig.GSON.toJson(r));
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private static void fail(Exception e) {
        if (errors.size() < 12) errors.add(e.toString()); phase = "failed";
        if (level != null) spawn(false);
        System.err.println("STELLAR_OPERATOR_NATURAL_FAILED " + e); e.printStackTrace(System.err);
        try { write(); } catch (Exception ignored) {}
    }
    public static final class Observer {
        @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true)
        public void before(FinalizeSpawnEvent e) { try { finalized(e, true); } catch (Exception ex) { fail(ex); } }
        @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true)
        public void after(FinalizeSpawnEvent e) { try { finalized(e, false); } catch (Exception ex) { fail(ex); } }
        @SubscribeEvent(priority=EventPriority.LOWEST, receiveCanceled=true)
        public void join(EntityJoinLevelEvent e) { try { joined(e); } catch (Exception ex) { fail(ex); } }
        @SubscribeEvent public void post(ServerTickEvent.Post e) { try { tick(e); } catch (Exception ex) { fail(ex); } }
    }
}
