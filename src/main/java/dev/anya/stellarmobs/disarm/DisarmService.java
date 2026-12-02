package dev.anya.stellarmobs.disarm;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import static dev.anya.stellarmobs.disarm.DisarmResult.Status.*;

/**
 * Server-only disarm. Caller must already have checked the trait, successful hostile
 * damage, source player, exact attacking hand, targeting/protection rules and cooldown.
 */
public final class DisarmService {
    private static final AttemptGate<UUID> ATTEMPTS = new AttemptGate<>(4096);
    public static final boolean VERIFIED_WORN_BACKPACK_ADAPTER = true; // exact Store It binaries only; runtime gates still apply
    public static final boolean DURABLE_PROTECTED_DROP_AVAILABLE = false;
    public static final String SAFETY_STATUS = "Inventory relocation, then exact Store It worn-bag transaction; unavailable or protected paths leave the stack in hand.";

    private DisarmService() { }

    public static DisarmResult tryDisarm(ServerPlayer player, InteractionHand hand) {
        if (player == null || hand == null) return DisarmResult.unchanged(INELIGIBLE_PLAYER);
        MinecraftServer server = player.getServer();
        if (server == null || !server.isSameThread()) return DisarmResult.unchanged(WRONG_THREAD);
        if (!player.isAlive() || player.isRemoved() || player.isCreative() || player.isSpectator())
            return DisarmResult.unchanged(INELIGIBLE_PLAYER);
        // A modded container can reserve slots or mutate inventory from its own logic.
        // Ordinary inventory relocation is enabled only when no such menu is open.
        if (player.containerMenu != player.inventoryMenu) return DisarmResult.unchanged(OPEN_CONTAINER);
        AttemptGate.Admission admission = ATTEMPTS.enter(player.getUUID(), server.getTickCount());
        if (admission != AttemptGate.Admission.ENTERED) return DisarmResult.unchanged(switch (admission) {
            case DUPLICATE -> DUPLICATE_HIT;
            case REENTRANT -> REENTRANT;
            case CAPACITY -> CAPACITY_LIMIT;
            default -> STATE_CHANGED;
        });
        try {
            DisarmResult result;
            try {
                Inventory inventory = player.getInventory();
                int selected = inventory.selected;
                if (selected < 0 || selected >= 9 || inventory.items.size() != 36 || inventory.offhand.size() != 1)
                    return DisarmResult.unchanged(STATE_CHANGED);
                ItemStack expected = player.getItemInHand(hand);
                ItemStack snapshot = expected.copy();
                int sourceIndex = hand == InteractionHand.MAIN_HAND ? 36 + selected : 45;
                int inventoryIndex = hand == InteractionHand.MAIN_HAND ? selected : 40;
                Slot source = player.inventoryMenu.getSlot(sourceIndex);
                // The reentrancy gate is already held before any slot permission callback.
                if (source.container != inventory || source.getSlotIndex() != inventoryIndex || !source.mayPickup(player))
                    return DisarmResult.unchanged(INVENTORY_RULE);
                if (inventory.selected != selected || player.getItemInHand(hand) != expected || !ItemStack.matches(expected, snapshot))
                    return DisarmResult.unchanged(STATE_CHANGED);
                result = InventoryTransaction.move(new VanillaInventoryPort(player, hand));
                if (result.status() == NO_SAFE_DESTINATION)
                    result = StoreItBackpackAdapter.move(player, hand, expected, snapshot, selected);
            } catch (RuntimeException unsupportedInventory) {
                // Ordinary writes use the non-null backing lists. The native adapter
                // handles its own transaction errors; query failures do not crash damage.
                return DisarmResult.unchanged(STATE_CHANGED);
            }
            if (result.moved()) {
                player.getInventory().setChanged();
                // Notification is after the atomic pair, never between inventory writes.
                player.inventoryMenu.broadcastChanges();
            }
            return result;
        } finally {
            ATTEMPTS.exit(player.getUUID());
        }
    }

    /** Cleanup never destroys item data: the gate contains only an id and tick. */
    public static void forget(UUID playerId) { ATTEMPTS.forget(playerId); }
    public static void reset() { ATTEMPTS.clear(); StoreItBackpackAdapter.reset(); }

    private static final class VanillaInventoryPort implements InventoryTransaction.Port<ItemStack> {
        private final Inventory inventory;
        private final InteractionHand hand;
        private final InventoryMenu menu;
        private final int originalSelected;

        VanillaInventoryPort(ServerPlayer player, InteractionHand hand) {
            inventory = player.getInventory();
            this.hand = hand;
            menu = player.inventoryMenu;
            originalSelected = inventory.selected;
        }

        public ItemStack held() {
            return hand == InteractionHand.MAIN_HAND ? inventory.items.get(originalSelected) : inventory.offhand.get(0);
        }
        public ItemStack snapshot(ItemStack stack) { return stack.copy(); }
        public boolean matches(ItemStack stack, ItemStack snapshot) { return ItemStack.matches(stack, snapshot); }
        public boolean empty(ItemStack stack) { return stack.isEmpty(); }
        public ItemStack emptyStack() { return ItemStack.EMPTY; }
        public int count(ItemStack stack) { return stack.getCount(); }
        public int stackLimit(ItemStack stack) { return stack.getMaxStackSize(); }
        public int slotCount() { return inventory.items.size(); }
        public int selectedSlot() { return inventory.selected; }
        public ItemStack slot(int index) { return inventory.items.get(index); }
        public int slotLimit(int index, ItemStack stack) { return Math.min(menuSlot(index).getMaxStackSize(stack), stack.getMaxStackSize()); }
        public boolean canPlace(int index, ItemStack stack) {
            Slot slot = menuSlot(index);
            return slot.container == inventory && slot.getSlotIndex() == index
                    && inventory.canPlaceItem(index, stack) && slot.mayPlace(stack);
        }
        private Slot menuSlot(int inventoryIndex) { return menu.getSlot(inventoryIndex < 9 ? 36 + inventoryIndex : inventoryIndex); }
        public void setSlot(int index, ItemStack stack) { inventory.items.set(index, stack); }
        public void setHeld(ItemStack stack) {
            if (hand == InteractionHand.MAIN_HAND) inventory.items.set(originalSelected, stack);
            else inventory.offhand.set(0, stack);
        }
        public void restore(int destination, ItemStack originalHand, ItemStack originalDestination) {
            setHeld(originalHand);
            inventory.items.set(destination, originalDestination);
        }
    }
}
