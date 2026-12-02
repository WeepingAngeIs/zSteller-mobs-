package dev.anya.stellarmobs.core;

import net.minecraft.nbt.*;
import net.minecraft.world.entity.Mob;
import java.util.*;

public final class MobState {
    public static final String KEY="stellarmobs";
    public final List<Trait> traits;
    public final Set<Trait> disabled=EnumSet.noneOf(Trait.class);
    public final Map<Trait,Long> cooldowns=new EnumMap<>(Trait.class);
    public long nextFade=0;
    public boolean oneUpSpent;
    public String lastHit="",theme="pink";
    public MobState(Collection<Trait> traits) { this.traits=TraitRules.normalize(traits); }
    public boolean active(Trait trait) { return traits.contains(trait)&&!disabled.contains(trait); }
    public List<Trait> active() {return traits.stream().filter(t->!disabled.contains(t)).toList();}
    public void save(Mob mob) {mob.getPersistentData().put(KEY,tag());}
    public CompoundTag tag() {
        CompoundTag tag=new CompoundTag();tag.putInt("schema",1);
        ListTag list=new ListTag();for(Trait t:traits)list.add(StringTag.valueOf(t.id()));tag.put("traits",list);
        ListTag faded=new ListTag();for(Trait t:disabled)faded.add(StringTag.valueOf(t.id()));tag.put("disabled",faded);
        tag.putLong("nextFade",nextFade);tag.putString("theme",theme);
        if(traits.contains(Trait.ONE_UP)||oneUpSpent)tag.putBoolean("oneUpSpent",oneUpSpent);
        CompoundTag cds=new CompoundTag();cooldowns.forEach((k,v)->cds.putLong(k.id(),v));tag.put("cooldowns",cds);return tag;
    }
    public static MobState load(Mob mob) {return load(mob.getPersistentData().getCompound(KEY));}
    public static MobState load(CompoundTag tag) {
        if(tag.getInt("schema")!=1)return null;
        List<Trait> raw=new ArrayList<>();ListTag list=tag.getList("traits",Tag.TAG_STRING);
        for(int i=0;i<Math.min(64,list.size());i++)Trait.byId(list.getString(i))
                // Old/unsupported or malformed data never gains a fresh life on load.
                .filter(t->t!=Trait.ONE_UP||tag.contains("oneUpSpent",Tag.TAG_BYTE)).ifPresent(raw::add);
        MobState state=new MobState(raw); // persisted corruption cannot re-enable multiple directions
        ListTag faded=tag.getList("disabled",Tag.TAG_STRING);
        for(int i=0;i<Math.min(64,faded.size());i++)Trait.byId(faded.getString(i)).filter(state.traits::contains).ifPresent(state.disabled::add);
        state.nextFade=Math.max(0,tag.getLong("nextFade"));state.theme=tag.getString("theme");
        state.oneUpSpent=tag.getBoolean("oneUpSpent");
        if(state.oneUpSpent&&state.traits.contains(Trait.ONE_UP))state.disabled.add(Trait.ONE_UP);
        CompoundTag cds=tag.getCompound("cooldowns");for(Trait t:state.traits)state.cooldowns.put(t,cds.getLong(t.id()));
        return state.traits.isEmpty()?null:state;
    }
}
