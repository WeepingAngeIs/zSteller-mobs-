package dev.anya.stellarmobs.disarm;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static dev.anya.stellarmobs.disarm.AttemptGate.Admission.*;

class AttemptGateTest {
    @Test void rejectsReentrancyEvenAtADifferentTick() {
        AttemptGate<String> gate = new AttemptGate<>(2);
        assertEquals(ENTERED, gate.enter("owner", 1));
        assertEquals(REENTRANT, gate.enter("owner", 2));
        gate.exit("owner");
        assertEquals(ENTERED, gate.enter("owner", 2));
    }

    @Test void oneAttemptPerPlayerPerServerTickAcrossHandsOrMobs() {
        AttemptGate<String> gate = new AttemptGate<>(2);
        assertEquals(ENTERED, gate.enter("owner", 12));
        gate.exit("owner");
        assertEquals(DUPLICATE, gate.enter("owner", 12));
        assertEquals(ENTERED, gate.enter("other", 12));
        assertEquals(ENTERED, gate.enter("owner", 13));
    }

    @Test void overloadLeavesNewAttemptsBlockedAndNeverEvictsActiveOwners() {
        AttemptGate<String> gate = new AttemptGate<>(1);
        assertEquals(ENTERED, gate.enter("owner", 1));
        assertEquals(CAPACITY, gate.enter("other", 1));
        assertEquals(CAPACITY, gate.enter("other", 2));
        assertEquals(1, gate.size());
        gate.exit("owner");
        assertEquals(ENTERED, gate.enter("other", 2));
        assertEquals(1, gate.size());
    }

    @Test void failedAttemptCanRetryNextTickAndResetCarriesNoItemData() {
        AttemptGate<UUID> gate = new AttemptGate<>(2);
        UUID owner = UUID.randomUUID();
        assertEquals(ENTERED, gate.enter(owner, 500));
        gate.exit(owner);
        assertEquals(DUPLICATE, gate.enter(owner, 500));
        gate.clear();
        assertEquals(0, gate.size());
        assertEquals(ENTERED, gate.enter(owner, 0));
    }

    @Test void cleanupCannotReleaseAnInflightAttempt() {
        AttemptGate<String> gate = new AttemptGate<>(1);
        gate.enter("owner", 1);
        gate.forget("owner");
        gate.clear();
        assertEquals(REENTRANT, gate.enter("owner", 1));
        gate.exit("owner");
        gate.forget("owner");
        assertEquals(0, gate.size());
    }
}
