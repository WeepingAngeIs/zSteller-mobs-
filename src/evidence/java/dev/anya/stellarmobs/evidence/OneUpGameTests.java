package dev.anya.stellarmobs.evidence;

import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.gametest.*;

/** Focused headless adapter checks against the packaged candidate. Direct tick calls
 * are explicit test inputs here; separate client/server evidence observes normal ticks. */
@GameTestHolder("stellaroneupevidence")
@PrefixGameTestTemplate(false)
public final class OneUpGameTests {
    private static final class Fixture implements AutoCloseable {
        final GameTestHelper h;
        final EngineGameTests.Rules rules=new EngineGameTests.Rules();
        final List<Mob> mobs=new ArrayList<>();
        int assertions;
        Fixture(GameTestHelper h){this.h=h;rules.c.trait(Trait.ONE_UP).enabled=true;StellarEngine.reset();}
        Mob mob(){return mob(EntityType.ZOMBIE);}
        Mob mob(EntityType<? extends Mob> type){
            Mob m=type.create(h.getLevel());ok(m!=null,"entity created");
            BlockPos p=h.absolutePos(new BlockPos(4,3,4));m.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
            m.setNoAi(true);m.setNoGravity(true);m.setSilent(true);m.setPersistenceRequired();
            ok(h.getLevel().addFreshEntity(m),"entity joined actual server level");mobs.add(m);return m;
        }
        Mob armed(){Mob m=mob();ok(StellarEngine.assign(m,List.of(Trait.ONE_UP)),"explicit one_up assignment");return m;}
        void ok(boolean value,String message){assertions++;h.assertTrue(value,message);}
        void done(String name){System.out.println("STELLAR_ONE_UP_HEADLESS_PASS name="+name+" assertions="+assertions);h.succeed();}
        public void close(){for(Mob m:mobs)m.discard();rules.close();StellarEngine.reset();}
    }
    public static final class HealObserver implements AutoCloseable {
        final Mob subject;final boolean cancel,reenter;int calls;float multiplier=1;
        HealObserver(Mob m,boolean cancel,boolean reenter){subject=m;this.cancel=cancel;this.reenter=reenter;NeoForge.EVENT_BUS.register(this);}
        @SubscribeEvent public void heal(LivingHealEvent e){if(e.getEntity()!=subject)return;calls++;if(cancel)e.setCanceled(true);if(multiplier!=1)e.setAmount(e.getAmount()*multiplier);if(reenter)StellarEngine.tick(subject);}
        public void close(){NeoForge.EVENT_BUS.unregister(this);}
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_is_opt_in_and_keeps_assignment_denials(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            f.ok(Trait.ONE_UP.implemented()&&!new StellarConfig().trait(Trait.ONE_UP).enabled,"new capability must default off");
            Mob m=f.mob();f.rules.c.trait(Trait.ONE_UP).enabled=false;
            f.ok(!StellarEngine.assign(m,List.of(Trait.ONE_UP)),"disabled trait assignment refused");
            f.rules.c.traits.remove("one_up");
            f.ok(!f.rules.c.trait(Trait.ONE_UP).enabled&&!StellarEngine.assign(m,List.of(Trait.ONE_UP)),"omitted imported trait rule cannot implicitly enable new capability");
            f.rules.c.traits.put("one_up",new StellarConfig.TraitRule());
            f.rules.c.trait(Trait.ONE_UP).enabled=true;
            var rule=new StellarConfig.EntityRule();rule.deny.add("one_up");f.rules.c.entities.put("minecraft:zombie",rule);
            f.ok(!StellarEngine.assign(m,List.of(Trait.ONE_UP)),"entity denial wins");
            rule.deny.clear();rule.allow.add("bulwark");
            f.ok(!StellarEngine.assign(m,List.of(Trait.ONE_UP)),"entity whitelist excludes 1UP");
            rule.allow.clear();m.getPersistentData().putBoolean("notInfernal",true);
            CompoundTag before=m.getPersistentData().copy();
            f.ok(!StellarEngine.assign(m,List.of(Trait.ONE_UP))&&m.getPersistentData().equals(before),"legacy marker remains untouched");
            f.done("opt_in_and_denials");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_strict_quarter_boundary_and_single_use(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            Mob m=f.armed();try(HealObserver events=new HealObserver(m,false,true)){
                m.setHealth(m.getMaxHealth()*.25f);StellarEngine.tick(m);
                f.ok(events.calls==0&&!StellarEngine.state(m).tag().getBoolean("oneUpSpent"),"exactly 25 percent cannot activate");
                m.setHealth(m.getMaxHealth()*.25f-.01f);StellarEngine.tick(m);
                f.ok(events.calls==1&&m.getHealth()==m.getMaxHealth(),"below 25 percent restores bounded maximum once");
                var s=StellarEngine.state(m);
                f.ok(s.tag().getBoolean("oneUpSpent")&&!s.active(Trait.ONE_UP)&&s.disabled.contains(Trait.ONE_UP),"used charge is inactive and gray");
                f.ok(m.getPersistentData().getCompound(MobState.KEY).getBoolean("oneUpSpent"),"charge consumed before reentrant hook");
                m.setHealth(1);for(int i=0;i<10;i++)StellarEngine.tick(m);
                f.ok(events.calls==1&&m.getHealth()==1,"duplicate ticks cannot grant another life");
            }f.done("quarter_boundary_single_use_reentry");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_chance_cooldown_and_disable_gates(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            Mob m=f.armed();m.setHealth(1);var r=f.rules.c.trait(Trait.ONE_UP);r.chance=0;r.cooldownTicks=40;
            StellarEngine.tick(m);var s=StellarEngine.state(m);long now=m.level().getGameTime();
            f.ok(m.getHealth()==1&&!s.tag().getBoolean("oneUpSpent")&&s.cooldowns.get(Trait.ONE_UP)==now+40,"failed chance records bounded retry deadline");
            r.chance=1;StellarEngine.tick(m);f.ok(m.getHealth()==1&&!s.tag().getBoolean("oneUpSpent"),"chance edit does not skip active cooldown");
            s.cooldowns.put(Trait.ONE_UP,now);s.save(m);r.enabled=false;StellarEngine.tick(m);
            f.ok(m.getHealth()==1&&!s.tag().getBoolean("oneUpSpent"),"disabled global trait cannot heal existing holder");
            r.enabled=true;StellarEngine.tick(m);f.ok(m.getHealth()==m.getMaxHealth()&&s.tag().getBoolean("oneUpSpent"),"eligible expiry/chance control activates");
            f.done("chance_cooldown_disable");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_shares_effect_budget_and_caps_health(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            Mob a=f.armed(),b=f.armed();a.setHealth(1);b.setHealth(1);f.rules.c.maxEffectsPerTick=1;
            StellarEngine.tick(a);StellarEngine.tick(b);
            f.ok(StellarEngine.state(a).tag().getBoolean("oneUpSpent")&&!StellarEngine.state(b).tag().getBoolean("oneUpSpent")&&b.getHealth()==1,"shared per-level per-tick budget is respected");
            StellarEngine.reset();f.rules.c.maxEffectsPerTick=32;
            Mob capped=f.armed();capped.getAttribute(Attributes.MAX_HEALTH).setBaseValue(800);capped.setHealth(10);f.rules.c.maxHealth=100;
            try(HealObserver amplified=new HealObserver(capped,false,false)){amplified.multiplier=3;StellarEngine.tick(capped);f.ok(amplified.calls==1,"real healing event multiplier exercised");}
            f.ok(capped.getHealth()==100&&capped.getMaxHealth()==800,"external health above cap never bypasses recovery cap or rewrites attributes");
            Mob aboveCap=f.armed();aboveCap.getAttribute(Attributes.MAX_HEALTH).setBaseValue(800);aboveCap.setHealth(150);StellarEngine.tick(aboveCap);
            f.ok(aboveCap.getHealth()==150&&!StellarEngine.state(aboveCap).tag().getBoolean("oneUpSpent"),"recovery never lowers already higher health to the cap");
            f.done("effect_budget_and_health_cap");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_honors_heal_cancellation_and_cannot_revive(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            Mob canceled=f.armed();canceled.setHealth(1);
            try(HealObserver events=new HealObserver(canceled,true,true)){
                StellarEngine.tick(canceled);StellarEngine.tick(canceled);
                f.ok(events.calls==1&&canceled.getHealth()==1&&StellarEngine.state(canceled).tag().getBoolean("oneUpSpent"),"canceled healing is honored and cannot retry or reenter");
            }
            Mob dead=f.armed();dead.setHealth(0);StellarEngine.tick(dead);
            f.ok(dead.getHealth()==0&&!StellarEngine.state(dead).tag().getBoolean("oneUpSpent"),"dead entities never revive");
            Mob removed=f.armed();removed.setHealth(1);removed.discard();StellarEngine.tick(removed);
            f.ok(removed.getHealth()==1&&!StellarEngine.state(removed).tag().getBoolean("oneUpSpent"),"removed entities never recover");
            f.done("healing_cancel_dead_removed");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_state_is_fail_closed_and_keeps_spent_latch(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            MobState fresh=new MobState(List.of(Trait.ONE_UP,Trait.BULWARK));CompoundTag valid=fresh.tag();
            MobState armed=MobState.load(valid);f.ok(armed!=null&&armed.active(Trait.ONE_UP)&&!armed.tag().getBoolean("oneUpSpent"),"explicit unspent marker survives serialization");
            CompoundTag old=valid.copy();old.remove("oneUpSpent");CompoundTag unchanged=old.copy();MobState loaded=MobState.load(old);
            f.ok(loaded!=null&&!loaded.traits.contains(Trait.ONE_UP)&&loaded.active(Trait.BULWARK)&&old.equals(unchanged),"old unsupported marker cannot arm and read does not rewrite NBT");
            old.putString("oneUpSpent","false");f.ok(!MobState.load(old).traits.contains(Trait.ONE_UP),"malformed marker cannot arm");
            valid.putBoolean("oneUpSpent",true);valid.remove("disabled");loaded=MobState.load(valid);
            f.ok(loaded.tag().getBoolean("oneUpSpent")&&!loaded.active(Trait.ONE_UP),"spent latch wins even if disabled list is missing");
            Mob m=f.armed();m.setHealth(1);StellarEngine.tick(m);
            f.ok(StellarEngine.assign(m,List.of(Trait.BULWARK)),"explicit trait removal accepted");
            f.ok(m.getPersistentData().getCompound(MobState.KEY).getBoolean("oneUpSpent"),"removing trait retains spent history");
            f.ok(StellarEngine.assign(m,List.of(Trait.ONE_UP))&&!StellarEngine.state(m).active(Trait.ONE_UP),"reassigning trait cannot mint another charge");
            f.done("persistence_and_reassignment_latch");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_real_damage_fade_prevents_recovery(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            Mob m=f.armed(),attacker=f.mob(EntityType.IRON_GOLEM);
            long seed=0;while(seed<100000&&RandomSource.create(seed).nextDouble()>=.25)seed++;
            f.ok(seed<100000,"deterministic fade-success input found");m.setHealth(m.getMaxHealth()*.28f);m.getRandom().setSeed(seed);m.invulnerableTime=0;
            f.ok(m.hurt(attacker.damageSources().mobAttack(attacker),.5f),"real damage entry accepted");var s=StellarEngine.state(m);
            f.ok(s.disabled.contains(Trait.ONE_UP)&&!s.tag().getBoolean("oneUpSpent"),"accepted low-health hit faded unused 1UP");
            m.setHealth(1);StellarEngine.tick(m);
            f.ok(m.getHealth()==1&&!s.tag().getBoolean("oneUpSpent"),"fade disables recovery mechanics before next tick");
            MobState saved=MobState.load(s.tag());f.ok(!saved.active(Trait.ONE_UP)&&!saved.tag().getBoolean("oneUpSpent"),"unused faded charge remains inactive after serialization");
            f.done("accepted_damage_fade_disables_one_up");
        }
    }
    @GameTest(templateNamespace="stellaroneupevidence",template="empty",timeoutTicks=80)
    public static void one_up_selected_only_after_explicit_pool_opt_in(GameTestHelper h){
        try(Fixture f=new Fixture(h)){
            boolean enabled=f.rules.c.enabled;double chance=f.rules.c.spawnChance,ultra=f.rules.c.ultraChance;int min=f.rules.c.minTraits,max=f.rules.c.maxTraits;
            try{
                f.rules.c.enabled=true;f.rules.c.spawnChance=1;f.rules.c.ultraChance=0;f.rules.c.minTraits=f.rules.c.maxTraits=1;
                for(var r:f.rules.c.traits.values())r.enabled=false;
                Mob off=f.mob();StellarEngine.rollNew(off);f.ok(StellarEngine.state(off)==null,"disabled pool does not silently assign new ability");
                f.rules.c.trait(Trait.ONE_UP).enabled=true;Mob on=f.mob();StellarEngine.rollNew(on);
                f.ok(StellarEngine.state(on)!=null&&StellarEngine.state(on).traits.equals(List.of(Trait.ONE_UP)),"explicit opt-in reaches production selection entry");
                var denied=new StellarConfig.EntityRule();denied.deny.add("one_up");f.rules.c.entities.put("minecraft:zombie",denied);
                Mob deny=f.mob();StellarEngine.rollNew(deny);f.ok(StellarEngine.state(deny)==null,"new assignment retains entity deny");
            }finally{f.rules.c.enabled=enabled;f.rules.c.spawnChance=chance;f.rules.c.ultraChance=ultra;f.rules.c.minTraits=min;f.rules.c.maxTraits=max;}
            f.done("explicit_pool_opt_in");
        }
    }
}
