package justfatlard.moredoor.gametest;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What the hatch tests share: an empty place in the air, hatches laid in it, and where every trapdoor of it is. */
final class Hatches {
	private Hatches() {}

	static final int REACH = 9;

	/** A place in the air with nothing round it, emptied of whatever the last case left. */
	static BlockPos clear(ServerPlayer player) {
		BlockPos at = player.blockPosition().atY(player.level().getMinY() + 60);
		ServerLevel level = player.level();
		for (int again = 0; again < 2; again++) {
			for (BlockPos pos : around(at)) {
				if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		for (Entity left : level.getEntitiesOfClass(ItemEntity.class, box(at))) left.discard();
		check(standing(level, at).isEmpty(), "the place was not empty to begin with: the scene is wrong");
		return at;
	}

	static Iterable<BlockPos> around(BlockPos at) {
		return BlockPos.betweenClosed(at.offset(-REACH, -REACH, -REACH), at.offset(REACH, REACH, REACH));
	}

	static AABB box(BlockPos at) {
		return new AABB(at).inflate(REACH + 2);
	}

	static BlockState trapdoor(Block block, Direction facing, Half half) {
		return block.defaultBlockState().setValue(TrapDoorBlock.FACING, facing).setValue(TrapDoorBlock.HALF, half);
	}

	/** A shut hatch of this many trapdoors east and south of its corner, all hung one way. */
	static Set<BlockPos> lay(ServerLevel level, BlockPos corner, int east, int south, BlockState trapdoor) {
		Set<BlockPos> laid = new LinkedHashSet<>();
		for (int x = 0; x < east; x++) {
			for (int z = 0; z < south; z++) {
				BlockPos pos = corner.offset(x, 0, z);
				level.setBlock(pos, trapdoor, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				laid.add(pos);
			}
		}
		return laid;
	}

	/** Squares this many east and up from a corner: a leaf standing against the north or south edge of its hatch. */
	static Set<BlockPos> wall(BlockPos corner, int east, int up) {
		Set<BlockPos> squares = new LinkedHashSet<>();
		for (int x = 0; x < east; x++) for (int y = 0; y < Math.abs(up); y++) squares.add(corner.offset(x, up < 0 ? -y : y, 0));
		return squares;
	}

	static Set<BlockPos> moved(Set<BlockPos> squares, Direction way, int by) {
		Set<BlockPos> out = new LinkedHashSet<>();
		for (BlockPos square : squares) out.add(square.relative(way, by));
		return out;
	}

	static Set<BlockPos> standing(ServerLevel level, BlockPos at) {
		Set<BlockPos> found = new LinkedHashSet<>();
		for (BlockPos pos : around(at)) if (level.getBlockState(pos).getBlock() instanceof TrapDoorBlock) found.add(pos.immutable());
		return found;
	}

	/** Every trapdoor of the place stands on exactly these squares, and all of them open or all shut, unless null. */
	static void stands(ServerLevel level, BlockPos at, Set<BlockPos> squares, Boolean open, String what) {
		Set<BlockPos> found = standing(level, at);
		check(found.equals(squares), what + ": stands on " + told(at, found) + " where it should be on " + told(at, squares));
		if (open == null) return;
		for (BlockPos square : squares) {
			check(level.getBlockState(square).getValue(TrapDoorBlock.OPEN) == open,
				what + ": the trapdoor at " + told(at, Set.of(square)) + " is " + (open ? "shut" : "open"));
		}
	}

	/** Squares as they lie from the place's middle, in an order that reads the same each time. */
	private static String told(BlockPos at, Set<BlockPos> squares) {
		Set<String> said = new TreeSet<>();
		for (BlockPos square : squares) {
			BlockPos from = square.subtract(at);
			said.add("(" + from.getX() + " " + from.getY() + " " + from.getZ() + ")");
		}
		return said.toString();
	}

	static void use(ServerPlayer player, BlockPos pos) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setShiftKeyDown(false);
		player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
	}

	static void stone(ServerLevel level, BlockPos pos) {
		level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
	}

	static void air(ServerLevel level, BlockPos pos) {
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	static void signal(ServerLevel level, BlockPos pos) {
		level.setBlock(pos, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
	}

	static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
