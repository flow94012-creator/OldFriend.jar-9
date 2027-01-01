package com.oldfriend.registry;

import com.oldfriend.OldFriendMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, OldFriendMod.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.oldfriend"))
            .icon(() -> new ItemStack(ModItems.OLD_PHOTO.get()))
            .displayItems((params, out) -> {
                out.accept(ModItems.FRIEND_EGG.get());
                out.accept(ModItems.OLD_PHOTO.get());
                out.accept(ModItems.MEMORY_FRAGMENT.get());
                out.accept(ModItems.DISC_CHASE.get());
                out.accept(ModItems.DISC_CORRIDOR.get());
                out.accept(ModItems.DISC_LOBBY.get());
                out.accept(ModItems.DISC_FINAL.get());
                out.accept(ModItems.DISC_HUG.get());
                out.accept(ModItems.DISC_VIOLIN.get());
            }).build());
}
