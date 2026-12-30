package com.aiplayers;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(AIPlayers.ID)
public class AIPlayers {
    public static final String ID = "aiplayers";
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<AIPlayer>> AI_PLAYER = ENTITIES.register("ai_player",
            () -> EntityType.Builder.of(AIPlayer::new, MobCategory.CREATURE).sized(0.6f, 1.8f).build("ai_player"));

    public AIPlayers() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(AI_PLAYER.get(), AIPlayer.attributes().build()));
        MinecraftForge.EVENT_BUS.register(new Events());
    }
}
