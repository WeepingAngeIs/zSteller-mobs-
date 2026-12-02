package dev.anya.stellarmobs;

import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoreRulesTest {
    @Test void only_below_thirty_percent_and_positive_health_are_eligible(){
        assertEquals(FadeRule.Outcome.INELIGIBLE,FadeRule.roll(5,0,30,100,3,0).outcome());
        assertEquals(FadeRule.Outcome.DISABLED,FadeRule.roll(5,0,29.99,100,3,0).outcome());
        assertEquals(FadeRule.Outcome.INELIGIBLE,FadeRule.roll(5,0,0,100,3,0).outcome());
    }
    @Test void successful_rolls_can_chain_on_next_eligible_hit(){
        var first=FadeRule.roll(100,0,20,100,4,0.249999);assertEquals(FadeRule.Outcome.DISABLED,first.outcome());
        assertEquals(FadeRule.Outcome.DISABLED,FadeRule.roll(101,first.nextAttempt(),19,100,3,0.1).outcome());
    }
    @Test void failure_alone_locks_for_exactly_six_hundred_ticks(){
        var failed=FadeRule.roll(100,0,20,100,4,0.25);assertEquals(FadeRule.Outcome.FAILED,failed.outcome());assertEquals(700,failed.nextAttempt());
        assertEquals(FadeRule.Outcome.INELIGIBLE,FadeRule.roll(699,failed.nextAttempt(),19,100,4,0).outcome());
        assertEquals(FadeRule.Outcome.DISABLED,FadeRule.roll(700,failed.nextAttempt(),19,100,4,0).outcome());
    }
    @Test void healing_or_no_remaining_traits_does_not_consume_a_roll(){
        assertEquals(new FadeRule.Result(FadeRule.Outcome.INELIGIBLE,700),FadeRule.roll(900,700,50,100,4,0));
        assertEquals(FadeRule.Outcome.INELIGIBLE,FadeRule.roll(900,700,10,100,0,0).outcome());
        assertEquals(FadeRule.Outcome.INELIGIBLE,FadeRule.roll(900,700,Double.NaN,100,2,0).outcome());
    }
    @Test void every_pair_of_different_directions_is_rejected(){
        var directions=Arrays.stream(Trait.values()).filter(Trait::directional).toList();assertEquals(5,directions.size());
        for(Trait a:directions)for(Trait b:directions)assertFalse(TraitRules.compatible(List.of(a),b));
    }
    @Test void explicit_assignment_rejects_multiple_directions_in_any_order(){
        assertThrows(IllegalArgumentException.class,()->TraitRules.parseAssignment("yoink,push"));
        assertThrows(IllegalArgumentException.class,()->TraitRules.parseAssignment("sidestep_right,blast_off"));
        assertEquals(List.of(Trait.ALCHEMIST,Trait.YOINK),TraitRules.parseAssignment("alchemist,yoink"));
    }
    @Test void persistence_normalization_keeps_only_first_valid_direction(){
        assertEquals(List.of(Trait.YOINK,Trait.ALCHEMIST),TraitRules.normalize(List.of(Trait.YOINK,Trait.PUSH,Trait.ALCHEMIST,Trait.SIDESTEP_LEFT,Trait.ALCHEMIST)));
    }
    @Test void intended_legacy_conflicts_are_symmetric(){
        assertFalse(TraitRules.compatible(List.of(Trait.WEBBER),Trait.BLAST_OFF));assertFalse(TraitRules.compatible(List.of(Trait.BLAST_OFF),Trait.WEBBER));
        assertFalse(TraitRules.compatible(List.of(Trait.STORM),Trait.DISARM));assertFalse(TraitRules.compatible(List.of(Trait.DISARM),Trait.STORM));
    }
    @Test void directional_geometry_uses_the_mob_to_target_axis(){
        assertEquals(new MovementDirection.Vector(0.5,0.08,0),MovementDirection.resolve(Trait.SIDESTEP_LEFT,0,5,0.5));
        assertEquals(new MovementDirection.Vector(-0.5,0.08,0),MovementDirection.resolve(Trait.SIDESTEP_RIGHT,0,5,0.5));
        assertEquals(-0.5,MovementDirection.resolve(Trait.YOINK,0,5,0.5).z());
        assertEquals(0.5,MovementDirection.resolve(Trait.PUSH,0,5,0.5).z());
        assertEquals(0.5,MovementDirection.resolve(Trait.BLAST_OFF,0,5,0.5).y());
    }
    @Test void movement_force_is_bounded_and_zero_axis_is_not_invented(){
        assertEquals(0.9,MovementDirection.resolve(Trait.BLAST_OFF,0,1,100).y());
        assertEquals(0.6,MovementDirection.resolve(Trait.PUSH,1,0,100).x());
        assertEquals(new MovementDirection.Vector(0,0,0),MovementDirection.resolve(Trait.YOINK,0,0,1));
    }
    @Test void preset_rejects_nonfinite_unsafe_and_unknown_rules(){
        StellarConfig c=new StellarConfig();assertTrue(c.validate().isEmpty());
        c.spawnChance=Double.NaN;assertFalse(c.validate().isEmpty());c.spawnChance=0.1;
        c.trait(Trait.YOINK).cooldownTicks=0;assertFalse(c.validate().isEmpty());c.trait(Trait.YOINK).cooldownTicks=100;
        c.entities.computeIfAbsent("minecraft:zombie",x->new StellarConfig.EntityRule()).allow.add("made_up");assertFalse(c.validate().isEmpty());
    }
    @Test void preset_preserves_source_intent_and_starts_inactive(){
        try(var in=getClass().getResourceAsStream("/presets/unyielding-candidate.json")) {
            assertNotNull(in);var c=StellarConfig.GSON.fromJson(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8),StellarConfig.class);
            assertTrue(c.validate().isEmpty(),c.validate().toString());assertFalse(c.enabled);assertFalse(c.includePlayerCreatedGolems);
            assertEquals(1,c.rule("minecraft:iron_golem").spawnChance);assertEquals(150,c.rule("minecraft:iron_golem").baseHealth);
            assertEquals(8,c.rule("minecraft:iron_golem").deny.size());assertFalse(c.unresolvedClassHealth.isEmpty());
            // Pinned upstream trait classes name Creeper.class and Spider.class.
            // Sticky is intentionally replaced by Disarm; 1UP stays denied for Creepers even after explicit global opt-in.
            assertEquals(Set.of("berserk","disarm","lifesteal","one_up"),c.rule("minecraft:creeper").deny);
            assertEquals(Set.of("cloaking"),c.rule("minecraft:spider").deny);
            assertFalse(c.rule("minecraft:cave_spider").deny.contains("cloaking"),
                    "Do not infer a broader spider-family exclusion from legacy reverse assignability");
        }catch(java.io.IOException e){fail(e);}
    }
}
