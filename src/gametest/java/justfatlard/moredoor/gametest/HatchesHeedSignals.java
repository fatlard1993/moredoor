package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.air;
import static justfatlard.moredoor.gametest.Hatches.check;
import static justfatlard.moredoor.gametest.Hatches.clear;
import static justfatlard.moredoor.gametest.Hatches.lay;
import static justfatlard.moredoor.gametest.Hatches.moved;
import static justfatlard.moredoor.gametest.Hatches.signal;
import static justfatlard.moredoor.gametest.Hatches.stands;
import static justfatlard.moredoor.gametest.Hatches.stone;
import static justfatlard.moredoor.gametest.Hatches.trapdoor;
import static justfatlard.moredoor.gametest.Hatches.use;
import static justfatlard.moredoor.gametest.Hatches.wall;

import java.util.Set;
import justfatlard.moredoor.TrapSwings;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A signal at any square of a hatch opens all of it, and when it goes the hatch comes home, wherever it has gone. */
public final class HatchesHeedSignals implements FabricClientGameTest {
	private static final BlockState SOUTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);
	private static final BlockState IRON = trapdoor(Blocks.IRON_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);

	private BlockPos at;
	private BlockPos lever;
	private Set<BlockPos> home;
	private TrapSwings.Standing opened;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			// The far end, which swings furthest from it, in wood and in iron.
			for (BlockState kind : new BlockState[] {SOUTH_LOW, IRON}) {
				String what = kind == IRON ? "an iron hatch" : "a hatch";
				session.onServer(server -> {
					ServerLevel level = session.player().level();
					at = clear(session.player());
					home = lay(level, at, 2, 3, kind);
					if (kind == IRON) {
						use(session.player(), at);
						stands(level, at, home, false, "an iron hatch used by hand");
					}
					lever = at.offset(1, 0, 3);
					signal(level, lever);
					stands(level, at, wall(at, 2, 3), true, what + " with a signal at its far end");
					opened = TrapSwings.get(level).at(at);
				});
				session.waitTicks(5);
				session.onServer(server -> {
					stands(session.player().level(), at, wall(at, 2, 3), true, what + " a signal still holds");
					check(opened == TrapSwings.get(session.player().level()).at(at), what + " a signal still holds was shut and opened again");
					air(session.player().level(), lever);
				});
				session.waitTicks(5);
				session.onServer(server -> stands(session.player().level(), at, home, false, what + " whose signal is gone"));
			}

			// Kept from its hole when the signal goes, it waits, and goes home when it can.
			session.onServer(server -> {
				ServerLevel level = session.player().level();
				signal(level, lever);
				stone(level, at.south());
				air(level, lever);
			});
			session.waitTicks(10);
			session.onServer(server -> {
				stands(session.player().level(), at, wall(at, 2, 3), true, "a hatch whose hole was built into when its signal went");
				air(session.player().level(), at.south());
			});
			session.waitTicks(5);
			session.onServer(server -> {
				stands(session.player().level(), at, home, false, "a hatch whose hole is clear again after its signal went");

				// No room to swing: every square of it opens and shuts, not only the one by the lever.
				ServerLevel level = session.player().level();
				stone(level, at.above());
				signal(level, lever);
				stands(level, at, home, true, "a hatch with no room to swing and a signal");
				air(level, lever);
			});
			session.waitTicks(5);
			session.onServer(server -> {
				stands(session.player().level(), at, home, false, "a hatch with no room to swing whose signal is gone");

				ServerLevel level = session.player().level();
				at = clear(session.player());
				home = lay(level, at, 2, 2, SOUTH_LOW);
				for (BlockPos each : home) TrapSwings.get(level).setSlide(each, Direction.NORTH);
				lever = at.south(2);
				signal(level, lever);
			});
			session.waitTicks(15);
			session.onServer(server -> {
				stands(session.player().level(), at, moved(home, Direction.NORTH, 2), false, "a sliding hatch with a signal");
				air(session.player().level(), lever);
			});
			session.waitTicks(15);
			session.onServer(server -> {
				stands(session.player().level(), at, home, false, "a sliding hatch whose signal is gone");
				laidBySignal(session.player());
			});
			System.out.println("[moredoor test] PASSED HatchesHeedSignals");
		});
	}

	/** The last trapdoor of a hatch set beside a live signal: the game sets it down open, and the whole hatch opens. */
	private static void laidBySignal(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		lay(level, at, 2, 1, SOUTH_LOW);
		lay(level, at.south(), 1, 1, SOUTH_LOW);
		signal(level, at.offset(2, 0, 1));
		ItemStack held = new ItemStack(Items.OAK_TRAPDOOR);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		player.setShiftKeyDown(true);
		player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
			new BlockHitResult(new Vec3(at.getX() + 1.0, at.getY() + 0.1, at.getZ() + 1.5), Direction.EAST, at.south(), false));
		player.setShiftKeyDown(false);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		check(Hatches.standing(level, at).size() == 4, "no trapdoor was set beside the signal: the scene is wrong");
		stands(level, at, wall(at, 2, 2), true, "a hatch finished beside a live signal");
	}
}
