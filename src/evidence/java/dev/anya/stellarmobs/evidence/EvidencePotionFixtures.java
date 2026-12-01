package dev.anya.stellarmobs.evidence;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.alchemy.Potion;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Synthetic registry content exists only in the hosted evidence fixture mod. */
public final class EvidencePotionFixtures {
    private static final String MOD = "stellarmobsevidence";
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MOD);
    private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, MOD);

    private static final DeferredHolder<MobEffect, MobEffect> UNVERIFIED_INSTANT = EFFECTS.register(
            "unverified_instant", () -> new MobEffect(MobEffectCategory.HARMFUL, 0xcb74ae) {
                @Override public boolean isInstantenous() { return true; }
            });

    public static final DeferredHolder<Potion, Potion> BOUNDED = POTIONS.register("bounded_fixture",
            () -> new Potion(new MobEffectInstance(MobEffects.REGENERATION, 1000, 4)));
    public static final DeferredHolder<Potion, Potion> REJECTED_INSTANT = POTIONS.register("rejected_instant_fixture",
            () -> new Potion(new MobEffectInstance(UNVERIFIED_INSTANT, 1, 0)));

    private EvidencePotionFixtures() {}

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
        POTIONS.register(modBus);
    }
}
