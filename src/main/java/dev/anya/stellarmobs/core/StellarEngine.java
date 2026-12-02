package dev.anya.stellarmobs.core;

import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.disarm.DisarmService;
import dev.anya.stellarmobs.network.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import java.util.*;

public final class StellarEngine {
    private static final Map<Mob,MobState> states=new WeakHashMap<>();
    private static final Map<ServerLevel,Budget> budgets=new WeakHashMap<>();
    private static final Map<UUID,Attack> attacks=new HashMap<>();
    private static final Map<LivingDamageEvent.Post,Boolean> acceptedEvents=new WeakHashMap<>();
    private static boolean generatedDamage;
    private record Attack(long tick,UUID target,Object stack){}
    private static final class Budget {long tick=-1;int effects=0;}
    public static MobState state(Mob mob) {
        if(mob.level().isClientSide || !mob.getPersistentData().contains(MobState.KEY))return null;
        return states.computeIfAbsent(mob,MobState::load);
    }
    public static boolean legacyPresent(){return ModList.get().isLoaded("infernalmobs")||ModList.get().isLoaded("infernalirongolems");}
    public static boolean legacyOwned(Mob mob){var p=mob.getPersistentData();return p.contains("InfernalMobsMod")||p.contains("infernalMaxHealth")||p.contains("notInfernal");}
    public static boolean eligibleForNew(Mob mob) {
        StellarConfig c=ConfigStore.get();
        if(!mob.isAlive()||legacyOwned(mob)||mob.getPersistentData().contains(MobState.KEY)||mob instanceof TamableAnimal)return false;
        if(c.blockWhenLegacyInstalled&&legacyPresent())return false;
        if(c.deniedDimensions.contains(mob.level().dimension().location().toString()))return false;
        for(String tag:c.deniedPersistentTags)if(mob.getPersistentData().contains(tag))return false;
        String id=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        String sourceClass=mob.getClass().getSimpleName();
        if(!c.entities.containsKey(id) && (c.unresolvedClassAllowed.containsKey(sourceClass)||c.unresolvedClassForced.containsKey(sourceClass)||c.unresolvedClassHealth.containsKey(sourceClass)))return false;
        if(!c.rule(id).enabled)return false;
        if(mob.getType()==EntityType.IRON_GOLEM) return c.includePlayerCreatedGolems || !((IronGolem)mob).isPlayerCreated();
        return !c.hostileOnly || mob instanceof Enemy;
    }
    public static void rollNew(Mob mob) {
        StellarConfig c=ConfigStore.get();if(!c.enabled || !eligibleForNew(mob) || mob.getPersistentData().getBoolean("stellarmobs_checked"))return;
        mob.getPersistentData().putBoolean("stellarmobs_checked",true);
        if(states.keySet().stream().filter(m->m!=null&&!m.isRemoved()&&m.level()==mob.level()).count()>=c.maxActivePerLevel)return;
        var rule=c.rule(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
        double chance=rule.spawnChance>=0?rule.spawnChance:c.spawnChance;
        if(mob.getRandom().nextDouble()>=chance)return;
        int count=c.minTraits+mob.getRandom().nextInt(c.maxTraits-c.minTraits+1);
        if(mob.getRandom().nextDouble()<c.ultraChance){count+=3+mob.getRandom().nextInt(2);if(mob.getRandom().nextDouble()<c.infernalChance)count+=3+mob.getRandom().nextInt(2);}
        List<Trait> selected=new ArrayList<>(),pool=new ArrayList<>();
        for(Trait t:Trait.values())if(t.implemented() && c.trait(t).enabled && c.trait(t).weight>0 && (rule.allow.isEmpty()||rule.allow.contains(t.id())) && !rule.deny.contains(t.id()))pool.add(t);
        while(selected.size()<Math.min(12,count)&&!pool.isEmpty()) {
            double total=pool.stream().mapToDouble(t->c.trait(t).weight).sum(),draw=mob.getRandom().nextDouble()*total;
            Trait chosen=pool.getLast();for(Trait t:pool){draw-=c.trait(t).weight;if(draw<0){chosen=t;break;}}
            pool.remove(chosen);if(TraitRules.compatible(selected,chosen))selected.add(chosen);
        }
        if(!selected.isEmpty())assign(mob,selected);
    }
    /** Explicit admin assignment may alter an existing mob, but never overwrites legacy ownership. */
    public static boolean assign(Mob mob,List<Trait> traits) {
        if(mob.level().isClientSide || legacyOwned(mob)||traits.isEmpty() || !TraitRules.normalize(traits).equals(traits))return false;
        StellarConfig c=ConfigStore.get();if(c.blockWhenLegacyInstalled&&legacyPresent())return false;
        var rule=c.rule(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
        for(Trait t:traits)if(!c.trait(t).enabled || rule.deny.contains(t.id()) || !rule.allow.isEmpty()&&!rule.allow.contains(t.id()))return false;
        MobState state=new MobState(traits);state.theme=c.theme;
        // Removing/re-adding a trait through an explicit assignment cannot mint
        // another life for the same entity. Normal older saves are not re-armed.
        state.oneUpSpent=mob.getPersistentData().getCompound(MobState.KEY).getBoolean("oneUpSpent");
        if(state.oneUpSpent&&traits.contains(Trait.ONE_UP))state.disabled.add(Trait.ONE_UP);
        states.put(mob,state);state.save(mob);
        var health=mob.getAttribute(Attributes.MAX_HEALTH);
        if(health!=null) {
            health.removeModifier(id("health"));
            double baseline=rule.baseHealth>0?rule.baseHealth:health.getValue();
            double desired=Math.min(c.maxHealth,baseline*traits.size()*c.healthFactor*rule.healthMultiplier);
            attribute(mob,Attributes.MAX_HEALTH,"health",desired-health.getValue(),AttributeModifier.Operation.ADD_VALUE);
            mob.setHealth(mob.getMaxHealth());
        }
        attribute(mob,Attributes.ATTACK_DAMAGE,"damage",rule.damageMultiplier-1,AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        attribute(mob,Attributes.MOVEMENT_SPEED,"speed",rule.speedMultiplier-1,AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        attribute(mob,Attributes.ARMOR,"armor",rule.armorBonus,AttributeModifier.Operation.ADD_VALUE);
        refreshPassive(mob,state);return true;
    }
    private static ResourceLocation id(String id){return ResourceLocation.fromNamespaceAndPath("stellarmobs",id);}
    private static void attribute(Mob m,Holder<Attribute> attr,String key,double value,AttributeModifier.Operation op){var a=m.getAttribute(attr);if(a!=null){a.removeModifier(id(key));if(value!=0)a.addPermanentModifier(new AttributeModifier(id(key),value,op));}}
    private static void refreshPassive(Mob mob,MobState s){attribute(mob,Attributes.KNOCKBACK_RESISTANCE,"unyielding",s.active(Trait.UNYIELDING)?1:0,AttributeModifier.Operation.ADD_VALUE);}
    public static void rememberAttack(Player player,Entity target) {
        if(player instanceof ServerPlayer p && !ModList.get().isLoaded("bettercombat"))attacks.put(p.getUUID(),new Attack(p.serverLevel().getGameTime(),target.getUUID(),p.getMainHandItem()));
    }
    public static void beforeDamage(LivingDamageEvent.Pre event) {
        if(event.getEntity().level().isClientSide||generatedDamage)return;
        if(event.getEntity() instanceof Mob m){MobState s=state(m);if(s!=null&&s.active(Trait.BULWARK))event.setNewDamage(event.getNewDamage()*0.5f);}
        if(event.getSource().getDirectEntity() instanceof Mob m && m.getTarget()==event.getEntity()) {
            MobState s=state(m);if(s!=null&&s.active(Trait.BERSERK))event.setNewDamage((float)Math.min(event.getNewDamage()*1.5,event.getNewDamage()+ConfigStore.get().maxEffectDamage));
        }
    }
    public static void afterDamage(LivingDamageEvent.Post event) {
        if(event.getEntity().level().isClientSide||generatedDamage||event.getNewDamage()<=0)return;
        // The accepted damage event is the hit identity. Re-delivery is not another hit;
        // two genuine same-tick hits remain distinct even when intervening healing occurs.
        if(acceptedEvents.put(event,Boolean.TRUE)!=null)return;
        LivingEntity victim=event.getEntity();
        if(victim instanceof Mob mob) {
            MobState s=state(mob);
            if(s!=null) {
                var source=event.getSource();
                boolean hit=source.getEntity() instanceof LivingEntity && (source.getDirectEntity() instanceof LivingEntity || source.getDirectEntity() instanceof Projectile);
                if(hit) {
                    String key=mob.level().getGameTime()+":"+source.getEntity().getUUID()+":"+Float.floatToIntBits(mob.getHealth());
                    {
                        s.lastHit=key;var active=s.active();
                        var roll=FadeRule.roll(mob.level().getGameTime(),s.nextFade,mob.getHealth(),mob.getMaxHealth(),active.size(),mob.getRandom().nextDouble());
                        s.nextFade=roll.nextAttempt();
                        if(roll.outcome()==FadeRule.Outcome.DISABLED){s.disabled.add(active.get(mob.getRandom().nextInt(active.size())));refreshPassive(mob,s);}
                        s.save(mob);
                    }
                }
                if(source.getDirectEntity() instanceof ServerPlayer player && canAffect(mob,player,Trait.DISARM,false) && ready(mob,s,Trait.DISARM)) {
                    Attack a=attacks.remove(player.getUUID());
                    if(a!=null && a.tick==mob.level().getGameTime() && a.target.equals(mob.getUUID()) && a.stack==player.getMainHandItem())DisarmService.tryDisarm(player,InteractionHand.MAIN_HAND);
                }
                if(source.getDirectEntity() instanceof LivingEntity attacker && canAffect(mob,attacker,Trait.VENGEANCE,false)&&ready(mob,s,Trait.VENGEANCE))damage(mob,attacker,Math.min(ConfigStore.get().maxEffectDamage,event.getNewDamage()*0.25f));
            }
        }
        if(event.getSource().getDirectEntity() instanceof Mob attacker && attacker.getTarget()==victim && victim.isAlive()) {
            MobState s=state(attacker);if(s==null)return;
            for(Trait trait:s.active()) {
                if(Set.of(Trait.DISARM,Trait.VENGEANCE,Trait.REGEN,Trait.BULWARK,Trait.BERSERK,Trait.UNYIELDING,Trait.ONE_UP).contains(trait))continue;
                if(!canAffect(attacker,victim,trait,true)||!ready(attacker,s,trait))continue;
                if(trait.directional()){performMovement(attacker,victim,trait);continue;}
                switch(trait) {
                    case ALCHEMIST -> performSplash(attacker,victim);
                    case POISONOUS -> effect(attacker,victim,MobEffects.POISON,80);
                    case WITHER -> effect(attacker,victim,MobEffects.WITHER,60);
                    case WEAKNESS -> effect(attacker,victim,MobEffects.WEAKNESS,100);
                    case DARKNESS -> effect(attacker,victim,MobEffects.BLINDNESS,60);
                    case GRAVITY,QUICKSAND,WEBBER -> effect(attacker,victim,MobEffects.MOVEMENT_SLOWDOWN,80);
                    case SAPPER -> effect(attacker,victim,MobEffects.HUNGER,100);
                    case EXHAUST -> {if(victim instanceof Player p)p.causeFoodExhaustion(1);}
                    case FIERY -> victim.igniteForSeconds(2);
                    case LIFESTEAL -> attacker.heal((float)Math.min(4,event.getNewDamage()*0.25));
                    case STORM -> damage(attacker,victim,Math.min(4,ConfigStore.get().maxEffectDamage));
                    case CLOAKING -> effect(attacker,attacker,MobEffects.INVISIBILITY,60);
                    case SPRINT -> effect(attacker,attacker,MobEffects.MOVEMENT_SPEED,80);
                    default -> {}
                }
            }
        }
    }
    public static boolean canAffect(Mob mob,LivingEntity target,Trait trait,boolean currentOnly) {
        if(!(mob.level() instanceof ServerLevel) || !mob.isAlive()||!target.isAlive() || mob.level()!=target.level())return false;
        if(currentOnly&&mob.getTarget()!=target)return false;
        if(target!=mob && !mob.canAttack(target))return false;
        if(target instanceof Player p && (p.isCreative()||p.isSpectator()))return false;
        if(target!=mob && (mob.isAlliedTo(target)||target instanceof TamableAnimal t && t.isTame()))return false;
        var rule=ConfigStore.get().trait(trait);
        if(mob.distanceToSqr(target)>rule.range*rule.range || !mob.hasLineOfSight(target) || target.isInvulnerable())return false;
        if(!ProtectionChecks.allowsAttack(mob,target))return false;
        return !NeoForge.EVENT_BUS.post(new StellarTargetEvent(mob,target,trait)).isCanceled();
    }
    private static boolean ready(Mob mob,MobState s,Trait trait) {
        var rule=ConfigStore.get().trait(trait);long now=mob.level().getGameTime();
        if(!s.active(trait)||!rule.enabled||now<s.cooldowns.getOrDefault(trait,0L))return false;
        // Passive traits do not consume activation budget.
        if(Set.of(Trait.BULWARK,Trait.BERSERK,Trait.UNYIELDING).contains(trait))return false;
        Budget b=budgets.computeIfAbsent((ServerLevel)mob.level(),x->new Budget());if(b.tick!=now){b.tick=now;b.effects=0;}
        if(b.effects>=ConfigStore.get().maxEffectsPerTick)return false;
        s.cooldowns.put(trait,now+rule.cooldownTicks);s.save(mob);
        if(mob.getRandom().nextDouble()>=rule.chance)return false;
        b.effects++;return true;
    }
    public static boolean move(Mob mob,LivingEntity target,Trait trait) {
        MobState s=state(mob);if(s==null||!trait.directional()||!canAffect(mob,target,trait,true)||!ready(mob,s,trait))return false;
        return performMovement(mob,target,trait);
    }
    private static boolean performMovement(Mob mob,LivingEntity target,Trait trait) {
        MobState s=state(mob);if(s==null||!s.active(trait)||!trait.directional()||!canAffect(mob,target,trait,true)||target.isPassenger())return false;
        var r=ConfigStore.get().trait(trait);var dir=MovementDirection.resolve(trait,target.getX()-mob.getX(),target.getZ()-mob.getZ(),r.strength);
        Vec3 velocity=new Vec3(dir.x(),dir.y(),dir.z());
        if(velocity.lengthSqr()<0.001)return false;
        Vec3 swept=velocity.scale(trait==Trait.BLAST_OFF?5:4);
        if(!mob.level().noCollision(target,target.getBoundingBox().expandTowards(swept).inflate(0.05,0,0.05)))return false;
        if(mob.level().clip(new ClipContext(target.getEyePosition(),target.getEyePosition().add(swept),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,target)).getType()!=HitResult.Type.MISS)return false;
        target.setDeltaMovement(velocity);target.hurtMarked=true;
        if(target instanceof ServerPlayer p)p.connection.send(new ClientboundSetEntityMotionPacket(p));return true;
    }
    private static void effect(Mob m,LivingEntity target,Holder<MobEffect> effect,int ticks){target.addEffect(new MobEffectInstance(effect,ticks,0),m);}
    private static void damage(Mob m,LivingEntity target,double amount){if(amount<=0)return;generatedDamage=true;try{target.hurt(m.damageSources().mobAttack(m),(float)amount);}finally{generatedDamage=false;}}
    public static int splash(Mob mob,LivingEntity target) {
        MobState s=state(mob);if(s==null||!canAffect(mob,target,Trait.ALCHEMIST,true)||!ready(mob,s,Trait.ALCHEMIST))return 0;
        return performSplash(mob,target);
    }
    private static int performSplash(Mob mob,LivingEntity target) {
        MobState s=state(mob);if(s==null||!s.active(Trait.ALCHEMIST)||!canAffect(mob,target,Trait.ALCHEMIST,true))return 0;
        var rules=ConfigStore.get().potions;var chosen=PotionPool.choose(PotionPool.discover(rules),mob.getRandom());if(chosen.isEmpty())return 0;
        List<LivingEntity> targets=new ArrayList<>(mob.level().getEntitiesOfClass(LivingEntity.class,target.getBoundingBox().inflate(rules.radius),e->e.distanceToSqr(target)<=rules.radius*rules.radius));
        targets.sort(Comparator.comparingDouble(e->e.distanceToSqr(target)));int affected=0;
        for(LivingEntity nearby:targets) {
            if(affected>=rules.maxTargets)break;
            if(!canAffect(mob,nearby,Trait.ALCHEMIST,false))continue;
            boolean applied=false;
            for(MobEffectInstance original:chosen.get().potion().getEffects()) {
                int amplifier=Math.min(original.getAmplifier(),rules.maxAmplifier);
                if(original.getEffect().is(MobEffects.HEAL)){nearby.heal(Math.min(4,2<<amplifier));applied=true;}
                else if(original.getEffect().is(MobEffects.HARM)){damage(mob,nearby,Math.min(ConfigStore.get().maxEffectDamage,2<<amplifier));applied=true;}
                else {var bounded=new MobEffectInstance(original.getEffect(),Math.min(Math.max(1,original.getDuration()),rules.maxDurationTicks),amplifier);if(nearby.canBeAffected(bounded))applied|=nearby.addEffect(bounded,mob);}
            }
            if(applied)affected++;
        }
        mob.level().levelEvent(2002,target.blockPosition(),0xb969dd);return affected;
    }
    public static void tick(Mob mob) {
        MobState s=state(mob);if(s==null||!mob.isAlive()||mob.isRemoved())return;
        if(s.active(Trait.ONE_UP)&&!s.oneUpSpent) {
            float maximum=mob.getMaxHealth(),limit=(float)Math.min(maximum,ConfigStore.get().maxHealth);
            float health=mob.getHealth();
            if(Float.isFinite(maximum)&&Float.isFinite(limit)&&Float.isFinite(health)&&health>0&&health<maximum*0.25f&&health<limit&&ready(mob,s,Trait.ONE_UP)) {
                // Consume before invoking the cancellable healing hook, so re-entry,
                // partial healing or cancellation cannot grant repeat activations.
                s.oneUpSpent=true;s.disabled.add(Trait.ONE_UP);s.save(mob);
                mob.heal(limit-health);
                // A healing-event multiplier must not expand this activation's cap.
                if(mob.getHealth()>limit)mob.setHealth(limit);
            }
        }
        if(mob.tickCount%20!=0)return;
        if(s.active(Trait.REGEN)&&!mob.isOnFire()&&mob.getTarget()!=null && ready(mob,s,Trait.REGEN))mob.heal(1);
    }
    public static void hud(ServerPlayer player) {
        HudSnapshot snapshot=new HudSnapshot();Vec3 eye=player.getEyePosition(),view=player.getLookAngle();
        Mob selected=null;double score=Double.NEGATIVE_INFINITY;
        for(Mob mob:player.serverLevel().getEntitiesOfClass(Mob.class,player.getBoundingBox().inflate(24),m->state(m)!=null&&m.isAlive())) {
            Vec3 toward=mob.getEyePosition().subtract(eye);double distance=toward.length();double dot=distance<0.001?1:view.dot(toward.scale(1/distance));
            if(dot<0.6||!player.hasLineOfSight(mob))continue;double candidate=dot*100-distance;if(candidate>score){score=candidate;selected=mob;}
        }
        if(selected!=null) {MobState s=state(selected);snapshot.entityId=selected.getId();snapshot.name=selected.getName().getString();snapshot.theme=s.theme;snapshot.health=selected.getHealth();snapshot.maxHealth=selected.getMaxHealth();snapshot.traits=s.traits.stream().map(Trait::id).toList();snapshot.disabled=s.disabled.stream().map(Trait::id).toList();}
        StellarNetwork.hud(player,snapshot);
    }
    public static void forget(UUID player){attacks.remove(player);}
    public static void reset(){states.clear();budgets.clear();attacks.clear();acceptedEvents.clear();generatedDamage=false;}
}
