package dev.anya.stellarmobs.evidence;

import dev.anya.stellarmobs.core.ProtectionChecks;
import dev.anya.stellarmobs.core.StellarEngine;
import dev.anya.stellarmobs.core.Trait;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Optional matching-OPAC hosted fixture. Only documented public APIs are invoked.
 * Missing dependency prints NOT_EXECUTED, never the executed claims-pass marker.
 */
@GameTestHolder("stellarmobsevidence")
@PrefixGameTestTemplate(false)
public final class ProtectionGameTests {
    private static final String OPAC = "openpartiesandclaims";

    private static final class SyntheticClaim implements AutoCloseable {
        private final Object claims;
        private final Method unclaim;
        private final ResourceLocation dimension;
        private final int x, z;
        private boolean installed;

        SyntheticClaim(ServerLevel level, BlockPos protectedPosition, BiConsumer<Boolean, String> verify) throws ReflectiveOperationException {
            dimension = level.dimension().location();
            x = protectedPosition.getX() >> 4;
            z = protectedPosition.getZ() >> 4;
            Class<?> access = Class.forName("xaero.pac.common.server.api.OpenPACServerAPI");
            Class<?> claimsType = Class.forName("xaero.pac.common.server.claims.api.IServerClaimsManagerAPI");
            Class<?> managerType = Class.forName("xaero.pac.common.server.player.config.api.v2.IPlayerConfigManagerAPI");
            Class<?> configType = Class.forName("xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI");
            Class<?> optionType = Class.forName("xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI");
            Class<?> options = Class.forName("xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions");
            Object api = access.getMethod("get", MinecraftServer.class).invoke(null, level.getServer());
            claims = access.getMethod("getServerClaimsManager").invoke(api);
            unclaim = claimsType.getMethod("unclaim", ResourceLocation.class, int.class, int.class);
            verify.accept(claimsType.getMethod("get", ResourceLocation.class, int.class, int.class)
                    .invoke(claims, dimension, x, z) == null, "Fixture must never replace a pre-existing claim");

            // A generated owner belongs only to this hosted fixture, never a user/player account.
            UUID owner = UUID.randomUUID();
            Object manager = access.getMethod("getPlayerConfigManager").invoke(api);
            Object config = managerType.getMethod("getLoadedConfig", UUID.class).invoke(manager, owner);
            Method set = configType.getMethod("tryToSet", optionType, Object.class);
            Method effective = configType.getMethod("getEffective", optionType);
            Method defaultValue = configType.getMethod("getDefaultRawValue", optionType);
            Object protect = options.getField("PROTECT_CLAIMED_CHUNKS").get(null);
            Object mobs = options.getField("CLAIM_EXCEPTION_ENTITIES_BY_MOBS").get(null);
            Object pickup = options.getField("CLAIM_EXCEPTION_ITEM_PICKUP_MOBS").get(null);
            // The reviewed 0.33.0 public option's default is the no-exception player group.
            Object noException = defaultValue.invoke(config, mobs);
            verify.accept(noException instanceof String, "OPAC exception option changed type");
            set.invoke(config, protect, true);
            set.invoke(config, mobs, noException);
            set.invoke(config, pickup, noException);
            verify.accept(Boolean.TRUE.equals(effective.invoke(config, protect))
                            && Objects.equals(noException, effective.invoke(config, mobs))
                            && Objects.equals(noException, effective.invoke(config, pickup)),
                    "Synthetic claim policy was rejected; no protection pass can be claimed");
            Object claim = claimsType.getMethod("claim", ResourceLocation.class, UUID.class,
                    int.class, int.class, int.class, boolean.class).invoke(claims, dimension, owner, -1, x, z, false);
            installed = claim != null;
            verify.accept(installed, "OPAC did not create the synthetic protected chunk");
        }

        @Override public void close() throws ReflectiveOperationException {
            if (installed) unclaim.invoke(claims, dimension, x, z);
        }
    }

    private static Mob mob(ServerLevel level, BiConsumer<Boolean, String> verify, EntityType<? extends Mob> type,
                           double x, double y, double z, List<Entity> cleanup) {
        Mob result = type.create(level);
        verify.accept(result != null, "Claim fixture entity could not be created");
        result.setNoAi(true);
        result.setNoGravity(true);
        result.setPersistenceRequired();
        result.setPos(x, y, z);
        verify.accept(level.addFreshEntity(result), "Claim fixture entity failed to join level");
        cleanup.add(result);
        return result;
    }

    private static ItemEntity item(ServerLevel level, BiConsumer<Boolean, String> verify, Mob at, List<Entity> cleanup) {
        ItemEntity result = new ItemEntity(level, at.getX(), at.getY(), at.getZ(), new ItemStack(Items.STICK));
        result.setNoGravity(true);
        verify.accept(level.addFreshEntity(result), "Claim fixture item failed to join level");
        cleanup.add(result);
        return result;
    }

    @GameTest(templateNamespace="stellarmobsevidence", template="empty", timeoutTicks=100)
    public static void opac_real_claim_blocks_direct_splash_and_pickup_only_on_protected_side(GameTestHelper helper)
            throws ReflectiveOperationException {
        if (!ModList.get().isLoaded(OPAC)) {
            helper.assertTrue(!Boolean.getBoolean("stellarmobs.test.opac.required"), "Required OPAC fixture dependency was not loaded");
            System.out.println("STELLAR_OPAC_CLAIM_TEST: NOT_EXECUTED (optional dependency absent)");
            helper.succeed();
            return;
        }
        runClaimScenario(helper.getLevel(), helper.absolutePos(new BlockPos(7, 6, 7)), helper::assertTrue);
        helper.succeed();
    }

    /** The ordinary dedicated-server runner executes these same assertions, without a GameTestServer shim. */
    static String runClaimScenario(ServerLevel level, BlockPos origin, BiConsumer<Boolean, String> verify)
            throws ReflectiveOperationException {
        verify.accept(ModList.get().isLoaded(OPAC), "Required OPAC fixture dependency was not loaded");
        String version = ModList.get().getModContainerById(OPAC).orElseThrow().getModInfo().getVersion().toString();
        verify.accept(version.equals("0.33.0"), "Claims fixture requires the source-reviewed OPAC0.33.0 binary");
        verify.accept(ProtectionChecks.status().contains("public API adapter"), "OPAC public adapter could not bind");
        int boundary = ((origin.getX() >> 4) + 1) << 4;
        List<Entity> cleanup = new ArrayList<>();
        try (EngineGameTests.Rules rules = new EngineGameTests.Rules()) {
            Mob actor = mob(level, verify, EntityType.ZOMBIE, boundary - 2.8, origin.getY(), origin.getZ() + 0.5, cleanup);
            Mob outside = mob(level, verify, EntityType.COW, boundary - 0.8, origin.getY(), origin.getZ() + 0.5, cleanup);
            Mob inside = mob(level, verify, EntityType.COW, boundary + 0.8, origin.getY(), origin.getZ() + 0.5, cleanup);
            try (SyntheticClaim claim = new SyntheticClaim(level, inside.blockPosition(), verify)) {
                verify.accept(ProtectionChecks.allowsAttack(actor, outside), "Unclaimed-side control was unexpectedly blocked");
                verify.accept(!ProtectionChecks.allowsAttack(actor, inside), "Actual protected cow was not blocked");
                actor.setTarget(outside);
                rules.c.potions.allow = new TreeSet<>(Set.of("minecraft:poison"));
                rules.c.potions.radius = 3;
                rules.c.potions.maxTargets = 8;
                verify.accept(StellarEngine.assign(actor, List.of(Trait.ALCHEMIST)), "Claim splash fixture assignment failed");
                verify.accept(StellarEngine.splash(actor, outside) == 1, "Splash did not independently filter its protected victim");
                verify.accept(outside.hasEffect(MobEffects.POISON), "Unclaimed-side splash control received no effect");
                verify.accept(!inside.hasEffect(MobEffects.POISON), "Splash crossed the protected claim boundary");
                ItemEntity outsideItem = item(level, verify, outside, cleanup);
                ItemEntity insideItem = item(level, verify, inside, cleanup);
                verify.accept(ProtectionChecks.allowsPickup(actor, outsideItem), "Unclaimed item pickup control was blocked");
                verify.accept(!ProtectionChecks.allowsPickup(actor, insideItem), "Public pickup check ignored protected item policy");
                verify.accept(StellarEngine.assign(actor, List.of(Trait.BLAST_OFF)), "Claim directional fixture assignment failed");
                actor.setTarget(inside);
                var protectedMotion = inside.getDeltaMovement();
                verify.accept(!StellarEngine.move(actor, inside, Trait.BLAST_OFF)
                                && protectedMotion.equals(inside.getDeltaMovement()),
                        "Directional mechanic changed a protected current target");
                actor.setTarget(outside);
                verify.accept(StellarEngine.move(actor, outside, Trait.BLAST_OFF) && outside.getDeltaMovement().y > 0,
                        "Unclaimed current-target directional control did not launch");
            }
        } finally { cleanup.forEach(Entity::discard); }
        System.out.println("STELLAR_OPAC_CLAIM_TEST: EXECUTED_PASS direct_attack splash_each_victim pickup_policy directional_current_target version=0.33.0");
        return version;
    }
}
