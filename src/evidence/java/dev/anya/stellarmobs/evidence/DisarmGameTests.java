package dev.anya.stellarmobs.evidence;

import com.mojang.authlib.GameProfile;
import dev.anya.stellarmobs.core.StellarEngine;
import dev.anya.stellarmobs.core.Trait;
import dev.anya.stellarmobs.disarm.DisarmResult;
import dev.anya.stellarmobs.disarm.DisarmService;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual dedicated-server adapter tests, packaged only in the evidence mod. */
@GameTestHolder("stellarmobsevidence")
@PrefixGameTestTemplate(false)
public final class DisarmGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "StellarTest"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.containerMenu = player.inventoryMenu;
        player.setHealth(player.getMaxHealth());
        BlockPos position = helper.absolutePos(new BlockPos(1, 1, 1));
        player.setPos(position.getX() + .5, position.getY(), position.getZ() + .5);
        return player;
    }

    private static ItemStack decoratedSword() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.setDamageValue(137);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Synthetic Stellar test sword"));
        CompoundTag custom = new CompoundTag();
        custom.putString("test_owner", "synthetic");
        CompoundTag nested = new CompoundTag();
        nested.putInt("identity", 42);
        nested.putString("keep", "all components");
        custom.put("nested", nested);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return stack;
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    private static int matchingStacks(ServerPlayer player, ItemStack expected) {
        int matches = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (ItemStack.matches(player.getInventory().getItem(i), expected)) matches++;
        return matches;
    }

    private static void fillMain(ServerPlayer player) {
        for (int i = 0; i < 36; i++) player.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
    }

    public static final class VanillaAttackRecorder implements AutoCloseable {
        final ServerPlayer player;
        final Mob target;
        int attacks, acceptedHits;
        VanillaAttackRecorder(ServerPlayer player, Mob target) {
            this.player = player; this.target = target; NeoForge.EVENT_BUS.register(this);
        }
        @SubscribeEvent public void attack(AttackEntityEvent event) {
            if (event.getEntity() == player && event.getTarget() == target) attacks++;
        }
        @SubscribeEvent public void damage(LivingDamageEvent.Post event) {
            if (event.getEntity() == target && event.getSource().getDirectEntity() == player
                    && event.getNewDamage() > 0) acceptedHits++;
        }
        @Override public void close() { NeoForge.EVENT_BUS.unregister(this); }
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_real_vanilla_attack_relocates_exact_stack_and_preserves_offhand(GameTestHelper helper) {
        FakePlayer player = player(helper);
        Mob target = EntityType.ZOMBIE.create(helper.getLevel());
        check(helper, target != null, "Vanilla combat fixture could not create its zombie");
        try (EngineGameTests.Rules rules = new EngineGameTests.Rules()) {
            rules.c.trait(Trait.DISARM).chance = 1;
            BlockPos position = helper.absolutePos(new BlockPos(4, 2, 4));
            player.setPos(position.getX() + .5, position.getY(), position.getZ() + .5);
            player.setOnGround(true); player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(8);
            target.setPos(player.getX(), player.getY(), player.getZ() + 2);
            target.setNoAi(true); target.setNoGravity(true); target.setPersistenceRequired(); target.setTarget(player);
            check(helper, helper.getLevel().addFreshEntity(target), "Vanilla combat target failed to join the server");
            check(helper, StellarEngine.assign(target, List.of(Trait.DISARM)), "Vanilla combat fixture assignment failed");
            // A non-damageable attacking stack lets this scenario compare every
            // component unchanged, without conflating ordinary weapon wear with Disarm.
            ItemStack original = new ItemStack(Items.STICK, 7);
            original.set(DataComponents.CUSTOM_NAME, Component.literal("Synthetic exact attacking stack"));
            original.set(DataComponents.CUSTOM_DATA, decoratedSword().get(DataComponents.CUSTOM_DATA));
            ItemStack expected = original.copy();
            ItemStack offhand = decoratedSword(); ItemStack expectedOffhand = offhand.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, original);
            player.setItemInHand(InteractionHand.OFF_HAND, offhand);
            float health = target.getHealth();
            try (VanillaAttackRecorder events = new VanillaAttackRecorder(player, target)) {
                // Only the real vanilla attack drives AttackEntityEvent and damage
                // handlers. No attack-memory, damage-handler, or Disarm call is injected.
                player.attack(target);
                check(helper, events.attacks == 1 && events.acceptedHits == 1 && target.getHealth() < health,
                        "Vanilla attack did not traverse exactly one accepted damage event");
                check(helper, player.getMainHandItem().isEmpty(), "Accepted vanilla hit did not trigger Disarm");
                check(helper, player.getInventory().items.get(9) == original && ItemStack.matches(expected, original),
                        "Vanilla combat Disarm changed the exact stack, count or components");
                check(helper, matchingStacks(player, expected) == 1, "Vanilla combat duplicated or lost the attacking stack");
                check(helper, player.getOffhandItem() == offhand && ItemStack.matches(expectedOffhand, offhand)
                                && matchingStacks(player, expectedOffhand) == 1,
                        "Vanilla combat changed the non-attacking offhand");
            }
        } finally {
            target.discard(); StellarEngine.forget(player.getUUID()); DisarmService.forget(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_main_hand_exact_components_and_duplicate_hit(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack original = decoratedSword();
        ItemStack expected = original.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        DisarmResult result = DisarmService.tryDisarm(player, InteractionHand.MAIN_HAND);
        check(helper, result.moved(), "Actual main-hand relocation failed: " + result.status());
        check(helper, player.getMainHandItem().isEmpty(), "Main hand was not cleared");
        check(helper, player.getInventory().items.get(result.destinationSlot()) == original, "ItemStack identity was changed");
        check(helper, matchingStacks(player, expected) == 1, "Components changed or stack duplicated");
        ItemStack second = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, second);
        DisarmResult repeat = DisarmService.tryDisarm(player, InteractionHand.MAIN_HAND);
        check(helper, repeat.status() == DisarmResult.Status.DUPLICATE_HIT, "Repeated same-tick event was not rejected");
        check(helper, player.getMainHandItem() == second, "Duplicate event moved another stack");
        DisarmService.forget(player.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_exact_offhand_does_not_move_main_hand(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack main = new ItemStack(Items.NETHERITE_AXE);
        ItemStack offhand = decoratedSword();
        ItemStack expected = offhand.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, offhand);
        DisarmResult result = DisarmService.tryDisarm(player, InteractionHand.OFF_HAND);
        check(helper, result.moved(), "Actual offhand relocation failed: " + result.status());
        check(helper, player.getMainHandItem() == main, "A non-attacking main hand was modified");
        check(helper, player.getOffhandItem().isEmpty(), "Attacking offhand was not cleared");
        check(helper, player.getInventory().items.get(result.destinationSlot()) == offhand, "Exact offhand identity was not preserved");
        check(helper, matchingStacks(player, expected) == 1, "Offhand stack lost components or duplicated");
        DisarmService.forget(player.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_full_inventory_lava_and_void_leave_stack_held(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.LAVA);
        FakePlayer lavaPlayer = player(helper);
        fillMain(lavaPlayer);
        ItemStack lavaStack = decoratedSword();
        lavaPlayer.setItemInHand(InteractionHand.MAIN_HAND, lavaStack);
        DisarmResult lava = DisarmService.tryDisarm(lavaPlayer, InteractionHand.MAIN_HAND);
        check(helper, lava.status() == DisarmResult.Status.NO_SAFE_DESTINATION, "Full inventory at lava did not fail safely");
        check(helper, lavaPlayer.getMainHandItem() == lavaStack && matchingStacks(lavaPlayer, lavaStack.copy()) == 1,
                "Lava fallback modified or duplicated held stack");
        check(helper, lavaPlayer.getInventory().armor.stream().allMatch(ItemStack::isEmpty), "Armor slot was used as fallback");
        check(helper, lavaPlayer.getOffhandItem().isEmpty(), "Offhand was used as fallback");

        FakePlayer voidPlayer = player(helper);
        fillMain(voidPlayer);
        ItemStack voidStack = decoratedSword();
        voidPlayer.setItemInHand(InteractionHand.MAIN_HAND, voidStack);
        voidPlayer.setPos(voidPlayer.getX(), helper.getLevel().getMinBuildHeight() - 128, voidPlayer.getZ());
        DisarmResult belowWorld = DisarmService.tryDisarm(voidPlayer, InteractionHand.MAIN_HAND);
        check(helper, belowWorld.status() == DisarmResult.Status.NO_SAFE_DESTINATION, "Void fallback did not leave stack in hand");
        check(helper, voidPlayer.getMainHandItem() == voidStack && matchingStacks(voidPlayer, voidStack.copy()) == 1,
                "Void fallback modified or duplicated held stack");
        check(helper, !DisarmService.DURABLE_PROTECTED_DROP_AVAILABLE, "Test must not claim a protected-drop path exists");
        DisarmService.forget(lavaPlayer.getUUID());
        DisarmService.forget(voidPlayer.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_player_nbt_roundtrip_preserves_one_stack(GameTestHelper helper) {
        FakePlayer originalPlayer = player(helper);
        ItemStack original = decoratedSword();
        ItemStack expected = original.copy();
        originalPlayer.setItemInHand(InteractionHand.OFF_HAND, original);
        DisarmResult result = DisarmService.tryDisarm(originalPlayer, InteractionHand.OFF_HAND);
        check(helper, result.moved(), "Relocation needed before serialization");
        CompoundTag serialized = originalPlayer.saveWithoutId(new CompoundTag());
        FakePlayer restoredPlayer = player(helper);
        restoredPlayer.load(serialized);
        check(helper, restoredPlayer.getOffhandItem().isEmpty(), "Serialized source hand was not empty");
        check(helper, ItemStack.matches(expected, restoredPlayer.getInventory().items.get(result.destinationSlot())),
                "Actual player NBT roundtrip lost components/count");
        check(helper, matchingStacks(restoredPlayer, expected) == 1, "Actual player NBT roundtrip duplicated stack");
        // An NBT roundtrip is explicitly not a real server restart or disk-fault test.
        DisarmService.forget(originalPlayer.getUUID());
        DisarmService.forget(restoredPlayer.getUUID());
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_respects_creative_spectator_and_open_container(GameTestHelper helper) {
        FakePlayer creative = player(helper);
        ItemStack original = decoratedSword();
        creative.setItemInHand(InteractionHand.MAIN_HAND, original);
        creative.setGameMode(GameType.CREATIVE);
        check(helper, DisarmService.tryDisarm(creative, InteractionHand.MAIN_HAND).status() == DisarmResult.Status.INELIGIBLE_PLAYER,
                "Creative player was disarmed");
        check(helper, creative.getMainHandItem() == original, "Creative held stack changed");
        creative.setGameMode(GameType.SPECTATOR);
        check(helper, DisarmService.tryDisarm(creative, InteractionHand.MAIN_HAND).status() == DisarmResult.Status.INELIGIBLE_PLAYER,
                "Spectator was disarmed");
        FakePlayer containerPlayer = player(helper);
        ItemStack containerStack = decoratedSword();
        containerPlayer.setItemInHand(InteractionHand.MAIN_HAND, containerStack);
        containerPlayer.containerMenu = ChestMenu.threeRows(37, containerPlayer.getInventory());
        check(helper, DisarmService.tryDisarm(containerPlayer, InteractionHand.MAIN_HAND).status() == DisarmResult.Status.OPEN_CONTAINER,
                "Open external container was not respected");
        check(helper, containerPlayer.getMainHandItem() == containerStack, "Open-container stack changed");
        containerPlayer.containerMenu = containerPlayer.inventoryMenu;
        helper.succeed();
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=80)
    public static void disarm_offhand_never_rearms_empty_selected_slot(GameTestHelper helper) {
        FakePlayer player = player(helper);
        fillMain(player);
        player.getInventory().items.set(0, ItemStack.EMPTY);
        ItemStack original = decoratedSword();
        player.setItemInHand(InteractionHand.OFF_HAND, original);
        DisarmResult result = DisarmService.tryDisarm(player, InteractionHand.OFF_HAND);
        check(helper, result.status() == DisarmResult.Status.NO_SAFE_DESTINATION, "Selected slot was treated as storage");
        check(helper, player.getMainHandItem().isEmpty() && player.getOffhandItem() == original, "Offhand was transferred to active hand");
        DisarmService.forget(player.getUUID());
        helper.succeed();
    }
}
