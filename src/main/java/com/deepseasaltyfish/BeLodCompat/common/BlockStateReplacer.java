package com.deepseasaltyfish.BeLodCompat.common;

import com.deepseasaltyfish.BeLodCompat.common.cache.BlockDataCache;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiChunkProcessingEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

public class BlockStateReplacer extends DhApiChunkProcessingEvent {
    private static final DebugLogger LOGGER = DebugLogger.getLogger(BlockStateReplacer.class);
    private static final AtomicBoolean DEAD = new AtomicBoolean(false);
    @Override
    public void blockOrBiomeChangedDuringChunkProcessing(DhApiEventParam<EventParam> e)
    {
        if (DEAD.get()) return;

        BlockPos pos = new BlockPos(
                (e.value.chunkX << 4) + e.value.relativeBlockPosX,
                e.value.blockPosY,
                (e.value.chunkZ << 4) + e.value.relativeBlockPosZ
        );

		String dimName = e.value.levelWrapper.getDimensionName();
        BlockState state = BlockDataCache.getBlockStateAt(pos, dimName);

        if (state == null) return;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        try {
			LOGGER.debug("BState override pos {},{},{} to {}", pos.getX(), pos.getY(), pos.getZ(), id.toString());
            IDhApiBlockStateWrapper wrapper = DhApi.Delayed.wrapperFactory
                    .getDefaultBlockStateWrapper(id.toString(), e.value.levelWrapper);
            e.value.setBlockOverride(wrapper);
        } catch (IOException ex) {
            LOGGER.error("DH cant package {}", id, ex);
            if (!DEAD.getAndSet(true)) {
                DhApi.events.unbind(DhApiChunkProcessingEvent.class, this.getClass());
            }
        }
    }
}