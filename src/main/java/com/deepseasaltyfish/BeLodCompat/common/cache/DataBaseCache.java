package com.deepseasaltyfish.BeLodCompat.common.cache;

import com.deepseasaltyfish.BeLodCompat.config.ModConfigs;
import com.deepseasaltyfish.BeLodCompat.util.DatabaseManager;
import com.deepseasaltyfish.BeLodCompat.util.DebugLogger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;

public class DataBaseCache {
    private static final DebugLogger LOGGER = DebugLogger.getLogger(DataBaseCache.class);
    private static final String TABLE_DICT = "block_state_dict";
    private static final String COL_X = "x";
    private static final String COL_Y = "y";
    private static final String COL_Z = "z";
    private static final String COL_CHUNK_X = "chunk_x";
    private static final String COL_CHUNK_Z = "chunk_z";
    private static final String COL_STATE_ID = "state_id";
    private static final String COL_COLOR = "color";
    private static final String COL_VERSION = "version";
	private static final String MOD_ID = "mod_id";
    public static final int CURRENT_VERSION = 2;

    // Table creation records per database file (to avoid repeated CREATE TABLE)
    private static final ConcurrentHashMap<Path, ConcurrentSkipListSet<String>> createdTablesMap = new ConcurrentHashMap<>();
    // State ID cache per database file
    private static final ConcurrentHashMap<Path, ConcurrentHashMap<String, Integer>> stateIdCacheMap = new ConcurrentHashMap<>();

    private static ConcurrentSkipListSet<String> getCreatedTables(Path dbFile) {
        return createdTablesMap.computeIfAbsent(dbFile, k -> new ConcurrentSkipListSet<>());
    }

    private static ConcurrentHashMap<String, Integer> getStateIdCache(Path dbFile) {
        return stateIdCacheMap.computeIfAbsent(dbFile, k -> new ConcurrentHashMap<>());
    }

	private static String sanitizeNegativeInt(int num) {
		String prefix = "";
		if (num < 0) {
			prefix = "n";
		}
		return prefix + Integer.toString(Math.abs(num));
	}

	private static String generateTable(int regionX, int regionZ) {
		return "r_" + sanitizeNegativeInt(regionX) + "_" + sanitizeNegativeInt(regionZ) + "_block_data";
	}

	private static String getTableName(ChunkPos chunkPos) {
		int regionX = chunkPos.x >> 5;
		int regionZ = chunkPos.z >> 5;
		return generateTable(regionX, regionZ);
	}

	private static String getTableName(BlockPos pos) {
		int regionX = pos.getX() >> 9;
		int regionZ = pos.getZ() >> 9;
		return generateTable(regionX, regionZ);
	}

    /**
     * Ensures that the block_data table for the given mod exists in the specified database.
     * If the table does not exist, it is created.
     *
     * @param dbFile the database file path
     * @param tableName the table name
     */
    private static void ensureTableExists(Path dbFile, String tableName) {
        if (!DatabaseManager.isReady(dbFile)) return;
        ConcurrentSkipListSet<String> created = getCreatedTables(dbFile);
        if (created.contains(tableName)) return;

        String checkSQL = "SELECT name FROM sqlite_master WHERE type='table' AND name=?";
        boolean[] exists = {false};
        DatabaseManager.executeQuery(dbFile, checkSQL, rs -> {
            try { if (rs.next()) exists[0] = true; } catch (SQLException e) {}
        }, tableName);
        if (exists[0]) {
            created.add(tableName);
            return;
        }

        String sql = "CREATE TABLE IF NOT EXISTS " + tableName + " (" +
                COL_X + " INT NOT NULL, " +
                COL_Y + " INT NOT NULL, " +
                COL_Z + " INT NOT NULL, " +
                COL_CHUNK_X + " INT NOT NULL, " +
                COL_CHUNK_Z + " INT NOT NULL, " +
                COL_STATE_ID + " INT NOT NULL, " +
                COL_COLOR + " INT NOT NULL, " +
                COL_VERSION + " INT DEFAULT " + CURRENT_VERSION + ", " +
                "PRIMARY KEY (" + COL_X + ", " + COL_Y + ", " + COL_Z + "))";
        DatabaseManager.executeUpdate(dbFile, sql);
        String idxChunk = "CREATE INDEX IF NOT EXISTS idx_" + tableName + "_chunk ON " + tableName + " (" + COL_CHUNK_X + ", " + COL_CHUNK_Z + ")";
        DatabaseManager.executeUpdate(dbFile, idxChunk);

        exists[0] = false;
        DatabaseManager.executeQuery(dbFile, checkSQL, rs -> {
            try { if (rs.next()) exists[0] = true; } catch (SQLException e) {}
        }, tableName);
        if (exists[0]) {
            created.add(tableName);
            LOGGER.debug("Table {} created for {}", tableName, dbFile);
        } else {
            LOGGER.error("Failed to create table {} for {}", tableName, dbFile);
        }
    }

    /**
     * Initializes the global state dictionary table for the given database file.
     *
     * @param dbFile the database file path
     */
    public static void initTable(Path dbFile) {
        if (!DatabaseManager.isReady(dbFile)) return;
        String dictSQL = "CREATE TABLE IF NOT EXISTS " + TABLE_DICT + " (id INTEGER PRIMARY KEY, state TEXT UNIQUE NOT NULL)";
        DatabaseManager.executeUpdate(dbFile, dictSQL);
        LOGGER.info("Table {} initialized for {}", TABLE_DICT, dbFile);
    }

    private static int getOrCreateStateId(Path dbFile, String blockStateStr) {
        if (blockStateStr == null) return 0;
        ConcurrentHashMap<String, Integer> cache = getStateIdCache(dbFile);
        Integer cached = cache.get(blockStateStr);
        if (cached != null) return cached;

        String selectSQL = "SELECT id FROM " + TABLE_DICT + " WHERE state = ?";
        int[] id = {-1};
        DatabaseManager.executeQuery(dbFile, selectSQL, rs -> {
            try { if (rs.next()) id[0] = rs.getInt("id"); } catch (SQLException e) {}
        }, blockStateStr);
        if (id[0] != -1) {
            cache.put(blockStateStr, id[0]);
            return id[0];
        }

        DatabaseManager.executeUpdate(dbFile, "INSERT OR IGNORE INTO " + TABLE_DICT + " (state) VALUES (?)", blockStateStr);
        DatabaseManager.executeQuery(dbFile, selectSQL, rs -> {
            try { if (rs.next()) id[0] = rs.getInt("id"); } catch (SQLException e) {}
        }, blockStateStr);
        if (id[0] != -1) {
            cache.put(blockStateStr, id[0]);
            return id[0];
        }
        LOGGER.error("Failed to get or create state id for {} in {}", blockStateStr, dbFile);
        return 0;
    }

    /**
     * Stores block data for a specific mod asynchronously or synchronously based on configuration.
     *
     * @param dbFile        the database file path
     * @param pos           the block position
     * @param blockStateStr the block state string
     * @param color         the color (ARGB)
     * @param version       the data version
     */
    public static void putBlockData(Path dbFile, String modId, BlockPos pos, String blockStateStr, int color, int version) {
        if (!DatabaseManager.isReady(dbFile)) return;
		String tableName = getTableName(pos);
		ensureTableExists(dbFile, tableName);
        int stateId = getOrCreateStateId(dbFile, blockStateStr);
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        String sql = "INSERT OR REPLACE INTO " + tableName + " (" +
                COL_X + ", " + COL_Y + ", " + COL_Z + ", " +
                COL_CHUNK_X + ", " + COL_CHUNK_Z + ", " +
                COL_STATE_ID + ", " + COL_COLOR + ", " + COL_VERSION +
                ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        if (ModConfigs.useAsyncDbWrite) {
            DatabaseManager.executeUpdateAsync(dbFile, sql, pos.getX(), pos.getY(), pos.getZ(), chunkX, chunkZ, stateId, color, version);
        } else {
            DatabaseManager.executeUpdate(dbFile, sql, pos.getX(), pos.getY(), pos.getZ(), chunkX, chunkZ, stateId, color, version);
        }
        LOGGER.debug("putBlockData: mod={}, pos={}, color=0x{}", modId, pos, Integer.toHexString(color));
    }

    /**
     * Loads all block data for a given chunk and mod into the provided map.
     *
     * @param dbFile    the database file path
     * @param chunkPos  the chunk position
     * @param targetMap the map to populate (must accept BlockPos as key and BlockDataEntry as value)
     */
    public static void loadChunk(Path dbFile, ChunkPos chunkPos, Map<BlockPos, ? super BlockDataEntry> targetMap) {
        if (!DatabaseManager.isReady(dbFile)) return;
		String tableName = getTableName(chunkPos);
		ensureTableExists(dbFile, tableName);
        String sql = "SELECT d." + COL_X + ", d." + COL_Y + ", d." + COL_Z + ", s.state, d." + COL_COLOR + ", d." + COL_VERSION +
                " FROM " + tableName + " d JOIN " + TABLE_DICT + " s ON d." + COL_STATE_ID + " = s.id " +
                "WHERE d." + COL_CHUNK_X + " = ? AND d." + COL_CHUNK_Z + " = ?";
        DatabaseManager.executeQuery(dbFile, sql, (rs) -> {
            try {
                while (rs.next()) {
                    int x = rs.getInt(COL_X);
                    int y = rs.getInt(COL_Y);
                    int z = rs.getInt(COL_Z);
                    String blockStateStr = rs.getString("state");
                    int color = rs.getInt(COL_COLOR);
                    int version = rs.getInt(COL_VERSION);
                    targetMap.put(new BlockPos(x, y, z), new BlockDataEntry(blockStateStr, color, version));
                }
            } catch (SQLException e) {
                LOGGER.error("Error processing result set", e);
            }
        }, chunkPos.x, chunkPos.z);
    }

    /**
     * Retrieves the color of a block from the database.
     *
     * @param dbFile the database file path
     * @param pos    the block position
     * @return the color (ARGB), or null if not found
     */
    public static Integer getColor(Path dbFile, BlockPos pos) {
        if (!DatabaseManager.isReady(dbFile)) return null;
		String tableName = getTableName(pos);
		ensureTableExists(dbFile, tableName);
        String sql = "SELECT " + COL_COLOR + " FROM " + tableName + " WHERE " +
                COL_X + " = ? AND " + COL_Y + " = ? AND " + COL_Z + " = ?";
        final int[] result = {-1};
        DatabaseManager.executeQuery(dbFile, sql, (rs) -> {
            try { if (rs.next()) result[0] = rs.getInt(COL_COLOR); } catch (SQLException e) {}
        }, pos.getX(), pos.getY(), pos.getZ());
        return result[0] == -1 ? null : result[0];
    }

    /**
     * Removes block data for a specific position from the database.
     *
     * @param dbFile the database file path
     * @param pos    the block position
     */
    public static void removeBlockData(Path dbFile, BlockPos pos) {
        if (!DatabaseManager.isReady(dbFile)) return;
		String tableName = getTableName(pos);
        ensureTableExists(dbFile, tableName);
        String sql = "DELETE FROM " + tableName + " WHERE " + COL_X + " = ? AND " + COL_Y + " = ? AND " + COL_Z + " = ?";
        DatabaseManager.executeUpdate(dbFile, sql, pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * Removes all block data for a whole chunk from the database.
     *
     * @param dbFile    the database file path
     * @param chunkPos  the chunk position
     */
    public static void removeChunk(Path dbFile, ChunkPos chunkPos) {
        if (!DatabaseManager.isReady(dbFile)) return;
		String tableName = getTableName(chunkPos);
        ensureTableExists(dbFile, tableName);
        String sql = "DELETE FROM " + tableName + " WHERE " + COL_CHUNK_X + " = ? AND " + COL_CHUNK_Z + " = ?";
        DatabaseManager.executeUpdate(dbFile, sql, chunkPos.x, chunkPos.z);
    }

    /**
     * Performs a VACUUM operation on the database to reclaim unused space.
     * Use with caution.
     *
     * @param dbFile the database file path
     */
    public static void vacuum(Path dbFile) {
        if (!DatabaseManager.isReady(dbFile)) return;
        DatabaseManager.executeUpdate(dbFile, "VACUUM");
        LOGGER.info("Database vacuumed for {}", dbFile);
    }

    /**
     * Simple data container for a block database entry.
     */
    public static class BlockDataEntry {
        public final String blockStateStr;
        public final int color;
        public final int version;

        public BlockDataEntry(String blockStateStr, int color, int version) {
            this.blockStateStr = blockStateStr;
            this.color = color;
            this.version = version;
        }
    }
}