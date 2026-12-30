package com.aiplayers;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class Events {
    private static List<AIPlayer> nearby(ServerPlayer p) {
        return p.level().getEntitiesOfClass(AIPlayer.class, p.getBoundingBox().inflate(48));
    }

    @SubscribeEvent
    public void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("aiplayer")
                .then(Commands.literal("spawn")
                        .executes(c -> spawn(c, Math.random() < 0.3))
                        .then(Commands.literal("friend").executes(c -> spawn(c, false)))
                        .then(Commands.literal("enemy").executes(c -> spawn(c, true)))));
    }

    private int spawn(CommandContext<CommandSourceStack> c, boolean enemy) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        AIPlayer bot = AIPlayers.AI_PLAYER.get().spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.COMMAND);
        if (bot == null) return 0;
        bot.randomize();
        bot.enemy = enemy;
        bot.say(enemy ? "you're going down, " + p.getName().getString() : "hi " + p.getName().getString() + "!");
        return 1;
    }

    @SubscribeEvent
    public void moreCommands(RegisterCommandsEvent e) {
        Actions.register(e);
    }

    @SubscribeEvent
    public void chat(ServerChatEvent e) {
        String msg = e.getRawText().toLowerCase(Locale.ROOT);
        List<AIPlayer> bots = nearby(e.getPlayer());
        if (bots.isEmpty()) return;
        AIPlayer bot = bots.stream()
                .filter(b -> msg.contains(b.getName().getString().toLowerCase(Locale.ROOT)))
                .findFirst().orElse(bots.get(0));
        if (bot.enemy) {
            bot.say("stop talking and fight!");
        } else if (msg.contains("stay")) {
            bot.following = false;
            bot.getNavigation().stop();
            bot.say("ok i'll do my own thing");
        } else if (msg.contains("wood")) {
            bot.wood = 5;
            bot.say("getting some wood");
        } else if (msg.contains("farm")) {
            bot.crops = 10;
            bot.say("time to farm");
        } else if (msg.contains("follow")) {
            bot.following = true;
            bot.say("coming!");
        } else if (msg.matches(".*\\b(hi|hello|hey)\\b.*")) {
            bot.say("hey!");
        } else if (msg.contains("how are you")) {
            bot.say("good, you?");
        } else if (msg.contains("bye")) {
            bot.say("see ya");
        } else {
            String[] any = {"lol", "nice", "ok", "what do you mean?", "wanna go mining?"};
            bot.say(any[bot.getRandom().nextInt(any.length)]);
        }
    }
}
