package dev.anya.stellarmobs.disarm;

import static dev.anya.stellarmobs.disarm.DisarmResult.Status.*;

/**
 * Move a whole hand stack within ONE player's save unit. This is deliberately not an
 * item-handler insertion API: splitting, copying into another store, and arbitrary
 * callbacks between writes would destroy its safety assumptions.
 */
public final class InventoryTransaction {
    private InventoryTransaction() { }

    /**
     * The production implementation uses ordinary non-null inventory list assignments.
     * Mutation methods MUST be synchronous, callback-free, and confined to this player.
     * restore() must restore both list references without further fallible work.
     */
    public interface Port<S> {
        S held();
        S snapshot(S stack);
        boolean matches(S stack, S snapshot);
        boolean empty(S stack);
        S emptyStack();
        int count(S stack);
        int stackLimit(S stack);
        int slotCount();
        int selectedSlot();
        S slot(int index);
        int slotLimit(int index, S stack);
        boolean canPlace(int index, S stack);
        void setSlot(int index, S stack);
        void setHeld(S stack);
        void restore(int destination, S originalHand, S originalDestination);
    }

    public static <S> DisarmResult move(Port<S> port) {
        S original = port.held();
        if (original == null || port.empty(original)) return DisarmResult.unchanged(EMPTY_HAND);
        S snapshot = port.snapshot(original);
        if (port.count(original) < 1 || port.count(original) > port.stackLimit(original))
            return DisarmResult.unchanged(INVALID_STACK);
        int slots = port.slotCount();
        int selected = port.selectedSlot();
        if (slots != 36 || selected < 0 || selected >= 9) return DisarmResult.unchanged(STATE_CHANGED);

        // Prefer the main storage area. The remaining hotbar follows, without selecting it.
        for (int order = 0; order < 36; order++) {
            int slot = (order + 9) % 36;
            if (slot == selected || !port.empty(port.slot(slot))) continue;
            if (!port.canPlace(slot, original) || port.slotLimit(slot, original) < port.count(original)) continue;

            // A permission/capacity callback may have changed state. Recheck everything
            // before either write; never overwrite a newly occupied destination.
            S beforeDestination = port.slot(slot);
            if (port.held() != original || !port.matches(original, snapshot)
                    || port.selectedSlot() != selected || !port.empty(beforeDestination))
                return DisarmResult.unchanged(STATE_CHANGED);
            S empty = port.emptyStack();
            try {
                port.setSlot(slot, original);
                port.setHeld(empty);
            } catch (RuntimeException exception) {
                // No externally owned store has been touched. Restore the exact references.
                port.restore(slot, original, beforeDestination);
                return DisarmResult.unchanged(ROLLED_BACK);
            }
            return new DisarmResult(MOVED_TO_INVENTORY, slot);
        }
        // No verified worn-backpack transaction or durable escrow transaction exists yet.
        // The explicit fail-safe is to leave the original stack in its original hand.
        return DisarmResult.unchanged(NO_SAFE_DESTINATION);
    }
}
