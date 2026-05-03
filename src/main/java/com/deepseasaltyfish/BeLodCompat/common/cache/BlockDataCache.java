package com.deepseasaltyfish.BeLodCompat.common.cache;

import com.deepseasaltyfish.BeLodCompat.chunk.ChunkEventHandler;
import com.deepseasaltyfish.BeLodCompat.util.BlockDataUtil;
import com.deepseasaltyfish.BeLodCompat.util.DatabaseManager;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;

public class BlockDataCache {
    private static final String MOD_ID = "dh";
    private static final DebugLogger LOGGER = DebugLogger.getLogger(BlockDataCache.class);
    private static final long REMOVAL_DELAY_MS = 30_000;
    private static final ConcurrentHashMap<String, ChunkCache<DHBlockData>> cacheMap = new ConcurrentHashMap<>();
    private static ChunkCache<DHBlockData> getCache(String dimName) {
        if (dimName == null) return null;
        return cacheMap.computeIfAbsent(dimName, d -> new ChunkCache<>(REMOVAL_DELAY_MS));
    }

	/**
	 * Extract color from IR rail NBT and cache it.
	 *
	 * @param pos      block position
	 * @param state Minecraft BlockState
	 * @param color    override color. use default of 0 if none
	 */
	public static void cacheAndStore(BlockPos pos, BlockState state, int color, String dimName) {
		Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
		if (dbFile == null) {
			LOGGER.warn("cacheAndStore: No database for dimension: {}", dimName);
			return;
		}
		try {
			ChunkCache<DHBlockData> cache = getCache(dimName);
			if (cache == null) return;
			cache.put(pos, new DHBlockData(state, color), (old, fresh) ->
															  old.getBlockState().equals(fresh.getBlockState()) && old.getColor() == fresh.getColor());
			putToDb(pos, state, color, dimName);
		} catch (Exception e) {
			LOGGER.error("Failed to cache block at {}", pos, e);
		}
	}

    /**
	 * Extract color from IR rail NBT and cache it.
	 *
	 * @param pos      block position
	 * @param newState new blockstate
	 * @param color    override color. use default of 0 if none
	 */
	public static void putToDb(BlockPos pos, BlockState newState, int color, String dimName) {
		Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
		if (dbFile == null) {
			LOGGER.warn("LtPut: No database for dimension: {}", dimName);
			return;
		}
		DHBlockData newData = new DHBlockData(newState, color);
		ChunkCache<DHBlockData> cache = getCache(dimName);
		if (cache == null) return;
		boolean changed = cache.put(pos, newData, (old, fresh) ->
													  old.getBlockState().equals(fresh.getBlockState()) && old.getColor() == fresh.getColor());
		ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(newState.getBlock());
		if (changed && DatabaseManager.isReady(dbFile)) {
			if (color != 0xFFFFFFFF) {
				DataBaseCache.putBlockData(dbFile, MOD_ID, pos, blockId.toString(), color, DataBaseCache.CURRENT_VERSION);
			} else {
				DataBaseCache.removeBlockData(dbFile, pos);
			}
		}
	}

    /**
     * Retrieves the cached BlockState for the given position.
     * <p>
     * This method is called concurrently from DH's LOD Builder threads
     * ("DH-LOD Builder Thread[x]"). The implementation must be thread-safe.
     * The underlying cache uses ConcurrentHashMap, which is safe for concurrent reads.
     *
     * @param pos the block position
     * @return the cached BlockState, or null if not found
     */
	public static int getColorAt(BlockPos pos, String dimName) {
		if (pos == null) {
			LOGGER.error("LTBlockData getColorAt called with null pos");
			return 0;
		}
		ChunkCache<DHBlockData> cache = getCache(dimName);
		if (cache == null) return 0;
		DHBlockData data = cache.get(pos);
		if (data == null) {
			Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
			if (dbFile != null && DatabaseManager.isReady(dbFile)) {
				loadChunkFromDB(new ChunkPos(pos), dimName);
				data = cache.get(pos);
			}
		}
		return data != null ? data.getColor() : 0;
	}
    public static BlockState getBlockStateAt(BlockPos pos, String dimName) {
        if (pos == null) {
            LOGGER.error("DHBlockData getBlockStateAt called with null pos");
            return null;
        }
        ChunkCache<DHBlockData> cache = getCache(dimName);
        if (cache == null) {
            LOGGER.warn("No cache for dimension: {}", dimName);
            return null;
        }
        DHBlockData data = cache.get(pos);
		if (data == null) {
			Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
			if (dbFile != null && DatabaseManager.isReady(dbFile)) {
				loadChunkFromDB(new ChunkPos(pos), dimName);
				data = cache.get(pos);
			}
		}
        return data != null ? data.getBlockState() : null;
    }

    public static void removeChunkInMemory(ChunkPos chunkPos, String dimName) {
        ChunkCache<DHBlockData> cache = getCache(dimName);
        if (cache != null) {
            cache.removeChunkInMemory(chunkPos, (cp, removed) ->
                    LOGGER.debug("Delayed removal of chunk {} with {} entries for dimension {}", cp, removed.size(), dimName));
        }
    }
    public static void removeAt(BlockPos pos, String dimName) {
        ChunkCache<DHBlockData> cache = getCache(dimName);
        if (cache != null) cache.removeAt(pos);
        Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
        if (dbFile != null && DatabaseManager.isReady(dbFile)) {
            DataBaseCache.removeBlockData(dbFile, pos);
        }
    }
    public static void clearAll() {
        cacheMap.values().forEach(ChunkCache::clearAll);
        cacheMap.clear();
        LOGGER.debug("Cleared all IR memory caches for all dimensions");
    }
    public static void clearForDimension(String dimName) {
        ChunkCache<DHBlockData> cache = cacheMap.remove(dimName);
        if (cache != null) {
            cache.clearAll();
            LOGGER.debug("Cleared cache for dimension {}", dimName);
        }
    }
    public static boolean contains(BlockPos pos, String dimName) {
        ChunkCache<DHBlockData> cache = getCache(dimName);
        return cache != null && cache.contains(pos);
    }
    public static int getCacheSize(String dimName) {
        ChunkCache<DHBlockData> cache = getCache(dimName);
        return cache != null ? cache.getChunkCount() : 0;
    }

    //debug
    public static String dumpAllEntries(String dimName) {
        ChunkCache<DHBlockData> cache = getCache(dimName);
        if (cache == null) return "No cache available for dimension: " + dimName;
        return cache.dumpToString("BlockDataCache", data ->
                BuiltInRegistries.BLOCK.getKey(data.getBlockState().getBlock()).toString()
        );
    }

    //database
    private static void loadChunkFromDB(ChunkPos chunkPos, String dimName) {
        Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
        if (dbFile == null) return;
        ChunkCache<DHBlockData> cache = getCache(dimName);
        if (cache == null) return;
        cache.loadChunkFromDB(chunkPos, entry -> {
            BlockState state = BlockDataUtil.toDefaultBlockState(entry.blockStateStr, null, LOGGER, false);
            return new DHBlockData(state, entry.color);
        }, dbFile, LOGGER);
    }
}