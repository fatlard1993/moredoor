package justfatlard.moredoor.gametest;

import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;

/**
 * Pictures of mega doors and trapdoors, to set one way of drawing them beside another: banks of
 * like doors two and three wide, one and two doors high, shut and open, and trapdoors laid three
 * by three, flat and stood open against a wall. With {@code -Ppictures} only, into
 * {@code build/run/clientGameTest/screenshots/} and nowhere else: the readme's pictures are Showcase's.
 */
public final class MegaLook implements FabricClientGameTest {
	private static final long SEED = 20261021L;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);

			BlockPos base = server.computeOnServer(s -> Pictures.ground(s.overworld(), 0, 0)).above();
			int x0 = base.getX() - 9, y = base.getY(), z = base.getZ();
			server.runCommand("fill %d %d %d %d %d %d minecraft:smooth_stone".formatted(x0 - 2, y - 1, z - 2, x0 + 20, y - 1, z + 12));
			server.runCommand("fill %d %d %d %d %d %d minecraft:air".formatted(x0 - 2, y, z - 2, x0 + 20, y + 8, z + 12));
			server.runCommand("fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x0 - 2, y, z, x0 + 20, y + 5, z));

			bank(server, x0, y, z, 2, 1, false);
			bank(server, x0 + 4, y, z, 3, 1, true);
			bank(server, x0 + 9, y, z, 2, 2, false);
			bank(server, x0 + 13, y, z, 3, 2, true);
			context.waitTicks(10);
			// Again, every one as asked: a door set beside others can come up swung by its bank.
			bank(server, x0, y, z, 2, 1, false);
			bank(server, x0 + 4, y, z, 3, 1, true);
			bank(server, x0 + 9, y, z, 2, 2, false);
			bank(server, x0 + 13, y, z, 3, 2, true);

			Pictures.look(server, new Vec3(x0 + 8.5, y + 0.5, z + 13), new Vec3(x0 + 8.5, y + 2, z));
			System.out.println("[moredoor test] picture " + take(context, connection, "mega-doors").toAbsolutePath());

			// Trapdoors: three by three flat on the floor, and three by three stood open on the wall.
			int tz = z + 5;
			server.runCommand("fill %d %d %d %d %d %d minecraft:oak_trapdoor[facing=south,half=bottom,open=false]"
				.formatted(x0 + 2, y, tz, x0 + 4, y, tz + 2));
			// Clear of the door banks, which end at x0 + 15.
			server.runCommand("fill %d %d %d %d %d %d minecraft:oak_trapdoor[facing=south,half=bottom,open=true]"
				.formatted(x0 + 17, y, z + 1, x0 + 19, y + 2, z + 1));
			Pictures.look(server, new Vec3(x0 + 10.5, y + 3, z + 12), new Vec3(x0 + 10.5, y + 0.5, z + 4));
			System.out.println("[moredoor test] picture " + take(context, connection, "mega-trapdoors").toAbsolutePath());
		}
	}

	/** Settled and taken, but left in the run folder: these are for looking over a change, not for the readme. */
	private static Path take(ClientGameTestContext context, TestServerConnection connection, String name) {
		Pictures.settle(context, connection);
		context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
		context.waitTick();
		return context.takeScreenshot(TestScreenshotOptions.of(name).withSize(Pictures.WIDTH, Pictures.HEIGHT).disableCounterPrefix());
	}

	/** A rectangle of oak doors {@code wide} across and {@code high} doors tall, all facing south. */
	private static void bank(TestServerContext server, int x, int y, int z, int wide, int high, boolean open) {
		for (int i = 0; i < wide; i++) {
			for (int j = 0; j < high; j++) {
				for (String half : new String[] {"lower", "upper"}) {
					int dy = j * 2 + (half.equals("upper") ? 1 : 0);
					server.runCommand("setblock %d %d %d minecraft:oak_door[facing=south,half=%s,hinge=left,open=%s]"
						.formatted(x + i, y + dy, z + 1, half, open));
				}
			}
		}
	}
}
