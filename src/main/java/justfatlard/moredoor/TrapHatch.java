package justfatlard.moredoor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.jspecify.annotations.Nullable;

/**
 * A full rectangle of trapdoors that moves as one piece, and where each of them stands on the way.
 *
 * <p>Squares are counted {@code c} along the hinge and {@code d} away from it. Lying flat, the hinge
 * is the edge the trapdoors' facing points away from, and {@code d} runs the way they face.
 * Standing {@code upright} against a wall, {@code d} runs up.
 *
 * <p>A frame is where every square stands at one moment: 0 is where the hatch lives, the last is
 * all the way open. A leaf has nothing between, for the reason a mega door has nothing: part way
 * round it lies across the corners of its squares, and blocks cannot.
 *
 * @param slide the way it slides; empty for one on a hinge
 * @param flaps whether every trapdoor turns in its own square instead, as the game's own do
 * @param origin square (0, 0), shut
 */
public record TrapHatch(Optional<Direction> slide, boolean flaps, Direction facing, Half half, boolean upright,
		BlockPos origin, int width, int depth) {
	static final Codec<TrapHatch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Direction.CODEC.optionalFieldOf("slide").forGetter(TrapHatch::slide),
		Codec.BOOL.optionalFieldOf("flaps", false).forGetter(TrapHatch::flaps),
		Direction.CODEC.fieldOf("facing").forGetter(TrapHatch::facing),
		Codec.BOOL.xmap(top -> top ? Half.TOP : Half.BOTTOM, half -> half == Half.TOP).fieldOf("top").forGetter(TrapHatch::half),
		Codec.BOOL.optionalFieldOf("upright", false).forGetter(TrapHatch::upright),
		BlockPos.CODEC.fieldOf("origin").forGetter(TrapHatch::origin),
		Codec.INT.fieldOf("width").forGetter(TrapHatch::width),
		Codec.INT.fieldOf("depth").forGetter(TrapHatch::depth)
	).apply(instance, TrapHatch::new));

	/** These squares as one hatch hung the way {@code like} is, or null when they fill no rectangle. */
	static @Nullable TrapHatch of(Collection<BlockPos> squares, BlockState like, @Nullable Direction slide) {
		return of(squares, like.getValue(TrapDoorBlock.FACING), like.getValue(TrapDoorBlock.HALF),
			like.getValue(TrapDoorBlock.OPEN), slide);
	}

	static @Nullable TrapHatch of(Collection<BlockPos> squares, Direction facing, Half half, boolean upright,
			@Nullable Direction slide) {
		Direction along = facing.getClockWise(), out = upright ? Direction.UP : facing;
		int minC = Integer.MAX_VALUE, maxC = Integer.MIN_VALUE, minD = Integer.MAX_VALUE, maxD = Integer.MIN_VALUE;
		BlockPos any = null;
		for (BlockPos square : squares) {
			any = square;
			int c = count(square, along), d = count(square, out);
			minC = Math.min(minC, c);
			maxC = Math.max(maxC, c);
			minD = Math.min(minD, d);
			maxD = Math.max(maxD, d);
		}
		if (any == null) return null;
		int width = maxC - minC + 1, depth = maxD - minD + 1;
		if (width * depth != squares.size()) return null;
		BlockPos origin = any.relative(along, minC - count(any, along)).relative(out, minD - count(any, out)).immutable();
		return new TrapHatch(Optional.ofNullable(slide), slide == null && depth == 1, facing, half, upright, origin, width, depth);
	}

	private static int count(BlockPos pos, Direction way) {
		return pos.getX() * way.getStepX() + pos.getY() * way.getStepY() + pos.getZ() * way.getStepZ();
	}

	/** The same squares, each turning where it lies. */
	TrapHatch inPlace() {
		return new TrapHatch(slide, true, facing, half, upright, origin, width, depth);
	}

	/** The same hatch turned, with its square (0, 0) here. */
	TrapHatch from(BlockPos origin, Rotation turned) {
		return new TrapHatch(slide.map(turned::rotate), flaps, turned.rotate(facing), half, upright, origin, width, depth);
	}

	/** Whether this is a leaf, which swings out as one piece. */
	boolean swings() {
		return slide.isEmpty() && !flaps;
	}

	public int size() {
		return width * depth;
	}

	/** The last frame: all the way open. */
	public int frames() {
		if (slide.isEmpty()) return 1;
		return slide.get().getAxis() == facing.getClockWise().getAxis() ? width : depth;
	}

	/** Where square {@code i} stands at this frame. */
	public BlockPos at(int i, int frame) {
		int c = i / depth, d = i % depth;
		BlockPos row = origin.relative(facing.getClockWise(), c);
		if (swings() && frame > 0) return row.relative(half == Half.TOP ? Direction.DOWN : Direction.UP, d);
		BlockPos home = row.relative(upright ? Direction.UP : facing, d);
		return slide.isPresent() ? home.relative(slide.get(), frame) : home;
	}

	/** Every square at this frame, in order. */
	public List<BlockPos> squares(int frame) {
		List<BlockPos> all = new ArrayList<>(size());
		for (int i = 0; i < size(); i++) all.add(at(i, frame));
		return all;
	}

	/** Squares a leaf turns through without coming to rest on. */
	List<BlockPos> sweep() {
		List<BlockPos> swept = new ArrayList<>();
		if (!swings()) return swept;
		for (int c = 0; c < width; c++) {
			swept.addAll(Sweep.quarter(at(c * depth, 0), facing, half == Half.TOP ? Direction.DOWN : Direction.UP, depth - 1));
		}
		return swept;
	}

	/** What a trapdoor of this hatch is at this frame: turned on a hinge, unchanged on a slide. */
	BlockState state(BlockState was, int frame) {
		if (slide.isPresent()) return was.setValue(TrapDoorBlock.OPEN, upright);
		return was.setValue(TrapDoorBlock.OPEN, frame > 0).setValue(TrapDoorBlock.FACING, facing);
	}
}
