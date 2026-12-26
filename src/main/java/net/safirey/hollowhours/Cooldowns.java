package net.safirey.hollowhours;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.plugin.java.JavaPlugin;

/** The main thread owns the map. A single writer publishes snapshots in order. */
final class Cooldowns implements AutoCloseable {
    private final Path file;
    private final JavaPlugin plugin;
    private final Map<String,Long> deadlines = new HashMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private final long min, max, repeat;

    Cooldowns(JavaPlugin plugin, Settings settings) throws IOException {
        this.plugin = plugin;
        file = plugin.getDataFolder().toPath().resolve("cooldowns.properties");
        min = Math.round(settings.number("timing.minimum-minutes")*60000);
        max = Math.round(settings.number("timing.maximum-minutes")*60000);
        repeat = Math.round(settings.number("timing.repeat-minutes")*60000);
        if (!Files.exists(file)) return;
        Properties saved = new Properties();
        try (InputStream input=Files.newInputStream(file)) { saved.load(input); }
        for (String id : saved.stringPropertyNames()) {
            try {
                long time = Long.parseLong(saved.getProperty(id));
                if (time>System.currentTimeMillis()) deadlines.put(id,time);
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("Skipped invalid cooldown " + id);
            }
        }
    }

    boolean ready(UUID player, Scare s, long now) {
        return deadlines.getOrDefault(player.toString(),0L)<=now &&
            (s==null || deadlines.getOrDefault(player+"."+s.id,0L)<=now);
    }
    void start(UUID player, Scare s) {
        long now = System.currentTimeMillis();
        deadlines.put(player.toString(), now+ThreadLocalRandom.current().nextLong(min,max+1));
        markRepeat(player,s);
    }
    void markRepeat(UUID player, Scare s) {
        long now = System.currentTimeMillis();
        deadlines.values().removeIf(t -> t<=now);
        deadlines.put(player+"."+s.id,now+repeat);
        Properties snapshot = new Properties();
        deadlines.forEach((key,t)->snapshot.setProperty(key,t.toString()));
        writer.submit(()->write(snapshot));
    }
    private void write(Properties snapshot) {
        Path tmp = file.resolveSibling("cooldowns.tmp");
        try {
            try (OutputStream out=Files.newOutputStream(tmp)) { snapshot.store(out,"HollowHours UTC deadlines in milliseconds"); }
            try { Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save cooldowns: " + ex.getMessage());
        }
    }
    public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(5,TimeUnit.SECONDS)) plugin.getLogger().warning("Cooldown writer still busy.");
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }
}
