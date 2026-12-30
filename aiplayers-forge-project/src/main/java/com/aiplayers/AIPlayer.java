package com.aiplayers;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import java.util.ArrayDeque;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class AIPlayer extends PathfinderMob {
    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(AIPlayer.class, EntityDataSerializers.INT);
    private static final String[] A = {"Pixel", "Shadow", "Turbo", "Mossy", "Frost", "Lucky", "Sneaky", "Cobble"};
    private static final String[] B = {"Fox", "Miner", "Wolf", "Panda", "Creeper", "Knight", "Otter", "Byte"};

    public boolean following;
    public boolean enemy;
    public BlockPos mineTarget;
    public BlockPos placeTarget;
    public int wood;
    public int crops;
    public boolean hasHouse;
    public final ArrayDeque<BlockPos> build = new ArrayDeque<>();
    public final SimpleContainer inventory = new SimpleContainer(36);
    private String reply;
    private int replyDelay;

    public AIPlayer(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(true);
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
    }

    public void randomize() {
        String name = A[random.nextInt(A.length)] + B[random.nextInt(B.length)] + random.nextInt(1000);
        setCustomName(Component.literal(name));
        setCustomNameVisible(true);
        entityData.set(SKIN, random.nextInt(20000));
    }

    public int skin() { return entityData.get(SKIN); }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 3);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SKIN, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new OpenDoorGoal(this, true));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(2, new MineGoal());
        goalSelector.addGoal(2, new PlaceGoal());
        goalSelector.addGoal(3, new FollowGoal());
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override public boolean canUse() { return crops == 0 && super.canUse(); }
        });
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true) {
            @Override public boolean canUse() { return enemy && super.canUse(); }
        });
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, true));
    }

    public void say(String text) {
        reply = text;
        replyDelay = 30 + random.nextInt(30);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide && isAlive()) {
            if (tickCount % 20 == 0) equip();
            boolean block = getOffhandItem().is(Items.SHIELD) && getTarget() != null
                    && distanceToSqr(getTarget()) < 16 && tickCount % 40 < 20;
            if (block && !isUsingItem()) startUsingItem(InteractionHand.OFF_HAND);
            else if (!block && isUsingItem()) stopUsingItem();
            if (tickCount % 100 == 0 && !enemy && !following && getTarget() == null
                    && mineTarget == null && placeTarget == null && wood == 0 && crops == 0
                    && build.isEmpty() && !isSleeping()) Brain.decide(this);
            if (!build.isEmpty() && tickCount % 5 == 0) Brain.buildStep(this);
            if (isSleeping() && level().isDay()) stopSleeping();
            if (tickCount % 30 == 0) shoot();
            if (crops > 0 && tickCount % 10 == 0) farm();
            if (tickCount % 40 == 0 && getHealth() < getMaxHealth()) eat();
            if (wood > 0 && mineTarget == null && tickCount % 20 == 0) {
                mineTarget = BlockPos.findClosestMatch(blockPosition(), 10, 5,
                        p -> level().getBlockState(p).is(BlockTags.LOGS)).orElse(null);
                wood = mineTarget == null ? 0 : wood - 1;
            }
        }
        if (!level().isClientSide && reply != null && --replyDelay <= 0) {
            level().getServer().getPlayerList().broadcastSystemMessage(
                    Component.literal("<" + getName().getString() + "> " + reply), false);
            reply = null;
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Skin", skin());
        tag.put("Inv", inventory.createTag());
        tag.putBoolean("House", hasHouse);
        tag.putBoolean("Following", following);
        tag.putBoolean("Enemy", enemy);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SKIN, tag.getInt("Skin"));
        inventory.fromTag(tag.getList("Inv", 10));
        hasHouse = tag.getBoolean("House");
        enemy = tag.getBoolean("Enemy");
        following = tag.getBoolean("Following");
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) { return inventory.canAddItem(stack); }

    @Override
    protected void pickUpItem(ItemEntity item) {
        int before = item.getItem().getCount();
        ItemStack rest = inventory.addItem(item.getItem());
        take(item, before - rest.getCount());
        if (rest.isEmpty()) item.discard();
        else item.setItem(rest);
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        inventory.removeAllItems().forEach(this::spawnAtLocation);
    }

    private void equip() {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            EquipmentSlot slot = Mob.getEquipmentSlotForItem(stack);
            boolean weapon = stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem;
            if (stack.is(Items.STONE_SWORD) && getMainHandItem().is(Items.WOODEN_SWORD)) {
                ItemStack old = getMainHandItem();
                setItemSlot(EquipmentSlot.MAINHAND, inventory.removeItem(i, 1));
                inventory.addItem(old);
            } else if ((slot.isArmor() || weapon || stack.is(Items.SHIELD)) && getItemBySlot(slot).isEmpty()) {
                setItemSlot(slot, inventory.removeItem(i, 1));
                setDropChance(slot, 2.0f);
            }
        }
    }

    @Override
    protected boolean isImmobile() { return super.isImmobile() || isSleeping(); }

    private void shoot() {
        LivingEntity target = getTarget();
        if (target == null || distanceToSqr(target) < 36 || !hasLineOfSight(target)
                || !inventory.hasAnyMatching(s -> s.is(Items.BOW))) return;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (!inventory.getItem(i).is(Items.ARROW)) continue;
            Arrow arrow = new Arrow(level(), this);
            double x = target.getX() - getX(), z = target.getZ() - getZ();
            double y = target.getY(0.33) - arrow.getY();
            arrow.shoot(x, y + Math.sqrt(x * x + z * z) * 0.2, z, 1.6f, 6);
            level().addFreshEntity(arrow);
            inventory.removeItem(i, 1);
            swing(InteractionHand.MAIN_HAND);
            return;
        }
    }

    private void farm() {
        BlockPos pos = BlockPos.findClosestMatch(blockPosition(), 10, 3, p -> {
            BlockState s = level().getBlockState(p);
            return s.getBlock() instanceof CropBlock c && c.isMaxAge(s);
        }).orElse(null);
        if (pos == null) { crops = 0; return; }
        if (distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) > 6) {
            getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.0);
            return;
        }
        CropBlock crop = (CropBlock) level().getBlockState(pos).getBlock();
        level().destroyBlock(pos, true, this);
        level().setBlockAndUpdate(pos, crop.defaultBlockState());
        swing(InteractionHand.MAIN_HAND);
        crops--;
    }

    private void eat() {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEdible()) continue;
            heal(stack.getItem().getFoodProperties().getNutrition());
            inventory.removeItem(i, 1);
            swing(InteractionHand.MAIN_HAND);
            return;
        }
    }

    private class PlaceGoal extends Goal {
        private int time;
        PlaceGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return placeTarget != null; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() { time = 0; }
        @Override public void tick() {
            BlockPos p = placeTarget;
            if (p == null) return;
            if (++time > 300 || !level().getBlockState(p).canBeReplaced()) { placeTarget = null; return; }
            getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            if (distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) > 12) {
                if (time % 10 == 1) getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.0);
                return;
            }
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (!(stack.getItem() instanceof BlockItem item)) continue;
                BlockState state = item.getBlock().defaultBlockState();
                if (state.canSurvive(level(), p) && level().isUnobstructed(state, p, CollisionContext.empty())) {
                    level().setBlockAndUpdate(p, state);
                    inventory.removeItem(i, 1);
                    swing(InteractionHand.MAIN_HAND);
                    break;
                }
            }
            placeTarget = null;
        }
    }

    private class FollowGoal extends Goal {
        private Player player;
        FollowGoal() { setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() {
            player = level().getNearestPlayer(AIPlayer.this, 32);
            return !enemy && following && player != null && distanceToSqr(player) > 25;
        }
        @Override public void tick() {
            if (tickCount % 5 == 0) getNavigation().moveTo(player, 1.1);
        }
        @Override public void stop() { getNavigation().stop(); }
    }

    private class MineGoal extends Goal {
        private int progress, time;
        MineGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return mineTarget != null; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void start() { progress = 0; time = 0; }
        @Override public void tick() {
            BlockPos p = mineTarget;
            if (p == null) return;
            if (++time > 300 || level().getBlockState(p).isAir()) { mineTarget = null; return; }
            getLookControl().setLookAt(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            if (distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) > 12) {
                if (time % 10 == 1) getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.0);
                return;
            }
            getNavigation().stop();
            if (++progress % 6 == 0) swing(InteractionHand.MAIN_HAND);
            level().destroyBlockProgress(getId(), p, progress / 4);
            if (progress >= 40) {
                level().destroyBlock(p, true, AIPlayer.this);
                mineTarget = null;
            }
        }
        @Override public void stop() {
            if (mineTarget != null) level().destroyBlockProgress(getId(), mineTarget, -1);
        }
    }
}
