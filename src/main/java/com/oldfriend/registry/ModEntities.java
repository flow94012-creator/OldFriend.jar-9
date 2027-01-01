package com.oldfriend.registry;

import com.oldfriend.OldFriendMod;
import com.oldfriend.entity.FriendEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, OldFriendMod.MODID);

    public static final RegistryObject<EntityType<FriendEntity>> FRIEND = ENTITIES.register("friend",
            () -> EntityType.Builder.<FriendEntity>of(FriendEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f).clientTrackingRange(64).build("friend"));
}
