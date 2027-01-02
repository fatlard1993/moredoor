package justfatlard.moredoor.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import justfatlard.moredoor.DoorGroup;
import justfatlard.moredoor.DoorSwings;
import justfatlard.moredoor.GateGroup;
import justfatlard.moredoor.GateSwing;
import justfatlard.moredoor.GateSwings;
import justfatlard.moredoor.Swing;
import justfatlard.moredoor.TrapBank;
import justfatlard.moredoor.TrapHatch;
import justfatlard.moredoor.TrapSwings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/** An open door, gate or hatch whose land is still on its way, or the land beside it, is no reason for the server to stop and make it. */
public final class DoorsWaitForNoLand implements FabricClientGameTest {
	private static int places;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;
		places = 0;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(s -> {
				ServerLevel level = s.overworld();
				door(level, false);
				door(level, true);
				gate(level, false);
				gate(level, true);
				hatch(level, false);
				hatch(level, true);
				hatchUsed(level);
			});
			context.waitTicks(10);
		}
		if (places != 7) throw new AssertionError("only " + places + " of 7 were tried");
		System.out.println("[moredoor test] PASSED DoorsWaitForNoLand");
	}

	private static void door(ServerLevel level, boolean edge) {
		BlockPos unmade = asked(level, edge);
		BlockPos at = edge ? unmade.west() : unmade;
		DoorSwings swings = DoorSwings.get(level);
		DoorSwings.OpenDoor open = new DoorSwings.OpenDoor("minecraft:oak_door", Direction.SOUTH, DoorHingeSide.LEFT, Swing.SLIDE_UP, at.asLong(), 1, 1);
		List<BlockPos> standing = DoorGroup.of(open).squares(true);
		swings.markOpen(open, standing);
		try {
			if (edge) {
				// Held open by a signal, so its home is asked whether one is still there: that reads the land beside it.
				BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.OPEN, true).setValue(DoorBlock.POWERED, true);
				put(level, standing.get(0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
				put(level, standing.get(1), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
			}
			ready(level, unmade);
			watch("justfatlard.moredoor.DoorSwing", level);
			check(level, unmade, edge ? "a door beside land on its way" : "a door");
		} finally {
			swings.clearOpen(open);
		}
	}

	private static void gate(ServerLevel level, boolean edge) {
		BlockPos unmade = asked(level, edge);
		BlockPos at = edge ? unmade.west() : unmade;
		GateSwings swings = GateSwings.get(level);
		GateSwings.OpenGate open = new GateSwings.OpenGate("minecraft:oak_fence_gate", Direction.SOUTH, at.asLong(), 1, 1, GateSwing.LEFT);
		// Put down without its mark, which is a block's and would be looked for on land that is not there.
		squares(swings).put(at.asLong(), open);
		try {
			if (edge) for (BlockPos square : GateGroup.of(open).squares(true)) put(level, square, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH).setValue(FenceGateBlock.OPEN, true).setValue(FenceGateBlock.POWERED, true));
			ready(level, unmade);
			watch("justfatlard.moredoor.GateMove", level);
			check(level, unmade, edge ? "a gate beside land on its way" : "a gate");
		} finally {
			squares(swings).remove(at.asLong());
		}
	}

	private static void hatch(ServerLevel level, boolean edge) {
		BlockPos unmade = asked(level, edge);
		BlockPos at = edge ? unmade.west() : unmade;
		TrapSwings swings = TrapSwings.get(level);
		TrapSwings.Standing open = new TrapSwings.Standing(
			new TrapHatch(Optional.of(Direction.NORTH), false, Direction.SOUTH, Half.BOTTOM, false, at, 1, 1), at.asLong(), 0);
		swings.stand(open, 1);
		try {
			if (edge) put(level, at.north(), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.POWERED, true));
			ready(level, unmade);
			watch("justfatlard.moredoor.TrapMove", level);
			check(level, unmade, edge ? "a hatch beside land on its way" : "a hatch");
		} finally {
			swings.stand(open, 0);
		}
	}

	/** Two trapdoors at the edge of the land, turned: whether there is more of their hatch past it nobody can say yet. */
	private static void hatchUsed(ServerLevel level) {
		BlockPos unmade = asked(level, true);
		BlockState trapdoor = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST);
		put(level, unmade.west(), trapdoor);
		put(level, unmade.west(2), trapdoor);
		ready(level, unmade);
		TrapBank.toggled(level, unmade.west(2), trapdoor, null);
		check(level, unmade, "a hatch used beside land on its way");
		for (BlockPos each : new BlockPos[] {unmade.west(), unmade.west(2)}) {
			if (!level.getBlockState(each).equals(trapdoor)) throw new AssertionError("a hatch moved beside land nobody can see: " + level.getBlockState(each));
		}
	}

	/** The first block, seen from the west, of land asked for and not made; at an edge, the land west of it is made. */
	private static BlockPos asked(ServerLevel level, boolean edge) {
		BlockPos at = new BlockPos(100_000 + 1600 * ++places, 120, 8);
		if (edge) level.getChunk(at.west());
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(at), 2);
		level.getChunkSource().tick(() -> false, false);
		if (!level.isLoaded(at)) throw new AssertionError("the land at " + at + " was not asked for, so this shows nothing");
		if (made(level, at)) throw new AssertionError("the land at " + at + " is made already, so this shows nothing");
		return at;
	}

	private static void put(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		if (!level.getBlockState(pos).equals(state)) throw new AssertionError("nothing stands at " + pos + ", so this shows nothing");
	}

	private static void ready(ServerLevel level, BlockPos unmade) {
		if (made(level, unmade)) throw new AssertionError("the land came before anything asked, so this shows nothing");
	}

	private static void check(ServerLevel level, BlockPos unmade, String who) {
		if (made(level, unmade)) throw new AssertionError(who + " stopped the server to make the land");
	}

	private static boolean made(ServerLevel level, BlockPos at) {
		return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
	}

	private static void watch(String mover, ServerLevel level) {
		try {
			Method watch = Class.forName(mover).getDeclaredMethod("watchSignals", ServerLevel.class);
			watch.setAccessible(true);
			watch.invoke(null, level);
		} catch (InvocationTargetException e) {
			throw new AssertionError(e.getCause());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@SuppressWarnings("unchecked")
	private static java.util.Map<Long, GateSwings.OpenGate> squares(GateSwings swings) {
		try {
			var field = GateSwings.class.getDeclaredField("squares");
			field.setAccessible(true);
			return (java.util.Map<Long, GateSwings.OpenGate>) field.get(swings);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
