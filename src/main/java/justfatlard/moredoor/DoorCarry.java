package justfatlard.moredoor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jspecify.annotations.Nullable;

/**
 * For a mod that picks doors up and sets them down somewhere else, as a ship does: a door's lock and
 * the way it hangs are kept by where it stands, so they have to be taken off there and put back on
 * where it lands. Big Boats calls this by name.
 */
public final class DoorCarry {
	private DoorCarry() {}

	private record Carried(Optional<DoorLocks.Lock> lock, Optional<Swing> slide, boolean detached) {
		static final Codec<Carried> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			DoorLocks.Lock.CODEC.optionalFieldOf("lock").forGetter(Carried::lock),
			Codec.STRING.xmap(Swing::parse, Swing::name).optionalFieldOf("slide").forGetter(Carried::slide),
			Codec.BOOL.optionalFieldOf("detached", false).forGetter(Carried::detached)
		).apply(instance, Carried::new));
	}

	/**
	 * Take off what is kept for the door half standing here, while it still stands. Asked of both
	 * halves; what there is comes with the lower one.
	 *
	 * @return null when there is nothing to carry
	 */
	public static @Nullable CompoundTag lift(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof DoorBlock)) return null;
		DoorSwings swings = DoorSwings.get(level);
		if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
			swings.leave(level, pos);
			return null;
		}

		BlockPos home = swings.homeOf(pos);
		Swing swing = swings.settingOf(home, state);
		Carried carried = new Carried(Optional.ofNullable(DoorLocks.get(level).take(pos)),
			swing.isSlide() ? Optional.of(swing) : Optional.empty(), swings.isDetached(home));
		swings.forgetSetting(level, home);
		swings.setDetached(level, home, false);
		swings.leave(level, pos);
		if (carried.lock().isEmpty() && carried.slide().isEmpty() && !carried.detached()) return null;
		return (CompoundTag) Carried.CODEC.encodeStart(NbtOps.INSTANCE, carried).getOrThrow();
	}

	/** A door's lower half set down here with what {@link #lift} took off it; null clears whatever was kept for this spot. */
	public static void lay(ServerLevel level, BlockPos foot, @Nullable CompoundTag tag) {
		Carried carried = tag == null ? null : Carried.CODEC.parse(NbtOps.INSTANCE, tag)
			.resultOrPartial(problem -> Main.LOGGER.warn("What a door carried to {} was dropped: {}", foot, problem))
			.orElse(null);
		DoorLocks locks = DoorLocks.get(level);
		DoorSwings swings = DoorSwings.get(level);
		locks.forget(foot);
		swings.forgetSetting(level, foot);
		swings.setDetached(level, foot, false);
		if (carried == null) return;
		carried.lock().ifPresent(lock -> locks.put(foot, lock));
		carried.slide().ifPresent(slide -> swings.setSetting(level, foot, slide));
		if (carried.detached()) swings.setDetached(level, foot, true);
	}

	/** Whether a lock keeps this player from opening the door here, telling them so if it does. */
	public static boolean turnsAway(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
		DoorLocks locks = DoorLocks.get(level);
		if (!locks.refuses(player, level, pos, state)) return false;
		DoorInteraction.refuse(level, player, locks, pos, state);
		return true;
	}
}
