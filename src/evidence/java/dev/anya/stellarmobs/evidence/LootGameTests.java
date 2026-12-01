package dev.anya.stellarmobs.evidence;

import com.mojang.authlib.GameProfile;
import dev.anya.stellarmobs.config.ConfigStore;
import dev.anya.stellarmobs.config.StellarConfig;
import dev.anya.stellarmobs.core.MobState;
import dev.anya.stellarmobs.core.StellarLoot;
import dev.anya.stellarmobs.core.Trait;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Authored hosted-server tests. No result is claimed until their recorded Actions run executes. */
@GameTestHolder("stellarmobsevidence")
@PrefixGameTestTemplate(false)
public final class LootGameTests {
    private static final List<Trait> TRAITS=List.of(Trait.BERSERK,Trait.ALCHEMIST,Trait.DISARM,Trait.CLOAKING,
        Trait.DARKNESS,Trait.EXHAUST,Trait.FIERY,Trait.GRAVITY,Trait.LIFESTEAL,Trait.POISONOUS,Trait.QUICKSAND,Trait.REGEN);
    private static Mob mob(GameTestHelper helper,int count) {
        Mob mob=EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(mob!=null,"Could not create synthetic zombie");
        BlockPos p=helper.absolutePos(new BlockPos(2,1,2));mob.setPos(p.getX()+.5,p.getY(),p.getZ()+.5);
        MobState state=new MobState(TRAITS.subList(0,count));state.disabled.addAll(state.traits);state.save(mob);
        helper.assertTrue(state.traits.size()==count,"Test trait count normalized unexpectedly");
        return mob;
    }
    private static ServerPlayer player(GameTestHelper helper) {
        var p=FakePlayerFactory.get(helper.getLevel(),new GameProfile(UUID.randomUUID(),"StellarLoot"));p.setGameMode(GameType.SURVIVAL);return p;
    }
    private static StellarConfig.LootRule deterministic() {
        var r=new StellarConfig.LootRule();r.elite=List.of("{id:\"minecraft:cookie\",count:5}");
        r.ultra=List.of("{id:\"minecraft:gold_nugget\",count:2}");r.infernal=List.of("{id:\"minecraft:diamond\",count:3}");return r;
    }
    @GameTest(templateNamespace="stellarmobsevidence",template="empty",timeoutTicks=80)
    public static void loot_archived_source_tables_parse_in_real_registry(GameTestHelper helper) throws Exception {
        try(InputStream in=LootGameTests.class.getResourceAsStream("/presets/unyielding-candidate.json")) {
            helper.assertTrue(in!=null,"Candidate source preset absent");
            StellarConfig cfg=StellarConfig.GSON.fromJson(new String(in.readAllBytes(),StandardCharsets.UTF_8),StellarConfig.class);
            int total=0;
            for(List<String> table:List.of(cfg.loot.elite,cfg.loot.ultra,cfg.loot.infernal))for(String entry:table){
                ItemStack parsed=StellarLoot.parse(helper.getLevel(),entry);
                helper.assertTrue(!parsed.isEmpty(),"A source SNBT entry failed registry parsing");total++;
            }
            helper.assertTrue(total==47,"Source table count changed without a provenance update");
        }
        helper.succeed();
    }
    @GameTest(templateNamespace="stellarmobsevidence",template="empty",timeoutTicks=80)
    public static void loot_parse_preserves_components_and_omits_invalid_entries(GameTestHelper helper) {
        ItemStack original=new ItemStack(Items.DIAMOND_SWORD);
        original.setDamageValue(123);original.set(DataComponents.CUSTOM_NAME,Component.literal("Synthetic loot component check"));
        CompoundTag data=new CompoundTag();data.putString("marker","synthetic");data.putIntArray("values",new int[]{3,5,8});
        original.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        ItemStack decoded=StellarLoot.parse(helper.getLevel(),original.save(helper.getLevel().registryAccess()).toString());
        helper.assertTrue(ItemStack.matches(original,decoded),"Loot parsing changed components, damage, item or count");
        helper.assertTrue(StellarLoot.parse(helper.getLevel(),"{id:\"missing_mod:unknown\",count:1}").isEmpty(),"Unknown item accepted");
        helper.assertTrue(StellarLoot.parse(helper.getLevel(),"{id:\"minecraft:diamond\",count:65}").isEmpty(),"Over-cap count accepted");
        helper.assertTrue(StellarLoot.parse(helper.getLevel(),"{id:\"minecraft:diamond_sword\",count:2}").isEmpty(),"Invalid overstacked equipment accepted");
        helper.assertTrue(StellarLoot.parse(helper.getLevel(),"not SNBT").isEmpty(),"Malformed SNBT accepted");
        helper.assertTrue(StellarLoot.parse(helper.getLevel(),"{id:\"minecraft:diamond\",count:1,components:{\"missing_mod:unknown\":1}}").isEmpty(),"Unknown component accepted");
        helper.assertTrue(StellarLoot.parse(helper.getLevel()," ".repeat(8193)).isEmpty(),"Oversize entry accepted");
        helper.succeed();
    }
    @GameTest(templateNamespace="stellarmobsevidence",template="empty",timeoutTicks=80)
    public static void loot_faded_traits_keep_original_tier_and_duplicate_events_do_not_pay(GameTestHelper helper) {
        var cfg=ConfigStore.get();var previous=cfg.loot;cfg.loot=deterministic();StellarLoot.clearCache();
        try {
            for(int count:new int[]{5,6,11,12}) {
                Mob mob=mob(helper,count);List<ItemEntity> drops=new ArrayList<>();
                ItemEntity vanilla=new ItemEntity(helper.getLevel(),mob.getX(),mob.getY(),mob.getZ(),new ItemStack(Items.IRON_HELMET));drops.add(vanilla);
                LivingDropsEvent event=new LivingDropsEvent(mob,helper.getLevel().damageSources().generic(),drops,true);
                StellarLoot.drops(event);
                helper.assertTrue(drops.size()==1+StellarLoot.drawCount(count),"Original trait count did not determine draw count");
                helper.assertTrue(drops.getFirst()==vanilla,"Existing vanilla/equipment drop changed");
                for(int i=1;i<drops.size();i++) {
                    ItemStack stack=drops.get(i).getItem();
                    helper.assertTrue(count<=5?stack.is(Items.COOKIE)&&stack.getCount()==5:count<=10?stack.is(Items.GOLD_NUGGET)&&stack.getCount()==2:stack.is(Items.DIAMOND)&&stack.getCount()==3,"Wrong tier or original source count");
                }
                int first=drops.size();StellarLoot.drops(event);helper.assertTrue(drops.size()==first,"Duplicate event produced another payout");
                Mob reloaded=mob(helper,count);reloaded.load(mob.saveWithoutId(new CompoundTag()));
                List<ItemEntity> afterReload=new ArrayList<>();StellarLoot.drops(new LivingDropsEvent(reloaded,helper.getLevel().damageSources().generic(),afterReload,true));
                helper.assertTrue(afterReload.isEmpty(),"Persisted payout guard was lost on NBT roundtrip");
            }
            helper.assertTrue(StellarLoot.drawCount(0)==0&&StellarLoot.drawCount(Integer.MAX_VALUE)==3,"Draw budget or integer overflow protection failed");
        } finally {cfg.loot=previous;StellarLoot.clearCache();}
        helper.succeed();
    }
    @GameTest(templateNamespace="stellarmobsevidence",template="empty",timeoutTicks=80)
    public static void loot_respects_cancel_ownership_player_kill_and_xp_addition(GameTestHelper helper) {
        var cfg=ConfigStore.get();var previous=cfg.loot;cfg.loot=deterministic();StellarLoot.clearCache();
        try {
            Mob owned=mob(helper,5);List<ItemEntity> drops=new ArrayList<>();
            LivingDropsEvent canceled=new LivingDropsEvent(owned,helper.getLevel().damageSources().generic(),drops,true);canceled.setCanceled(true);StellarLoot.drops(canceled);
            helper.assertTrue(drops.isEmpty()&&!owned.getPersistentData().getBoolean(StellarLoot.LOOT_PAID),"Canceled event was paid or consumed");
            StellarLoot.drops(new LivingDropsEvent(owned,helper.getLevel().damageSources().generic(),drops,false));
            helper.assertTrue(drops.isEmpty(),"Non-player kill received bonus loot");
            Mob ordinary=EntityType.ZOMBIE.create(helper.getLevel());
            StellarLoot.drops(new LivingDropsEvent(ordinary,helper.getLevel().damageSources().generic(),drops,true));
            helper.assertTrue(drops.isEmpty(),"Unowned entity received bonus loot");
            owned.getPersistentData().putString("InfernalMobsMod","Berserk");
            StellarLoot.drops(new LivingDropsEvent(owned,helper.getLevel().damageSources().generic(),drops,true));
            helper.assertTrue(drops.isEmpty(),"Legacy mixed-state mob received duplicate-system loot");
            owned.getPersistentData().remove("InfernalMobsMod");
            LivingExperienceDropEvent noPlayer=new LivingExperienceDropEvent(owned,null,7);StellarLoot.experience(noPlayer);
            helper.assertTrue(noPlayer.getDroppedExperience()==7,"No-player experience changed");
            LivingExperienceDropEvent xp=new LivingExperienceDropEvent(owned,player(helper),7);StellarLoot.experience(xp);
            helper.assertTrue(xp.getDroppedExperience()==32,"Bonus XP replaced rather than added to vanilla XP");
            StellarLoot.experience(xp);helper.assertTrue(xp.getDroppedExperience()==32,"Repeated XP event paid twice");
        } finally {cfg.loot=previous;StellarLoot.clearCache();}
        helper.succeed();
    }
    @GameTest(batch="stellar_loot_pipeline",templateNamespace="stellarmobsevidence",template="empty",timeoutTicks=80)
    public static void loot_real_player_hit_death_reaches_registered_handlers(GameTestHelper helper) {
        var cfg=ConfigStore.get();var previous=cfg.loot;
        ItemStack reward=new ItemStack(Items.DIAMOND,3);CompoundTag marker=new CompoundTag();marker.putString("stellar_test_reward","death_pipeline");reward.set(DataComponents.CUSTOM_DATA,CustomData.of(marker));
        var rules=deterministic();rules.elite=List.of(reward.save(helper.getLevel().registryAccess()).toString());cfg.loot=rules;StellarLoot.clearCache();
        Mob actual=mob(helper,5);actual.setNoAi(true);helper.getLevel().addFreshEntity(actual);
        boolean hit=actual.hurt(helper.getLevel().damageSources().playerAttack(player(helper)),10000);
        if(!hit){cfg.loot=previous;StellarLoot.clearCache();helper.fail("Synthetic player hit did not damage target");return;}
        helper.runAfterDelay(25,()->{
            try {
                helper.assertTrue(actual.getPersistentData().getBoolean(StellarLoot.LOOT_PAID),"Real death did not reach registered drops handler");
                helper.assertTrue(actual.getPersistentData().getBoolean(StellarLoot.XP_PAID),"Real death did not reach registered experience handler");
                long matching=helper.getLevel().getEntitiesOfClass(ItemEntity.class,actual.getBoundingBox().inflate(4)).stream().filter(e->ItemStack.matches(e.getItem(),reward)).count();
                helper.assertTrue(matching==1,"Actual death produced zero or duplicate configured reward stacks");
                helper.succeed();
            } finally {cfg.loot=previous;StellarLoot.clearCache();}
        });
    }
}
