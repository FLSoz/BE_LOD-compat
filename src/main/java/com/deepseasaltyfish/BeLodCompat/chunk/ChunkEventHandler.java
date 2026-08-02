package com.deepseasaltyfish.BeLodCompat.chunk;

import com.deepseasaltyfish.BeLodCompat.BeLodCompat;
import com.deepseasaltyfish.BeLodCompat.common.cache.BlockDataCache;
import com.deepseasaltyfish.BeLodCompat.common.cache.DataBaseCache;
import com.deepseasaltyfish.BeLodCompat.util.BlockDataUtil;
import com.deepseasaltyfish.BeLodCompat.util.DatabaseManager;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import com.deepseasaltyfish.BeLodCompat.util.WorldPathUtil;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiChunkModifiedEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = BeLodCompat.MODID)
public class ChunkEventHandler {

	private static final DebugLogger LOGGER =
		DebugLogger.getLogger(ChunkEventHandler.class);

	private static final Map<String, IDhApiLevelWrapper> LevelMap =
		new HashMap<>();

	public static void fireDhChunkUpdate(ChunkAccess chunk, Level level, String dimName) {
		ChunkPos pos = chunk.getPos();
		try {
			LOGGER.debug(
				"Noticed change in chunk {}, {}. Updating DH",
				pos.x,
				pos.z
			            );
			IDhApiLevelWrapper levelWrapper = LevelMap.computeIfAbsent(
				dimName,
				d -> DhApi.Delayed.worldProxy.getAllLoadedLevelsWithDimensionNameLike(d)
					.iterator()
					.next()
			                                                          );
			DhApi.Delayed.terrainRepo.overwriteChunkDataAsync(levelWrapper, new Object[]{chunk, level});
		} catch (Exception ex) {
			LOGGER.error(
				"Failed to fire DH LOD update event for chunk {}, {}",
				pos.x,
				pos.z,
				ex
			            );
		}
	}

	public static void updateChunkEntities(LevelChunk chunk,
		String eventName) {
		Level level = chunk.getLevel();
		String dimName = level.dimension()
			.location()
			.toString();
		Map<BlockPos, BlockEntity> blockEntities = chunk.getBlockEntities();
		boolean dirtyChunk = blockEntities.keySet()
			.stream()
			.anyMatch((pos) -> {
				BlockEntity be = blockEntities.get(pos);
				CompoundTag beTag =
					be.saveWithFullMetadata(level.registryAccess());
				LOGGER.debug(
					"{} tag: {} at pos: {}",
					eventName,
					beTag,
					pos
				            );
				return BlockDataUtil.calcAndStoreOverridesFromTag(
					beTag,
					pos,
					dimName
				                                                 );
			});

		if (dirtyChunk) {
			fireDhChunkUpdate(
				chunk,
				level,
				dimName
			                 );
		}
	}

	@SubscribeEvent
	public static void onChunkLoad(ChunkEvent.Load event) {
		if (!(event.getChunk() instanceof LevelChunk chunk))
			return;
		updateChunkEntities(
			chunk,
			"onChunkLoad"
		                   );
	}

	@SubscribeEvent
	public static void onChunkUnload(ChunkEvent.Unload event) {
		LevelChunk chunk = (LevelChunk) event.getChunk();
		Level level = chunk.getLevel();
		if (level.isClientSide())
			return;
		String dimName = level.dimension()
			.location()
			.toString();
		ChunkPos pos = chunk.getPos();
		BlockDataCache.removeChunkInMemory(
			pos,
			dimName
		                                  );
	}

	@SubscribeEvent
	@OnlyIn(Dist.CLIENT)
	public static void onClientDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
		BlockDataCache.clearAll();
		levelDbMap.values()
			.forEach(DatabaseManager::close);
		levelDbMap.clear();
		LOGGER.info("Disconnected, cleared all block data Cache and closed all" +
						" DB connections");
	}

	@SubscribeEvent
	public static void onWorldUnload(LevelEvent.Unload event) {
		Level level = (Level) event.getLevel();
		String dimName = level.dimension()
			.location()
			.toString();
		Path dbFile = levelDbMap.remove(dimName);
		if (dbFile != null) {
			DatabaseManager.close(dbFile);
			BlockDataCache.clearForDimension(dimName);
			LOGGER.info(
				"Closed database and cleared cache for dimension: {}",
				dimName
			           );
		} else {
			LOGGER.info(
				"No stored dbFile for dimension: {}",
				dimName
			           );
		}
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		levelDbMap.values()
			.forEach(DatabaseManager::close);
		levelDbMap.clear();
		LOGGER.info("Server stopped, closed all remaining DB connections");
	}

	private static Level pendingLevel = null;
	private static String pendingDimName = null;
	private static final ConcurrentHashMap<String, Path> levelDbMap =
		new ConcurrentHashMap<>();

	@SubscribeEvent
	public static void onLevelLoad(LevelEvent.Load event) {
		Level level = (Level) event.getLevel();
		if (!level.isClientSide() && level.getServer() == null)
			return;

		if (level.isClientSide() && Minecraft.getInstance()
			.getSingleplayerServer() == null)
		{
			pendingLevel = level;
			pendingDimName = level.dimension()
				.location()
				.getPath()
				.replace(
					'/',
					'_'
				        );
			LOGGER.debug("Database open delayed for multiplayer client");
			return;
		}

		Path dbFile = getDbFileForLevel(level);
		if (dbFile == null)
			return;

		openDatabase(
			level,
			dbFile
		            );
	}

	@SubscribeEvent
	@OnlyIn(Dist.CLIENT)
	public static void onClientLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
		String sanitizedIp;
		java.net.SocketAddress remoteAddr = event.getConnection()
			.getRemoteAddress();
		if (remoteAddr instanceof java.net.InetSocketAddress) {
			java.net.InetSocketAddress addr =
				(java.net.InetSocketAddress) remoteAddr;
			String host = addr.getHostString();
			int port = addr.getPort();
			String ip = host + "_" + port;
			sanitizedIp = ip.replace(
					':',
					'_'
			                        )
				.replace(
					'/',
					'_'
				        )
				.replace(
					'\\',
					'_'
				        );
		} else {
			sanitizedIp = "singleplayer_local";//will not be used truly
		}
		WorldPathUtil.setCachedServerIp(sanitizedIp);

		if (pendingLevel != null && pendingDimName != null) {
			Path dbFile = getDbFileForLevel(pendingLevel);
			if (dbFile != null) {
				openDatabase(
					pendingLevel,
					dbFile
				            );
				LOGGER.info("Database opened after login");
			}
			pendingLevel = null;
			pendingDimName = null;
		}
	}

	private static Path getDbFileForLevel(Level level) {
		Path worldRoot = WorldPathUtil.getWorldRootPath(level);
		String dimName = level.dimension()
			.location()
			.getPath()
			.replace(
				'/',
				'_'
			        );
		Path dbFile;
		boolean isMultiplayerClient = worldRoot.toString()
			.contains("belodcompat_servers");
		if (isMultiplayerClient) {
			dbFile = worldRoot.resolve(dimName + ".db");
		} else {
			Path dbRoot = worldRoot.resolve("belodcompat");
			dbFile = dbRoot.resolve(dimName + ".db");
			try {
				java.nio.file.Files.createDirectories(dbRoot);
			} catch (IOException e) {
				LOGGER.error(
					"Failed to create database directory",
					e
				            );
				return null;
			}
		}
		LOGGER.info(
			"getDbFileForLevel: level={}, worldRoot={}, dimName={}, result={}",
			level,
			worldRoot,
			dimName,
			dbFile
		           );
		return dbFile;
	}

	public static Path getDbFileForDimension(String dimName) {
		return levelDbMap.get(dimName);
	}

	private static void openDatabase(Level level, Path dbFile) {
		LOGGER.info(
			"openDatabase called with dbFile: {}",
			dbFile
		           );
		DatabaseManager.open(dbFile);
		DataBaseCache.initTable(dbFile);
		levelDbMap.put(
			level.dimension()
				.location()
				.toString(),
			dbFile
		              );
	}
}