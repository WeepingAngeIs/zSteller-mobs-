package dev.anya.stellarmobs.disarm;

import dev.anya.stellarmobs.StellarMobs;
import java.lang.reflect.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.fml.ModList;
import static dev.anya.stellarmobs.disarm.DisarmResult.Status.*;

/** Optional, exact-binary Store It adapter. All storage writes use its public
 * transaction API. No private fields, raw component writes or generic handlers. */
public final class StoreItBackpackAdapter {
    private static boolean checked, disabled;
    private static Api api;
    private static String availability = "Not checked";
    private StoreItBackpackAdapter() { }

    /** Identity checks are cached; no dependency-file I/O on subsequent hits. */
    public static String availability() { resolve(); return availability; }
    static void reset() { checked=false; disabled=false; api=null; availability="Not checked"; }

    static DisarmResult move(ServerPlayer player, InteractionHand hand, ItemStack held,
                             ItemStack snapshot, int selected) {
        if (hand != InteractionHand.MAIN_HAND) return DisarmResult.unchanged(BACKPACK_RULE);
        // The native transaction copies stacks. Weapon/tool hurtEnemy callbacks
        // can still mutate the old hand reference later in the attack. Until that
        // separate lifecycle is verified, accept only plain vanilla items without
        // damage or enchantment callbacks; leave every other item in hand.
        if (held.getItem().getClass()!=Item.class || held.isDamageableItem()
                || !BuiltInRegistries.ITEM.getKey(held.getItem()).getNamespace().equals("minecraft")
                || !held.getOrDefault(DataComponents.ENCHANTMENTS,ItemEnchantments.EMPTY).isEmpty())
            return DisarmResult.unchanged(BACKPACK_RULE);
        Api access=resolve();
        if (access==null || disabled) return DisarmResult.unchanged(NO_SAFE_DESTINATION);
        MinecraftServer server=player.getServer();
        try {
            if (!eligible(player,server,held,snapshot,selected)) return DisarmResult.unchanged(STATE_CHANGED);
            Object config=access.config.invoke(null);
            long revision=access.revision.getLong(config);
            Object profile=access.profile.invoke(null,player);
            if (!access.backpacks.getBoolean(config) || (boolean)access.protectedSlot.invoke(profile,selected))
                return DisarmResult.unchanged(BACKPACK_RULE);
            List<?> equipped=(List<?>)access.equipped.invoke(null,player);
            // One unambiguous, physical native back slot. Cosmetic and inventory
            // preference pointers, ground bags and other owners are never searched.
            if (equipped.size()!=1) return DisarmResult.unchanged(NO_SAFE_DESTINATION);
            Object source=equipped.getFirst();
            if ((int)access.playerSlot.invoke(source)!=-1) return DisarmResult.unchanged(BACKPACK_RULE);
            ItemStack outer=(ItemStack)access.stack.invoke(source);
            var tag=outer.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            // Native opening initializes incomplete bags. Refuse those here so a
            // failed automatic attempt cannot initialize or repair an old item.
            if (outer.getCount()!=1 || !tag.hasUUID("BagId") || !tag.contains("Tier",Tag.TAG_STRING)
                    || !tag.contains("Capacity",Tag.TAG_INT) || tag.getInt("Capacity")<9
                    || tag.getInt("Capacity")>216 || !(boolean)access.unique.invoke(null,player,outer))
                return DisarmResult.unchanged(BACKPACK_RULE);
            ItemStack outerBefore=outer.copy();
            Container bag=(Container)access.open.invoke(source,player);
            if (bag.getClass()!=access.bagClass || !ItemStack.matches(outer,outerBefore)
                    || !bag.stillValid(player) || bag.getContainerSize()<9 || bag.getContainerSize()>216)
                return DisarmResult.unchanged(STATE_CHANGED);
            int destination=-1;
            for (int i=0;i<bag.getContainerSize();i++) {
                if (bag.getItem(i).isEmpty() && bag.canPlaceItem(i,snapshot)
                        && snapshot.getCount()<=Math.min(bag.getMaxStackSize(),snapshot.getMaxStackSize())) {
                    destination=i; break;
                }
            }
            if (destination<0) return DisarmResult.unchanged(NO_SAFE_DESTINATION);
            Container main=(Container)access.main.newInstance(player);
            int target=destination;
            BooleanSupplier guard=()->{
                try {
                    Object now=access.config.invoke(null);
                    return !disabled && eligible(player,server,held,snapshot,selected)
                            && now==config && access.revision.getLong(now)==revision && access.backpacks.getBoolean(now)
                            && !(boolean)access.protectedSlot.invoke(access.profile.invoke(null,player),selected)
                            && access.stack.invoke(source)==outer && ItemStack.matches(outer,outerBefore)
                            && bag.stillValid(player) && bag.getItem(target).isEmpty()
                            && bag.canPlaceItem(target,snapshot)
                            && !(boolean)access.quarantined.invoke(null,main) && !(boolean)access.quarantined.invoke(null,bag);
                } catch (ReflectiveOperationException | RuntimeException failure) { return false; }
            };
            // The worn container is outside the main-inventory snapshot, so its
            // outer components are not double-counted as source inventory items.
            Object plan=access.plan.newInstance(List.of(main,bag),guard);
            ItemStack[] mainAfter=(ItemStack[])access.work.invoke(plan,main);
            ItemStack[] bagAfter=(ItemStack[])access.work.invoke(plan,bag);
            ItemStack[] mainBefore=(ItemStack[])access.original.invoke(plan,main);
            ItemStack[] bagBefore=(ItemStack[])access.original.invoke(plan,bag);
            if (!guard.getAsBoolean() || !ItemStack.matches(mainAfter[selected],snapshot))
                return DisarmResult.unchanged(STATE_CHANGED);
            mainAfter[selected]=ItemStack.EMPTY;
            bagAfter[target]=snapshot.copy(); // one whole stack; no merge, split or partial insertion
            if (!(boolean)access.conserved.invoke(plan)) return DisarmResult.unchanged(STATE_CHANGED);
            String problem=(String)access.commit.invoke(plan,server);
            if (!problem.isEmpty()) {
                if (matches(main,mainBefore) && matches(bag,bagBefore) && ItemStack.matches(outer,outerBefore))
                    return DisarmResult.unchanged(ROLLED_BACK);
                // The reviewed native API quarantines an unsuccessful rollback.
                // Stop this adapter globally; never manufacture a second copy or
                // attempt a competing restoration over its recovery state.
                disable("Native rollback could not be verified; retain native recovery state and inspect Store It logs");
                return DisarmResult.unchanged(STATE_CHANGED);
            }
            if (!matches(main,mainAfter) || !matches(bag,bagAfter) || access.stack.invoke(source)!=outer
                    || !bag.stillValid(player)) {
                disable("Native commit readback changed; automatic backpack transfers disabled");
                return DisarmResult.unchanged(STATE_CHANGED);
            }
            return new DisarmResult(MOVED_TO_WORN_BACKPACK,target);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            // The native commit itself owns rollback. An unexpected ABI/callback
            // failure cannot trigger another insertion or a synthetic item drop.
            disable("Native API failed ("+failure.getClass().getSimpleName()+"); automatic backpack transfers disabled");
            return DisarmResult.unchanged(STATE_CHANGED);
        }
    }

    private static boolean eligible(ServerPlayer p,MinecraftServer server,ItemStack held,ItemStack snapshot,int selected) {
        if (server==null || p.getServer()!=server || !server.isSameThread() || !p.isAlive() || p.isRemoved()
                || p.isCreative() || p.isSpectator() || p.containerMenu!=p.inventoryMenu
                || selected<0 || selected>=9 || p.getInventory().selected!=selected
                || p.getInventory().items.size()!=36 || p.getMainHandItem()!=held
                || held.isEmpty() || !ItemStack.matches(held,snapshot)) return false;
        var slot=p.inventoryMenu.getSlot(36+selected);
        return slot.container==p.getInventory() && slot.getSlotIndex()==selected && slot.mayPickup(p)
                && p.getMainHandItem()==held && ItemStack.matches(held,snapshot);
    }
    private static boolean matches(Container container,ItemStack[] expected) {
        if (container.getContainerSize()!=expected.length) return false;
        for(int i=0;i<expected.length;i++)if(!ItemStack.matches(container.getItem(i),expected[i]))return false;
        return true;
    }
    private static void disable(String reason) {
        disabled=true; availability=reason; StellarMobs.LOGGER.error("Store It Disarm fallback: {}",reason);
    }
    private static Api resolve() {
        if (checked) return disabled?null:api;
        checked=true;
        try {
            verify("anyastorage","0.3.0-beta.9-camera","7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912");
            verify("accessories","1.1.0-beta.53+1.21.1","10017a3da78ea63e9ece27a1ca32f8cf490362f348778cf8cb759e7282f3beb0");
            verify("owo","0.12.15.5-beta.1+1.21","de6ed336bd80154b7241a7b3276694befc1c94550add8bcdfe7f82e5172fd13d");
            api=new Api(); availability="Exact Store It native worn-backpack transaction available; protected slots stay protected";
        } catch (ReflectiveOperationException | java.io.IOException | java.security.GeneralSecurityException | RuntimeException failure) {
            availability="Unavailable: "+failure.getMessage(); api=null;
        }
        return api;
    }
    private static void verify(String id,String version,String hash) throws java.io.IOException,java.security.GeneralSecurityException {
        var mod=ModList.get().getModContainerById(id).orElseThrow(()->new IllegalStateException("Missing "+id+" "+version));
        if (!version.equals(mod.getModInfo().getVersion().toString())) throw new IllegalStateException("Unreviewed "+id+" version");
        Path file=ModList.get().getModFileById(id).getFile().getFilePath();
        if(!Files.isRegularFile(file) || Files.size(file)>64*1024*1024)throw new IllegalStateException("Unverified "+id+" JAR");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(var input=Files.newInputStream(file)){byte[] buffer=new byte[32768];int n;while((n=input.read(buffer))!=-1)digest.update(buffer,0,n);}
        if(!hash.equals(HexFormat.of().formatHex(digest.digest())))throw new IllegalStateException("Unreviewed "+id+" bytes");
    }

    private static final class Api {
        final Class<?> bagClass=Class.forName("dev.anya.storage.BagInventory");
        final Class<?> source=Class.forName("dev.anya.storage.BackpackAccess$Source");
        final Class<?> access=Class.forName("dev.anya.storage.BackpackAccess");
        final Class<?> transactions=Class.forName("dev.anya.storage.Transactions");
        final Class<?> planClass=Class.forName("dev.anya.storage.Transactions$Plan");
        final Class<?> configClass=Class.forName("dev.anya.storage.Config");
        final Class<?> data=Class.forName("dev.anya.storage.Config$Data");
        final Method equipped=access.getMethod("equipped",ServerPlayer.class), unique=access.getMethod("unique",ServerPlayer.class,ItemStack.class);
        final Method playerSlot=source.getMethod("playerSlot"), stack=source.getMethod("stack"), open=source.getMethod("open",ServerPlayer.class);
        final Method config=configClass.getMethod("get"), profile=Class.forName("dev.anya.storage.Profiles").getMethod("of",ServerPlayer.class);
        final Field backpacks=data.getField("backpacks"), revision=data.getField("revision");
        final Method protectedSlot=Class.forName("dev.anya.storage.Profiles$PlayerState").getMethod("protectedSlot",int.class);
        final Constructor<?> main=Class.forName("dev.anya.storage.MainInventory").getConstructor(ServerPlayer.class);
        final Constructor<?> plan=planClass.getConstructor(Collection.class,BooleanSupplier.class);
        final Method work=planClass.getMethod("work",Container.class), original=planClass.getMethod("original",Container.class);
        final Method conserved=planClass.getMethod("conserved"), commit=planClass.getMethod("commit",MinecraftServer.class);
        final Method quarantined=transactions.getMethod("quarantined",Container.class);
        Api() throws ReflectiveOperationException { }
    }
}
