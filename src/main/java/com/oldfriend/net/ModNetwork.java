package com.oldfriend.net;

import com.oldfriend.OldFriendMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetwork {
    private static final String VER = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(OldFriendMod.MODID, "main"), () -> VER, VER::equals, VER::equals);

    public static void register() {
        CH.registerMessage(0, EffectPacket.class, EffectPacket::encode, EffectPacket::decode, EffectPacket::handle);
    }

    public static void send(ServerPlayer p, EffectPacket pkt) {
        CH.send(PacketDistributor.PLAYER.with(() -> p), pkt);
    }
}
