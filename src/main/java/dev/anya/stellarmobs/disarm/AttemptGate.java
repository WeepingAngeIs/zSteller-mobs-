package dev.anya.stellarmobs.disarm;

import java.util.HashMap;
import java.util.Map;

/** A bounded gate: no item data, pending drops, or receipts are retained here. */
public final class AttemptGate<K> {
    public enum Admission { ENTERED, DUPLICATE, REENTRANT, CAPACITY }
    private record Entry(long tick, boolean active) { }
    private final int capacity;
    private final Map<K, Entry> entries = new HashMap<>();

    public AttemptGate(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        this.capacity = capacity;
    }

    public synchronized Admission enter(K key, long tick) {
        Entry previous = entries.get(key);
        if (previous != null && previous.active()) return Admission.REENTRANT;
        if (previous != null && previous.tick() == tick) return Admission.DUPLICATE;
        // Retain only in-flight calls and attempts from this exact server tick.
        // A different server tick permits a new attempt, including after clock reset.
        entries.entrySet().removeIf(e -> !e.getValue().active() && e.getValue().tick() != tick);
        if (entries.size() >= capacity && !entries.containsKey(key)) return Admission.CAPACITY;
        entries.put(key, new Entry(tick, true));
        return Admission.ENTERED;
    }

    public synchronized void exit(K key) {
        Entry previous = entries.get(key);
        if (previous != null) entries.put(key, new Entry(previous.tick(), false));
    }

    public synchronized void forget(K key) {
        Entry previous = entries.get(key);
        if (previous == null || !previous.active()) entries.remove(key);
    }

    public synchronized void clear() {
        entries.entrySet().removeIf(e -> !e.getValue().active());
    }

    public synchronized int size() { return entries.size(); }
}
