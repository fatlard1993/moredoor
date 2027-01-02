package justfatlard.moredoor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What {@link DoorCarry} is for a door, for a trapdoor: its slide, and the way home of a hatch that
 * stands open. Everything is kept as it lies from the trapdoor itself and turned by as much as the
 * trapdoor has been, so a ship may land facing another way. Big Boats calls this by name.
 */
public final class HatchCarry {
	private HatchCarry() {}

	/** Which square of an open hatch a trapdoor is, and where that hatch and the one it is named by lie from it. */
	private record Away(TrapHatch hatch, BlockPos together, int frame, int square) {
		static final Codec<Away> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			TrapHatch.CODEC.fieldOf("hatch").forGetter(Away::hatch),
			BlockPos.CODEC.fieldOf("together").forGetter(Away::together),
			Codec.INT.fieldOf("frame").forGetter(Away::frame),
			Codec.INT.fieldOf("square").forGetter(Away::square)
		).apply(instance, Away::new));
	}

	private record Carried(Direction facing, Optional<Direction> slide, Optional<Away> away) {
		static final Codec<Carried> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Direction.CODEC.fieldOf("facing").forGetter(Carried::facing),
			Direction.CODEC.optionalFieldOf("slide").forGetter(Carried::slide),
			Away.CODEC.optionalFieldOf("away").forGetter(Carried::away)
		).apply(instance, Carried::new));
	}

	/** Take off what is kept for the trapdoor standing here, while it still stands; null when there is nothing to carry. */
	public static @Nullable CompoundTag lift(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof TrapDoorBlock)) return null;
		TrapSwings swings = TrapSwings.get(level);
		TrapSwings.Standing standing = swings.at(pos);
		Optional<Away> away = Optional.empty();
		if (standing != null) {
			TrapHatch hatch = standing.hatch;
			for (int i = 0; i < hatch.size(); i++) {
				if (!standing.has(i) || !hatch.at(i, standing.frame()).equals(pos)) continue;
				away = Optional.of(new Away(hatch.from(hatch.origin().subtract(pos), Rotation.NONE),
					BlockPos.of(standing.together).subtract(pos), standing.frame(), i));
			}
		}
		Optional<Direction> slide = standing == null ? Optional.ofNullable(swings.slideOf(pos)) : Optional.empty();
		swings.forget(pos);
		if (slide.isEmpty() && away.isEmpty()) return null;
		return (CompoundTag) Carried.CODEC.encodeStart(NbtOps.INSTANCE, new Carried(state.getValue(TrapDoorBlock.FACING), slide, away)).getOrThrow();
	}

	/** A trapdoor set down here with what {@link #lift} took off it; null clears whatever was kept for this spot. */
	public static void lay(ServerLevel level, BlockPos pos, @Nullable CompoundTag tag) {
		TrapSwings swings = TrapSwings.get(level);
		swings.forget(pos);
		BlockState state = level.getBlockState(pos);
		if (tag == null || !(state.getBlock() instanceof TrapDoorBlock)) return;
		Carried carried = Carried.CODEC.parse(NbtOps.INSTANCE, tag)
			.resultOrPartial(problem -> Main.LOGGER.warn("What a trapdoor carried to {} was dropped: {}", pos, problem))
			.orElse(null);
		if (carried == null) return;
		Rotation turned = between(carried.facing(), state.getValue(TrapDoorBlock.FACING));
		carried.slide().ifPresent(slide -> swings.setSlide(pos, turned.rotate(slide)));
		carried.away().ifPresent(away -> {
			TrapHatch hatch = away.hatch().from(pos.offset(away.hatch().origin().rotate(turned)), turned);
			if (away.square() < 0 || away.square() >= hatch.size() || !hatch.at(away.square(), away.frame()).equals(pos)) {
				Main.LOGGER.warn("An open hatch's trapdoor set down at {} does not fit the hatch it came from, and stays as it is", pos);
				return;
			}
			swings.join(hatch, pos.offset(away.together().rotate(turned)).asLong(), away.frame(), away.square());
		});
	}

	private static Rotation between(Direction was, Direction now) {
		for (Rotation rotation : Rotation.values()) if (rotation.rotate(was) == now) return rotation;
		return Rotation.NONE;
	}
}
