package com.aiplayers;

import com.mojang.text2speech.Narrator;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AIPlayers.ID, value = Dist.CLIENT)
public class Voice {
    @SubscribeEvent
    public static void speak(ClientChatReceivedEvent.System e) {
        String text = e.getMessage().getString();
        int end = text.indexOf("> ");
        if (!e.isOverlay() && text.startsWith("<") && end > 0) {
            Narrator.getNarrator().say(text.substring(end + 2), false);
        }
    }
}
