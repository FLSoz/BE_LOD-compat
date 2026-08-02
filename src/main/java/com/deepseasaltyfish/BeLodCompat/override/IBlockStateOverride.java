package com.deepseasaltyfish.BeLodCompat.override;

import com.deepseasaltyfish.BeLodCompat.common.cache.DHBlockData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

public interface IBlockStateOverride {
	String id();

	boolean hasBlockOverride(String id, CompoundTag tag);

	DHBlockData getBlockDataOverride(String id, CompoundTag tag, BlockPos pos, String dimName);
}
