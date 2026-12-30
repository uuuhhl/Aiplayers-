package com.aiplayers;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraftforge.common.Tags;

public class Brain {
    private static int count(AIPlayer bot, Predicate<ItemStack> test) {
        int total = 0;
        for (int i = 0; i < bot.inventory.getContainerSize(); i++) {
            ItemStack s = bot.inventory.getItem(i);
            if (test.test(s)) total += s.getCount();
        }
        return total;
    }

    static void decide(AIPlayer bot) {
        // 1. grab items lying nearby
        List<ItemEntity> drops = bot.level().getEntitiesOfClass(ItemEntity.class,
                bot.getBoundingBox().inflate(8), d -> bot.wantsToPickUp(d.getItem()));
        if (!drops.isEmpty()) {
            bot.getNavigation().moveTo(drops.get(0), 1.0);
            return;
        }
        // 2. craft a wooden sword if unarmed
        if (bot.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty() && count(bot, s -> s.is(Items.WOODEN_SWORD)) == 0) {
            if (count(bot, s -> s.is(ItemTags.PLANKS)) < 8
                    && Actions.craft(bot, s -> s.is(ItemTags.PLANKS), false)) return;
            if (count(bot, s -> s.is(Items.STICK)) < 1
                    && Actions.craft(bot, s -> s.is(Items.STICK), false)) return;
            boolean table = BlockPos.findClosestMatch(bot.blockPosition(), 4, 2,
                    p -> bot.level().getBlockState(p).is(Blocks.CRAFTING_TABLE)).isPresent();
            if (table) {
                if (Actions.craft(bot, s -> s.is(Items.WOODEN_SWORD), true)) {
                    bot.say("made myself a sword");
                    return;
                }
            } else if (count(bot, s -> s.is(Items.CRAFTING_TABLE)) > 0
                    || Actions.craft(bot, s -> s.is(Items.CRAFTING_TABLE), false)) {
                place(bot, Items.CRAFTING_TABLE, Blocks.CRAFTING_TABLE);
                return;
            }
        }
        if (sleep(bot) || light(bot) || supplies(bot) || tools(bot) || smelt(bot) || store(bot) || house(bot)) return;
        // 3. otherwise pick something to do
        int choice = bot.getRandom().nextInt(4);
        if (choice == 0) {
            bot.wood = 3;
            bot.say("gonna get some wood");
        } else if (choice == 1) {
            bot.crops = 5;
        }
        // any other choice: wander and look around
    }

    private static boolean sleep(AIPlayer bot) {
        if (!bot.level().isNight()) return false;
        BlockPos bed = BlockPos.findClosestMatch(bot.blockPosition(), 8, 3, p -> {
            var s = bot.level().getBlockState(p);
            return s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD
                    && !s.getValue(BedBlock.OCCUPIED);
        }).orElse(null);
        if (bed == null) return false;
        if (bot.distanceToSqr(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5) > 6) {
            bot.getNavigation().moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 1.0);
        } else {
            bot.startSleeping(bed);
        }
        return true;
    }

    private static boolean tools(AIPlayer bot) {
        boolean stone = count(bot, s -> s.is(Items.STONE_PICKAXE)) > 0;
        boolean wooden = count(bot, s -> s.is(Items.WOODEN_PICKAXE)) > 0;
        boolean table = BlockPos.findClosestMatch(bot.blockPosition(), 4, 2,
                p -> bot.level().getBlockState(p).is(Blocks.CRAFTING_TABLE)).isPresent();
        if (table && !stone && Actions.craft(bot, s -> s.is(Items.STONE_PICKAXE), true)) return true;
        if (table && !wooden && !stone && Actions.craft(bot, s -> s.is(Items.WOODEN_PICKAXE), true)) return true;
        if (table && count(bot, s -> s.is(Items.STONE_SWORD)) == 0
                && !bot.getMainHandItem().is(Items.STONE_SWORD)
                && Actions.craft(bot, s -> s.is(Items.STONE_SWORD), true)) return true;
        if ((!stone && !wooden) || bot.getRandom().nextBoolean()) return false;
        BlockPos target = BlockPos.findClosestMatch(bot.blockPosition(), 8, 4, p -> {
            var s = bot.level().getBlockState(p);
            boolean wanted = s.is(BlockTags.BASE_STONE_OVERWORLD) || (stone && s.is(Tags.Blocks.ORES));
            return wanted && bot.level().isEmptyBlock(p.above());
        }).orElse(null);
        bot.mineTarget = target;
        return target != null;
    }

    private static boolean smelt(AIPlayer bot) {
        BlockPos pos = BlockPos.findClosestMatch(bot.blockPosition(), 4, 2,
                p -> bot.level().getBlockEntity(p) instanceof FurnaceBlockEntity).orElse(null);
        if (pos == null) return false;
        FurnaceBlockEntity furnace = (FurnaceBlockEntity) bot.level().getBlockEntity(pos);
        boolean did = false;
        if (!furnace.getItem(2).isEmpty() && bot.inventory.canAddItem(furnace.getItem(2))) {
            bot.inventory.addItem(furnace.removeItemNoUpdate(2));
            did = true;
        }
        for (int i = 0; i < bot.inventory.getContainerSize(); i++) {
            ItemStack s = bot.inventory.getItem(i);
            int slot = s.is(Items.RAW_IRON) || s.is(Items.RAW_GOLD) || s.is(Items.RAW_COPPER) ? 0
                    : s.is(Items.COAL) ? 1 : -1;
            if (slot >= 0 && furnace.getItem(slot).isEmpty()) {
                furnace.setItem(slot, bot.inventory.removeItemNoUpdate(i));
                did = true;
            }
        }
        if (did) furnace.setChanged();
        return did;
    }

    private static boolean store(AIPlayer bot) {
        if (count(bot, s -> s.is(Items.COBBLESTONE)) <= 128) return false;
        BlockPos pos = BlockPos.findClosestMatch(bot.blockPosition(), 4, 2,
                p -> bot.level().getBlockEntity(p) instanceof ChestBlockEntity).orElse(null);
        if (pos == null) return false;
        ChestBlockEntity chest = (ChestBlockEntity) bot.level().getBlockEntity(pos);
        for (int i = 0; i < bot.inventory.getContainerSize(); i++) {
            if (!bot.inventory.getItem(i).is(Items.COBBLESTONE)) continue;
            bot.inventory.setItem(i, HopperBlockEntity.addItem(null, chest, bot.inventory.getItem(i), null));
            return true;
        }
        return false;
    }

    private static boolean material(ItemStack s) {
        return s.is(Items.COBBLESTONE) || s.is(ItemTags.PLANKS);
    }

    /** A 5x5 hut with a doorway and a flat roof, only on clear, solid ground. */
    private static boolean house(AIPlayer bot) {
        if (bot.hasHouse || count(bot, Brain::material) < 71) return false;
        BlockPos start = bot.blockPosition().offset(2, 0, 2);
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                BlockPos ground = start.offset(x, -1, z);
                if (!bot.level().getBlockState(ground).isSolidRender(bot.level(), ground)) return false;
                for (int y = 0; y < 4; y++) {
                    if (!bot.level().getBlockState(start.offset(x, y, z)).canBeReplaced()) return false;
                }
            }
        }
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    boolean wall = x == 0 || x == 4 || z == 0 || z == 4;
                    boolean door = x == 2 && z == 0 && y < 2;
                    if (y == 3 || (wall && !door)) bot.build.add(start.offset(x, y, z));
                }
            }
        }
        bot.hasHouse = true;
        bot.say("building my house!");
        return true;
    }

    static void buildStep(AIPlayer bot) {
        BlockPos p = bot.build.poll();
        if (p == null || !bot.level().getBlockState(p).canBeReplaced()) return;
        for (int i = 0; i < bot.inventory.getContainerSize(); i++) {
            ItemStack s = bot.inventory.getItem(i);
            if (!material(s) || !(s.getItem() instanceof net.minecraft.world.item.BlockItem item)) continue;
            bot.level().setBlockAndUpdate(p, item.getBlock().defaultBlockState());
            bot.inventory.removeItem(i, 1);
            bot.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return;
        }
        bot.build.clear();
    }

    private static boolean near(AIPlayer bot, net.minecraft.world.level.block.Block block) {
        return BlockPos.findClosestMatch(bot.blockPosition(), 8, 3,
                p -> bot.level().getBlockState(p).is(block)).isPresent();
    }

    private static boolean light(AIPlayer bot) {
        if (bot.level().getMaxLocalRawBrightness(bot.blockPosition()) >= 8) return false;
        if (count(bot, s -> s.is(Items.TORCH)) == 0
                && !Actions.craft(bot, s -> s.is(Items.TORCH), false)) return false;
        return place(bot, Items.TORCH, Blocks.TORCH);
    }

    /** Makes a shield, and a furnace and chest if none are close. Needs a crafting table. */
    private static boolean supplies(AIPlayer bot) {
        if (!near(bot, Blocks.CRAFTING_TABLE)) return false;
        if (!bot.getOffhandItem().is(Items.SHIELD) && count(bot, s -> s.is(Items.SHIELD)) == 0
                && Actions.craft(bot, s -> s.is(Items.SHIELD), true)) return true;
        if (!near(bot, Blocks.FURNACE) && (count(bot, s -> s.is(Items.FURNACE)) > 0
                || Actions.craft(bot, s -> s.is(Items.FURNACE), true))) {
            return place(bot, Items.FURNACE, Blocks.FURNACE);
        }
        if (!near(bot, Blocks.CHEST) && (count(bot, s -> s.is(Items.CHEST)) > 0
                || Actions.craft(bot, s -> s.is(Items.CHEST), true))) {
            return place(bot, Items.CHEST, Blocks.CHEST);
        }
        return false;
    }

    private static boolean place(AIPlayer bot, net.minecraft.world.item.Item item,
                                 net.minecraft.world.level.block.Block block) {
        BlockPos spot = BlockPos.findClosestMatch(bot.blockPosition(), 2, 1,
                p -> bot.level().getBlockState(p).isAir() && !p.equals(bot.blockPosition())
                        && bot.level().getBlockState(p.below()).isSolidRender(bot.level(), p.below())).orElse(null);
        if (spot == null) return false;
        for (int i = 0; i < bot.inventory.getContainerSize(); i++) {
            if (!bot.inventory.getItem(i).is(item)) continue;
            bot.inventory.removeItem(i, 1);
            bot.level().setBlockAndUpdate(spot, block.defaultBlockState());
            return true;
        }
        return false;
    }
}
