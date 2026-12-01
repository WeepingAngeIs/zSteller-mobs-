package dev.anya.stellarmobs.client;

import dev.anya.stellarmobs.config.StellarConfig;
import net.neoforged.fml.loading.FMLPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Local presentation preferences. These never change server rules. */
public final class ClientSettings {
    public int animation = 2;
    public int particles = 1;
    public boolean details = false;
    public boolean hud = true;
    public static ClientSettings load() {
        try {
            Path path=path();
            if (Files.isRegularFile(path)) {
                ClientSettings result=StellarConfig.GSON.fromJson(Files.readString(path),ClientSettings.class);
                if (result!=null) {result.animation=Math.clamp(result.animation,0,2);result.particles=Math.clamp(result.particles,0,2);return result;}
            }
        } catch (IOException | RuntimeException ignored) { }
        return new ClientSettings();
    }
    public boolean save() {
        try {
            Files.createDirectories(path().getParent());
            Path temporary=path().resolveSibling(path().getFileName()+".tmp");
            Files.writeString(temporary,StellarConfig.GSON.toJson(this),StandardCharsets.UTF_8);
            try {Files.move(temporary,path(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch (AtomicMoveNotSupportedException ex) {Files.move(temporary,path(),StandardCopyOption.REPLACE_EXISTING);}
            return true;
        } catch (IOException ex) {return false;}
    }
    private static Path path() {return FMLPaths.CONFIGDIR.get().resolve("stellarmobs-client.json");}
}
