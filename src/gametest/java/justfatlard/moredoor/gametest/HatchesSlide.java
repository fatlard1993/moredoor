package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.air;
import static justfatlard.moredoor.gametest.Hatches.check;
import static justfatlard.moredoor.gametest.Hatches.clear;
import static justfatlard.moredoor.gametest.Hatches.lay;
import static justfatlard.moredoor.gametest.Hatches.moved;
import static justfatlard.moredoor.gametest.Hatches.stands;
import static justfatlard.moredoor.gametest.Hatches.stone;
import static justfatlard.moredoor.gametest.Hatches.trapdoor;
import static justfatlard.moredoor.gametest.Hatches.use;
import static justfatlard.moredoor.gametest.Hatches.wall;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;
import justfatlard.moredoor.TrapMenu;
import justfatlard.moredoor.TrapSwings;
import justfatlard.pandorical.api.PandoricalApi;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A hatch told to slide goes along its own plane by its own size, the way its menu says as the
 * player sees it, and comes back the same way, or as soon as something stops it.
 */
public final class HatchesSlide implements FabricClientGameTest {
	private static final BlockState SOUTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);

	private BlockPos at;
	private Set<BlockPos> home;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.onServer(server -> menu(session.player()));
			for (Direction way : Direction.Plane.HORIZONTAL) {
				int far = way.getAxis() == Direction.Axis.X ? 2 : 3;
				session.onServer(server -> {
					sliding(session.player(), 2, 3, way);
					use(session.player(), at);
					stands(session.player().level(), at, moved(home, way, 1), false, "a hatch sliding " + way + ", just used");
				});
				session.waitTicks(20);
				session.onServer(server -> {
					stands(session.player().level(), at, moved(home, way, far), false, "a hatch slid " + way);
					use(session.player(), moved(home, way, far).iterator().next());
				});
				session.waitTicks(20);
				session.onServer(server -> stands(session.player().level(), at, home, false, "a hatch slid " + way + " and back"));
			}

			// Stopped part way: home again. Stopped before it starts: it stays.
			session.onServer(server -> {
				sliding(session.player(), 3, 2, Direction.EAST);
				stone(session.player().level(), at.offset(4, 0, 1));
				use(session.player(), at);
				stands(session.player().level(), at, moved(home, Direction.EAST, 1), false, "a hatch with a block further along its way, just used");
			});
			session.waitTicks(40);
			session.onServer(server -> {
				stands(session.player().level(), at, home, false, "a hatch that slid into a block");
				check(session.player().level().getBlockState(at.offset(4, 0, 1)).is(Blocks.STONE), "a hatch slid through a block");
				stone(session.player().level(), at.offset(3, 0, 0));
				use(session.player(), at);
				stands(session.player().level(), at, home, false, "a hatch with a block against it");
				// And one of its trapdoors broken while it is on its way goes, alone.
				air(session.player().level(), at.offset(3, 0, 0));
				air(session.player().level(), at.offset(4, 0, 1));
				use(session.player(), at);
				air(session.player().level(), at.east());
			});
			session.waitTicks(20);
			session.onServer(server -> {
				Set<BlockPos> left = new LinkedHashSet<>(home);
				left.remove(at);
				stands(session.player().level(), at, moved(left, Direction.EAST, 3), false, "a hatch with one broken out of it on its way");
			});

			// Two halves told to part do it on one click, and a shutter goes up its wall.
			session.onServer(server -> {
				sliding(session.player(), 2, 2, Direction.WEST);
				TrapSwings swings = TrapSwings.get(session.player().level());
				for (BlockPos each : lay(session.player().level(), at.east(2), 2, 2, SOUTH_LOW)) swings.setSlide(each, Direction.EAST);
				use(session.player(), at);
			});
			session.waitTicks(20);
			session.onServer(server -> {
				Set<BlockPos> apart = moved(home, Direction.WEST, 2);
				apart.addAll(moved(home, Direction.EAST, 4));
				stands(session.player().level(), at, apart, false, "two halves that slide apart, used once");
				use(session.player(), at.west());
			});
			session.waitTicks(20);
			session.onServer(server -> {
				Set<BlockPos> both = new LinkedHashSet<>(home);
				both.addAll(moved(home, Direction.EAST, 2));
				stands(session.player().level(), at, both, false, "two halves that slid apart, used again");

				ServerLevel level = session.player().level();
				at = clear(session.player());
				home = wall(at, 2, 3);
				for (BlockPos each : home) {
					level.setBlock(each, SOUTH_LOW.setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					TrapSwings.get(level).setSlide(each, Direction.UP);
				}
				use(session.player(), at);
			});
			session.waitTicks(20);
			session.onServer(server -> {
				stands(session.player().level(), at, moved(home, Direction.UP, 3), true, "a shutter that slides up its wall, used");
				use(session.player(), at.above(3));
			});
			session.waitTicks(20);
			session.onServer(server -> {
				stands(session.player().level(), at, home, true, "a shutter that slid up its wall, used again");
				joins(session.player());
			});
			System.out.println("[moredoor test] PASSED HatchesSlide");
		});
	}

	private void sliding(ServerPlayer player, int east, int south, Direction way) {
		at = clear(player);
		home = lay(player.level(), at, east, south, SOUTH_LOW);
		for (BlockPos each : home) TrapSwings.get(player.level()).setSlide(each, way);
	}

	/** A trapdoor set against a sliding hatch slides with it, and one set where it stood, after it is gone, does not. */
	private void joins(ServerPlayer player) {
		sliding(player, 2, 1, Direction.SOUTH);
		ServerLevel level = player.level();
		ItemStack held = new ItemStack(Items.OAK_TRAPDOOR, 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		player.setShiftKeyDown(true);
		player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
			new BlockHitResult(new Vec3(at.getX() + 2.0, at.getY() + 0.1, at.getZ() + 0.5), Direction.EAST, at.east(), false));
		player.setShiftKeyDown(false);
		check(level.getBlockState(at.east(2)).is(Blocks.OAK_TRAPDOOR), "no trapdoor was set beside the sliding hatch: the scene is wrong");
		check(TrapSwings.get(level).slideOf(at.east(2)) == Direction.SOUTH, "a trapdoor set beside a sliding hatch does not slide with it");
		air(level, at);
		check(TrapSwings.get(level).slideOf(at) == null, "a trapdoor broken out of a sliding hatch left its slide behind");
	}

	/** Every button, from every side, for a hatch in a floor and a shutter on a wall. */
	private void menu(ServerPlayer player) {
		ServerLevel level = player.level();
		TrapSwings swings = TrapSwings.get(level);
		for (Direction toward : Direction.Plane.HORIZONTAL) {
			at = clear(player);
			home = lay(level, at, 2, 2, SOUTH_LOW);
			player.setYRot(toward.toYRot());
			TrapMenu.open(player, at, level.getBlockState(at));
			String[] buttons = {"hatch_slide_far", "hatch_slide_near", "hatch_slide_left", "hatch_slide_right"};
			Direction[] ways = {toward, toward.getOpposite(), toward.getCounterClockWise(), toward.getClockWise()};
			for (int i = 0; i < 4; i++) {
				press(player, "chooseSlide", buttons[i]);
				for (BlockPos each : home) {
					check(swings.slideOf(each) == ways[i], "looking " + toward + ", " + buttons[i] + " slides " + swings.slideOf(each) + " and not " + ways[i]);
				}
			}
			press(player, "chooseSlide", buttons[3]);
			check(swings.slideOf(at) == null, "pressing the lit slide did not hang the hatch on its hinge again");
			press(player, "chooseSlide", buttons[0]);
			press(player, "chooseEdge", "hatch_far");
			check(swings.slideOf(at) == null, "choosing an edge left the hatch sliding");
			check(level.getBlockState(at).getValue(TrapDoorBlock.FACING) == toward.getOpposite(), "looking " + toward + ", the far edge hangs it facing " + level.getBlockState(at).getValue(TrapDoorBlock.FACING));
		}
		// Chosen with the hatch standing open: it comes home first.
		use(player, at);
		BlockPos up = at;
		for (BlockPos each : Hatches.standing(level, at)) if (each.getY() > at.getY()) up = each;
		check(!up.equals(at), "the hatch did not open: the scene is wrong");
		TrapMenu.open(player, up, level.getBlockState(up));
		press(player, "chooseSlide", "hatch_slide_left");
		stands(level, at, home, false, "a hatch told to slide while it stood open");
		check(home.stream().allMatch(each -> swings.slideOf(each) != null), "a hatch told to slide while it stood open does not slide");

		at = clear(player);
		home = wall(at, 2, 2);
		for (BlockPos each : home) level.setBlock(each, SOUTH_LOW.setValue(TrapDoorBlock.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		TrapMenu.open(player, at, level.getBlockState(at));
		press(player, "chooseSlide", "hatch_slide_far");
		stands(level, at, home, true, "a shutter told to slide");
		for (BlockPos each : home) check(swings.slideOf(each) == Direction.UP, "a shutter told to go up slides " + swings.slideOf(each));
		PandoricalApi.screens().close(player, TrapMenu.TYPE);
	}

	private static void press(ServerPlayer player, String handler, String button) {
		try {
			Method press = TrapMenu.class.getDeclaredMethod(handler, ServerPlayer.class, String.class);
			press.setAccessible(true);
			press.invoke(null, player, button);
		} catch (InvocationTargetException e) {
			throw new AssertionError(button + " threw", e.getCause());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
