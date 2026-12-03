package gay.duxo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Config file: <game dir>/config/fracturedlastlife.json */
public final class FracturedConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static FracturedConfig instance = new FracturedConfig();

    /** Seconds in the Nether before the sickness starts (first penalty). */
    public int netherSicknessSeconds = 600;
    /** Seconds in the End before the sickness starts (first penalty). */
    public int endSicknessSeconds = 600;
    /** Seconds between each further penalty once the sickness has started. */
    public int penaltyIntervalSeconds = 60;
    /** Max health lost per penalty, in half hearts. */
    public int halfHeartsPerPenalty = 1;
    /** true: penalties keep repeating. false: only one penalty per visit. */
    public boolean repeatPenalty = true;

    public static FracturedConfig get() {
        return instance;
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FracturedLife.MOD_ID + ".json");
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path)) {
                FracturedConfig loaded = GSON.fromJson(reader, FracturedConfig.class);
                if (loaded != null) instance = loaded;
            } catch (Exception e) {
                FracturedLife.LOGGER.error("Could not read {}, using defaults", path, e);
                instance = new FracturedConfig();
            }
        }
        instance.sanitise();
        // Always write back so new options appear in old files.
        try (Writer writer = Files.newBufferedWriter(path)) {
            GSON.toJson(instance, writer);
        } catch (IOException e) {
            FracturedLife.LOGGER.error("Could not write {}", path, e);
        }
    }

    private void sanitise() {
        netherSicknessSeconds = Math.max(1, netherSicknessSeconds);
        endSicknessSeconds = Math.max(1, endSicknessSeconds);
        penaltyIntervalSeconds = Math.max(1, penaltyIntervalSeconds);
        halfHeartsPerPenalty = Math.max(1, halfHeartsPerPenalty);
    }
}