package com.aiplayers;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.event.RegisterCommandsEvent;

public class Actions {
    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("aiplayer")
                .then(Commands.literal("inventory").executes(Actions::open)));
    }

    private static AIPlayer friend(ServerPlayer p) {
        return p.level().getEntitiesOfClass(AIPlayer.class, p.getBoundingBox().inflate(16), b -> !b.enemy)
                .stream().findFirst().orElse(null);
    }

    private static int fail(CommandContext<CommandSourceStack> c, String why) {
        c.getSource().sendFailure(Component.literal(why));
        return 0;
    }

    private static int open(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        AIPlayer bot = friend(p);
        if (bot == null) return fail(c, "No friendly bot nearby.");
        p.openMenu(new SimpleMenuProvider(
                (id, inv, who) -> new ChestMenu(MenuType.GENERIC_9x4, id, inv, bot.inventory, 4), bot.getName()));
        return 1;
    }

    /** Crafts one recipe whose result matches, if the bot has the materials. */
    static boolean craft(AIPlayer bot, Predicate<ItemStack> wanted, boolean table) {
        for (CraftingRecipe r : bot.level().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = r.getResultItem(bot.level().registryAccess());
            if (result.isEmpty() || !wanted.test(result) || (!table && !r.canCraftInDimensions(2, 2))) continue;
            List<ItemStack> copy = new ArrayList<>();
            for (int i = 0; i < bot.inventory.getContainerSize(); i++) copy.add(bot.inventory.getItem(i).copy());
            boolean ok = !r.getIngredients().isEmpty();
            for (Ingredient need : r.getIngredients()) {
                if (need.isEmpty()) continue;
                ItemStack found = copy.stream().filter(x -> !x.isEmpty() && need.test(x)).findFirst().orElse(null);
                if (found == null) { ok = false; break; }
                found.shrink(1);
            }
            if (!ok) continue;
            for (int i = 0; i < copy.size(); i++) bot.inventory.setItem(i, copy.get(i));
            ItemStack rest = bot.inventory.addItem(result.copy());
            if (!rest.isEmpty()) bot.spawnAtLocation(rest);
            return true;
        }
        return false;
    }
}
