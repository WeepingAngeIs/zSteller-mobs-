package dev.anya.stellarmobs.evidence;

import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** Separate evidence fixture, never packaged into the production mod JAR. */
@Mod("stellarmobsevidence")
public final class EvidenceMod {
    public EvidenceMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(EvidenceMod::verifyProductionJar);
        if (Boolean.getBoolean("stellarmobs.evidence.wornineligible")) {
            WornIneligibleEvidence.register(modBus);
            if (FMLEnvironment.dist == Dist.CLIENT) WornIneligibleClient.register();
            return;
        }
        if (Boolean.getBoolean("stellarmobs.evidence.wornbackpack")) {
            WornBackpackEvidence.register(modBus);
            if (FMLEnvironment.dist == Dist.CLIENT) WornBackpackClient.register();
            return;
        }
        if (Boolean.getBoolean("stellarmobs.evidence.storeit")) {
            StoreItEvidence.register(modBus);
            if (FMLEnvironment.dist == Dist.CLIENT) StoreItClient.register();
            return;
        }
        if (Boolean.getBoolean("stellarmobs.evidence.oneup")) {
            OneUpEvidence.register(modBus);
            if (FMLEnvironment.dist == Dist.CLIENT) OneUpClient.register();
            return;
        }
        if (Boolean.getBoolean("stellarmobs.evidence.lifecycle")) {
            LifecycleEvidence.register(modBus);
            if (FMLEnvironment.dist == Dist.CLIENT) LifecycleClient.register();
            return;
        }
        if (Boolean.getBoolean("stellarmobs.evidence.editor")) {
            EditorFlowEvidence.register(modBus);
            if (OperatorNaturalEvidence.enabled()) OperatorNaturalEvidence.register();
            if (OperatorPersistenceEvidence.enabled()) OperatorPersistenceEvidence.register();
            if (EntityExclusionEvidence.enabled()) EntityExclusionEvidence.register();
            if (TraitCountEvidence.enabled()) TraitCountEvidence.register();
            if (FMLEnvironment.dist == Dist.CLIENT) {
                if (OperatorNaturalEvidence.enabled() || OperatorPersistenceEvidence.enabled() || EntityExclusionEvidence.enabled() || TraitCountEvidence.enabled()) OperatorNaturalClient.register();
                else EditorFlowClient.register();
            }
            return;
        }
        EvidencePotionFixtures.register(modBus);
        if (Boolean.getBoolean("stellarmobs.evidence.opac")) NeoForge.EVENT_BUS.addListener(OpacEvidence::tick);
        if (!Boolean.getBoolean("stellarmobs.evidence")) return;
        modBus.addListener(VisualEvidence::registerPackets);
        NeoForge.EVENT_BUS.addListener(VisualEvidence::login);
        if (FMLEnvironment.dist == Dist.CLIENT) VisualEvidence.Client.register();
    }

    private static void verifyProductionJar(ServerAboutToStartEvent event) {
        // This hook also runs in GameTestServer, before tests or world loading.
        // Verification exceptions deliberately abort startup instead of allowing
        // headless evidence from loose classes or a different production JAR.
        var artifact = VisualEvidence.productionArtifact();
        String scope = event.getServer() instanceof GameTestServer ? "GAMETEST" : "SERVER";
        System.out.println("STELLAR_" + scope + "_PRODUCTION_JAR: VERIFIED file="
                + artifact.get("loadedJar").getAsString() + " sha256="
                + artifact.get("loadedJarSha256").getAsString() + " workflowHashMatched="
                + artifact.get("matchedWorkflowJar").getAsBoolean());
    }
}
