package com.oldfriend;

import com.mojang.logging.LogUtils;
import com.oldfriend.net.ModNetwork;
import com.oldfriend.registry.ModBlocks;
import com.oldfriend.registry.ModEntities;
import com.oldfriend.registry.ModItems;
import com.oldfriend.registry.ModSounds;
import com.oldfriend.registry.ModTabs;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(OldFriendMod.MODID)
public class OldFriendMod {
    public static final String MODID = "oldfriend";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OldFriendMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModSounds.SOUNDS.register(bus);
        ModBlocks.BLOCKS.register(bus);
        ModItems.ITEMS.register(bus);
        ModTabs.TABS.register(bus);
        ModEntities.ENTITIES.register(bus);
        bus.addListener(this::commonSetup);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }
}
