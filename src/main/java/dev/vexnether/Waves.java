package dev.vexnether;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Modo ondas. Cada onda spawna soldados (kit do exercito) e, a partir de
 * certa onda, comandantes (membros do time). Quando restam poucos bots vivos,
 * a proxima onda comeca. Configuracao em config/vexnether-waves.json.
 */
public final class Waves {
    private enum Phase { IDLE, COUNTDOWN, ACTIVE }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("vexnether-waves.json");
    private static final Random RNG = new Random();

    private static Phase phase = Phase.IDLE;
    private static int wave;
    private static int countdown;
    private static ServerPlayer starter;
    private static Vec3 origin;
    private static final List<String> alive = new ArrayList<>();
    private static int total;

    public static void createDefaults() {
        try {
            if (Files.exists(FILE)) return;
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, """
                    // Cada onda: soldados (kit do exercito), comandantes (membros do time) e quantos bots
                    // podem sobrar vivos para a proxima onda comecar.
                    // "commanders": lista de nomes do time que entram nessa onda.
                    {
                      "waves": [
                        { "soldiers": 5,  "commanders": [],                                   "leftToAdvance": 0 },
                        { "soldiers": 8,  "commanders": [],                                   "leftToAdvance": 1 },
                        { "soldiers": 10, "commanders": ["EmberRat"],                         "leftToAdvance": 1 },
                        { "soldiers": 12, "commanders": ["4blaze", "FerreMC"],                "leftToAdvance": 2 },
                        { "soldiers": 15, "commanders": ["TorrianTheTitan", "Shoebilly_"],    "leftToAdvance": 2 },
                        { "soldiers": 20, "commanders": ["Clownpierce"],                      "leftToAdvance": 0 }
                      ]
                    }
                    """);
        } catch (Exception ignored) {}
    }

    private static JsonArray waves() throws Exception {
        try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            JsonReader jr = new JsonReader(r);
            jr.setStrictness(Strictness.LENIENT);
            return JsonParser.parseReader(jr).getAsJsonObject().getAsJsonArray("waves");
        }
    }

    public static int start(CommandSourceStack source) {
        if (phase != Phase.IDLE) { source.sendFailure(Component.literal("[VexNether] Ja tem uma onda rodando.")); return 0; }
        if (!Runner.hasVexBot(source)) return 0;
        try {
            starter = source.getPlayerOrException();
            origin = starter.position();
            wave = 0;
            alive.clear();
            beginCountdown(source.getServer());
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("[VexNether] " + e.getMessage()));
            return 0;
        }
    }

    public static int stop(CommandSourceStack source) {
        if (phase == Phase.IDLE) { source.sendFailure(Component.literal("[VexNether] Nenhuma onda rodando.")); return 0; }
        killAll(source.getServer());
        phase = Phase.IDLE;
        say(source.getServer(), "§8[§cNether§8] §cOndas paradas.");
        return 1;
    }

    public static int status(CommandSourceStack source) {
        String s = phase == Phase.IDLE ? "parado" : "onda " + (wave + 1) + ", " + phase.name().toLowerCase() + ", vivos: " + alive.size();
        source.sendSuccess(() -> Component.literal("[VexNether] " + s), false);
        return 1;
    }

    private static void beginCountdown(MinecraftServer server) {
        phase = Phase.COUNTDOWN;
        try { countdown = Config.num("countdownSeconds") * 20; } catch (Exception e) { countdown = 200; }
        say(server, "§8[§cNether§8] §7Onda §f" + (wave + 1) + "§7 em §f" + countdown / 20 + "s");
    }

    static void tick(MinecraftServer server) {
        if (phase == Phase.IDLE) return;
        if (starter == null || starter.isRemoved()) { killAll(server); phase = Phase.IDLE; return; }
        if (phase == Phase.COUNTDOWN) {
            if (--countdown <= 0) launch(server);
            return;
        }
        // ACTIVE: tira da lista quem morreu ou saiu
        if (server.getTickCount() % 20 != 0) return;
        alive.removeIf(n -> server.getPlayerList().getPlayerByName(n) == null
                || !server.getPlayerList().getPlayerByName(n).isAlive());
        try {
            JsonArray all = waves();
            int left = all.get(Math.min(wave, all.size() - 1)).getAsJsonObject().get("leftToAdvance").getAsInt();
            if (alive.size() <= left) next(server, all.size());
        } catch (Exception e) {
            say(server, "§cwaves.json: " + e.getMessage());
            phase = Phase.IDLE;
        }
    }

    private static void next(MinecraftServer server, int count) {
        killAll(server);
        wave++;
        if (wave >= count) {
            say(server, "§8[§cNether§8] §aTodas as ondas vencidas!");
            phase = Phase.IDLE;
            return;
        }
        beginCountdown(server);
    }

    private static void launch(MinecraftServer server) {
        try {
            JsonObject w = waves().get(wave).getAsJsonObject();
            int soldiers = w.get("soldiers").getAsInt();
            List<String> commanders = new ArrayList<>();
            for (JsonElement e : w.getAsJsonArray("commanders")) commanders.add(e.getAsString());
            CommandSourceStack src = starter.createCommandSourceStack().withSuppressedOutput();
            String team = Config.str("teamName");

            Runner.run(src, Config.str("teamCreateCommand").replace("{team}", team));
            for (String c : commanders) {
                Roster.Member m = Roster.TEAM.stream().filter(x -> x.name().equals(c)).findFirst().orElse(null);
                if (m == null) continue;
                Vec3 p = spot();
                Runner.run(src, Config.str("spawnCommand").replace("{name}", m.name()).replace("{kit}", m.kit())
                        .replace("{team}", team).replace("{x}", fmt(p.x)).replace("{y}", fmt(p.y)).replace("{z}", fmt(p.z)));
                alive.add(m.name());
            }
            String prefix = Config.str("armyNamePrefix");
            for (int i = 0; i < soldiers; i++) {
                String name = prefix + (wave + 1) + "_" + (i + 1);
                Vec3 p = spot();
                Runner.run(src, Config.str("spawnCommand").replace("{name}", name).replace("{kit}", Config.str("armyKit"))
                        .replace("{team}", team).replace("{x}", fmt(p.x)).replace("{y}", fmt(p.y)).replace("{z}", fmt(p.z)));
                alive.add(name);
            }
            total = alive.size();
            phase = Phase.ACTIVE;
            say(server, "§8[§cNether§8] §7Onda §f" + (wave + 1) + "§7: §f" + total + " §7bots!");
        } catch (Exception e) {
            say(server, "§c[VexNether] " + e.getMessage());
            phase = Phase.IDLE;
        }
    }

    private static Vec3 spot() throws Exception {
        int min = Config.num("minDistance"), max = Math.max(min + 1, Config.num("maxDistance"));
        double ang = RNG.nextDouble() * Math.PI * 2, d = min + RNG.nextDouble() * (max - min);
        return new Vec3(origin.x + Math.cos(ang) * d, origin.y + 1, origin.z + Math.sin(ang) * d);
    }

    private static String fmt(double v) { return String.format(java.util.Locale.ROOT, "%.2f", v); }

    private static void killAll(MinecraftServer server) {
        CommandSourceStack src = server.createCommandSourceStack().withSuppressedOutput();
        for (String n : new ArrayList<>(alive)) Runner.run(src, "vexbot despawn " + n);
        alive.clear();
    }

    private static void say(MinecraftServer server, String msg) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
    }

    static void reset() { phase = Phase.IDLE; alive.clear(); starter = null; }

    private Waves() {}
}
