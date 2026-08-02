package com.deepseasaltyfish.BeLodCompat.override;

import com.deepseasaltyfish.BeLodCompat.common.cache.DHBlockData;
import com.deepseasaltyfish.BeLodCompat.util.BlockDataUtil;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import com.ldtteam.domumornamentum.block.IMateriallyTexturedBlock;
import com.ldtteam.domumornamentum.block.IMateriallyTexturedBlockComponent;
import com.ldtteam.domumornamentum.client.model.data.MaterialTextureData;
import com.ldtteam.domumornamentum.entity.block.IMateriallyTexturedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class DOOverride implements IBlockStateOverride {
	public String id() {
		return "domum_ornamentum:materially_retexturable";
	}
	private static final DebugLogger LOGGER = DebugLogger.getLogger(DOOverride.class);

	@Override
	public boolean hasBlockOverride(String id, CompoundTag tag) {
		return tag.contains("textureData", 10);
	}

	@Override
	public DHBlockData getBlockDataOverride(String id, CompoundTag tag, BlockPos pos, String dimName) {
		CompoundTag textureData = tag.getCompound("textureData");
		String main;
		BlockState blockState;
		if (!(main = textureData.getString("minecraft:block/clay")).isEmpty()) {
			blockState = BlockDataUtil.toDefaultBlockState(main, pos, LOGGER, false);
			LOGGER.debug("Override applied at {} of {}", pos, main);
		} else if (!(main = textureData.getString("minecraft:block/glowstone")).isEmpty()) {
			blockState = BlockDataUtil.toDefaultBlockState(main, pos, LOGGER, false);
			LOGGER.debug("Override applied at {} of {}", pos, main);
		} else if (!(main = textureData.getString("minecraft:block/dark_oak_planks")).isEmpty()) {
			blockState = BlockDataUtil.toDefaultBlockState(main, pos, LOGGER, false);
			LOGGER.debug("Override applied at {} of {}", pos, main);
		} else if (!(main = textureData.getString("minecraft:block/oak_planks")).isEmpty()) {
			blockState = BlockDataUtil.toDefaultBlockState(main, pos, LOGGER, false);
			LOGGER.debug("Override applied at {} of {}", pos, main);
		} else {
			blockState = Blocks.BLACK_WOOL.defaultBlockState();
			LOGGER.error("Invalid DO block with missing texture data at {}. using default of Stone", pos);
		}
		return new DHBlockData(blockState);
	}
}
