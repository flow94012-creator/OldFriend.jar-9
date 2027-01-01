package com.oldfriend.block;

import com.oldfriend.dream.DreamManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class WhitePortalBlock extends Block {
    public WhitePortalBlock() {
        super(BlockBehaviour.Properties.of().noCollission().strength(-1.0F, 3600000.0F).noLootTable().lightLevel(s -> 15));
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer sp) {
            DreamManager.onPortal(sp);
        }
    }
}
