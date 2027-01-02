package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.check;
import static justfatlard.moredoor.gametest.Hatches.clear;
import static justfatlard.moredoor.gametest.Hatches.lay;
import static justfatlard.moredoor.gametest.Hatches.trapdoor;
import static justfatlard.moredoor.gametest.Hatches.use;

import justfatlard.moredoor.TrapSwings;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/** A hatch on its way when the server stops has arrived before the world is saved, and it and one left standing open still come home after. */
public final class HatchesOutliveStops implements FabricClientGameTest {
	private static final BlockState SOUTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);
	/** So long that the world is closed well before the hatch has gone its own length. */
	private static final int LONG = 32;

	private static BlockPos watched;
	private static String atTheStop;
	private static boolean listening;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!listening) {
			listening = true;
			// After the mod's own, which was registered before it.
			ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
				if (watched != null) atTheStop = row(server.overworld(), watched);
			});
		}
		atTheStop = null;
		TestWorldSave save;
		BlockPos at;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			save = world.getWorldSave();
			at = world.getServer().computeOnServer(s -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				ServerLevel level = player.level();
				BlockPos place = clear(player);
				for (BlockPos each : lay(level, place.west(LONG), LONG, 1, SOUTH_LOW)) TrapSwings.get(level).setSlide(each, Direction.EAST);
				lay(level, place.north(5), 2, 3, SOUTH_LOW);
				use(player, place.north(5));
				use(player, place.west());
				check(row(level, place).equals(LONG + " from " + (1 - LONG)), "the hatch did not set off: " + row(level, place));
				check(upright(level, place), "the leaf did not open: the scene is wrong");
				watched = place;
				return place;
			});
		} finally {
			watched = null;
		}
		check((LONG + " from 0").equals(atTheStop), "a hatch on its way when the server stopped was saved as " + atTheStop + " and not " + LONG + " from 0");
		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(s -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				ServerLevel level = player.level();
				check(row(level, at).equals(LONG + " from 0"), "after the stop the hatch is " + row(level, at));
				check(upright(level, at), "after the stop the leaf stands open no longer");
				use(player, at.north(5).above(2));
				use(player, at);
				check(!upright(level, at) && level.getBlockState(at.north(3)).is(Blocks.OAK_TRAPDOOR), "after the stop the leaf did not come home");
			});
			context.waitTicks(LONG * 3 + 20);
			world.getServer().runOnServer(s -> check(row(s.overworld(), at).equals(LONG + " from " + -LONG),
				"after the stop the hatch came home as " + row(s.overworld(), at)));
		}
		context.waitTicks(10);
		System.out.println("[moredoor test] PASSED HatchesOutliveStops");
	}

	/** How many trapdoors of the long row there are, and where along it the first stands. */
	private static String row(ServerLevel level, BlockPos at) {
		int count = 0, first = 0;
		for (int x = LONG; x >= -LONG; x--) {
			if (!level.getBlockState(at.east(x)).is(Blocks.OAK_TRAPDOOR)) continue;
			count++;
			first = x;
		}
		return count + " from " + first;
	}

	/** Whether the leaf stands three high at its hinge. */
	private static boolean upright(ServerLevel level, BlockPos at) {
		for (int y = 0; y < 3; y++) {
			BlockState there = level.getBlockState(at.north(5).above(y));
			if (!there.is(Blocks.OAK_TRAPDOOR) || !there.getValue(TrapDoorBlock.OPEN)) return false;
		}
		return true;
	}
}
