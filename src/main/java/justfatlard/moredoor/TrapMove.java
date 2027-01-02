package justfatlard.moredoor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Opening and shutting a hatch by moving it, the way {@link DoorSwing} moves a mega door.
 *
 * <p>A leaf goes over in one move, each row to the block it really sweeps to, and a slide travels a
 * block at a time. Where a door with something in its arc swings out, knocks and comes back, a leaf
 * is asked about its whole way first and does not set out: a hatch that cannot swing opens with
 * every trapdoor turning in its own square, so none that opened before this stays shut.
 */
public final class TrapMove {
	private TrapMove() {}

	/** What came of asking a hatch to open. */
	enum Outcome {
		MOVED,
		/** Something is in the way. */
		NO_ROOM,
		/** Part of its way is over land that is not loaded: nobody can say, so nothing is done. */
		UNSEEN
	}

	/** Ticks between one block and the next of a slide. */
	private static final int SLIDE_TICKS = 2;

	private static final List<Motion> moving = new ArrayList<>();

	/** A hatch is being carried: what its blocks set off around them must not set it off again. */
	private static boolean carrying;

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			for (Motion motion : List.copyOf(moving)) {
				if (motion.level == level && motion.tick()) moving.remove(motion);
			}
			watchSignals(level);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> finish());
	}

	/** A hatch caught part way when the server stops would be saved there; each one finishes now. */
	static void finish() {
		for (Motion motion : moving) {
			try {
				while (!motion.tick()) motion.wait = 0;
			} catch (RuntimeException e) {
				Main.LOGGER.error("A sliding hatch at {} could not finish", motion.standing.hatch.origin(), e);
			}
		}
		moving.clear();
	}

	static boolean isCarrying() {
		return carrying;
	}

	static boolean isMoving(TrapSwings.Standing standing) {
		for (Motion motion : moving) if (motion.standing == standing) return true;
		return false;
	}

	/** Open a hatch that swings or slides; the knock against what stops it is for whoever tried by hand. */
	static Outcome open(ServerLevel level, @Nullable Entity by, TrapHatch hatch, long together) {
		List<BlockPos> from = hatch.squares(0), to = hatch.squares(hatch.frames());
		if (!Loaded.around(level, from, to, hatch.sweep())) return Outcome.UNSEEN;
		TrapSwings.Standing standing = new TrapSwings.Standing(hatch, together, 0);
		if (hatch.slide().isPresent()) {
			if (!step(level, by, standing, 1, true)) return Outcome.NO_ROOM;
			moving.add(new Motion(level, by, standing, true));
			return Outcome.MOVED;
		}
		BlockPos caught = inTheWay(level, by, from, to);
		if (caught == null) {
			for (BlockPos over : hatch.sweep()) {
				if (!free(level, over)) caught = over;
			}
		}
		if (caught != null) {
			if (by != null) Sweep.struck(level, caught);
			return Outcome.NO_ROOM;
		}
		carry(level, standing, 1);
		settle(level, standing);
		return Outcome.MOVED;
	}

	/**
	 * Turn every trapdoor of a hatch in its own square, as the game's own do. Written down like any
	 * other, so that it shuts with what it opened with and when the signal at any square of it goes.
	 */
	static boolean openInPlace(ServerLevel level, TrapHatch hatch, long together) {
		if (!Loaded.around(level, hatch.squares(0))) return false;
		TrapSwings.Standing standing = new TrapSwings.Standing(hatch.inPlace(), together, 0);
		carry(level, standing, 1);
		settle(level, standing);
		return true;
	}

	/** What keeps this hatch from going home, or null when nothing does. */
	static @Nullable BlockPos keptOpenBy(ServerLevel level, TrapSwings.Standing standing) {
		return inTheWay(level, null, standing.squares(standing.frame), standing.squares(0));
	}

	/** Bring a hatch home, asking first that there is nothing where it lives. */
	static boolean shut(ServerLevel level, @Nullable Entity by, TrapSwings.Standing standing) {
		if (isMoving(standing)) return false;
		if (!Loaded.around(level, standing.squares(standing.frame), standing.squares(0))) return false;
		BlockPos caught = keptOpenBy(level, standing);
		if (caught != null) {
			if (by != null) Sweep.struck(level, caught);
			return false;
		}
		standing.stuck = false;
		if (standing.hatch.slide().isPresent()) {
			if (!step(level, null, standing, standing.frame - 1, true)) return false;
			moving.add(new Motion(level, null, standing, false));
		} else {
			carry(level, standing, 0);
			settle(level, standing);
		}
		return true;
	}

	/** Home at once, wherever it is on its way, for a menu that is about to hang it another way. */
	static boolean home(ServerLevel level, TrapSwings.Standing standing) {
		moving.removeIf(motion -> motion.standing == standing);
		if (!Loaded.around(level, standing.squares(standing.frame), standing.squares(0))) return false;
		if (keptOpenBy(level, standing) != null) return false;
		while (standing.frame > 0) {
			if (!step(level, null, standing, standing.frame - 1, false)) return false;
		}
		settle(level, standing);
		return true;
	}

	/** One frame on, or nothing at all when a square of it is taken. */
	private static boolean step(ServerLevel level, @Nullable Entity by, TrapSwings.Standing standing, int next, boolean knock) {
		List<BlockPos> from = standing.squares(standing.frame), to = standing.squares(next);
		if (!Loaded.around(level, from, to)) return false;
		BlockPos caught = inTheWay(level, by, from, to);
		if (caught != null) {
			if (knock) Sweep.struck(level, caught);
			return false;
		}
		carry(level, standing, next);
		return true;
	}

	/** The first square this hatch cannot move into, or null when it can move into all of them. */
	private static @Nullable BlockPos inTheWay(ServerLevel level, @Nullable Entity by, List<BlockPos> from, List<BlockPos> to) {
		Set<BlockPos> own = new HashSet<>(from);
		if (own.containsAll(to)) return null;
		// Glue, or a claim, is kept by square. A hatch that left it, or came into somebody else's,
		// would stand where whoever holds the one square has no say, so it moves only among
		// squares that are all held or all free.
		boolean held = !from.isEmpty() && held(level, from.get(0));
		for (BlockPos square : from) if (held(level, square) != held) return square;
		for (BlockPos square : to) {
			if (own.contains(square)) continue;
			if (!free(level, square) || held(level, square) != held) return square;
			if (by instanceof Player player && !level.mayInteract(player, square)) return square;
		}
		return null;
	}

	private static boolean held(ServerLevel level, BlockPos pos) {
		return !PandoricalApi.workRights().mayBreak(level, null, pos, level.getBlockState(pos));
	}

	/** Whether a trapdoor can come to stand here: where one could be placed by hand, but never into lava. */
	private static boolean free(ServerLevel level, BlockPos pos) {
		if (level.isOutsideBuildHeight(pos)) return false;
		BlockState there = level.getBlockState(pos);
		return there.canBeReplaced() && (there.getFluidState().isEmpty() || there.getFluidState().is(FluidTags.WATER));
	}

	/**
	 * Move what is left of a hatch to another frame: lifted out whole, then set down, so no square
	 * lands on another's old spot. A source of water stays where it is, left behind by the trapdoor
	 * that held it and held by the one that comes.
	 */
	private static void carry(ServerLevel level, TrapSwings.Standing standing, int next) {
		TrapHatch hatch = standing.hatch;
		int size = hatch.size(), was = standing.frame;
		BlockState[] lifted = new BlockState[size];
		carrying = true;
		try {
			Set<BlockPos> own = new HashSet<>(standing.squares(was));
			for (int i = 0; i < size; i++) {
				if (!standing.has(i)) continue;
				lifted[i] = level.getBlockState(hatch.at(i, was));
				if (!(lifted[i].getBlock() instanceof TrapDoorBlock)) {
					lifted[i] = null;
					TrapSwings.get(level).lose(standing, i);
				}
			}
			for (int i = 0; i < size; i++) {
				if (lifted[i] == null) continue;
				BlockPos to = hatch.at(i, next);
				BlockState there = level.getBlockState(to);
				if (!own.contains(to) && !there.isAir() && !(there.getBlock() instanceof LiquidBlock)) level.destroyBlock(to, true);
			}
			for (int i = 0; i < size; i++) {
				if (lifted[i] == null || hatch.at(i, was).equals(hatch.at(i, next))) continue;
				BlockPos from = hatch.at(i, was);
				level.setBlock(from, level.getFluidState(from).createLegacyBlock(), Sweep.MOVE);
			}
			for (int i = 0; i < size; i++) {
				if (lifted[i] == null) continue;
				BlockPos to = hatch.at(i, next);
				BlockState now = hatch.state(lifted[i], next);
				if (!to.equals(hatch.at(i, was))) {
					now = now.setValue(TrapDoorBlock.WATERLOGGED, level.getFluidState(to).isSourceOfType(Fluids.WATER));
				}
				level.setBlock(to, now, Sweep.MOVE);
				if (now.getValue(TrapDoorBlock.WATERLOGGED)) level.scheduleTick(to, Fluids.WATER, Fluids.WATER.getTickDelay(level));
			}
			TrapSwings.get(level).stand(standing, next);
			lift(level, standing.squares(next));
		} finally {
			carrying = false;
		}
	}

	/**
	 * Whoever has a shutting hatch come through their feet is stood on it. They would otherwise be
	 * left inside a slab too thin to hold them up, and drop through a hatch that is shut.
	 */
	private static void lift(ServerLevel level, List<BlockPos> squares) {
		for (BlockPos square : squares) {
			BlockState state = level.getBlockState(square);
			if (!(state.getBlock() instanceof TrapDoorBlock) || state.getValue(TrapDoorBlock.OPEN)) continue;
			double top = square.getY() + (state.getValue(TrapDoorBlock.HALF) == Half.TOP ? 1.0 : 3.0 / 16.0);
			AABB slab = new AABB(square.getX(), top - 3.0 / 16.0, square.getZ(), square.getX() + 1.0, top, square.getZ() + 1.0);
			for (Entity inside : level.getEntities((Entity) null, slab, TrapMove::stands)) {
				double by = top - inside.getY();
				if (by <= 0.0 || by > 1.0 || !level.noCollision(inside, inside.getBoundingBox().move(0.0, by, 0.0))) continue;
				inside.teleportRelative(0.0, by, 0.0);
			}
		}
	}

	private static boolean stands(Entity entity) {
		return (entity instanceof LivingEntity || entity instanceof ItemEntity) && !entity.isSpectator() && !entity.isPassenger();
	}

	/** Come to rest: everything beside where the hatch was and where it is now hears of it, which it did not on the way. */
	private static void settle(ServerLevel level, TrapSwings.Standing standing) {
		Set<BlockPos> touched = new HashSet<>(standing.hatch.squares(0));
		touched.addAll(standing.hatch.squares(standing.hatch.frames()));
		for (BlockPos square : touched) {
			BlockState now = level.getBlockState(square);
			now.updateNeighbourShapes(level, square, Block.UPDATE_ALL);
			level.updateNeighborsAt(square, now.getBlock());
		}
		for (BlockPos square : standing.squares(standing.frame)) {
			level.neighborChanged(square, level.getBlockState(square).getBlock(), null);
		}
	}

	/** Whether a signal reaches any of these hatches, where they live or where they stand. */
	static boolean signalled(ServerLevel level, List<TrapSwings.Standing> hatches) {
		for (TrapSwings.Standing standing : hatches) {
			for (BlockPos square : standing.squares(0)) if (level.hasNeighborSignal(square)) return true;
			for (BlockPos square : standing.squares(standing.frame)) if (level.hasNeighborSignal(square)) return true;
		}
		return false;
	}

	static boolean seen(ServerLevel level, List<TrapSwings.Standing> hatches) {
		for (TrapSwings.Standing standing : hatches) {
			if (!Loaded.around(level, standing.squares(standing.frame), standing.squares(0))) return false;
		}
		return true;
	}

	/** Write on every square of this hatch whether a signal holds it, without telling anything beside it. */
	static void power(ServerLevel level, Iterable<BlockPos> squares, boolean powered) {
		for (BlockPos square : squares) {
			BlockState there = level.getBlockState(square);
			if (!(there.getBlock() instanceof TrapDoorBlock) || there.getValue(TrapDoorBlock.POWERED) == powered) continue;
			level.setBlock(square, there.setValue(TrapDoorBlock.POWERED, powered), Sweep.MOVE);
		}
	}

	/**
	 * A hatch that has moved is no longer beside the lever that opened it, and nobody tells air that
	 * a signal has gone. So every open hatch a signal holds looks at home for itself, once a tick,
	 * and goes back when nothing there calls for it, as soon as nothing is in its way.
	 *
	 * <p>A hatch not loaded, or whose home is not, waits until it is: reading it would load its
	 * chunks every tick.
	 */
	private static void watchSignals(ServerLevel level) {
		TrapSwings swings = TrapSwings.get(level);
		for (TrapSwings.Standing standing : swings.standing()) {
			if (standing.isEmpty() || standing.frame == 0) continue;
			if (isMoving(standing) || !Loaded.around(level, standing.squares(standing.frame), standing.squares(0))) continue;
			boolean powered = false;
			BlockState trapdoor = null;
			for (int i = 0; i < standing.hatch.size(); i++) {
				if (!standing.has(i)) continue;
				BlockState there = level.getBlockState(standing.hatch.at(i, standing.frame));
				if (!(there.getBlock() instanceof TrapDoorBlock)) swings.lose(standing, i);
				else {
					trapdoor = there;
					powered |= there.getValue(TrapDoorBlock.POWERED);
				}
			}
			if (standing.isEmpty()) continue;
			if (standing.frame < standing.hatch.frames() && !standing.stuck) {
				moving.add(new Motion(level, null, standing, true));
				continue;
			}
			if (!powered) continue;
			List<TrapSwings.Standing> all = swings.with(standing);
			if (!seen(level, all) || signalled(level, all)) continue;
			boolean shut = false;
			for (TrapSwings.Standing each : all) {
				if (isMoving(each) || keptOpenBy(level, each) != null) continue;
				power(level, each.squares(each.frame), false);
				shut |= shut(level, null, each);
			}
			if (shut) TrapBank.sound(level, standing.hatch.origin(), trapdoor, null, false);
		}
	}

	/** A sliding hatch on its way, a block at a time. */
	private static final class Motion {
		final ServerLevel level;
		final TrapSwings.Standing standing;
		/** Whoever set it going; null when a signal did. */
		private final @Nullable Entity by;
		private boolean opening;
		private boolean returning;
		int wait = SLIDE_TICKS;

		Motion(ServerLevel level, @Nullable Entity by, TrapSwings.Standing standing, boolean opening) {
			this.level = level;
			this.by = by;
			this.standing = standing;
			this.opening = opening;
		}

		/** @return whether it has come to rest */
		boolean tick() {
			if (standing.isEmpty()) return true;
			if (wait-- > 0) return false;
			wait = SLIDE_TICKS;
			if (standing.frame == (opening ? standing.hatch.frames() : 0)) {
				BlockState trapdoor = level.getBlockState(standing.squares(standing.frame).get(0));
				if (returning && trapdoor.getBlock() instanceof TrapDoorBlock) {
					TrapBank.sound(level, standing.hatch.origin(), trapdoor, null, opening);
				}
				settle(level, standing);
				return true;
			}
			if (step(level, returning ? null : by, standing, standing.frame + (opening ? 1 : -1), !returning)) return false;
			if (returning) {
				standing.stuck = true;
				settle(level, standing);
				return true;
			}
			// Against something: held there a moment, then back the way it came.
			returning = true;
			opening = !opening;
			wait = Sweep.HIT_TICKS;
			return false;
		}
	}
}
