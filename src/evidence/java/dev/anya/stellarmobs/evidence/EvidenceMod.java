package dev.anya.stellarmobs.evidence;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

/** Separate evidence fixture, never packaged into the production mod JAR. */
@Mod("stellarmobsevidence")
public final class EvidenceMod {
    public EvidenceMod(IEventBus modBus) {
        EvidencePotionFixtures.register(modBus);
        if (!Boolean.getBoolean("stellarmobs.evidence")) return;
        modBus.addListener(VisualEvidence::registerPackets);
        NeoForge.EVENT_BUS.addListener(VisualEvidence::login);
        if (FMLEnvironment.dist == Dist.CLIENT) VisualEvidence.Client.register();
    }
}
