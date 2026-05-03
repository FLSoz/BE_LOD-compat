package com.deepseasaltyfish.BeLodCompat.common;

import com.deepseasaltyfish.BeLodCompat.common.cache.BlockDataCache;
import com.deepseasaltyfish.BeLodCompat.util.BlockDataUtil;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockColorOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import net.minecraft.core.BlockPos;

public class BlockColorReplacer extends DhApiBlockColorOverrideEvent {
    private static final DebugLogger LOGGER = DebugLogger.getLogger(BlockColorReplacer.class);
    @Override
    public void blockStateWrapperCreated(DhApiEventParam<EventParam> eventParam) {
        EventParam param = eventParam.value;

        int x = param.getBlockPosX();
        int y = param.getBlockPosY();
        int z = param.getBlockPosZ();
        BlockPos pos = new BlockPos(x, y, z);

        String dimName = param.getLevelWrapper().getDimensionName();
        int cachedColor = BlockDataCache.getColorAt(pos, dimName);

        if (cachedColor != 0 && cachedColor != 0xFFFFFFFF) {
			int originalColor = param.getColorAsInt();
            int blended = BlockDataUtil.multiplyArgb(originalColor, cachedColor);

            LOGGER.debug("origin: #{}, cached: #{}, blended: #{} at {}",
                    String.format("%08X", BlockDataUtil.argbToRgba(originalColor)),
                    String.format("%08X", BlockDataUtil.argbToRgba(cachedColor)),
                    String.format("%08X", BlockDataUtil.argbToRgba(blended)),
                    pos
            );

            int alpha = (cachedColor >> 24) & 0xFF;
            int red   = (cachedColor >> 16) & 0xFF;
            int green = (cachedColor >> 8) & 0xFF;
            int blue  = cachedColor & 0xFF;
            param.setColor(alpha, red, green, blue);
        }
    }
}