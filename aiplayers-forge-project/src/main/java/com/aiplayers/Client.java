package com.aiplayers;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AIPlayers.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Client {
    // 5 x 8 x 10 x 5 x 5 x 2 = 20,000 different skins
    private static final int[] TONE = {0xF6D3B3, 0xE0AC84, 0xC68658, 0x8D5A3B, 0x5C3A28};
    private static final int[] HAIR = {0x1B1B1B, 0x5A3418, 0xB5651D, 0xE8C35A, 0xD9D9D9, 0xC0392B, 0x2E6FD8, 0x8E44AD};
    private static final int[] SHIRT = {0xE74C3C, 0xE67E22, 0xF1C40F, 0x27AE60, 0x16A085,
            0x2980B9, 0x8E44AD, 0xEC70AB, 0xECF0F1, 0x34495E};
    private static final int[] PANTS = {0x2C3E50, 0x1F4E79, 0x4E342E, 0x555555, 0x33691E};
    private static final int[] EYES = {0x1565C0, 0x2E7D32, 0x4E342E, 0x6A1B9A, 0xB71C1C};
    private static final Map<Integer, ResourceLocation> CACHE = new HashMap<>();

    private static ResourceLocation skin(int id) {
        return CACHE.computeIfAbsent(Math.floorMod(id, 20000), n -> {
            int tone = TONE[n % 5];
            int hair = HAIR[n / 5 % 8];
            int shirt = SHIRT[n / 40 % 10];
            int pants = PANTS[n / 400 % 5];
            int eyes = EYES[n / 2000 % 5];
            boolean longHair = n / 10000 == 1;
            NativeImage img = new NativeImage(64, 64, true);
            // head and hair
            fill(img, 0, 0, 32, 16, tone);
            fill(img, 8, 0, 8, 8, hair);
            fill(img, 0, 8, 32, longHair ? 6 : 3, hair);
            fill(img, 8, 10, 8, 6, tone);
            fill(img, 24, 8, 8, longHair ? 8 : 5, hair);
            fill(img, 9, 12, 2, 1, eyes);
            fill(img, 13, 12, 2, 1, eyes);
            fill(img, 11, 14, 2, 1, 0x8A4B3A);
            // body and arms
            fill(img, 16, 16, 24, 16, shirt);
            for (int[] arm : new int[][] {{40, 16}, {32, 48}}) {
                fill(img, arm[0], arm[1], 16, 16, tone);
                fill(img, arm[0] + 4, arm[1], 4, 4, shirt);
                fill(img, arm[0], arm[1] + 4, 16, 5, shirt);
            }
            // legs and shoes
            for (int[] leg : new int[][] {{0, 16}, {16, 48}}) {
                fill(img, leg[0], leg[1], 16, 16, pants);
                fill(img, leg[0], leg[1] + 14, 16, 2, 0x222222);
            }
            return Minecraft.getInstance().getTextureManager().register("aiplayers_skin", new DynamicTexture(img));
        });
    }

    private static void fill(NativeImage img, int x, int y, int w, int h, int rgb) {
        int abgr = 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 0xFF);
        for (int i = x; i < x + w; i++) {
            for (int j = y; j < y + h; j++) img.setPixelRGBA(i, j, abgr);
        }
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(AIPlayers.AI_PLAYER.get(), ctx ->
                new HumanoidMobRenderer<AIPlayer, PlayerModel<AIPlayer>>(
                        ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f) {
                    @Override
                    public ResourceLocation getTextureLocation(AIPlayer bot) {
                        return skin(bot.skin());
                    }
                });
    }
}
