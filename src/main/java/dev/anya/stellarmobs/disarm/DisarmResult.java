package dev.anya.stellarmobs.disarm;

/** A result describes an actual move; unavailable storage paths never report success. */
public record DisarmResult(Status status, int destinationSlot) {
    public enum Status {
        MOVED_TO_INVENTORY,
        EMPTY_HAND,
        INVALID_STACK,
        NO_SAFE_DESTINATION,
        WRONG_THREAD,
        INELIGIBLE_PLAYER,
        OPEN_CONTAINER,
        INVENTORY_RULE,
        DUPLICATE_HIT,
        REENTRANT,
        CAPACITY_LIMIT,
        STATE_CHANGED,
        ROLLED_BACK
    }

    public boolean moved() { return status == Status.MOVED_TO_INVENTORY; }
    public static DisarmResult unchanged(Status status) { return new DisarmResult(status, -1); }
}
