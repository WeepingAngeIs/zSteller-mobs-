package dev.anya.stellarmobs.core;

import dev.anya.stellarmobs.StellarMobs;
import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Original bounded reward hooks. Only owned Stellar states can receive these additions. */
public final class StellarLoot {
    public static final String LOOT_PAID="stellarmobs_loot_paid";
    public static final String XP_PAID="stellarmobs_xp_paid";
    private record Pools(StellarConfig.LootRule rule,long revision,List<ItemStack> elite,List<ItemStack> ultra,List<ItemStack> infernal) {}
    private static final Map<ServerLevel,Pools> CACHE=new WeakHashMap<>();
    private StellarLoot() {}
    public static void clearCache(){CACHE.clear();}

    /** Register at LOWEST priority without receiveCanceled; append to vanilla's captured drops. */
    public static void drops(LivingDropsEvent event) {
        if(event.isCanceled() || !event.isRecentlyHit() || !(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level))return;
        if(!level.getServer().isSameThread() || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))return;
        StellarConfig config=ConfigStore.get();
        if(config.loot==null || !config.loot.enabled || mob.getPersistentData().getBoolean(LOOT_PAID))return;
        MobState state=owned(mob);if(state==null)return;
        int originalCount=state.traits.size();
        Pools pools=pools(level,config);
        List<ItemStack> pool=originalCount<=5?pools.elite:originalCount<=10?pools.ultra:pools.infernal;
        // Mark even an empty/invalid table: changing config cannot re-pay the same death.
        mob.getPersistentData().putBoolean(LOOT_PAID,true);
        if(pool.isEmpty())return;
        List<ItemEntity> additions=new ArrayList<>();
        for(int i=0;i<drawCount(originalCount);i++) {
            ItemStack selected=pool.get(level.getRandom().nextInt(pool.size())).copy();
            ItemEntity drop=new ItemEntity(level,mob.getX(),mob.getY()+0.5,mob.getZ(),selected);
            drop.setDefaultPickUpDelay();
            additions.add(drop);
        }
        // No addFreshEntity: NeoForge owns dispatch of this collection once the event completes.
        event.getDrops().addAll(additions);
    }

    /** Add to the existing vanilla experience amount, never replacing or separately spawning it. */
    public static void experience(LivingExperienceDropEvent event) {
        if(event.isCanceled() || event.getAttackingPlayer()==null || !(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level))return;
        if(!level.getServer().isSameThread() || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))return;
        StellarConfig.LootRule rule=ConfigStore.get().loot;
        if(rule==null || !rule.enabled || mob.getPersistentData().getBoolean(XP_PAID) || owned(mob)==null)return;
        mob.getPersistentData().putBoolean(XP_PAID,true);
        long total=(long)Math.max(0,event.getDroppedExperience())+Math.clamp(rule.bonusExperience,0,250);
        event.setDroppedExperience((int)Math.min(Integer.MAX_VALUE,total));
    }

    private static MobState owned(Mob mob) {
        // A legacy entity with both states requires explicit migration review; never double-pay it.
        if(!mob.getPersistentData().getString("InfernalMobsMod").isBlank())return null;
        return MobState.load(mob);
    }
    public static int drawCount(int originalTraits){return originalTraits<=0?0:(int)Math.min(3,((long)originalTraits+4)/5);}

    /** Valid source components and count are retained; invalid/unknown/oversize entries are omitted whole. */
    public static ItemStack parse(ServerLevel level,String snbt) {
        if(snbt==null || snbt.getBytes(StandardCharsets.UTF_8).length>8192)return ItemStack.EMPTY;
        try {
            CompoundTag tag=TagParser.parseTag(snbt);
            if(!tag.contains("id",Tag.TAG_STRING))return ItemStack.EMPTY;
            for(String key:tag.getAllKeys())if(!Set.of("id","count","components").contains(key))return ItemStack.EMPTY;
            if(tag.contains("count")&&!tag.contains("count",Tag.TAG_INT))return ItemStack.EMPTY;
            int count=tag.contains("count",Tag.TAG_INT)?tag.getInt("count"):1;
            if(count<1||count>64)return ItemStack.EMPTY;
            ResourceLocation id=ResourceLocation.tryParse(tag.getString("id"));
            if(id==null||!BuiltInRegistries.ITEM.containsKey(id))return ItemStack.EMPTY;
            // Use only a fully successful codec result; never accept a partial decode that strips a bad component.
            ItemStack stack=ItemStack.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE),tag).result().orElse(ItemStack.EMPTY);
            if(stack.isEmpty() || stack.getCount()!=count || stack.getCount()>Math.min(64,stack.getMaxStackSize()))return ItemStack.EMPTY;
            return stack;
        } catch(Exception | LinkageError ex) {return ItemStack.EMPTY;}
    }
    private static Pools pools(ServerLevel level,StellarConfig config) {
        Pools existing=CACHE.get(level);
        if(existing!=null&&existing.rule==config.loot&&existing.revision==config.revision)return existing;
        List<ItemStack> elite=parseTable(level,config.loot.elite),ultra=parseTable(level,config.loot.ultra),infernal=parseTable(level,config.loot.infernal);
        Pools result=new Pools(config.loot,config.revision,elite,ultra,infernal);CACHE.put(level,result);return result;
    }
    private static List<ItemStack> parseTable(ServerLevel level,List<String> table) {
        if(table==null)return List.of();
        List<ItemStack> valid=new ArrayList<>();int rejected=0,totalBytes=0;
        for(String entry:table.subList(0,Math.min(table.size(),128))) {
            int bytes=entry==null?0:entry.getBytes(StandardCharsets.UTF_8).length;
            totalBytes+=bytes;if(totalBytes>65536){rejected++;break;}
            ItemStack parsed=parse(level,entry);if(parsed.isEmpty())rejected++;else valid.add(parsed);
        }
        if(rejected>0)StellarMobs.LOGGER.warn("Stellar loot omitted {} invalid, unavailable, or oversized entries; original preset retained",rejected);
        return List.copyOf(valid);
    }
}
