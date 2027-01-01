package com.oldfriend.client;

import com.oldfriend.OldFriendMod;
import com.oldfriend.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

@Mod.EventBusSubscriber(modid = OldFriendMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEffects {
    private static final int JUMP_LEN = 55;
    private static int glitch, jump, jumpVariant, fadeLeft, fadeTotal, flash;
    private static boolean hold;
    private static float holdA;
    private static final Random R = new Random();
    private static final ResourceLocation[] JS = {
            new ResourceLocation(OldFriendMod.MODID, "textures/gui/jumpscare_1.png"),
            new ResourceLocation(OldFriendMod.MODID, "textures/gui/jumpscare_2.png")};

    public static void handle(int type, int a, String s) {
        Minecraft mc = Minecraft.getInstance();
        switch (type) {
            case 0 -> glitch = a;
            case 1 -> {
                jump = JUMP_LEN;
                jumpVariant = (a - 1) & 1;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.JUMPSCARE.get(), 1.0F, 1.0F));
            }
            case 2 -> { fadeTotal = a; fadeLeft = a; }
            case 3 -> {
                SoundEvent ev = SoundEvent.createVariableRangeEvent(new ResourceLocation(OldFriendMod.MODID, s));
                mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, 1.0F, a / 100.0F));
            }
            case 4 -> { mc.getSoundManager().stop(); glitch = 0; jump = 0; flash = 0; }
            case 5 -> { flash = a; jumpVariant = R.nextInt(2); }
            case 6 -> hold = a == 1;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (glitch > 0) glitch--;
        if (jump > 0) jump--;
        if (flash > 0) flash--;
        holdA = Math.max(0F, Math.min(1F, holdA + (hold ? 0.05F : -0.034F)));
        if (fadeLeft > 0) fadeLeft--;
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post e) {
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();

        if (glitch > 0) {
            for (int i = 0; i < 28; i++) {
                int x = R.nextInt(w), y = R.nextInt(h);
                int ww = R.nextInt(Math.max(1, w / 3)) + 10, hh = R.nextInt(12) + 2;
                int c = switch (R.nextInt(4)) { case 0 -> 0xFF0000; case 1 -> 0x00FFFF; default -> 0xFFFFFF; };
                g.fill(x, y, x + ww, y + hh, (0x99 << 24) | c);
            }
            if (R.nextInt(6) == 0) g.fill(0, 0, w, h, 0xCCFFFFFF);
            else if (R.nextInt(8) == 0) g.fill(0, 0, w, h, 0xDD000000);
        }

        if (fadeLeft > 0 && fadeTotal > 0) {
            double p = 1.0 - (double) fadeLeft / fadeTotal;
            double al = p < 0.3 ? p / 0.3 : (p < 0.6 ? 1.0 : (1.0 - p) / 0.4);
            int a = (int) Math.max(0, Math.min(255, al * 255));
            g.fill(0, 0, w, h, a << 24);
        }

        if (holdA > 0F) g.fill(0, 0, w, h, ((int) (holdA * 255) << 24));

        if (flash > 0) {
            g.fill(0, 0, w, h, 0xFF000000);
            g.blit(JS[jumpVariant], (w - h) / 2, 0, h, h, 0, 0, 256, 256, 256, 256);
        }

        if (jump > 0) {
            g.fill(0, 0, w, h, 0xFF000000);
            int size = (int) (h * (1.0 + 0.25 * (1.0 - (double) jump / JUMP_LEN)));
            int x = (w - size) / 2 + R.nextInt(17) - 8;
            int y = (h - size) / 2 + R.nextInt(17) - 8;
            g.blit(JS[jumpVariant], x, y, size, size, 0, 0, 256, 256, 256, 256);
            if (jump % 6 < 2) g.fill(0, 0, w, h, 0x55FF0000);
        }
    }
}
