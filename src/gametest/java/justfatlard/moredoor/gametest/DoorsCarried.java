package justfatlard.moredoor.gametest;

import justfatlard.moredoor.DoorCarry;
import justfatlard.moredoor.DoorGroup;
import justfatlard.moredoor.DoorLocks;
import justfatlard.moredoor.DoorSwings;
import justfatlard.moredoor.Swing;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** A door picked up and set down elsewhere keeps its lock and its hanging, shut or slid open, and leaves neither behind. */
public final class DoorsCarried implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				DoorLocks locks = DoorLocks.get(level);
				DoorSwings swings = DoorSwings.get(level);
				BlockPos a = session.player().blockPosition().south(6).above(10);
				BlockPos b = a.east();
				BlockPos landed = a.above(10);
				for (BlockPos foot : new BlockPos[] {a, b}) {
					place(level, foot);
					swings.setSetting(level, foot, Swing.SLIDE_LEFT);
				}
				locks.lock(session.player(), level, a, level.getBlockState(a));

				DoorGroup shut = DoorGroup.at(level, a);
				check(shut != null && shut.width == 2, "the two leaves are not one sliding door");
				// Slid open as the swing leaves it: the blocks a room along, the record on every square, the locks with their feet.
				var home = shut.feet();
				var away = shut.openFeet();
				for (int i = 0; i < home.size(); i++) {
					clear(level, home.get(i));
					place(level, away.get(i));
					locks.move(home.get(i), away.get(i));
				}
				swings.markOpen(shut.record(), shut.squares(true));

				for (int i = 0; i < away.size(); i++) {
					BlockPos foot = away.get(i);
					CompoundTag carried = DoorCarry.lift(level, foot);
					check(DoorCarry.lift(level, foot.above()) == null, "the upper half carried something of its own");
					clear(level, foot);
					check(carried != null, "nothing was lifted off the locked sliding leaf " + i);
					check(locks.lockAt(foot) == null && swings.openAt(foot) == null && swings.openAt(foot.above()) == null, "leaf " + i + " left a lock or an open door behind");
					check(swings.settingOf(home.get(i), Blocks.OAK_DOOR.defaultBlockState()) == Swing.LEFT, "leaf " + i + " left its slide behind where it stood shut");

					BlockPos at = landed.east(i);
					place(level, at);
					DoorCarry.lay(level, at, carried);
					check(locks.lockAt(at) != null && locks.lockAt(at).owner().equals(session.player().getUUID()), "leaf " + i + " landed without its lock");
					check(swings.settingOf(at, level.getBlockState(at)) == Swing.SLIDE_LEFT, "leaf " + i + " landed hung as " + swings.settingOf(at, level.getBlockState(at)));
				}
				DoorCarry.lay(level, landed, null);
				check(locks.lockAt(landed) == null && swings.settingOf(landed, level.getBlockState(landed)) == Swing.LEFT, "a door carrying nothing took what was kept for the spot");
			});
			System.out.println("[moredoor test] PASSED DoorsCarried");
		});
	}

	private static void place(ServerLevel level, BlockPos foot) {
		var door = Blocks.OAK_DOOR.defaultBlockState();
		level.setBlock(foot, door, Block.UPDATE_CLIENTS);
		level.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
	}

	private static void clear(ServerLevel level, BlockPos foot) {
		level.setBlock(foot.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		level.setBlock(foot, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
