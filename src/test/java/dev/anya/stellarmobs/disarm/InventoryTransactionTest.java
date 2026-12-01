package dev.anya.stellarmobs.disarm;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static dev.anya.stellarmobs.disarm.DisarmResult.Status.*;

/** Fault-injected transaction tests. These are not a substitute for a real server restart. */
class InventoryTransactionTest {
    private record Stack(String item, int count, int max, Map<String,String> components) { }
    private static final Stack EMPTY = new Stack("minecraft:air",0,64,Map.of());
    private static final Stack SWORD = new Stack("minecraft:diamond_sword",1,1,
            Map.of("minecraft:custom_name","Anya's sword", "minecraft:damage","13",
                    "minecraft:enchantments","sharpness=5", "test:nested_component","{identity:42, contents:[a,b]}"));
    private enum Fault { NONE, DESTINATION_BEFORE, DESTINATION_AFTER, SOURCE_BEFORE, SOURCE_AFTER }
    private static final class Storage implements InventoryTransaction.Port<Stack> {
        final Stack[] main = new Stack[36];
        int selected=0;
        boolean offhand;
        Stack secondary=EMPTY;
        Fault fault=Fault.NONE;
        final Set<Integer> denied=new HashSet<>();
        final Map<Integer,Integer> limits=new HashMap<>();
        Runnable duringPermission=()->{};
        int writes=0;
        Storage() {Arrays.fill(main,EMPTY);main[0]=SWORD;}
        public Stack held(){return offhand?secondary:main[selected];}
        public Stack snapshot(Stack s){return new Stack(s.item,s.count,s.max,Map.copyOf(s.components));}
        public boolean matches(Stack s,Stack copy){return s.equals(copy);}
        public boolean empty(Stack s){return s.count==0;}
        public Stack emptyStack(){return EMPTY;}
        public int count(Stack s){return s.count;}
        public int stackLimit(Stack s){return s.max;}
        public int slotCount(){return main.length;}
        public int selectedSlot(){return selected;}
        public Stack slot(int n){return main[n];}
        public int slotLimit(int n,Stack s){return limits.getOrDefault(n,s.max);}
        public boolean canPlace(int n,Stack s){duringPermission.run();return !denied.contains(n);}
        public void setSlot(int n,Stack s){
            if(fault==Fault.DESTINATION_BEFORE)throw new IllegalStateException("injected");
            main[n]=s;writes++;
            if(fault==Fault.DESTINATION_AFTER)throw new IllegalStateException("injected");
        }
        public void setHeld(Stack s){
            if(fault==Fault.SOURCE_BEFORE)throw new IllegalStateException("injected");
            if(offhand)secondary=s;else main[selected]=s;
            writes++;
            if(fault==Fault.SOURCE_AFTER)throw new IllegalStateException("injected");
        }
        public void restore(int n,Stack held,Stack destination){
            if(offhand)secondary=held;else main[selected]=held;
            main[n]=destination;
        }
        int occurrences(Stack s){int total=secondary==s?1:0;for(Stack x:main)if(x==s)total++;return total;}
    }

    @Test void wholeMainHandObjectAndEveryComponentMoveWithoutAClone() {
        Storage s=new Storage();
        DisarmResult r=InventoryTransaction.move(s);
        assertTrue(r.moved());assertEquals(9,r.destinationSlot());
        assertSame(EMPTY,s.main[0]);assertSame(SWORD,s.main[9]);
        assertEquals(1,s.occurrences(SWORD));assertEquals(SWORD.components,s.main[9].components);
    }

    @Test void exactOffhandMovesWithoutTouchingMainHandOrEquipment() {
        Storage s=new Storage();s.offhand=true;s.secondary=new Stack("minecraft:shield",1,1,Map.of("minecraft:banner_patterns","rose"));
        Stack original=s.secondary;
        assertTrue(InventoryTransaction.move(s).moved());
        assertSame(SWORD,s.main[0]);assertSame(EMPTY,s.secondary);assertSame(original,s.main[9]);
        assertEquals(1,s.occurrences(original));
    }

    @Test void selectedHotbarSlotIsNeverARearmingDestination() {
        Storage s=new Storage();s.offhand=true;s.secondary=SWORD;
        Arrays.fill(s.main,new Stack("minecraft:stone",64,64,Map.of()));s.main[0]=EMPTY;
        Stack[] before=s.main.clone();
        assertEquals(NO_SAFE_DESTINATION,InventoryTransaction.move(s).status());
        assertArrayEquals(before,s.main);assertSame(SWORD,s.secondary);assertEquals(0,s.writes);
    }

    @Test void inventoryRulesAndCapacityMustAcceptTheEntireStack() {
        Storage s=new Storage();s.denied.add(9);s.limits.put(10,0);
        DisarmResult r=InventoryTransaction.move(s);
        assertEquals(11,r.destinationSlot());assertSame(SWORD,s.main[11]);
        assertSame(EMPTY,s.main[9]);assertSame(EMPTY,s.main[10]);
    }

    @Test void fullInventoryIncludingAnUnverifiedBackpackNeverDropsOrMutates() {
        Storage s=new Storage();Arrays.fill(s.main,new Stack("minecraft:stone",64,64,Map.of()));s.main[0]=SWORD;
        s.main[9]=new Stack("sophisticatedbackpacks:netherite_backpack",1,1,Map.of("contents_uuid","external-store"));
        Stack[] before=s.main.clone();
        DisarmResult r=InventoryTransaction.move(s);
        assertEquals(NO_SAFE_DESTINATION,r.status());assertArrayEquals(before,s.main);
        assertSame(SWORD,s.held());assertEquals(1,s.occurrences(SWORD));assertEquals(0,s.writes);
    }

    @Test void availablePartialMergeCapacityDoesNotSplitOrReconstructExactStack() {
        Storage s=new Storage();Arrays.fill(s.main,new Stack("minecraft:apple",63,64,Map.of()));
        Stack original=new Stack("minecraft:apple",2,64,Map.of("test:owner","anya"));s.main[0]=original;
        assertEquals(NO_SAFE_DESTINATION,InventoryTransaction.move(s).status());
        assertSame(original,s.held());assertEquals(2,s.held().count);assertEquals(0,s.writes);
    }

    @Test void overstackAndEmptyHandAreUntouched() {
        Storage s=new Storage();s.main[0]=new Stack("minecraft:diamond_sword",2,1,Map.of());
        Stack original=s.main[0];assertEquals(INVALID_STACK,InventoryTransaction.move(s).status());assertSame(original,s.main[0]);
        s.main[0]=EMPTY;assertEquals(EMPTY_HAND,InventoryTransaction.move(s).status());assertEquals(0,s.writes);
    }

    @Test void occupiedDestinationDuringPermissionIsNotOverwritten() {
        Storage s=new Storage();Stack other=new Stack("minecraft:emerald",9,64,Map.of());
        s.duringPermission=()->s.main[9]=other;
        assertEquals(STATE_CHANGED,InventoryTransaction.move(s).status());
        assertSame(other,s.main[9]);assertSame(SWORD,s.held());assertEquals(0,s.writes);
    }

    @Test void replacedSourceDuringPermissionIsNotStolenOrRestoredOverNewStack() {
        Storage s=new Storage();Stack other=new Stack("minecraft:emerald",9,64,Map.of());
        s.duringPermission=()->s.main[0]=other;
        assertEquals(STATE_CHANGED,InventoryTransaction.move(s).status());
        assertSame(other,s.held());assertSame(EMPTY,s.main[9]);assertEquals(0,s.writes);
    }

    @Test void eachMutationFailureRollsBackExactReferencesAndCanRetry() {
        for(Fault fault:List.of(Fault.DESTINATION_BEFORE,Fault.DESTINATION_AFTER,Fault.SOURCE_BEFORE,Fault.SOURCE_AFTER)) {
            Storage s=new Storage();s.fault=fault;
            assertEquals(ROLLED_BACK,InventoryTransaction.move(s).status(),fault.name());
            assertSame(SWORD,s.held());assertSame(EMPTY,s.main[9]);assertEquals(1,s.occurrences(SWORD));
            s.fault=Fault.NONE;assertTrue(InventoryTransaction.move(s).moved());
            assertSame(SWORD,s.main[9]);assertEquals(1,s.occurrences(SWORD));
        }
    }

    @Test void sourceAndDestinationBelongToOneSaveSnapshot() {
        Storage s=new Storage();Stack[] before=s.main.clone();
        assertTrue(InventoryTransaction.move(s).moved());Stack[] after=s.main.clone();
        // In a serialized server event, a player save occurs before or after this pair.
        // This deliberately does not claim to simulate filesystem corruption or a real restart.
        assertEquals(1,Arrays.stream(before).filter(x->x==SWORD).count());
        assertEquals(1,Arrays.stream(after).filter(x->x==SWORD).count());
        assertSame(SWORD,before[0]);assertSame(SWORD,after[9]);
    }
}
