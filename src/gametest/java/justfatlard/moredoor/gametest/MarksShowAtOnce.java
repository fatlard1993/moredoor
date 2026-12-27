package justfatlard.moredoor.gametest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import justfatlard.pandorical.api.BlockMarkApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/** Doors cut loose, joined again and set to slide, and gates hung from one post, look it at once, with nothing beside them changed. */
public final class MarksShowAtOnce implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			Pictures.stage(context, server, 6000);
			BlockPos at = server.computeOnServer(s -> connection.getServerPlayer().blockPosition()).above(8);
			int x = at.getX(), y = at.getY(), z = at.getZ();
			server.runCommand("fill %d %d %d %d %d %d minecraft:stone".formatted(x - 2, y - 1, z - 2, x + 3, y - 1, z + 2));
			for (int again = 0; again < 2; again++) for (int i = 0; i < 2; i++) for (String half : new String[] {"lower", "upper"}) {
				server.runCommand("setblock %d %d %d minecraft:oak_door[facing=south,half=%s,hinge=left,open=false]".formatted(x + i, y + (half.equals("upper") ? 1 : 0), z, half));
			}
			Pictures.look(server, new Vec3(x + 1, y + 1 - 1.62, z + 3.5), new Vec3(x + 1, y + 1, z));
			List<String> stale = new ArrayList<>();
			BufferedImage before = seen(context, connection, "joined");
			before = step(context, server, connection, at, 2, "detached", BlockMarkApi.DOOR_DETACHED, true, before, stale);
			before = step(context, server, connection, at, 2, "joined again", BlockMarkApi.DOOR_DETACHED, false, before, stale);
			before = step(context, server, connection, at, 2, "sliding", BlockMarkApi.DOOR_SLIDING, true, before, stale);
			step(context, server, connection, at, 2, "swinging again", BlockMarkApi.DOOR_SLIDING, false, before, stale);
			server.runCommand("fill %d %d %d %d %d %d minecraft:air".formatted(x, y, z, x + 1, y + 1, z));
			server.runCommand("setblock %d %d %d minecraft:oak_fence_gate[facing=south,open=true]".formatted(x, y, z));
			before = seen(context, connection, "gate");
			before = step(context, server, connection, at, 1, "a gate hung from its left post", BlockMarkApi.GATE_HINGE_LEFT, true, before, stale);
			step(context, server, connection, at, 1, "a gate of two leaves again", BlockMarkApi.GATE_HINGE_LEFT, false, before, stale);
			if (!stale.isEmpty()) throw new AssertionError("doors and gates look as they did until something beside them changes, when " + stale);
			System.out.println("[moredoor test] PASSED MarksShowAtOnce");
		}
	}

	/** Marks blocks from {@code at} east, or takes the mark off, and leaves in {@code stale} what only showed once drawn again. */
	private static BufferedImage step(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, BlockPos at, int wide,
			String step, String mark, boolean on, BufferedImage before, List<String> stale) {
		server.runOnServer(s -> {
			for (int i = 0; i < wide; i++) {
				if (on) PandoricalApi.blockMarks().mark(s.overworld(), at.east(i), mark);
				else PandoricalApi.blockMarks().unmark(s.overworld(), at.east(i), mark);
			}
		});
		BufferedImage told = seen(context, connection, step);
		context.runOnClient(client -> client.level.setSectionDirtyWithNeighbors(SectionPos.blockToSectionCoord(at.getX()), SectionPos.blockToSectionCoord(at.getY()), SectionPos.blockToSectionCoord(at.getZ())));
		BufferedImage redrawn = seen(context, connection, step + " redrawn");
		System.out.println("MARKS %s: %d pixels changed at once, %d more once drawn again".formatted(step, apart(before, told), apart(told, redrawn)));
		if (apart(before, redrawn) < 200) throw new AssertionError(step + " looks as it did, so nothing here is measured");
		if (apart(told, redrawn) >= 200) stale.add(step);
		return redrawn;
	}

	private static BufferedImage seen(ClientGameTestContext context, TestServerConnection connection, String name) {
		context.waitTicks(25);
		try {
			return javax.imageio.ImageIO.read(Pictures.frame(context, connection, "marks-" + name.replace(' ', '-')).toFile());
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	/** How many pixels of the middle of the picture, where the doors are, are plainly another colour. */
	private static int apart(BufferedImage a, BufferedImage b) {
		int w = a.getWidth(), h = a.getHeight(), count = 0;
		for (int x = w / 4; x < w * 3 / 4; x++) for (int y = h / 8; y < h * 7 / 8; y++) {
			int p = a.getRGB(x, y), q = b.getRGB(x, y), by = 0;
			for (int shift = 0; shift <= 16; shift += 8) by += Math.abs((p >> shift & 0xFF) - (q >> shift & 0xFF));
			if (by > 24) count++;
		}
		return count;
	}
}
