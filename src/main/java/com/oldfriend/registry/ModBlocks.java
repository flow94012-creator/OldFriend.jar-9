package com.oldfriend.registry;

import com.oldfriend.OldFriendMod;
import com.oldfriend.block.WhitePortalBlock;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, OldFriendMod.MODID);

    public static final RegistryObject<Block> WHITE_PORTAL = BLOCKS.register("white_portal", WhitePortalBlock::new);
}
