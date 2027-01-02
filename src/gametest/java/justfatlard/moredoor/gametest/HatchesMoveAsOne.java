package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.air;
import static justfatlard.moredoor.gametest.Hatches.check;
import static justfatlard.moredoor.gametest.Hatches.clear;
import static justfatlard.moredoor.gametest.Hatches.lay;
import static justfatlard.moredoor.gametest.Hatches.signal;
import static justfatlard.moredoor.gametest.Hatches.standing;
import static justfatlard.moredoor.gametest.Hatches.stands;
import static justfatlard.moredoor.gametest.Hatches.stone;
import static justfatlard.moredoor.gametest.Hatches.trapdoor;
import static justfatlard.moredoor.gametest.Hatches.use;
import static justfatlard.moredoor.gametest.Hatches.wall;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.WorkRightsApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Trapdoors laid together swing as one leaf, out to where it would really come to stand and back
 * again, and whatever happens to it on the way no trapdoor is made or lost.
 */
public final class HatchesMoveAsOne implements FabricClientGameTest {
	private static final BlockState SOUTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);
	private static final BlockState SOUTH_HIGH = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.TOP);
	private static final BlockState NORTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.NORTH, Half.BOTTOM);
	/** Squares held by somebody, as glue holds them, for the one case that asks. */
	private static final Set<BlockPos> HELD = new HashSet<>();
	private static boolean registered;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		HELD.clear();
		if (!registered) {
			registered = true;
			PandoricalApi.workRights().register(new WorkRightsApi.Rights() {
				@Override
				public boolean refusesBreaking(ServerLevel level, UUID owner, BlockPos pos, BlockState state) {
					return HELD.contains(pos);
				}
			});
		}
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				laidByHand(player);
				laidLongAgo(player);
				swings(player);
				oneDeep(player);
				cellarDoors(player);
				noRoom(player);
				builtInto(player);
				notOne(player);
				copper(player);
				water(player);
				held(player);
				gust(player);
				brokenAndBlownUp(player);
			});
			BlockPos[] place = new BlockPos[1];
			session.onServer(server -> place[0] = pushed(session.player()));
			session.waitTicks(20);
			session.onServer(server -> pushedThenShut(session.player(), place[0]));
			System.out.println("[moredoor test] PASSED HatchesMoveAsOne");
		});
	}

	/** Set against all four walls of a hole, aimed high and low, as somebody walking round it would. */
	private static void laidByHand(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		for (int x = -1; x <= 3; x++) for (int z = -1; z <= 3; z++) {
			if (x == -1 || z == -1 || x == 3 || z == 3) stone(level, at.offset(x, 0, z));
		}
		set(player, at.offset(0, 0, -1), Direction.SOUTH, 0.9, false);
		set(player, at.offset(1, 0, -1), Direction.SOUTH, 0.2, false);
		set(player, at.offset(3, 0, 0), Direction.WEST, 0.2, false);
		set(player, at.offset(3, 0, 1), Direction.WEST, 0.9, false);
		set(player, at.offset(2, 0, 3), Direction.NORTH, 0.2, false);
		set(player, at.offset(1, 0, 3), Direction.NORTH, 0.9, false);
		set(player, at.offset(-1, 0, 2), Direction.EAST, 0.2, false);
		set(player, at.offset(-1, 0, 1), Direction.EAST, 0.9, false);
		set(player, at.offset(0, 0, 1), Direction.EAST, 0.9, true);
		Set<BlockPos> home = square(at, 3, 3);
		stands(level, at, home, false, "nine laid by hand from every side");
		for (BlockPos each : home) {
			BlockState there = level.getBlockState(each);
			check(there.getValue(TrapDoorBlock.HALF) == Half.TOP && there.getValue(TrapDoorBlock.FACING) == Direction.SOUTH,
				"laid by hand from every side, one hangs its own way: " + there);
		}
		// Any of them, out and home, brings the whole of it back.
		Set<BlockPos> hanging = wall(at, 3, -3);
		for (BlockPos clicked : hanging) {
			use(player, at.offset(1, 0, 1));
			stands(level, at, hanging, true, "a hatch of nine laid by hand, opened");
			use(player, clicked);
			stands(level, at, home, false, "a hatch of nine laid by hand, shut from one of its squares");
		}
		// Sneaking against a wall is the game's own choice, for the other half of a pair.
		air(level, at.offset(2, 0, 2));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_TRAPDOOR));
		set(player, at.offset(2, 0, 3), Direction.NORTH, 0.2, true);
		BlockState own = level.getBlockState(at.offset(2, 0, 2));
		check(own.is(Blocks.OAK_TRAPDOOR) && own.getValue(TrapDoorBlock.FACING) == Direction.NORTH && own.getValue(TrapDoorBlock.HALF) == Half.BOTTOM,
			"set against a wall sneaking, it did not hang the game's own way: " + own);
	}

	/** Trapdoors from before they took their neighbours' hanging: one hatch to look at, and now to open. */
	private static void laidLongAgo(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Direction[] facings = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.SOUTH};
		for (int i = 0; i < 4; i++) lay(level, at.offset(i % 2, 0, i / 2), 1, 1, trapdoor(Blocks.OAK_TRAPDOOR, facings[i], Half.BOTTOM));
		use(player, at.east());
		stands(level, at, wall(at, 2, 2), true, "four facing every way, opened");
		use(player, at.above());
		stands(level, at, square(at, 2, 2), false, "four facing every way, shut");
	}

	private static void swings(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 2, 3, SOUTH_LOW);
		use(player, at.south(2));
		stands(level, at, wall(at, 2, 3), true, "a low hatch three deep, opened");
		use(player, at.above(2));
		stands(level, at, home, false, "a low hatch three deep, shut from its far end");

		at = clear(player);
		home = lay(level, at, 2, 3, SOUTH_HIGH);
		use(player, at);
		stands(level, at, wall(at, 2, -3), true, "a high hatch three deep, opened");
		use(player, at.below(2));
		stands(level, at, home, false, "a high hatch three deep, shut from its far end");
	}

	private static void oneDeep(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 4, 1, SOUTH_LOW);
		use(player, at.east(3));
		stands(level, at, home, true, "a row one deep, opened");
		use(player, at);
		stands(level, at, home, false, "a row one deep, shut");
	}

	private static void cellarDoors(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 3, 2, SOUTH_LOW);
		home.addAll(lay(level, at.south(2), 3, 2, NORTH_LOW));
		Set<BlockPos> open = wall(at, 3, 2);
		open.addAll(wall(at.south(3), 3, 2));
		for (BlockPos clicked : new BlockPos[] {at, at.south(3).above()}) {
			use(player, at.south(1));
			stands(level, at, open, true, "a pair of cellar doors, opened by one click");
			use(player, clicked);
			stands(level, at, home, false, "a pair of cellar doors, shut by one click");
		}
	}

	/** Nowhere to stand, or something in the quarter circle it turns through: it opens all the same, where it lies. */
	private static void noRoom(ServerPlayer player) {
		for (boolean inTheArc : new boolean[] {false, true}) {
			BlockPos at = clear(player);
			ServerLevel level = player.level();
			Set<BlockPos> home = lay(level, at, 2, 3, SOUTH_LOW);
			BlockPos wall = inTheArc ? at.offset(1, 1, 1) : at.above(2);
			stone(level, wall);
			String what = inTheArc ? "a hatch with a block in its arc" : "a hatch with a block where it would stand";
			use(player, at);
			stands(level, at, home, true, what + ", opened");
			check(level.getBlockState(wall).is(Blocks.STONE), what + " went through it");
			use(player, at.south(2));
			stands(level, at, home, false, what + ", shut");
		}
	}

	/** Somebody has built where it lives: it waits, and comes home once that is gone. */
	private static void builtInto(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 2, 2, SOUTH_LOW);
		use(player, at);
		stone(level, at.south());
		use(player, at);
		stands(level, at, wall(at, 2, 2), true, "a hatch whose hole was built into, clicked");
		check(level.getBlockState(at.south()).is(Blocks.STONE), "a hatch shut through the block in its hole");
		air(level, at.south());
		use(player, at);
		stands(level, at, home, false, "a hatch whose hole was cleared again, clicked");
	}

	/** An L, a blind and a floor of them are not drawn as one hatch: they open together, each in its own square. */
	private static void notOne(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> ell = lay(level, at, 2, 1, SOUTH_LOW);
		ell.addAll(lay(level, at.south(), 1, 1, SOUTH_LOW));
		use(player, at);
		stands(level, at, ell, true, "three in an L, opened");
		use(player, at);
		stands(level, at, ell, false, "three in an L, shut");

		at = clear(player);
		Set<BlockPos> blind = lay(level, at, 2, 2, SOUTH_LOW);
		blind.addAll(lay(level, at.above(), 2, 2, SOUTH_LOW));
		use(player, at);
		stands(level, at, blind, true, "a blind two high, opened");

		at = clear(player).offset(-4, 0, -4);
		Set<BlockPos> floor = lay(level, at, 9, 8, SOUTH_LOW);
		use(player, at);
		stands(level, at.offset(4, 0, 4), floor, true, "a floor of seventy-two, opened");
	}

	/** Copper weathers a block at a time, and the hatch stays one hatch. */
	private static void copper(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Block fresh = Blocks.COPPER_TRAPDOOR.asList().getFirst();
		Block aged = WeatheringCopper.getNext(WeatheringCopper.getFirst(fresh)).orElseThrow();
		Set<BlockPos> home = lay(level, at, 2, 2, trapdoor(WeatheringCopper.getFirst(fresh), Direction.SOUTH, Half.BOTTOM));
		lay(level, at.south(), 1, 1, trapdoor(aged, Direction.SOUTH, Half.BOTTOM));
		use(player, at);
		stands(level, at, wall(at, 2, 2), true, "a copper hatch part weathered, opened");
		level.setBlock(at.east().above(), aged.withPropertiesOf(level.getBlockState(at.east().above())), Block.UPDATE_ALL);
		use(player, at);
		stands(level, at, home, false, "a copper hatch that weathered while it stood open, shut");
		check(level.getBlockState(at.south()).is(aged) && level.getBlockState(at.offset(1, 0, 1)).is(aged), "a copper hatch forgot how old its trapdoors were");
	}

	/** Water a trapdoor holds stays where it is when the trapdoor goes, and is held again when it comes back. */
	private static void water(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		for (int x = -1; x <= 2; x++) for (int z = -1; z <= 2; z++) {
			stone(level, at.offset(x, -1, z));
			if (x == -1 || z == -1 || x == 2 || z == 2) stone(level, at.offset(x, 0, z));
		}
		Set<BlockPos> home = lay(level, at, 2, 2, SOUTH_LOW.setValue(TrapDoorBlock.WATERLOGGED, true));
		use(player, at);
		stands(level, at, wall(at, 2, 2), true, "a hatch under water, opened");
		check(level.getBlockState(at.south()).is(Blocks.WATER) && level.getFluidState(at.south()).isSourceOfType(Fluids.WATER),
			"the water a trapdoor held is gone with it: " + level.getBlockState(at.south()));
		check(level.getFluidState(at).isSourceOfType(Fluids.WATER), "the row that only turned lost its water");
		check(level.getFluidState(at.above()).isEmpty(), "a trapdoor took its water up with it");
		use(player, at);
		stands(level, at, home, false, "a hatch under water, shut");
		for (BlockPos each : home) check(level.getBlockState(each).getValue(TrapDoorBlock.WATERLOGGED), "a trapdoor came home dry at " + each.subtract(at));
	}

	/** One square glued: the hatch opens where it lies, so that nothing leaves the glue on it. */
	private static void held(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 2, 2, SOUTH_LOW);
		for (BlockPos one : new BlockPos[] {at.south(), at.above()}) {
			HELD.clear();
			HELD.add(one);
			String what = one.equals(at.south()) ? "a hatch with one trapdoor glued" : "a hatch with somebody's square where it would stand";
			use(player, at);
			stands(level, at, home, true, what + ", opened");
			use(player, at);
			stands(level, at, home, false, what + ", shut");
		}
		HELD.addAll(home);
		HELD.addAll(wall(at, 2, 2));
		use(player, at);
		stands(level, at, wall(at, 2, 2), true, "a hatch in the middle of what is all glued, opened");
		HELD.clear();
	}

	/** A wind charge reaches every trapdoor of a hatch at once, and turns the hatch once. */
	private static void gust(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 2, 2, SOUTH_LOW);
		level.explode(null, at.getX() + 1.0, at.getY() + 0.6, at.getZ() + 1.0, 2.0F, Level.ExplosionInteraction.TRIGGER);
		stands(level, at, wall(at, 2, 2), true, "a hatch a gust blew open");
		home = lay(level, at.east(5), 4, 1, SOUTH_LOW);
		level.explode(null, at.getX() + 7.0, at.getY() + 0.6, at.getZ() + 0.5, 3.0F, Level.ExplosionInteraction.TRIGGER);
		for (BlockPos each : home) check(level.getBlockState(each).getValue(TrapDoorBlock.OPEN), "a gust left part of a row shut at " + each.subtract(at));
	}

	private static void brokenAndBlownUp(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		Set<BlockPos> home = lay(level, at, 2, 3, SOUTH_LOW);
		use(player, at);
		level.destroyBlock(at.above(), true);
		use(player, at.above(2));
		Set<BlockPos> left = new LinkedHashSet<>(home);
		left.remove(at.south());
		stands(level, at, left, false, "a hatch with one trapdoor broken out while open, shut");
		check(dropped(level, at) == 1, "one trapdoor broken dropped " + dropped(level, at));

		at = clear(player);
		lay(level, at, 3, 3, SOUTH_LOW);
		use(player, at);
		level.explode(null, at.getX() + 0.5, at.getY() + 2.5, at.getZ() + 1.0, 1.5F, Level.ExplosionInteraction.BLOCK);
		Set<BlockPos> after = standing(level, at);
		check(after.size() < 9 && !after.isEmpty(), "the blast left " + after.size() + " of nine: the scene is wrong");
		check(after.size() + dropped(level, at) <= 9, "a blast made trapdoors: " + after.size() + " stand and " + dropped(level, at) + " lie about");
		use(player, after.iterator().next());
		Set<BlockPos> back = standing(level, at);
		check(back.size() == after.size(), "of " + after.size() + " trapdoors a blast left, " + back.size() + " came home");
		for (BlockPos each : back) check(each.getY() == at.getY() && !level.getBlockState(each).getValue(TrapDoorBlock.OPEN),
			"what a blast left of a hatch did not come home: one is at " + each.subtract(at));
	}

	private static BlockPos pushed(ServerPlayer player) {
		BlockPos at = clear(player);
		ServerLevel level = player.level();
		lay(level, at, 2, 2, SOUTH_LOW);
		use(player, at);
		stands(level, at, wall(at, 2, 2), true, "the hatch to push, opened");
		level.setBlock(at.above().north(), Blocks.PISTON.defaultBlockState()
			.setValue(net.minecraft.world.level.block.DirectionalBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
		signal(level, at.above().north(2));
		return at;
	}

	private static void pushedThenShut(ServerPlayer player, BlockPos at) {
		ServerLevel level = player.level();
		check(!(level.getBlockState(at.above()).getBlock() instanceof TrapDoorBlock), "the piston moved nothing: the scene is wrong");
		int before = standing(level, at).size() + dropped(level, at);
		check(before == 4, "a piston pushed one of four trapdoors and " + before + " are left");
		use(player, at);
		check(standing(level, at).size() + dropped(level, at) == 4, "a hatch with one pushed out of it shut into " + standing(level, at).size());
		for (BlockPos each : new BlockPos[] {at, at.east(), at.offset(1, 0, 1)}) {
			check(level.getBlockState(each).is(Blocks.OAK_TRAPDOOR) && !level.getBlockState(each).getValue(TrapDoorBlock.OPEN),
				"a hatch with one pushed out of it did not come home at " + each.subtract(at));
		}
	}

	private static int dropped(ServerLevel level, BlockPos at) {
		int count = 0;
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, Hatches.box(at))) {
			if (item.getItem().is(Items.OAK_TRAPDOOR)) count += item.getItem().getCount();
		}
		return count;
	}

	private static Set<BlockPos> square(BlockPos corner, int east, int south) {
		Set<BlockPos> squares = new LinkedHashSet<>();
		for (int x = 0; x < east; x++) for (int z = 0; z < south; z++) squares.add(corner.offset(x, 0, z));
		return squares;
	}

	/** One oak trapdoor set by hand against a face of a block, this far up it. */
	private static void set(ServerPlayer player, BlockPos against, Direction face, double up, boolean sneaking) {
		ItemStack held = new ItemStack(Items.OAK_TRAPDOOR);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		player.setShiftKeyDown(sneaking);
		try {
			player.gameMode.useItemOn(player, player.level(), held, InteractionHand.MAIN_HAND, new BlockHitResult(
				new Vec3(against.getX() + 0.5 + face.getStepX() * 0.5, against.getY() + up, against.getZ() + 0.5 + face.getStepZ() * 0.5), face, against, false));
		} finally {
			player.setShiftKeyDown(false);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		}
		check(player.level().getBlockState(against.relative(face)).is(Blocks.OAK_TRAPDOOR), "no trapdoor went down against " + face + ": the scene is wrong");
	}
}
