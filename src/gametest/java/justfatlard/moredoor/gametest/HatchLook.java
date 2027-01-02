package justfatlard.moredoor.gametest;

import justfatlard.moredoor.TrapMenu;
import justfatlard.moredoor.TrapSwings;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Pictures of hatches, to look over a change by: a low one, a high one and a pair of cellar doors
 * set in a floor, a sliding one on it and a sliding shutter, all shut, all open, and the sliding
 * ones on their way; then the menu of each kind. With {@code -Ppictures} only, and kept in the run
 * folder as {@link MegaLook}'s are.
 */
public final class HatchLook implements FabricClientGameTest {
	private static final long SEED = 20261021L;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);

			BlockPos base = server.computeOnServer(s -> Pictures.ground(s.overworld(), 0, 0)).above(4);
			int x = base.getX() - 11, y = base.getY(), z = base.getZ();
			fill(server, x - 2, y, z - 3, x + 27, y + 10, z + 14, "air");
			fill(server, x - 2, y - 5, z - 2, x + 27, y - 1, z + 9, "smooth_stone");
			fill(server, x - 2, y, z - 2, x + 27, y + 4, z - 2, "stone_bricks");

			BlockPos low = new BlockPos(x, y - 1, z + 2), high = low.east(5), cellar = low.east(10), sliding = new BlockPos(x + 16, y, z + 2);
			for (BlockPos pit : new BlockPos[] {low, high, cellar, sliding.below()}) {
				int deep = pit.equals(cellar) ? 3 : 2;
				fill(server, pit.getX(), pit.getY() - 3, pit.getZ(), pit.getX() + 2, pit.getY(), pit.getZ() + deep, "air");
			}
			hatch(server, low, 3, "facing=south,half=bottom");
			hatch(server, high, 3, "facing=south,half=top");
			hatch(server, cellar, 2, "facing=south,half=bottom");
			hatch(server, cellar.south(2), 2, "facing=north,half=bottom");
			hatch(server, sliding, 3, "facing=south,half=bottom");
			BlockPos shutter = new BlockPos(x + 16, y + 1, z - 1);
			fill(server, shutter.getX(), y + 1, z - 2, shutter.getX() + 2, y + 2, z - 2, "air");
			fill(server, shutter.getX(), y + 1, z - 1, shutter.getX() + 2, y + 2, z - 1, "oak_trapdoor[facing=south,half=bottom,open=true]");
			server.runOnServer(s -> {
				TrapSwings swings = TrapSwings.get(s.overworld());
				for (int i = 0; i < 3; i++) {
					for (int j = 0; j < 3; j++) swings.setSlide(sliding.offset(i, 0, j), Direction.EAST);
					for (int j = 0; j < 2; j++) swings.setSlide(shutter.offset(i, j, 0), Direction.EAST);
				}
			});
			Pictures.look(server, new Vec3(x + 11.5, y + 8, z + 15), new Vec3(x + 11.5, y, z + 2));
			Pictures.settle(context, connection);
			take(context, "hatches-shut");

			server.runCommand("gamemode creative @a");
			Pictures.settle(context, connection);
			use(server, connection, sliding, shutter);
			context.waitTicks(3);
			take(context, "hatches-on-their-way");
			use(server, connection, low, high, cellar);
			context.waitTicks(20);
			Pictures.settle(context, connection);
			take(context, "hatches-open");

			Pictures.look(server, new Vec3(x + 4, y + 3, z + 9), new Vec3(x + 4, y, z + 2));
			Pictures.settle(context, connection);
			take(context, "hatches-open-close-by");

			menu(context, server, connection, low.above(), "hatch-menu");
			menu(context, server, connection, sliding.east(3), "hatch-menu-sliding");
			menu(context, server, connection, shutter.east(3), "shutter-menu");
			server.runOnServer(s -> connection.getServerPlayer().closeContainer());
		}
	}

	private static void menu(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, BlockPos pos, String name) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			TrapMenu.open(connection.getServerPlayer(), pos, level.getBlockState(pos));
		});
		context.waitFor(client -> client.gui.screen() != null);
		context.waitTicks(10);
		take(context, name);
	}

	private static void use(TestServerContext server, TestServerConnection connection, BlockPos... each) {
		server.runOnServer(s -> {
			for (BlockPos pos : each) Hatches.use(connection.getServerPlayer(), pos);
		});
	}

	private static void hatch(TestServerContext server, BlockPos corner, int south, String hung) {
		fill(server, corner.getX(), corner.getY(), corner.getZ(), corner.getX() + 2, corner.getY(), corner.getZ() + south - 1,
			"oak_trapdoor[" + hung + ",open=false]");
	}

	private static void fill(TestServerContext server, int x, int y, int z, int x2, int y2, int z2, String block) {
		server.runCommand("fill %d %d %d %d %d %d minecraft:%s".formatted(x, y, z, x2, y2, z2, block));
	}

	private static void take(ClientGameTestContext context, String name) {
		System.out.println("[moredoor test] picture " + context.takeScreenshot(
			TestScreenshotOptions.of(name).withSize(Pictures.WIDTH, Pictures.HEIGHT).disableCounterPrefix()).toAbsolutePath());
	}
}
