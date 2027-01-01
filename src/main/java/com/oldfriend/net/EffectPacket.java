package com.oldfriend.net;

import com.oldfriend.client.ClientEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class EffectPacket {
    public static final int GLITCH = 0, JUMPSCARE = 1, FADE = 2, SOUND = 3, STOP_SOUNDS = 4, FLASH = 5, HOLD = 6;
    public final int type, a;
    public final String s;

    public EffectPacket(int type, int a, String s) { this.type = type; this.a = a; this.s = s; }

    public static EffectPacket glitch(int ticks) { return new EffectPacket(GLITCH, ticks, ""); }
    public static EffectPacket jumpscare(int variant) { return new EffectPacket(JUMPSCARE, variant, ""); }
    public static EffectPacket fade(int ticks) { return new EffectPacket(FADE, ticks, ""); }
    public static EffectPacket sound(String name, float vol) { return new EffectPacket(SOUND, Math.round(vol * 100), name); }
    /** Very short flash of the friend's face (a few ticks) - for the fake-out scares in the normal world. */
    public static EffectPacket flash(int ticks) { return new EffectPacket(FLASH, ticks, ""); }
    /** hold = true: the screen fades to black and STAYS black; false: fades back in. */
    public static EffectPacket hold(boolean on) { return new EffectPacket(HOLD, on ? 1 : 0, ""); }
    public static EffectPacket stopSounds() { return new EffectPacket(STOP_SOUNDS, 0, ""); }

    public static void encode(EffectPacket p, FriendlyByteBuf b) { b.writeVarInt(p.type); b.writeVarInt(p.a); b.writeUtf(p.s); }
    public static EffectPacket decode(FriendlyByteBuf b) { return new EffectPacket(b.readVarInt(), b.readVarInt(), b.readUtf()); }

    public static void handle(EffectPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEffects.handle(p.type, p.a, p.s)));
        ctx.get().setPacketHandled(true);
    }
}
