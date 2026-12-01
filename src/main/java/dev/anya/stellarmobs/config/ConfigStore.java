package dev.anya.stellarmobs.config;

import dev.anya.stellarmobs.StellarMobs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.io.IOException;

public final class ConfigStore {
    private static StellarConfig current = new StellarConfig();
    private static Path path;
    public static StellarConfig get() { return current; }
    public static void load(MinecraftServer server) {
        path=server.getWorldPath(LevelResource.ROOT).resolve("serverconfig/stellarmobs.json");
        current=new StellarConfig();
        if(Files.exists(path)) {
            try {
                if(Files.size(path)>131072)throw new IOException("Preset exceeds 128 KiB");
                StellarConfig loaded=StellarConfig.GSON.fromJson(Files.readString(path),StellarConfig.class);
                if(loaded==null || !loaded.validate().isEmpty())throw new IOException("Invalid preset");
                current=loaded;
            } catch(Exception ex) {StellarMobs.LOGGER.error("Stellar preset rejected; automatic spawning disabled. Original file retained.",ex);}
        } else {
            try(var in=ConfigStore.class.getResourceAsStream("/presets/unyielding-candidate.json")) {
                if(in!=null) {var candidate=StellarConfig.GSON.fromJson(new String(in.readAllBytes(),StandardCharsets.UTF_8),StellarConfig.class);if(candidate!=null && candidate.validate().isEmpty())current=candidate;}
                write(current);
            }catch(Exception ex){StellarMobs.LOGGER.error("Cannot persist initial Stellar preset; automatic spawning disabled",ex);current.enabled=false;}
        }
    }
    public static String apply(StellarConfig next,long expected) {
        if(next==null)return "Missing preset";
        if(expected!=current.revision)return "Preset changed on the server; reopen the editor before saving.";
        var errors=next.validate();if(!errors.isEmpty())return String.join("; ",errors.subList(0,Math.min(4,errors.size())));
        next.revision=current.revision+1;
        try {write(next);current=next.copy();return null;}catch(IOException ex){StellarMobs.LOGGER.error("Preset save failed; active rules unchanged",ex);return "Save failed; the previous rules are still active.";}
    }
    private static void write(StellarConfig value)throws IOException {
        if(path==null)throw new IOException("Server not ready");
        Files.createDirectories(path.getParent());
        byte[] bytes=StellarConfig.GSON.toJson(value).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>131072)throw new IOException("Preset too large");
        Path temp=Files.createTempFile(path.getParent(),"stellar-",".tmp");
        try {
            try(FileChannel f=FileChannel.open(temp,StandardOpenOption.WRITE)){ByteBuffer b=ByteBuffer.wrap(bytes);while(b.hasRemaining())f.write(b);f.force(true);}
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
}
