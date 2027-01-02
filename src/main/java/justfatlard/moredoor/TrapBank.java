package justfatlard.moredoor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Trapdoors laid together are one hatch: one click, one signal, one piece.
 *
 * <p>What is drawn as one hatch moves as one. That is trapdoors of a kind lying shut at one height,
 * in the same half of their blocks, filling a rectangle, whichever way each of them faces: facing
 * comes from where its placer stood, and a shut trapdoor does not show it. Two halves facing each
 * other are a pair of cellar doors, and each swings to its own side; facings any more mixed than
 * that are nobody's design, and the hatch hangs the way most of it does.
 *
 * <p>Anything else that touches (an L, a stack, a hatch standing open in its own squares, more of
 * them than are drawn as one) opens together the way the game opens one, every trapdoor turning
 * where it is, as long as they hang across the same gap.
 */
public final class TrapBank {
	private TrapBank() {}

	/** As many as are drawn as one hatch. */
	static final int MOST = 64;
	/** A stop against a whole floor of them. */
	private static final int MOST_TOGETHER = 256;

	/**
	 * What opens together from one trapdoor.
	 *
	 * @param leaves the hatches that move, each as one piece
	 * @param loose trapdoors that only turn where they are
	 * @param open whether they stand open already, turned in their own squares
	 */
	record Bank(List<TrapHatch> leaves, Set<BlockPos> loose, boolean open) {
		/** Every trapdoor of it, where it is now. */
		Set<BlockPos> squares() {
			Set<BlockPos> all = new LinkedHashSet<>(loose);
			for (TrapHatch leaf : leaves) all.addAll(leaf.squares(0));
			return all;
		}

		/** A trapdoor by itself, which is the game's own to open. */
		boolean isLone() {
			return leaves.stream().allMatch(leaf -> leaf.slide().isEmpty()) && squares().size() < 2;
		}
	}

	/** Hatches something without hands has just turned, so that the same gust turns each only once. */
	private static final Map<ServerLevel, Gust> gusts = new HashMap<>();
	private record Gust(long at, Set<BlockPos> squares) {}

	public static void register() {
		UseBlockCallback.EVENT.register(TrapBank::onUse);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> gusts.clear());
	}

	private static InteractionResult onUse(Player player, Level level, InteractionHand hand,
			BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;

		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof TrapDoorBlock)) return InteractionResult.PASS;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

		// A sneaking empty hand asks how the hatch hangs, the way it does on a door and a gate.
		if (player.isSecondaryUseActive()) {
			if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
			if (player instanceof ServerPlayer opener) TrapMenu.open(opener, pos, state);
			return InteractionResult.SUCCESS;
		}

		// An iron trapdoor is a redstone trapdoor; a hand is not the way it opens.
		if (!typeOf(state).canOpenByHand()) return InteractionResult.PASS;
		return use(server, pos, state, player) ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	/**
	 * Open or shut the whole hatch this trapdoor is part of.
	 *
	 * @return whether that was done here; false for a trapdoor by itself, which the game turns
	 */
	static boolean use(ServerLevel level, BlockPos pos, BlockState state, @Nullable Entity by) {
		TrapSwings.Standing standing = TrapSwings.get(level).at(pos);
		if (standing != null) {
			if (!TrapMove.isMoving(standing) && shut(level, standing, by)) sound(level, pos, state, by, false);
			return true;
		}
		Bank bank = at(level, pos, state);
		if (bank == null) return true;
		if (bank.isLone()) return false;
		turn(level, pos, state, bank, !bank.open(), by);
		return true;
	}

	/** A hatch turned by something with no hands, a gust or another mod, one trapdoor at a time. */
	public static boolean toggled(ServerLevel level, BlockPos pos, BlockState state, @Nullable Player player) {
		if (TrapMove.isCarrying()) return true;
		if (isAtSea(level, pos)) return false;
		if (player != null) return use(level, pos, state, player);
		Gust gust = gusts.get(level);
		if (gust != null && gust.at() == level.getGameTime() && gust.squares().contains(pos)) return true;
		TrapSwings.Standing standing = TrapSwings.get(level).at(pos);
		Bank bank = standing == null ? at(level, pos, state) : null;
		Set<BlockPos> touched = new HashSet<>();
		if (standing != null) {
			for (TrapSwings.Standing each : TrapSwings.get(level).with(standing)) touched.addAll(each.hatch.squares(0));
			for (TrapSwings.Standing each : TrapSwings.get(level).with(standing)) touched.addAll(each.squares(each.frame()));
			for (TrapSwings.Standing each : TrapSwings.get(level).with(standing)) touched.addAll(each.squares(each.frame() - 1));
		} else if (bank != null) {
			touched.addAll(bank.loose());
			for (TrapHatch leaf : bank.leaves()) {
				touched.addAll(leaf.squares(0));
				touched.addAll(leaf.squares(leaf.slide().isPresent() ? 1 : leaf.frames()));
			}
		}
		if (!use(level, pos, state, null)) return false;
		if (gust != null && gust.at() == level.getGameTime()) touched.addAll(gust.squares());
		gusts.put(level, new Gust(level.getGameTime(), touched));
		return true;
	}

	/** A trapdoor used where no land is stands on a ship under way, whose blocks answer at a place kept for them: the game turns that one. */
	private static boolean isAtSea(ServerLevel level, BlockPos pos) {
		return !Loaded.here(level, pos);
	}

	/** Shut a hatch and everything that opened with it; whatever something keeps open stays open. */
	private static boolean shut(ServerLevel level, TrapSwings.Standing standing, @Nullable Entity by) {
		boolean any = false;
		for (TrapSwings.Standing each : TrapSwings.get(level).with(standing)) any |= TrapMove.shut(level, by, each);
		return any;
	}

	private static void turn(ServerLevel level, BlockPos pos, BlockState state, Bank bank, boolean opening, @Nullable Entity by) {
		boolean turned = false;
		List<TrapHatch> inPlace = new ArrayList<>();
		long together = together(bank);
		for (TrapHatch leaf : bank.leaves()) {
			if (leaf.flaps()) {
				inPlace.add(leaf);
				continue;
			}
			TrapMove.Outcome outcome = TrapMove.open(level, by, leaf, together);
			if (outcome == TrapMove.Outcome.MOVED) turned = true;
			// A leaf with no room to swing opens as the game's own do. A slide has nowhere else to go.
			else if (outcome == TrapMove.Outcome.NO_ROOM && leaf.swings()) inPlace.add(leaf);
		}
		for (TrapHatch leaf : inPlace) {
			turned |= TrapMove.openInPlace(level, leaf, together);
		}
		for (BlockPos square : bank.loose()) {
			BlockState there = level.getBlockState(square);
			if (!(there.getBlock() instanceof TrapDoorBlock) || there.getValue(TrapDoorBlock.OPEN) == opening) continue;
			level.setBlock(square, there.setValue(TrapDoorBlock.OPEN, opening), Block.UPDATE_ALL);
			turned = true;
		}
		if (turned) sound(level, pos, state, by, opening);
	}

	/** Names a hatch by where it lives, so its leaves know each other while they are apart. */
	private static long together(Bank bank) {
		long least = Long.MAX_VALUE;
		for (TrapHatch leaf : bank.leaves()) least = Math.min(least, leaf.origin().asLong());
		return least;
	}

	/**
	 * One sound for one hatch, of the kind {@code trapdoor} is. Every trapdoor playing its own is a
	 * clatter, and the pitch wobble vanilla gives each one turns a bank of six into a dropped tray.
	 */
	static void sound(ServerLevel level, BlockPos pos, BlockState trapdoor, @Nullable Entity by, boolean opening) {
		BlockSetType type = typeOf(trapdoor);
		level.playSound(null, pos, opening ? type.trapdoorOpen() : type.trapdoorClose(),
			SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
		level.gameEvent(by, opening ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
	}

	private static BlockSetType typeOf(BlockState state) {
		return ((justfatlard.moredoor.mixin.TrapDoorTypeAccessor) state.getBlock()).moredoor$type();
	}

	/**
	 * A signal at any square of a hatch opens all of it, and it shuts when the last of it goes quiet.
	 * One that has moved is no longer beside its lever, and {@link TrapMove} watches its home for it.
	 *
	 * @return true when the hatch has been dealt with and vanilla should not also act
	 */
	public static boolean powerChanged(ServerLevel level, BlockPos pos, BlockState state) {
		if (TrapMove.isCarrying()) return true;
		if (isAtSea(level, pos)) return false;
		TrapSwings.Standing standing = TrapSwings.get(level).at(pos);
		if (standing != null) {
			if (state.getValue(TrapDoorBlock.POWERED)) return true;
			List<TrapSwings.Standing> all = TrapSwings.get(level).with(standing);
			if (!TrapMove.isMoving(standing) && TrapMove.seen(level, all) && TrapMove.signalled(level, all)) {
				for (TrapSwings.Standing each : all) TrapMove.power(level, each.squares(each.frame()), true);
			}
			return true;
		}
		// Asked before anything is walked: most of what a trapdoor hears about is no news of a signal.
		if (level.hasNeighborSignal(pos) == state.getValue(TrapDoorBlock.POWERED)) return false;
		Bank bank = at(level, pos, state);
		if (bank == null) return true;
		// What is not drawn as one is no more one to a signal than it was to the game.
		if (bank.leaves().isEmpty() || bank.isLone()) return false;
		Set<BlockPos> squares = bank.squares();
		if (!Loaded.around(level, List.copyOf(squares))) return true;
		boolean powered = false, same = true;
		for (BlockPos square : squares) powered |= level.hasNeighborSignal(square);
		for (BlockPos square : squares) same &= level.getBlockState(square).getValue(TrapDoorBlock.POWERED) == powered;
		if (same) return true;
		TrapMove.power(level, squares, powered);
		if (powered != bank.open()) turn(level, pos, state, bank, powered, null);
		return true;
	}

	/** What opens with the trapdoor here, which is at home; null when part of it is on land not loaded. */
	static @Nullable Bank at(ServerLevel level, BlockPos pos, BlockState state) {
		TrapSwings swings = TrapSwings.get(level);
		Direction slide = slideOf(swings, pos, state);
		boolean upright = state.getValue(TrapDoorBlock.OPEN);
		if (!upright || slide != null) {
			Set<BlockPos> drawn = drawnWith(level, pos, state);
			if (drawn == null) return null;
			if (drawn.size() <= MOST && TrapHatch.of(drawn, state, null) != null && !isStacked(level, drawn, state)) {
				Bank bank = parted(level, pos, state, drawn);
				if (!upright || bank.squares().contains(pos)) return bank;
			}
			if (slide != null) {
				Set<BlockPos> own = walk(level, pos, across(state), (next, there) ->
					drawsWith(there, state) && slide == slideOf(swings, next, there));
				if (own == null) return null;
				TrapHatch leaf = own.size() > MOST ? null : TrapHatch.of(own, state, slide);
				if (leaf != null) return new Bank(List.of(leaf), Set.of(), false);
			}
		}
		Set<BlockPos> touching = walk(level, pos, Direction.values(), (next, there) ->
			opensWith(there, state) && slide == slideOf(swings, next, there));
		return touching == null ? null : new Bank(List.of(), touching, upright);
	}

	/** A hatch drawn as one, as the leaves it moves in: one, unless it was hung or set to slide in halves. */
	private static Bank parted(ServerLevel level, BlockPos pos, BlockState state, Set<BlockPos> drawn) {
		TrapSwings swings = TrapSwings.get(level);
		boolean upright = state.getValue(TrapDoorBlock.OPEN);
		Map<Direction, Set<BlockPos>> sliding = new EnumMap<>(Direction.class);
		Set<BlockPos> hinged = new LinkedHashSet<>();
		for (BlockPos square : drawn) {
			Direction way = slideOf(swings, square, level.getBlockState(square));
			(way == null ? hinged : sliding.computeIfAbsent(way, k -> new LinkedHashSet<>())).add(square);
		}
		List<TrapHatch> leaves = new ArrayList<>();
		Set<BlockPos> loose = new LinkedHashSet<>();
		for (Map.Entry<Direction, Set<BlockPos>> each : sliding.entrySet()) {
			TrapHatch leaf = TrapHatch.of(each.getValue(), state, each.getKey());
			if (leaf != null) leaves.add(leaf);
			else if (!upright) loose.addAll(each.getValue());
		}
		// Standing against a wall, what does not slide has nothing to do with what does.
		if (upright || hinged.isEmpty()) return new Bank(leaves, loose, false);

		Map<Direction, Set<BlockPos>> facing = new EnumMap<>(Direction.class);
		for (BlockPos square : hinged) {
			facing.computeIfAbsent(level.getBlockState(square).getValue(TrapDoorBlock.FACING), k -> new LinkedHashSet<>()).add(square);
		}
		List<TrapHatch> halves = new ArrayList<>();
		for (Map.Entry<Direction, Set<BlockPos>> each : facing.entrySet()) {
			TrapHatch half = TrapHatch.of(each.getValue(), each.getKey(), state.getValue(TrapDoorBlock.HALF), false, null);
			if (half != null) halves.add(half);
		}
		boolean opposite = facing.size() == 2 && facing.containsKey(facing.keySet().iterator().next().getOpposite());
		if (halves.size() == facing.size() && (facing.size() == 1 || opposite)) {
			leaves.addAll(halves);
			return new Bank(leaves, loose, false);
		}
		Direction most = state.getValue(TrapDoorBlock.FACING);
		for (Direction way : facing.keySet()) {
			if (facing.get(way).size() > facing.getOrDefault(most, Set.of()).size()) most = way;
		}
		TrapHatch whole = TrapHatch.of(hinged, most, state.getValue(TrapDoorBlock.HALF), false, null);
		if (whole != null) leaves.add(whole);
		else loose.addAll(hinged);
		return new Bank(leaves, loose, false);
	}

	/** Whether any of a flat hatch has another shut above or below it, when they turn like the slats of a blind. */
	private static boolean isStacked(ServerLevel level, Set<BlockPos> squares, BlockState like) {
		if (like.getValue(TrapDoorBlock.OPEN)) return false;
		for (BlockPos square : squares) {
			for (BlockPos next : new BlockPos[] {square.above(), square.below()}) {
				BlockState there = level.getBlockState(next);
				if (opensWith(there, like) && !there.getValue(TrapDoorBlock.OPEN)) return true;
			}
		}
		return false;
	}

	/** Every trapdoor drawn as one sheet with this one, whether or not they fill a rectangle. */
	static @Nullable Set<BlockPos> drawnWith(ServerLevel level, BlockPos pos, BlockState state) {
		return walk(level, pos, across(state), (next, there) -> drawsWith(there, state));
	}

	/** The same rule the client draws by: Pandorical's trapdoor banks. */
	private static boolean drawsWith(BlockState other, BlockState like) {
		if (!sameKind(other, like) || other.getValue(TrapDoorBlock.OPEN) != like.getValue(TrapDoorBlock.OPEN)) return false;
		return like.getValue(TrapDoorBlock.OPEN)
			? other.getValue(TrapDoorBlock.FACING) == like.getValue(TrapDoorBlock.FACING)
			: other.getValue(TrapDoorBlock.HALF) == like.getValue(TrapDoorBlock.HALF);
	}

	/** The four ways across the sheet a trapdoor is part of: level when it lies shut, up its wall when it stands open. */
	private static Direction[] across(BlockState state) {
		if (!state.getValue(TrapDoorBlock.OPEN)) {
			return new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
		}
		Direction along = state.getValue(TrapDoorBlock.FACING).getClockWise();
		return new Direction[] {along, along.getOpposite(), Direction.UP, Direction.DOWN};
	}

	/** The way the trapdoor here slides, or null when it does not, or is no longer in the plane that way lies in. */
	private static @Nullable Direction slideOf(TrapSwings swings, BlockPos pos, BlockState state) {
		Direction slide = swings.slideOf(pos);
		if (slide == null) return null;
		for (Direction way : across(state)) if (way == slide) return slide;
		return null;
	}

	/**
	 * Every trapdoor of this kind touching this one, however it happens to be hung.
	 *
	 * <p>Looser than the others on purpose: a trapdoor in the other half of its block is not merely
	 * in a different hatch, it is invisible to the walk entirely, and there is no way to ask for it
	 * to be brought into line. This is what "make these one hatch" has to start from.
	 */
	static @Nullable Set<BlockPos> touchingOf(ServerLevel level, BlockPos pos, BlockState like) {
		return walk(level, pos, Direction.values(), (next, there) -> sameKind(there, like));
	}

	/** Every trapdoor hung the same way and touching this one, including it. */
	static @Nullable Set<BlockPos> bankOf(ServerLevel level, BlockPos pos, BlockState like) {
		return walk(level, pos, Direction.values(), (next, there) -> opensWith(there, like)
			&& there.getValue(TrapDoorBlock.FACING) == like.getValue(TrapDoorBlock.FACING));
	}

	/** The trapdoors reached from this one, never counting any of a hatch that is away from home; null at land not loaded. */
	private static @Nullable Set<BlockPos> walk(ServerLevel level, BlockPos pos, Direction[] ways,
			BiPredicate<BlockPos, BlockState> belongs) {
		TrapSwings swings = TrapSwings.get(level);
		Set<BlockPos> found = new LinkedHashSet<>();
		Set<BlockPos> seen = new HashSet<>();
		Deque<BlockPos> pending = new ArrayDeque<>();
		found.add(pos);
		seen.add(pos);
		pending.add(pos);

		while (!pending.isEmpty() && found.size() < MOST_TOGETHER) {
			BlockPos at = pending.poll();
			for (Direction step : ways) {
				BlockPos next = at.relative(step);
				if (!seen.add(next)) continue;
				if (!Loaded.here(level, next)) return null;
				if (!belongs.test(next, level.getBlockState(next)) || swings.at(next) != null) continue;
				found.add(next);
				pending.add(next);
			}
		}
		return found;
	}

	/** The same trapdoor across the same gap, from either side of it. */
	private static boolean opensWith(BlockState other, BlockState like) {
		return sameKind(other, like)
			&& other.getValue(TrapDoorBlock.HALF) == like.getValue(TrapDoorBlock.HALF)
			&& other.getValue(TrapDoorBlock.FACING).getAxis() == like.getValue(TrapDoorBlock.FACING).getAxis();
	}

	/** The same trapdoor, or the same copper one at another age: a hatch does not come apart as it weathers. */
	private static boolean sameKind(BlockState other, BlockState like) {
		return other.getBlock() instanceof TrapDoorBlock && (other.is(like.getBlock()) || bare(other) == bare(like));
	}

	private static Block bare(BlockState state) {
		Block block = state.getBlock();
		return WeatheringCopper.getFirst(HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(block, block));
	}

	/**
	 * A trapdoor set against others of its kind takes their hanging, so a hatch grows the way it was
	 * started, whichever walls its pieces were set against and wherever on them the builder aimed.
	 *
	 * <p>A sneaking player gets the game's own choice, as with a door, which is how the second half
	 * of a pair of cellar doors is hung the other way. Setting one on another trapdoor takes
	 * sneaking anyway, so then the one it is set on decides.
	 */
	public static BlockState hungLikeNeighbours(BlockPlaceContext context, BlockState placed) {
		BlockPos near = neighbourFor(context.getLevel(), context.getClickedPos(), placed,
			context.replacingClickedOnBlock() ? null : context.getClickedFace().getOpposite(),
			context.getPlayer() != null && context.getPlayer().isSecondaryUseActive());
		if (near == null) return placed;
		BlockState like = context.getLevel().getBlockState(near);
		return placed.setValue(TrapDoorBlock.FACING, like.getValue(TrapDoorBlock.FACING))
			.setValue(TrapDoorBlock.HALF, like.getValue(TrapDoorBlock.HALF));
	}

	private static @Nullable BlockPos neighbourFor(Level level, BlockPos pos, BlockState placed,
			@Nullable Direction setOn, boolean sneaking) {
		if (setOn != null && sameKind(level.getBlockState(pos.relative(setOn)), placed)) return pos.relative(setOn);
		if (sneaking) return null;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos near = pos.relative(side);
			if (level instanceof ServerLevel server && (!Loaded.here(server, near) || TrapSwings.get(server).at(near) != null)) continue;
			if (sameKind(level.getBlockState(near), placed)) return near;
		}
		return null;
	}

	/**
	 * A trapdoor set down: nothing kept for one that stood here before is its, and it slides if the
	 * hatch it joins does. Set down beside a signal, it comes up open by itself; then it is shut
	 * again and the signal opens the hatch.
	 */
	public static void placed(ServerLevel level, BlockPos pos, BlockState state) {
		TrapSwings swings = TrapSwings.get(level);
		swings.forget(pos);
		BlockState now = level.getBlockState(pos);
		if (!(now.getBlock() instanceof TrapDoorBlock)) return;
		BlockState shut = now.setValue(TrapDoorBlock.OPEN, false).setValue(TrapDoorBlock.POWERED, false);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos near = pos.relative(side);
			if (!Loaded.here(level, near) || swings.at(near) != null || !drawsWith(level.getBlockState(near), shut)) continue;
			Direction slide = swings.slideOf(near);
			if (slide != null && level.getBlockState(near).getValue(TrapDoorBlock.FACING) == now.getValue(TrapDoorBlock.FACING)) {
				swings.setSlide(pos, slide);
			}
			if (now.getValue(TrapDoorBlock.POWERED) && now.getValue(TrapDoorBlock.OPEN)) {
				level.setBlock(pos, shut, Sweep.MOVE);
				if (!powerChanged(level, pos, shut)) level.setBlock(pos, now, Sweep.MOVE);
				return;
			}
		}
	}
}
