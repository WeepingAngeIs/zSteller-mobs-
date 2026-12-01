package dev.anya.stellarmobs.evidence;

import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real hosted server fixtures; no test classes or synthetic potions ship in the main JAR. */
@GameTestHolder("stellarmobsevidence")
@PrefixGameTestTemplate(false)
public final class EngineGameTests {
    private static final List<Trait> DIRECTIONS = List.of(Trait.BLAST_OFF, Trait.YOINK, Trait.PUSH,
            Trait.SIDESTEP_LEFT, Trait.SIDESTEP_RIGHT);
    private static final double EPSILON = 0.00001;

    /** Every mutation is restored before returning to the server tick / another test. */
    static final class Rules implements AutoCloseable {
        final StellarConfig c = ConfigStore.get();
        final Map<String, StellarConfig.TraitRule> traits = c.traits;
        final Map<String, StellarConfig.EntityRule> entities = c.entities;
        final StellarConfig.PotionRule potions = c.potions;
        final int maxEffects = c.maxEffectsPerTick;
        final double factor = c.healthFactor, maxHealth = c.maxHealth;
        Rules() {
            c.traits = new StellarConfig().traits;
            c.entities = new TreeMap<>();
            c.potions = new StellarConfig.PotionRule();
            c.maxEffectsPerTick = 32;
            c.healthFactor = 1;
            c.maxHealth = 2048;
            for (var rule : c.traits.values()) {
                rule.chance = 1;
                rule.range = 16;
                rule.strength = 0.4;
                rule.cooldownTicks = 40;
            }
        }
        @Override public void close() {
            c.traits = traits;
            c.entities = entities;
            c.potions = potions;
            c.maxEffectsPerTick = maxEffects;
            c.healthFactor = factor;
            c.maxHealth = maxHealth;
        }
    }

    private static final class Pair implements AutoCloseable {
        final Mob actor, target;
        Pair(GameTestHelper helper) {
            actor = spawn(helper, EntityType.ZOMBIE, 4, 7);
            target = spawn(helper, EntityType.COW, 7, 7);
            actor.setTarget(target);
        }
        @Override public void close() { actor.discard(); target.discard(); }
    }

    private static Mob spawn(GameTestHelper helper, EntityType<? extends Mob> type, int x, int z) {
        Mob mob = type.create(helper.getLevel());
        helper.assertTrue(mob != null, "Fixture entity type failed to create");
        BlockPos pos = helper.absolutePos(new BlockPos(x, 2, z));
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        mob.setSilent(true);
        mob.setOnGround(true);
        helper.assertTrue(helper.getLevel().addFreshEntity(mob), "Fixture entity failed to join actual server level");
        return mob;
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 1; x <= 13; x++) for (int z = 1; z <= 13; z++)
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static void assign(GameTestHelper helper, Mob mob, Trait... traits) {
        helper.assertTrue(StellarEngine.assign(mob, List.of(traits)), "Fixture assignment was refused");
        helper.assertTrue(StellarEngine.state(mob) != null, "Assigned state was not available");
    }

    private static void vector(GameTestHelper helper, Vec3 actual, double x, double y, double z, String message) {
        helper.assertTrue(Math.abs(actual.x - x) < EPSILON && Math.abs(actual.y - y) < EPSILON
                && Math.abs(actual.z - z) < EPSILON, message + ": " + actual);
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void movement_all_five_directions_work_on_a_real_floor(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules()) {
            for (Trait direction : DIRECTIONS) try (Pair pair = new Pair(helper)) {
                assign(helper, pair.actor, direction);
                helper.assertTrue(StellarEngine.move(pair.actor, pair.target, direction),
                        "Clear, grounded movement failed for " + direction.id());
                Vec3 actual = pair.target.getDeltaMovement();
                switch (direction) {
                    case BLAST_OFF -> vector(helper, actual, 0, 0.4, 0, "Blast Off must lift vertically");
                    case YOINK -> vector(helper, actual, -0.4, 0.08, 0, "Yoink must pull toward the mob");
                    case PUSH -> vector(helper, actual, 0.4, 0.08, 0, "Push must move away from the mob");
                    case SIDESTEP_LEFT -> vector(helper, actual, 0, 0.08, -0.4, "Left is viewed from mob toward target");
                    case SIDESTEP_RIGHT -> vector(helper, actual, 0, 0.08, 0.4, "Right is viewed from mob toward target");
                    default -> throw new AssertionError("Unexpected movement fixture");
                }
                helper.assertTrue(actual.y <= 0.9 && actual.horizontalDistance() <= 0.6 + EPSILON,
                        "Movement exceeded its documented cap");
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void movement_requires_current_active_target_and_obeys_chance_cooldown(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules(); Pair pair = new Pair(helper)) {
            Mob bystander = spawn(helper, EntityType.COW, 7, 10);
            try {
                assign(helper, pair.actor, Trait.PUSH);
                MobState state = StellarEngine.state(pair.actor);
                helper.assertTrue(!StellarEngine.move(pair.actor, bystander, Trait.PUSH), "Non-target bystander was moved");
                vector(helper, bystander.getDeltaMovement(), 0, 0, 0, "Bystander velocity changed");
                helper.assertTrue(!state.cooldowns.containsKey(Trait.PUSH), "Rejected non-target consumed activation");
                helper.assertTrue(StellarEngine.move(pair.actor, pair.target, Trait.PUSH), "First valid movement failed");
                helper.assertTrue(state.cooldowns.get(Trait.PUSH) == helper.getLevel().getGameTime() + 40,
                        "Movement cooldown was not persisted as server ticks");
                pair.target.setDeltaMovement(Vec3.ZERO);
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.PUSH), "Same-tick cooldown was bypassed");
                vector(helper, pair.target.getDeltaMovement(), 0, 0, 0, "Cooldown rejection changed velocity");
                state.cooldowns.clear();
                state.disabled.add(Trait.PUSH);
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.PUSH), "Faded movement still applied");
                state.disabled.clear();
                rules.c.trait(Trait.PUSH).enabled = false;
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.PUSH), "Disabled rule still applied");
                rules.c.trait(Trait.PUSH).enabled = true;
                rules.c.trait(Trait.PUSH).chance = 0;
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.PUSH), "Zero chance still applied movement");
                vector(helper, pair.target.getDeltaMovement(), 0, 0, 0, "Inactive/chance rejection changed velocity");
            } finally { bystander.discard(); }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void movement_rejects_ceiling_and_swept_side_obstruction(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules()) {
            try (Pair pair = new Pair(helper)) {
                assign(helper, pair.actor, Trait.BLAST_OFF);
                helper.setBlock(new BlockPos(7, 4, 7), Blocks.STONE);
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.BLAST_OFF), "Blast Off ignored a low ceiling");
                vector(helper, pair.target.getDeltaMovement(), 0, 0, 0, "Blocked ceiling launch changed velocity");
                helper.setBlock(new BlockPos(7, 4, 7), Blocks.AIR);
            }
            try (Pair pair = new Pair(helper)) {
                assign(helper, pair.actor, Trait.SIDESTEP_LEFT);
                for (int y = 2; y <= 4; y++) helper.setBlock(new BlockPos(7, y, 5), Blocks.STONE);
                helper.assertTrue(pair.actor.hasLineOfSight(pair.target), "Side-wall fixture accidentally blocked attack sightline");
                helper.assertTrue(!StellarEngine.move(pair.actor, pair.target, Trait.SIDESTEP_LEFT), "Side movement ignored swept obstruction");
                vector(helper, pair.target.getDeltaMovement(), 0, 0, 0, "Blocked side movement changed velocity");
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void movement_is_connected_to_an_accepted_real_melee_hit(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules(); Pair pair = new Pair(helper)) {
            assign(helper, pair.actor, Trait.BLAST_OFF);
            float before = pair.target.getHealth();
            helper.assertTrue(pair.target.hurt(pair.actor.damageSources().mobAttack(pair.actor), 1), "Fixture melee hit was rejected");
            helper.assertTrue(pair.target.getHealth() < before, "Fixture hit did not commit damage");
            helper.assertTrue(StellarEngine.state(pair.actor).cooldowns.containsKey(Trait.BLAST_OFF),
                    "Committed melee event did not activate the assigned movement");
            helper.assertTrue(pair.target.getDeltaMovement().y >= 0.39, "Actual event did not launch current target");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void potion_pool_reads_real_registry_and_rejects_unsafe_candidates(GameTestHelper helper) {
        var rules = new StellarConfig.PotionRule();
        rules.allow.addAll(Set.of("minecraft:poison", "minecraft:regeneration", "minecraft:water",
                "stellarmobsevidence:bounded_fixture", "stellarmobsevidence:rejected_instant_fixture", "missing:absent"));
        List<PotionPool.Entry> pool = PotionPool.discover(rules);
        Set<String> ids = new TreeSet<>();
        pool.forEach(entry -> ids.add(entry.id().toString()));
        helper.assertTrue(ids.equals(Set.of("minecraft:poison", "minecraft:regeneration", "stellarmobsevidence:bounded_fixture")),
                "Registry discovery retained an empty/missing/unsupported-instant potion or lost a supported one: " + ids);
        helper.assertTrue(BuiltInRegistries.POTION.containsKey(ResourceLocation.parse("stellarmobsevidence:bounded_fixture")),
                "Modded-potion fixture was not registered");
        rules.deny.add("minecraft:poison");
        rules.weights.put("minecraft:regeneration", Double.NaN);
        pool = PotionPool.discover(rules);
        helper.assertTrue(pool.size() == 1 && pool.getFirst().id().toString().equals("stellarmobsevidence:bounded_fixture"),
                "Deny list or invalid-weight filtering failed");
        helper.assertTrue(PotionPool.choose(pool, RandomSource.create(77)).orElseThrow().id().equals(pool.getFirst().id()),
                "Actual registry pool selection did not use its only eligible candidate");
        rules.weights.put("stellarmobsevidence:bounded_fixture", 0.0);
        helper.assertTrue(PotionPool.choose(PotionPool.discover(rules), RandomSource.create(77)).isEmpty(),
                "An empty eligible registry pool still selected a potion");
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void potion_splash_applies_beneficial_harmful_and_bounded_modded_effects(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules()) {
            rules.c.potions.maxTargets = 1;
            rules.c.potions.maxDurationTicks = 12;
            rules.c.potions.maxAmplifier = 1;
            for (String id : List.of("minecraft:poison", "minecraft:regeneration", "stellarmobsevidence:bounded_fixture")) {
                rules.c.potions.allow = new TreeSet<>(Set.of(id));
                try (Pair pair = new Pair(helper)) {
                    assign(helper, pair.actor, Trait.ALCHEMIST);
                    helper.assertTrue(StellarEngine.splash(pair.actor, pair.target) == 1, "Actual splash did not apply " + id);
                    var effect = id.equals("minecraft:poison") ? MobEffects.POISON : MobEffects.REGENERATION;
                    MobEffectInstance actual = pair.target.getEffect(effect);
                    helper.assertTrue(actual != null && actual.getDuration() <= 12 && actual.getAmplifier() <= 1,
                            "Splash lost its effect bounds for " + id);
                    helper.assertTrue(!pair.actor.hasEffect(effect), "Splash exceeded one-target cap");
                    pair.target.removeEffect(effect);
                    helper.assertTrue(StellarEngine.splash(pair.actor, pair.target) == 0, "Splash cooldown was bypassed");
                    helper.assertTrue(!pair.target.hasEffect(effect), "Cooldown rejection applied a potion");
                    MobState state = StellarEngine.state(pair.actor);
                    state.cooldowns.clear();
                    state.disabled.add(Trait.ALCHEMIST);
                    helper.assertTrue(StellarEngine.splash(pair.actor, pair.target) == 0, "Faded alchemist still applied a potion");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void exclusive_direction_rules_cover_admin_assignment_and_corrupt_saved_state(GameTestHelper helper) {
        for (Trait first : DIRECTIONS) for (Trait second : DIRECTIONS) {
            if (first == second) continue;
            boolean rejected = false;
            try { TraitRules.parseAssignment(first.id() + "," + second.id()); }
            catch (IllegalArgumentException expected) { rejected = true; }
            helper.assertTrue(rejected, "Admin parser accepted two directional traits");
        }
        CompoundTag malformed = new CompoundTag();
        malformed.putInt("schema", 1);
        ListTag traits = new ListTag();
        for (String id : List.of("yoink", "push", "sidestep_left", "yoink", "regen", "unknown:test"))
            traits.add(StringTag.valueOf(id));
        malformed.put("traits", traits);
        ListTag faded = new ListTag();
        faded.add(StringTag.valueOf("yoink"));
        faded.add(StringTag.valueOf("push"));
        malformed.put("disabled", faded);
        malformed.putLong("nextFade", 600);
        MobState repaired = MobState.load(malformed);
        helper.assertTrue(repaired != null && repaired.traits.equals(List.of(Trait.YOINK, Trait.REGEN)),
                "Persisted duplicate/multiple directional traits were not normalized");
        helper.assertTrue(repaired.disabled.equals(Set.of(Trait.YOINK)), "Rejected directional trait survived in disabled state");
        helper.assertTrue(MobState.load(repaired.tag()).traits.equals(repaired.traits), "Normalized state was not stable across serialization");
        floor(helper);
        try (Rules rules = new Rules(); Pair pair = new Pair(helper)) {
            helper.assertTrue(!StellarEngine.assign(pair.actor, List.of(Trait.PUSH, Trait.YOINK)),
                    "Engine accepted two directions through direct assignment");
            helper.assertTrue(StellarEngine.state(pair.actor) == null, "Refused assignment partially mutated the mob");
        }
        helper.succeed();
    }

    public static final class HitRecorder {
        final Mob subject;
        LivingDamageEvent.Post last;
        HitRecorder(Mob subject) { this.subject = subject; }
        @SubscribeEvent public void record(LivingDamageEvent.Post event) {
            if (event.getEntity() == subject) last = event;
        }
    }

    private static void realHit(GameTestHelper helper, Mob victim, Mob attacker, long seed) {
        victim.getRandom().setSeed(seed);
        victim.invulnerableTime = 0;
        float before = victim.getHealth();
        helper.assertTrue(victim.hurt(attacker.damageSources().mobAttack(attacker), 0.5f), "Real fade fixture hit was rejected");
        helper.assertTrue(victim.getHealth() < before, "Real fade fixture did not commit damage");
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=100)
    public static void fading_real_hits_chain_success_reject_replayed_event_and_hold_health_bonus(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules(); Pair pair = new Pair(helper)) {
            assign(helper, pair.actor, Trait.REGEN, Trait.POISONOUS, Trait.WEAKNESS);
            pair.actor.setTarget(null);
            MobState state = StellarEngine.state(pair.actor);
            float maximum = pair.actor.getMaxHealth();
            HitRecorder recorder = new HitRecorder(pair.actor);
            NeoForge.EVENT_BUS.register(recorder);
            try {
                Long successSeed = null;
                for (int trial = 1; trial <= 96 && successSeed == null; trial++) {
                    long seed = 0x9E3779B97F4A7C15L * trial;
                    state.disabled.clear(); state.nextFade = 0; state.lastHit = "";
                    pair.actor.setHealth(maximum * 0.29f);
                    realHit(helper, pair.actor, pair.target, seed);
                    helper.assertTrue(state.disabled.size() <= 1, "One real hit disabled multiple traits");
                    if (state.disabled.size() == 1) successSeed = seed;
                }
                helper.assertTrue(successSeed != null, "No successful fade roll observed in seeded actual-hit fixtures");
                helper.assertTrue(state.nextFade == helper.getLevel().getGameTime(), "Successful roll imposed a failure cooldown");
                helper.assertTrue(recorder.last != null, "No actual committed-damage event was captured");
                // Another mod may heal between listeners/callbacks. A repeated Post
                // remains the same hit even when the mob's current health changes.
                pair.actor.setHealth(maximum * 0.29f);
                pair.actor.getRandom().setSeed(successSeed);
                StellarEngine.afterDamage(recorder.last);
                StellarEngine.afterDamage(recorder.last);
                helper.assertTrue(state.disabled.size() == 1, "Replaying the same actual damage event rolled again");
                // This separate accepted hit has the same tick, attacker and final
                // health as the first; those values are not a unique hit identity.
                realHit(helper, pair.actor, pair.target, successSeed);
                helper.assertTrue(state.disabled.size() == 2, "Next distinct eligible hit could not roll immediately after success");
                helper.assertTrue(Math.abs(pair.actor.getMaxHealth() - maximum) < EPSILON,
                        "Fading recalculated the original trait-count health bonus");
                MobState restored = MobState.load(state.tag());
                helper.assertTrue(restored != null && restored.disabled.equals(state.disabled)
                        && restored.nextFade == state.nextFade, "Faded state did not survive actual NBT serialization");
            } finally { NeoForge.EVENT_BUS.unregister(recorder); }
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=100)
    public static void fading_failed_real_hit_starts_600_ticks_and_ticks_rejected_hits_do_not_roll(GameTestHelper helper) {
        floor(helper);
        try (Rules rules = new Rules(); Pair pair = new Pair(helper)) {
            assign(helper, pair.actor, Trait.REGEN, Trait.POISONOUS, Trait.WEAKNESS);
            pair.actor.setTarget(null);
            MobState state = StellarEngine.state(pair.actor);
            float maximum = pair.actor.getMaxHealth();
            boolean failed = false;
            for (int trial = 1; trial <= 96 && !failed; trial++) {
                state.disabled.clear(); state.nextFade = 0; state.lastHit = "";
                pair.actor.setHealth(maximum * 0.29f);
                realHit(helper, pair.actor, pair.target, 0x9E3779B97F4A7C15L * trial);
                failed = state.disabled.isEmpty();
            }
            long next = helper.getLevel().getGameTime() + 600;
            helper.assertTrue(failed && state.nextFade == next, "Failed eligible hit did not start exactly 600 server ticks");
            realHit(helper, pair.actor, pair.target, 0xD1B54A32D192ED03L);
            helper.assertTrue(state.disabled.isEmpty() && state.nextFade == next, "Another real hit bypassed the failure cooldown");
            pair.actor.tickCount = 20;
            for (int i = 0; i < 20; i++) StellarEngine.tick(pair.actor);
            helper.assertTrue(state.disabled.isEmpty() && state.nextFade == next, "Tick callbacks provided extra fade rolls");
            pair.actor.setInvulnerable(true);
            helper.assertTrue(!pair.actor.hurt(pair.target.damageSources().mobAttack(pair.target), 1), "Invulnerable fixture hit was not rejected");
            helper.assertTrue(state.disabled.isEmpty() && state.nextFade == next, "Rejected hit changed fade state");
            pair.actor.setInvulnerable(false);
            state.nextFade = 0; state.lastHit = "";
            pair.actor.invulnerableTime = 0;
            pair.actor.hurt(pair.actor.damageSources().generic(), 0.5f);
            helper.assertTrue(state.disabled.isEmpty() && state.nextFade == 0 && state.lastHit.isEmpty(),
                    "Unattributed environmental damage counted as an eligible combat hit");
        }
        helper.succeed();
    }
}
