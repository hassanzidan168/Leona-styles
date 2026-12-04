package leona.styles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("leona-styles.json");

    public String accent = "000000";
    public String background = "0D0D13";
    public String image = "";
    public List<String> recent = new ArrayList<>();
    public double dim = 0;
    public double opacity = 0.7;
    /** Eintrag -> Name des Packs */
    public Map<String, String> chosen = new LinkedHashMap<>();
    public Map<String, Map<String, String>> presets = new LinkedHashMap<>();

    public static Config load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) return c;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new Config();
    }

    public void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
