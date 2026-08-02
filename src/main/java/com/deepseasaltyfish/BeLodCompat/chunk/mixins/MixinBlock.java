package com.deepseasaltyfish.BeLodCompat.chunk.mixins;

import com.deepseasaltyfish.BeLodCompat.chunk.ChunkEventHandler;
import com.deepseasaltyfish.BeLodCompat.util.BlockDataUtil;
import com.ldtteam.domumornamentum.entity.block.MateriallyTexturedBlockEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;


@Mixin(Block.class)
public class MixinBlock {
	@WrapMethod(method = "setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V")
	private void onBlockPlace(Level level, BlockPos pos, BlockState state,
		LivingEntity placer, ItemStack stack, Operation<Void> original) {
		original.call(
			level,
			pos,
			state,
			placer,
			stack
		             );

		final BlockEntity tileEntity = level.getBlockEntity(pos);

		if (tileEntity instanceof MateriallyTexturedBlockEntity blockEntity) {
			CompoundTag tag =
				blockEntity.saveWithFullMetadata(level.registryAccess());
			String dimName = level.dimension()
				.location()
				.toString();
			if (BlockDataUtil.calcAndStoreOverridesFromTag(
				tag,
				pos,
				dimName
			                                              ))
			{
				ChunkEventHandler.fireDhChunkUpdate(
					level.getChunk(pos),
					level,
					dimName
				                                   );
			}
		}
	}
}
