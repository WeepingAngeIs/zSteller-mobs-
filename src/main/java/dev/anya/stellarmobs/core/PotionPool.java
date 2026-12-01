package dev.anya.stellarmobs.core;

import dev.anya.stellarmobs.config.StellarConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.alchemy.Potion;
import java.util.*;

public final class PotionPool {
    public record Entry(ResourceLocation id,Potion potion,double weight) {}
    public static List<Entry> discover(StellarConfig.PotionRule rules) {
        List<Entry> out=new ArrayList<>();
        for(var key:BuiltInRegistries.POTION.keySet()) {
            String id=key.toString();
            if(!rules.allow.isEmpty()&&!rules.allow.contains(id) || rules.deny.contains(id))continue;
            Potion p=BuiltInRegistries.POTION.get(key);
            double weight=rules.weights.getOrDefault(id,1.0);
            if(p==null || p.getEffects().isEmpty() || p.getEffects().size()>8 || !Double.isFinite(weight)||weight<=0)continue;
            boolean valid=true;
            for(MobEffectInstance effect:p.getEffects()) {
                var holder=effect.getEffect();
                if(!holder.isBound() || BuiltInRegistries.MOB_EFFECT.getKey(holder.value())==null){valid=false;break;}
                // Arbitrary instant mod callbacks cannot be bounded by duration; omit until verified.
                if(holder.value().isInstantenous() && !holder.is(MobEffects.HEAL) && !holder.is(MobEffects.HARM)){valid=false;break;}
                if(effect.getAmplifier()<0){valid=false;break;}
            }
            if(valid)out.add(new Entry(key,p,Math.min(100,weight)));
        }
        out.sort(Comparator.comparing(e->e.id.toString()));return List.copyOf(out);
    }
    public static Optional<Entry> choose(List<Entry> pool,RandomSource random) {
        double total=pool.stream().mapToDouble(Entry::weight).sum();if(total<=0)return Optional.empty();
        double draw=random.nextDouble()*total;for(Entry e:pool){draw-=e.weight;if(draw<0)return Optional.of(e);}return Optional.of(pool.getLast());
    }
}
