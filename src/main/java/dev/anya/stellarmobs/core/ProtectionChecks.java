package dev.anya.stellarmobs.core;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Optional calls to documented OPAC public interfaces, never implementation
 * internals. Reflection only avoids requiring OPAC on standalone installations.
 * Protection denial, absent/changed API, and an unsupported known provider all
 * fail closed. This does not replace NeoForge's normal cancellable events.
 *
 * Source review: OPAC 0.33.0 at 258aa698197792a6894f50b2043d5f94521a468b.
 * Runtime integration still requires the hosted compatibility scenario.
 */
public final class ProtectionChecks {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String OPAC = "openpartiesandclaims";
    private static final String REVIEWED_VERSION = "0.33.0";
    private static final Set<String> OTHER_PROVIDERS = Set.of("ftbchunks", "flan");
    private static volatile Api api;
    private static volatile boolean loadAttempted;
    private static boolean warned;

    private record Api(Method get, Method protection, Method attack, Method pickup) {
        Object instance(MinecraftServer server) throws ReflectiveOperationException {
            return protection.invoke(get.invoke(null, server));
        }
    }

    private ProtectionChecks() {}

    /** Check every affected entity separately, including each splash target. */
    public static boolean allowsAttack(Entity actor, LivingEntity target) {
        if (actor == null || target == null || actor.level().isClientSide()
                || actor.level() != target.level() || actor.getServer() == null
                || actor.isRemoved() || !target.isAlive()) return false;
        if (hasUnsupportedProvider()) return deny("An unverified claims provider is loaded");
        if (!ModList.get().isLoaded(OPAC)) return true;
        Api bridge = api();
        if (bridge == null) return false;
        try {
            // Direct attack: source owner and direct source are both actor.
            // targetExceptions=true respects the server's configured exceptions.
            return Boolean.FALSE.equals(bridge.attack.invoke(bridge.instance(actor.getServer()),
                    actor, actor, target, null, InteractionHand.MAIN_HAND, true, false, true));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            return deny("OPAC attack protection could not be checked");
        }
    }

    /** A protected recovery item's owner restriction remains an additional gate. */
    public static boolean allowsPickup(Entity actor, ItemEntity item) {
        if (actor == null || item == null || actor.level().isClientSide()
                || actor.level() != item.level() || actor.getServer() == null
                || actor.isRemoved() || item.isRemoved()) return false;
        if (hasUnsupportedProvider()) return deny("An unverified claims provider is loaded");
        if (!ModList.get().isLoaded(OPAC)) return true;
        Api bridge = api();
        if (bridge == null) return false;
        try {
            return Boolean.FALSE.equals(bridge.pickup.invoke(bridge.instance(actor.getServer()), actor, item));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            return deny("OPAC pickup protection could not be checked");
        }
    }

    public static String status() {
        if (hasUnsupportedProvider()) return "Unverified claims provider: direct effects blocked";
        if (!ModList.get().isLoaded(OPAC)) return "No known claims provider; normal events still apply";
        if (!REVIEWED_VERSION.equals(opacVersion())) return "OPAC version not reviewed: direct effects blocked";
        return api() == null ? "OPAC API unavailable: direct effects blocked"
                : "OPAC 0.33.0 public API adapter; source reviewed, pack test required";
    }

    private static String opacVersion() {
        return ModList.get().getModContainerById(OPAC)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("");
    }

    private static boolean hasUnsupportedProvider() {
        return OTHER_PROVIDERS.stream().anyMatch(ModList.get()::isLoaded);
    }

    private static synchronized Api api() {
        if (loadAttempted) return api;
        loadAttempted = true;
        if (!REVIEWED_VERSION.equals(opacVersion())) {
            deny("The installed OPAC version has not been reviewed");
            return null;
        }
        try {
            ClassLoader loader = ProtectionChecks.class.getClassLoader();
            Class<?> access = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI", false, loader);
            Class<?> protection = Class.forName("xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI", false, loader);
            Method get = access.getMethod("get", MinecraftServer.class);
            Method getProtection = access.getMethod("getChunkProtection");
            Method attack = protection.getMethod("onEntityInteraction", Entity.class, Entity.class, Entity.class,
                    ItemStack.class, InteractionHand.class, boolean.class, boolean.class, boolean.class);
            Method pickup = protection.getMethod("onItemPickup", Entity.class, ItemEntity.class);
            if (attack.getReturnType() != boolean.class || pickup.getReturnType() != boolean.class
                    || !protection.isAssignableFrom(getProtection.getReturnType())) {
                return denyAndReturnNull();
            }
            api = new Api(get, getProtection, attack, pickup);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            deny("The documented OPAC API signature is unavailable");
        }
        return api;
    }

    private static Api denyAndReturnNull() {
        deny("The documented OPAC API signature differs");
        return null;
    }

    private static boolean deny(String reason) {
        if (!warned) {
            warned = true;
            LOG.warn("Stellar Mobs: {}. Relevant direct effects remain blocked.", reason);
        }
        return false;
    }
}
