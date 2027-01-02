package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.check;
import static justfatlard.moredoor.gametest.Hatches.clear;
import static justfatlard.moredoor.gametest.Hatches.lay;
import static justfatlard.moredoor.gametest.Hatches.stands;
import static justfatlard.moredoor.gametest.Hatches.trapdoor;
import static justfatlard.moredoor.gametest.Hatches.use;

import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Half;

/** Whoever has a shutting hatch come through their feet is stood on it, not left to fall through, and nobody is hurt by one. */
public final class HatchesSpareFolk implements FabricClientGameTest {
	private BlockPos at;
	private Set<BlockPos> home;
	private Pig pig;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			for (Half half : Half.values()) {
				double top = half == Half.TOP ? 1.0 : 3.0 / 16.0;
				session.onServer(server -> {
					ServerLevel level = session.player().level();
					at = clear(session.player());
					home = lay(level, at, 3, 3, trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, half));
					use(session.player(), at);
					pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
					// Left its wits, which is what it falls with, and kept from walking off.
					pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.0);
					pig.snapTo(at.getX() + 1.5, at.getY() + top - 0.12, at.getZ() + 2.0, 0, 0);
					level.addFreshEntity(pig);
					use(session.player(), at);
					stands(level, at, home, false, "a " + half + " hatch shut on a pig");
					check(Math.abs(pig.getY() - at.getY() - top) < 0.01, "a " + half + " hatch shut through a pig's feet left it "
						+ (pig.getY() - at.getY()) + " up its block and not on top at " + top);
				});
				session.waitTicks(40);
				session.onServer(server -> {
					check(pig.isAlive() && pig.getHealth() == pig.getMaxHealth(), "a " + half + " hatch hurt the pig it shut on");
					check(pig.getY() > at.getY() + top - 0.05, "the pig dropped through a " + half + " hatch that is shut, to " + (pig.getY() - at.getY()));
					pig.discard();
				});
			}
			System.out.println("[moredoor test] PASSED HatchesSpareFolk");
		});
	}
}
