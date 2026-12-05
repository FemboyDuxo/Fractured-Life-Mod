package gay.duxo;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class FracturedConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static FracturedConfig instance = new FracturedConfig();

    public int netherSicknessSeconds = 600;
    public int endSicknessSeconds = 600;
    public int penaltyIntervalSeconds = 60;
    public int halfHeartsPerPenalty = 1;
    public boolean repeatPenalty = true;

    public String contractTag = "contract_signed";
    public String lastLifeTeam = "lives_1";
    public int chainSeconds = 10;

    public List<String> returnPlayers = new ArrayList<>();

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
        chainSeconds = Math.max(1, chainSeconds);
        if (contractTag == null || contractTag.isBlank()) contractTag = "contract_signed";
        if (lastLifeTeam == null || lastLifeTeam.isBlank()) lastLifeTeam = "lives_1";
        if (returnPlayers == null) returnPlayers = new ArrayList<>();
        returnPlayers.removeIf(n -> n == null || n.isBlank());
    }
}