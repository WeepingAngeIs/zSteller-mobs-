package dev.anya.stellarmobs.core;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
/** Public integration veto for an individual ability target, including beneficial splashes. */
public final class StellarTargetEvent extends Event implements ICancellableEvent {
    public final Mob caster;
    public final LivingEntity target;
    public final Trait trait;
    public StellarTargetEvent(Mob caster,LivingEntity target,Trait trait){this.caster=caster;this.target=target;this.trait=trait;}
}
