package dev.vexnether;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Executa os comandos do VexBot, um a um, com intervalo entre eles.
 * Ordem: cria o time (se precisar) e depois spawna cada bot ja com kit e time.
 */
public final class Runner {
    private record Step(CommandSourceStack source, String command) {}

    private static final Deque<Step> QUEUE = new ArrayDeque<>();
    private static int gap;

    static void tick() {
        if (QUEUE.isEmpty()) return;
        if (gap-- > 0) return;
        Step step = QUEUE.poll();
        try {
            step.source.getServer().getCommands().getDispatcher().execute(step.command, step.source);
        } catch (CommandSyntaxException e) {
            step.source.sendFailure(Component.literal("[VexNether] " + step.command + " -> " + e.getMessage()));
        }
        try { gap = Config.num("spawnGapTicks"); } catch (Exception e) { gap = 4; }
    }

    static void clear() { QUEUE.clear(); }

    /** Executa um comando do VexBot na hora, ignorando erros (usado pelas ondas). */
    static void run(CommandSourceStack source, String command) {
        try {
            source.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            source.sendFailure(Component.literal("[VexNether] " + command + " -> " + e.getMessage()));
        }
    }

    static boolean hasVexBot(CommandSourceStack source) {
        boolean ok = source.getServer().getCommands().getDispatcher().getRoot().getChild("vexbot") != null;
        if (!ok) source.sendFailure(Component.literal("[VexNether] VexBot nao encontrado."));
        return ok;
    }

    private static String fill(String template, String name, String kit, String team, Vec3 pos, int amount) {
        return template
                .replace("{name}", name).replace("{kit}", kit).replace("{team}", team)
                .replace("{amount}", Integer.toString(amount))
                .replace("{x}", num(pos.x)).replace("{y}", num(pos.y)).replace("{z}", num(pos.z));
    }

    private static String num(double v) { return String.format(Locale.ROOT, "%.2f", v); }

    /** Cria o time, depois spawna os membros em grade ao redor de pos. */
    public static int spawnTeam(CommandSourceStack source) {
        if (!hasVexBot(source)) return 0;
        try {
            String team = Config.str("teamName");
            Vec3 origin = source.getPosition();
            QUEUE.add(new Step(source, fill(Config.str("teamCreateCommand"), "", "", team, origin, 0)));
            int i = 0;
            for (Roster.Member m : Roster.TEAM) {
                Vec3 pos = origin.add((i % 6) * 2 - 5, 0, 2 + (i / 6) * 2);
                QUEUE.add(new Step(source, fill(Config.str("spawnCommand"), m.name(), m.kit(), team, pos, 0)));
                i++;
            }
            int total = i;
            source.sendSuccess(() -> Component.literal("[VexNether] Time " + team + ": " + total + " bots na fila."), true);
            return total;
        } catch (Exception e) {
            source.sendFailure(Component.literal("[VexNether] config/vexnether.json: " + e.getMessage()));
            return 0;
        }
    }

    /** Exercito: usa o massspawn do VexBot com o kit do exercito. */
    public static int spawnArmy(CommandSourceStack source, int amount) {
        if (!hasVexBot(source)) return 0;
        try {
            String team = Config.str("teamName");
            Vec3 pos = source.getPosition();
            QUEUE.add(new Step(source, fill(Config.str("teamCreateCommand"), "", "", team, pos, 0)));
            QUEUE.add(new Step(source, fill(Config.str("massSpawnCommand"), "", Config.str("armyKit"), team, pos, amount)));
            source.sendSuccess(() -> Component.literal("[VexNether] Exercito: " + amount + " bots."), true);
            return amount;
        } catch (Exception e) {
            source.sendFailure(Component.literal("[VexNether] config/vexnether.json: " + e.getMessage()));
            return 0;
        }
    }

    private Runner() {}
}
