package com.oldfriend.registry;

import com.oldfriend.OldFriendMod;
import com.oldfriend.item.OldPhotoItem;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OldFriendMod.MODID);

    /** The "memory": found in the chest in dream 2, works in the following dreams. */
    public static final RegistryObject<Item> OLD_PHOTO = ITEMS.register("old_photo",
            () -> new OldPhotoItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    /** Dream 3: three of these must be collected. */
    public static final RegistryObject<Item> MEMORY_FRAGMENT = ITEMS.register("memory_fragment",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)) {
                @Override public boolean isFoil(ItemStack s) { return true; }
            });

    public static final RegistryObject<Item> FRIEND_EGG = ITEMS.register("friend_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.FRIEND, 0x9AA39B, 0x780606, new Item.Properties()));

    private static RegistryObject<Item> disc(String name, RegistryObject<SoundEvent> sound, int seconds) {
        return ITEMS.register(name, () -> new RecordItem(15, sound, new Item.Properties().stacksTo(1).rarity(Rarity.RARE), seconds * 20));
    }
    public static final RegistryObject<Item> DISC_CHASE = disc("disc_chase", ModSounds.MUSIC_CHASE, 48);
    public static final RegistryObject<Item> DISC_CORRIDOR = disc("disc_corridor", ModSounds.MUSIC_CORRIDOR, 64);
    public static final RegistryObject<Item> DISC_LOBBY = disc("disc_lobby", ModSounds.MUSIC_LOBBY, 64);
    public static final RegistryObject<Item> DISC_FINAL = disc("disc_final", ModSounds.MUSIC_FINAL, 64);
    public static final RegistryObject<Item> DISC_HUG = disc("disc_hug", ModSounds.MUSIC_HUG, 64);
    public static final RegistryObject<Item> DISC_VIOLIN = disc("disc_violin", ModSounds.MUSIC_VIOLIN, 120);
}
