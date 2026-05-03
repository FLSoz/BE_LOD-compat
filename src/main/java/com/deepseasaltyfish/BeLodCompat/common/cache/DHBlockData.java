package com.deepseasaltyfish.BeLodCompat.common.cache;


import net.minecraft.world.level.block.state.BlockState;

public class DHBlockData {
	private final BlockState blockState;
	private final int color; // ARGB
	public DHBlockData(BlockState blockState) {
		this.blockState = blockState;
		this.color = 0;
	}
	public DHBlockData(BlockState blockState, int color) {
		this.blockState = blockState;
		this.color = color;
	}
	public BlockState getBlockState() { return blockState; }
	public int getColor() { return color; }
}