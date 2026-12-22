package dev.vexnether;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class VexNetherMod implements ModInitializer {

    @Override
    public void onInitialize() {
        Config.createDefaults();
        Waves.createDefaults();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Runner.tick();
            Waves.tick(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Runner.clear();
            Waves.reset();
        });

        // Fase tardia: roda depois de o VexBot registrar /vexbot
        Identifier late = Identifier.fromNamespaceAndPath("vexnether", "late");
        CommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        CommandRegistrationCallback.EVENT.register(late, (dispatcher, registry, env) -> register(dispatcher));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tree(String root) {
        return Commands.literal(root)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn").executes(c -> Runner.spawnTeam(c.getSource())))
                .then(Commands.literal("army")
                        .then(Commands.argument("quantidade", IntegerArgumentType.integer(1, 50))
                                .executes(c -> Runner.spawnArmy(c.getSource(), IntegerArgumentType.getInteger(c, "quantidade")))))
                .then(Commands.literal("wave")
                        .then(Commands.literal("start").executes(c -> Waves.start(c.getSource())))
                        .then(Commands.literal("stop").executes(c -> Waves.stop(c.getSource())))
                        .then(Commands.literal("status").executes(c -> Waves.status(c.getSource()))))
                .then(Commands.literal("reload").executes(c -> reload(c.getSource())));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        // /vexnether ... sempre existe
        dispatcher.register(tree("vexnether"));
        // /vexbot nether ... so se o VexBot ja registrou /vexbot
        if (dispatcher.getRoot().getChild("vexbot") != null) {
            dispatcher.register(Commands.literal("vexbot").then(tree("nether")));
        }
    }

    private static int reload(CommandSourceStack source) {
        try {
            Config.read();
            source.sendSuccess(() -> Component.literal("[VexNether] config/vexnether.json valido."), false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("[VexNether] config/vexnether.json: " + e.getMessage()));
            return 0;
        }
    }
}
