package com.deepseasaltyfish.BeLodCompat.util;

import com.deepseasaltyfish.BeLodCompat.BeLodCompat;
import com.deepseasaltyfish.BeLodCompat.chunk.ChunkEventHandler;
import com.deepseasaltyfish.BeLodCompat.common.cache.BlockDataCache;
import com.deepseasaltyfish.BeLodCompat.config.ModConfigs;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Path;

@EventBusSubscriber(modid = BeLodCompat.MODID)
public class ModCommands {

	@SubscribeEvent
	public static void onRegisterCommands(RegisterCommandsEvent event) {
		CommandDispatcher<CommandSourceStack> dispatcher =
			event.getDispatcher();
		dispatcher.register(
			Commands.literal("belodcompat")
				.then(
					Commands.literal("refresh")
						.executes(ModCommands::refreshChunk)
				     )
				.then(
					Commands.literal("dump")
						.then(
							Commands.argument(
									"dimension",
									StringArgumentType.string()
							                 )
								.executes(ctx -> dumpCache(
									ctx,
									StringArgumentType.getString(
										ctx,
										"dimension"
									                            )
								                          ))
						     )
						.executes(ctx -> dumpCache(
							ctx,
							getDimension(ctx)
						                          ))
				     )
				.then(
					Commands.literal("showConfig")
						.executes(ModCommands::showConfig)
				     )
				.then(
					Commands.literal("getLtColor")
						.then(
							Commands.argument(
									"x",
									IntegerArgumentType.integer()
							                 )
								.then(
									Commands.argument(
											"y",
											IntegerArgumentType.integer()
									                 )
										.then(
											Commands.argument(
													"z",
													IntegerArgumentType.integer()
											                 )
												.then(
													Commands.argument(
															"dimension",
															StringArgumentType.string()
													                 )
														.executes(ctx -> getLtColorAt(
															ctx,
															IntegerArgumentType.getInteger(
																ctx,
																"x"
															                              ),
															IntegerArgumentType.getInteger(
																ctx,
																"y"
															                              ),
															IntegerArgumentType.getInteger(
																ctx,
																"z"
															                              ),
															StringArgumentType.getString(
																ctx,
																"dimension"
															                            )
														                             ))
												     )
												.executes(ctx -> getLtColorAt(
													ctx,
													IntegerArgumentType.getInteger(
														ctx,
														"x"
													                              ),
													IntegerArgumentType.getInteger(
														ctx,
														"y"
													                              ),
													IntegerArgumentType.getInteger(
														ctx,
														"z"
													                              ),
													getDimension(ctx)
												                             ))
										     )
								     )
						     )
				     )
				.then(
					Commands.literal("getBlockState")
						.then(
							Commands.argument(
									"x",
									IntegerArgumentType.integer()
							                 )
								.then(
									Commands.argument(
											"y",
											IntegerArgumentType.integer()
									                 )
										.then(
											Commands.argument(
													"z",
													IntegerArgumentType.integer()
											                 )
												.then(
													Commands.argument(
															"dimension",
															StringArgumentType.string()
													                 )
														.executes(ctx -> getBlockState(
															ctx,
															IntegerArgumentType.getInteger(
																ctx,
																"x"
															                              ),
															IntegerArgumentType.getInteger(
																ctx,
																"y"
															                              ),
															IntegerArgumentType.getInteger(
																ctx,
																"z"
															                              ),
															StringArgumentType.getString(
																ctx,
																"dimension"
															                            )
														                              ))
												     )
												.executes(ctx -> getBlockState(
													ctx,
													IntegerArgumentType.getInteger(
														ctx,
														"x"
													                              ),
													IntegerArgumentType.getInteger(
														ctx,
														"y"
													                              ),
													IntegerArgumentType.getInteger(
														ctx,
														"z"
													                              ),
													getDimension(ctx)
												                              ))
										     )
								     )
						     )
				     )
		                   );
	}

	private static int refreshChunk(CommandContext<CommandSourceStack> ctx) {
		String dimName = getDimension(ctx);
		if (!isDimensionValid(dimName)) {
			ctx.getSource()
				.sendFailure(Component.literal("Dimension '" + dimName + "' " +
												   "is" +
												   " not loaded or does not " +
												   "exist."));
			return 0;
		}
		return 1;
	}

	private static String getDimension(CommandContext<CommandSourceStack> ctx) {
		try {
			Level level = ctx.getSource()
				.getLevel();
			if (level != null) {
				return level.dimension()
					.location()
					.toString();
			}
		} catch (Exception ignored) {
		}
		return "minecraft:overworld";
	}

	private static boolean isDimensionValid(String dimName) {
		Path dbFile = ChunkEventHandler.getDbFileForDimension(dimName);
		return dbFile != null;
	}

	private static int getLtColorAt(CommandContext<CommandSourceStack> ctx,
		int x, int y, int z, String dimName)
	{
		if (!isDimensionValid(dimName)) {
			ctx.getSource()
				.sendFailure(Component.literal("Dimension '" + dimName + "' " +
												   "is" +
												   " not loaded or does not " +
												   "exist."));
			return 0;
		}
		BlockPos pos = new BlockPos(
			x,
			y,
			z
		);
		int color = BlockDataCache.getColorAt(
			pos,
			dimName
		                                     );
		if (color == 0) {
			ctx.getSource()
				.sendSuccess(
					() -> Component.literal("No LT color cached at " + pos +
												" in dimension " + dimName),
					false
				            );
		} else {
			String hex = String.format(
				"%08X",
				BlockDataUtil.argbToRgba(color)
			                          );
			ctx.getSource()
				.sendSuccess(
					() -> Component.literal("LT color at " + pos + " in " +
												"dimension " + dimName + " =" +
												" " +
												"#" + hex),
					false
				            );
		}
		return 1;
	}

	private static int getBlockState(CommandContext<CommandSourceStack> ctx,
		int x, int y, int z, String dimName)
	{
		if (!isDimensionValid(dimName)) {
			ctx.getSource()
				.sendFailure(Component.literal("Dimension '" + dimName + "' " +
												   "is" +
												   " not loaded or does not " +
												   "exist."));
			return 0;
		}
		BlockPos pos = new BlockPos(
			x,
			y,
			z
		);
		BlockState state = BlockDataCache.getBlockStateAt(
			pos,
			dimName
		                                                 );
		if (state == null) {
			ctx.getSource()
				.sendSuccess(
					() -> Component.literal("No block state cached at " + pos + " in dimension " + dimName),
					false
				            );
		} else {
			ResourceLocation rl =
				BuiltInRegistries.BLOCK.getKey(state.getBlock());
			ctx.getSource()
				.sendSuccess(
					() -> Component.literal("Block state at " + pos + " in " +
												"dimension " + dimName + " = " + rl),
					false
				            );
		}
		return 1;
	}

	private static int dumpCache(CommandContext<CommandSourceStack> ctx,
		String dimName)
	{
		if (!isDimensionValid(dimName)) {
			ctx.getSource()
				.sendFailure(Component.literal("Dimension '" + dimName + "' " +
												   "is" +
												   " not loaded or does not " +
												   "exist."));
			return 0;
		}
		String dump = BlockDataCache.dumpAllEntries(dimName);
		ctx.getSource()
			.sendSuccess(
				() -> Component.literal(dump),
				false
			            );
		return 1;
	}

	private static int showConfig(CommandContext<CommandSourceStack> ctx) {
		StringBuilder sb = new StringBuilder();
		Field[] fields = ModConfigs.class.getDeclaredFields();
		for (Field field : fields) {
			if (Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers())) {
				field.setAccessible(true);
				String name = field.getName();
				Object value;
				try {
					if ("overrideIrRailBlockId".equals(name)) {
						value = ModConfigs.getValidatedOverrideId();
					} else {
						value = field.get(null);
					}
				} catch (IllegalAccessException e) {
					value = "<error>";
				}
				sb.append(name)
					.append(": ")
					.append(value)
					.append("\n");
			}
		}
		ctx.getSource()
			.sendSuccess(
				() -> Component.literal(sb.toString()),
				false
			            );
		return 1;
	}
}