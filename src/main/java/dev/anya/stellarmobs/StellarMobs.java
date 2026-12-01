package dev.anya.stellarmobs;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import dev.anya.stellarmobs.config.*;
import dev.anya.stellarmobs.core.*;
import dev.anya.stellarmobs.disarm.DisarmService;
import dev.anya.stellarmobs.network.StellarNetwork;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.*;
import org.slf4j.Logger;

@Mod(StellarMobs.ID)
public final class StellarMobs {
    public static final String ID="stellarmobs";
    public static final Logger LOGGER=LogUtils.getLogger();
    public StellarMobs(IEventBus bus){bus.addListener(StellarNetwork::register);NeoForge.EVENT_BUS.register(this);}
    @SubscribeEvent public void starting(ServerAboutToStartEvent event){ConfigStore.load(event.getServer());}
    @SubscribeEvent public void stopped(ServerStoppedEvent event){StellarEngine.reset();StellarNetwork.reset();DisarmService.reset();StellarLoot.clearCache();}
    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent event){var id=event.getEntity().getUUID();StellarEngine.forget(id);StellarNetwork.forget(id);DisarmService.forget(id);}
    @SubscribeEvent public void spawn(MobSpawnEvent.FinalizeSpawn event){if(!event.getEntity().level().isClientSide)StellarEngine.rollNew(event.getEntity());}
    @SubscribeEvent public void join(EntityJoinLevelEvent event){if(!event.getLevel().isClientSide&&event.getEntity() instanceof Mob mob)StellarEngine.state(mob);}
    @SubscribeEvent public void attack(AttackEntityEvent event){StellarEngine.rememberAttack(event.getEntity(),event.getTarget());}
    @SubscribeEvent public void beforeDamage(LivingDamageEvent.Pre event){StellarEngine.beforeDamage(event);}
    @SubscribeEvent public void afterDamage(LivingDamageEvent.Post event){StellarEngine.afterDamage(event);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public void drops(LivingDropsEvent event){StellarLoot.drops(event);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public void experience(LivingExperienceDropEvent event){StellarLoot.experience(event);}
    @SubscribeEvent public void tick(EntityTickEvent.Post event){if(event.getEntity() instanceof Mob mob&&!mob.level().isClientSide)StellarEngine.tick(mob);}
    @SubscribeEvent public void playerTick(PlayerTickEvent.Post event){if(event.getEntity() instanceof ServerPlayer p&&p.tickCount%5==0)StellarEngine.hud(p);}
    @SubscribeEvent public void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("stellar").requires(s->s.hasPermission(2))
            .then(Commands.literal("editor").executes(ctx->{var p=ctx.getSource().getPlayerOrException();StellarNetwork.open(p);return 1;}))
            .then(Commands.literal("status").executes(ctx->{ctx.getSource().sendSuccess(()->Component.literal("Stellar Mobs test candidate | automatic spawning="+ConfigStore.get().enabled+" | legacy present="+StellarEngine.legacyPresent()+" | "+ProtectionChecks.status()),false);return 1;}))
            .then(Commands.literal("assign").then(Commands.argument("targets",EntityArgument.entities()).then(Commands.argument("traits",StringArgumentType.greedyString()).executes(ctx->{
                try{var traits=TraitRules.parseAssignment(StringArgumentType.getString(ctx,"traits"));int applied=0;for(var e:EntityArgument.getEntities(ctx,"targets"))if(e instanceof Mob m&&StellarEngine.assign(m,traits))applied++;final int n=applied;ctx.getSource().sendSuccess(()->Component.literal("Assigned Stellar traits to "+n+" eligible mobs."),false);return applied;}
                catch(IllegalArgumentException ex){ctx.getSource().sendFailure(Component.literal(ex.getMessage()));return 0;}
            })))));
    }
}
