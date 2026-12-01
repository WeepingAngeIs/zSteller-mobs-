package dev.anya.stellarmobs.evidence;

import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.MobState;
import dev.anya.stellarmobs.core.StellarEngine;
import dev.anya.stellarmobs.core.Trait;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual hosted spawn hooks and level joins; no claim of a full village-spawning simulation. */
@GameTestHolder("stellarmobsevidence")
@PrefixGameTestTemplate(false)
public final class SpawnGameTests {
    private static final String CHECKED = "stellarmobs_checked";
    private static final Set<String> GOLEM_DENY = Set.of("alchemist", "blast_off", "choke", "fiery",
            "ghastly", "gravity", "storm", "webber");
    private static final List<EntityType<? extends Mob>> TYPES = List.of(EntityType.SKELETON, EntityType.IRON_GOLEM);

    /** Synchronous scopes only: restore exact collection references before returning to a server tick. */
    private static final class Rules implements AutoCloseable {
        final StellarConfig c = ConfigStore.get();
        final StellarConfig before = c.copy();
        final Map<String, StellarConfig.EntityRule> entities = c.entities;
        final Map<String, StellarConfig.TraitRule> traits = c.traits;
        final Set<String> dimensions = c.deniedDimensions, tags = c.deniedPersistentTags;
        Rules() {
            c.enabled = true; c.hostileOnly = true; c.includePlayerCreatedGolems = false;
            c.spawnChance = 1; c.ultraChance = 0; c.infernalChance = 0;
            c.minTraits = 1; c.maxTraits = 1; c.maxActivePerLevel = 256;
            c.healthFactor = 1; c.maxHealth = 2048;
            c.entities = new TreeMap<>(); c.traits = new StellarConfig().traits;
            c.entities.put("minecraft:skeleton", new StellarConfig.EntityRule());
            c.entities.put("minecraft:iron_golem", new StellarConfig.EntityRule());
            c.deniedDimensions = new TreeSet<>(); c.deniedPersistentTags = new TreeSet<>();
        }
        void pool(Set<Trait> included) {
            for (Trait trait : Trait.values()) {
                c.trait(trait).enabled = included.contains(trait);
                c.trait(trait).weight = 1;
            }
        }
        @Override public void close() {
            c.enabled = before.enabled; c.hostileOnly = before.hostileOnly;
            c.includePlayerCreatedGolems = before.includePlayerCreatedGolems;
            c.spawnChance = before.spawnChance; c.ultraChance = before.ultraChance; c.infernalChance = before.infernalChance;
            c.minTraits = before.minTraits; c.maxTraits = before.maxTraits; c.maxActivePerLevel = before.maxActivePerLevel;
            c.healthFactor = before.healthFactor; c.maxHealth = before.maxHealth;
            c.entities = entities; c.traits = traits; c.deniedDimensions = dimensions; c.deniedPersistentTags = tags;
        }
    }

    private static final class Fixtures implements AutoCloseable {
        final GameTestHelper helper;
        final List<Mob> created = new ArrayList<>();
        Fixtures(GameTestHelper helper) { this.helper = helper; }
        <T extends Mob> T create(EntityType<T> type) {
            T mob = type.create(helper.getLevel());
            helper.assertTrue(mob != null, "Synthetic entity creation failed");
            created.add(mob);
            BlockPos position = helper.absolutePos(new BlockPos(5, 2, 5));
            mob.setPos(position.getX() + .5, position.getY(), position.getZ() + .5);
            mob.setNoAi(true); mob.setNoGravity(true); mob.setSilent(true); mob.setPersistenceRequired();
            return mob;
        }
        void finalizeSpawn(Mob mob) {
            EventHooks.finalizeMobSpawn(mob, helper.getLevel(),
                    helper.getLevel().getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.NATURAL, null);
            helper.assertTrue(!mob.isSpawnCancelled(), "Synthetic spawn was unexpectedly canceled");
        }
        void join(Mob mob) {
            helper.assertTrue(helper.getLevel().addFreshEntity(mob), "Synthetic entity failed to join server level");
        }
        @Override public void close() { created.forEach(Mob::discard); }
    }

    public static final class Recorder implements AutoCloseable {
        final Mob subject;
        int finalized, joined;
        Recorder(Mob subject) { this.subject = subject; NeoForge.EVENT_BUS.register(this); }
        @SubscribeEvent public void finalized(FinalizeSpawnEvent event) { if (event.getEntity() == subject) finalized++; }
        @SubscribeEvent public void joined(EntityJoinLevelEvent event) { if (event.getEntity() == subject) joined++; }
        @Override public void close() { NeoForge.EVENT_BUS.unregister(this); }
    }

    private record Snapshot(CompoundTag data, float health, float maximum, double damage, double speed, double armor) {
        static Snapshot of(Mob mob) {
            return new Snapshot(mob.getPersistentData().copy(), mob.getHealth(), mob.getMaxHealth(),
                    mob.getAttributeValue(Attributes.ATTACK_DAMAGE), mob.getAttributeValue(Attributes.MOVEMENT_SPEED),
                    mob.getAttributeValue(Attributes.ARMOR));
        }
        void unchanged(GameTestHelper helper, Mob mob, String scope) {
            helper.assertTrue(data.equals(mob.getPersistentData()), scope + " changed persistent state");
            helper.assertTrue(health == mob.getHealth() && maximum == mob.getMaxHealth(), scope + " changed health");
            helper.assertTrue(damage == mob.getAttributeValue(Attributes.ATTACK_DAMAGE)
                    && speed == mob.getAttributeValue(Attributes.MOVEMENT_SPEED)
                    && armor == mob.getAttributeValue(Attributes.ARMOR), scope + " changed damage, speed or armor");
        }
    }

    private static StellarConfig source(GameTestHelper helper) throws Exception {
        try (InputStream in = ConfigStore.class.getResourceAsStream("/presets/unyielding-candidate.json")) {
            helper.assertTrue(in != null, "Archived candidate preset missing from the production artifact");
            StellarConfig source = StellarConfig.GSON.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), StellarConfig.class);
            helper.assertTrue(source != null && source.validate().isEmpty(), "Archived candidate preset is invalid");
            return source;
        }
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void finalize_event_assigns_once_and_zero_chance_is_not_retried(GameTestHelper helper) {
        try (Rules rules = new Rules(); Fixtures fixtures = new Fixtures(helper)) {
            rules.pool(Set.of(Trait.BULWARK));
            Mob fresh = fixtures.create(EntityType.SKELETON);
            try (Recorder events = new Recorder(fresh)) {
                fixtures.finalizeSpawn(fresh);
                MobState assigned = StellarEngine.state(fresh);
                helper.assertTrue(events.finalized == 1 && assigned != null
                        && assigned.traits.equals(List.of(Trait.BULWARK)), "Registered finalize handler did not assign the new mob");
                helper.assertTrue(fresh.getPersistentData().getBoolean(CHECKED), "New spawn roll was not marked processed");
                CompoundTag data = fresh.getPersistentData().copy(); float maximum = fresh.getMaxHealth();
                fixtures.join(fresh); fixtures.finalizeSpawn(fresh);
                helper.assertTrue(events.joined == 1 && events.finalized == 2, "Actual event pipeline was not reached");
                helper.assertTrue(data.equals(fresh.getPersistentData()) && fresh.getMaxHealth() == maximum
                        && StellarEngine.state(fresh) == assigned, "Join or repeated finalization rerolled an assigned mob");
            }
            rules.c.spawnChance = 0;
            Mob declined = fixtures.create(EntityType.SKELETON); fixtures.finalizeSpawn(declined);
            helper.assertTrue(StellarEngine.state(declined) == null && declined.getPersistentData().getBoolean(CHECKED),
                    "Zero global chance did not produce a processed ordinary spawn");
            rules.c.spawnChance = 1; fixtures.join(declined); fixtures.finalizeSpawn(declined);
            helper.assertTrue(StellarEngine.state(declined) == null, "A declined spawn rerolled after a config change");
        }
        helper.succeed();
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void source_golem_forced_chance_base150_and_eight_denials_reach_spawn(GameTestHelper helper) throws Exception {
        StellarConfig archived = source(helper);
        StellarConfig.EntityRule golem = archived.rule("minecraft:iron_golem");
        helper.assertTrue(golem.enabled && golem.spawnChance == 1 && golem.baseHealth == 150
                && golem.deny.equals(GOLEM_DENY) && !archived.includePlayerCreatedGolems,
                "Archived golem rules changed without corresponding parity evidence");
        try (Rules rules = new Rules(); Fixtures fixtures = new Fixtures(helper)) {
            rules.c.entities.put("minecraft:iron_golem", golem); rules.c.spawnChance = 0;
            rules.c.minTraits = 12; rules.c.maxTraits = 12; rules.c.healthFactor = archived.healthFactor;
            Set<Trait> pool = EnumSet.of(Trait.REGEN);
            for (String denied : GOLEM_DENY) pool.add(Trait.byId(denied).orElseThrow());
            rules.pool(pool);
            IronGolem mob = fixtures.create(EntityType.IRON_GOLEM); fixtures.finalizeSpawn(mob); fixtures.join(mob);
            MobState state = StellarEngine.state(mob);
            helper.assertTrue(state != null && state.traits.equals(List.of(Trait.REGEN)),
                    "Forced golem spawn or eight-entry deny filtering did not hold");
            helper.assertTrue(mob.getMaxHealth() == 150 && mob.getHealth() == 150,
                    "Single-trait golem did not use the archived base health of 150");
            helper.assertTrue(mob.getTarget() == null && !mob.isPlayerCreated(), "Assignment changed peaceful golem target/ownership");
        }
        helper.succeed();
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void player_created_golem_is_excluded_until_explicit_opt_in(GameTestHelper helper) throws Exception {
        StellarConfig archived = source(helper);
        try (Rules rules = new Rules(); Fixtures fixtures = new Fixtures(helper)) {
            rules.c.entities.put("minecraft:iron_golem", archived.rule("minecraft:iron_golem"));
            rules.c.spawnChance = 0; rules.pool(Set.of(Trait.REGEN));
            IronGolem excluded = fixtures.create(EntityType.IRON_GOLEM); excluded.setPlayerCreated(true);
            Snapshot before = Snapshot.of(excluded); fixtures.finalizeSpawn(excluded); fixtures.join(excluded);
            helper.assertTrue(StellarEngine.state(excluded) == null, "Default rules assigned a player-created golem");
            before.unchanged(helper, excluded, "Excluded player-created golem");
            rules.c.includePlayerCreatedGolems = true;
            IronGolem optedIn = fixtures.create(EntityType.IRON_GOLEM); optedIn.setPlayerCreated(true);
            fixtures.finalizeSpawn(optedIn); fixtures.join(optedIn);
            helper.assertTrue(StellarEngine.state(optedIn) != null && optedIn.isPlayerCreated(),
                    "Explicit eligibility opt-in did not apply to a new golem or erased its ownership");
        }
        helper.succeed();
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void existing_unowned_entities_and_nbt_roundtrips_are_never_assigned_on_join(GameTestHelper helper) {
        try (Rules rules = new Rules(); Fixtures fixtures = new Fixtures(helper)) {
            rules.pool(Set.of(Trait.REGEN));
            for (EntityType<? extends Mob> type : TYPES) {
                Mob existing = fixtures.create(type);
                existing.getPersistentData().putString("synthetic_preserve", "unowned existing entity");
                existing.getAttribute(Attributes.MAX_HEALTH).setBaseValue(67);
                existing.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(9);
                existing.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.217);
                existing.getAttribute(Attributes.ARMOR).setBaseValue(6); existing.setHealth(29);
                Snapshot before = Snapshot.of(existing);
                try (Recorder events = new Recorder(existing)) {
                    fixtures.join(existing);
                    helper.assertTrue(events.joined == 1 && events.finalized == 0, "Existing join incorrectly invoked finalization");
                    before.unchanged(helper, existing, "Existing unowned join");
                }
                CompoundTag saved = existing.saveWithoutId(new CompoundTag()); existing.discard();
                Mob restored = fixtures.create(type); restored.load(saved);
                // Fresh synthetic identity avoids unrelated same-tick UUID registration rules.
                restored.setUUID(UUID.randomUUID()); fixtures.join(restored);
                before.unchanged(helper, restored, "Unowned entity NBT roundtrip and join");
                helper.assertTrue(StellarEngine.state(restored) == null && !restored.getPersistentData().contains(CHECKED),
                        "Loading unowned persistent data silently enrolled the entity");
            }
        }
        helper.succeed();
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void seeded_spawn_rolls_keep_only_one_direction_and_fill_other_traits(GameTestHelper helper) {
        try (Rules rules = new Rules()) {
            rules.c.minTraits = 12; rules.c.maxTraits = 12;
            rules.pool(EnumSet.of(Trait.BLAST_OFF, Trait.YOINK, Trait.PUSH, Trait.SIDESTEP_LEFT, Trait.SIDESTEP_RIGHT,
                    Trait.REGEN, Trait.BULWARK, Trait.POISONOUS));
            for (int sample = 0; sample < 24; sample++) try (Fixtures fixtures = new Fixtures(helper)) {
                Mob mob = fixtures.create(EntityType.SKELETON); mob.getRandom().setSeed(0x51E11A0L + sample);
                fixtures.finalizeSpawn(mob); fixtures.join(mob);
                MobState state = StellarEngine.state(mob);
                helper.assertTrue(state != null && state.traits.size() == 4
                        && state.traits.stream().filter(Trait::directional).count() == 1,
                        "Spawn roll stacked directional traits or failed to fill independent traits at seed " + sample);
                helper.assertTrue(state.traits.containsAll(List.of(Trait.REGEN, Trait.BULWARK, Trait.POISONOUS)),
                        "Rejecting extra directions discarded an unrelated eligible trait");
            }
        }
        helper.succeed();
    }

    @GameTest(batch="stellar_spawn_pipeline", templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void legacy_owned_and_notinfernal_tags_survive_finalize_and_join(GameTestHelper helper) {
        try (Rules rules = new Rules(); Fixtures fixtures = new Fixtures(helper)) {
            rules.pool(Set.of(Trait.REGEN));
            for (EntityType<? extends Mob> type : TYPES) for (int variant = 0; variant < 4; variant++) {
                Mob mob = fixtures.create(type); CompoundTag data = mob.getPersistentData();
                if (variant == 0) { data.putString("InfernalMobsMod", "Berserk Regen"); data.putDouble("infernalMaxHealth", 450); }
                if (variant == 1) data.putString("InfernalMobsMod", "notInfernal");
                if (variant == 2) data.putDouble("infernalMaxHealth", 450);
                if (variant == 3) data.putBoolean("notInfernal", true);
                data.putIntArray("synthetic_components", new int[]{3, 5, 8});
                CompoundTag before = data.copy(); float maximum = mob.getMaxHealth();
                fixtures.finalizeSpawn(mob); fixtures.join(mob);
                helper.assertTrue(before.equals(data) && mob.getMaxHealth() == maximum && StellarEngine.state(mob) == null,
                        "Finalize/join changed legacy ownership, health or data for marker " + variant);
                helper.assertTrue(!StellarEngine.assign(mob, List.of(Trait.REGEN)) && before.equals(data),
                        "Explicit assignment overwrote legacy ownership for marker " + variant);
            }
        }
        helper.succeed();
    }
}
