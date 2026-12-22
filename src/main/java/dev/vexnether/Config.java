package dev.vexnether;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Le config/vexnether.json do disco a cada uso (sem cache),
 * entao qualquer edicao vale no proximo comando, sem reiniciar.
 */
public final class Config {
    public static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("vexnether.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static void createDefaults() {
        try {
            if (Files.exists(FILE)) return;
            JsonObject o = new JsonObject();
            o.addProperty("teamName", "Nether");
            o.addProperty("armyKit", "clown2");
            o.addProperty("armyNamePrefix", "NetherArmy_");
            o.addProperty("spawnGapTicks", 4);
            o.addProperty("countdownSeconds", 10);
            o.addProperty("minDistance", 8);
            o.addProperty("maxDistance", 20);
            // spawn: {name} {kit} {team} {x} {y} {z}
            o.addProperty("spawnCommand", "vexbot spawn {name} {x} {y} {z} {kit} {team}");
            o.addProperty("teamCreateCommand", "vexbot team create {team}");
            o.addProperty("massSpawnCommand", "vexbot team {team} massspawn {amount} {kit} {x} {y} {z}");
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o));
        } catch (IOException e) {
            throw new IllegalStateException("Nao deu para criar " + FILE, e);
        }
    }

    public static JsonObject read() throws IOException {
        try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            JsonReader jr = new JsonReader(r);
            jr.setStrictness(Strictness.LENIENT);
            return JsonParser.parseReader(jr).getAsJsonObject();
        }
    }

    public static String str(String key) throws IOException { return read().get(key).getAsString(); }
    public static int num(String key) throws IOException { return read().get(key).getAsInt(); }
}
