package justfatlard.moredoor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * What a trapdoor cannot say about itself: that it slides and which way, and, for a hatch standing
 * open, which squares it is and where they live.
 *
 * <p>A trapdoor taken out of an open hatch, however it went, leaves it, and what is left still goes
 * home. The hatch is not forgotten whole: its blocks would be left hanging in the air.
 */
public final class TrapSwings extends SavedData {
	/** A hatch that is not at home: what it is, how far it has gone, and which of its squares are still there. */
	public static final class Standing {
		public final TrapHatch hatch;
		/** The same for every leaf opened by one click, so the next one shuts them all. */
		final long together;
		int frame;
		private final BitSet here;
		/** Stopped part way with nowhere to go, until somebody uses it. */
		boolean stuck;

		public Standing(TrapHatch hatch, long together, int frame) {
			this(hatch, together, frame, null);
		}

		private Standing(TrapHatch hatch, long together, int frame, @Nullable List<Integer> here) {
			this.hatch = hatch;
			this.together = together;
			this.frame = frame;
			this.here = new BitSet(hatch.size());
			if (here == null) this.here.set(0, hatch.size());
			else for (int i : here) if (i >= 0 && i < hatch.size()) this.here.set(i);
		}

		public int frame() {
			return frame;
		}

		boolean has(int i) {
			return here.get(i);
		}

		boolean isEmpty() {
			return here.isEmpty();
		}

		private List<Integer> left() {
			return here.stream().boxed().toList();
		}

		/** Where the squares still in this hatch stand at a frame. */
		List<BlockPos> squares(int at) {
			List<BlockPos> squares = new ArrayList<>(here.cardinality());
			for (int i = here.nextSetBit(0); i >= 0; i = here.nextSetBit(i + 1)) squares.add(hatch.at(i, at));
			return squares;
		}

		static final Codec<Standing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			TrapHatch.CODEC.fieldOf("hatch").forGetter(standing -> standing.hatch),
			Codec.LONG.fieldOf("together").forGetter(standing -> standing.together),
			Codec.INT.fieldOf("frame").forGetter(standing -> standing.frame),
			Codec.INT.listOf().fieldOf("squares").forGetter(Standing::left)
		).apply(instance, Standing::new));
	}

	private record Setting(long pos, Direction slide) {
		static final Codec<Setting> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("pos").forGetter(Setting::pos),
			Direction.CODEC.fieldOf("slide").forGetter(Setting::slide)
		).apply(instance, Setting::new));
	}

	public static final Codec<TrapSwings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Setting.CODEC.listOf().optionalFieldOf("slides", List.of()).forGetter(TrapSwings::settings),
		Standing.CODEC.listOf().optionalFieldOf("open", List.of()).forGetter(swings -> swings.standing)
	).apply(instance, TrapSwings::new));
	private static final SavedDataType<TrapSwings> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(Main.MOD_ID, "trap_swings"), TrapSwings::new, CODEC, DataFixTypes.LEVEL);

	/** Trapdoors that slide, by where they live. */
	private final Map<Long, Direction> slides = new HashMap<>();
	private final List<Standing> standing = new ArrayList<>();
	/** Every square of every hatch not at home, by where it stands now. */
	private final Map<Long, Standing> squares = new HashMap<>();

	private TrapSwings() {}

	private TrapSwings(List<Setting> settings, List<Standing> standing) {
		for (Setting setting : settings) this.slides.put(setting.pos(), setting.slide());
		for (Standing each : standing) {
			if (each.isEmpty()) continue;
			this.standing.add(each);
			for (BlockPos square : each.squares(each.frame)) this.squares.put(square.asLong(), each);
		}
	}

	private List<Setting> settings() {
		List<Setting> out = new ArrayList<>(slides.size());
		slides.forEach((pos, slide) -> out.add(new Setting(pos, slide)));
		return out;
	}

	public static TrapSwings get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** The way a trapdoor living here slides, or null for one on its hinge. */
	public @Nullable Direction slideOf(BlockPos home) {
		return slides.get(home.asLong());
	}

	public void setSlide(BlockPos home, @Nullable Direction slide) {
		Direction was = slide == null ? slides.remove(home.asLong()) : slides.put(home.asLong(), slide);
		if (was != slide) setDirty();
	}

	/** The hatch a trapdoor here is part of while it is not at home, or null. */
	public @Nullable Standing at(BlockPos pos) {
		return squares.get(pos.asLong());
	}

	public List<Standing> standing() {
		return List.copyOf(standing);
	}

	/** Every leaf that opened together with this one and is still open, this one first. */
	List<Standing> with(Standing one) {
		List<Standing> all = new ArrayList<>();
		all.add(one);
		for (Standing other : standing) if (other != one && other.together == one.together) all.add(other);
		return all;
	}

	/** Write down that this hatch now stands at {@code frame}; at home it is an ordinary hatch again. */
	public void stand(Standing hatch, int frame) {
		for (BlockPos square : hatch.squares(hatch.frame)) squares.remove(square.asLong(), hatch);
		standing.remove(hatch);
		hatch.frame = frame;
		if (frame > 0 && !hatch.isEmpty()) {
			standing.add(hatch);
			for (BlockPos square : hatch.squares(frame)) squares.put(square.asLong(), hatch);
		}
		setDirty();
	}

	/** Square {@code i} of a hatch set down away from home, beside whichever of its others are down already. */
	void join(TrapHatch hatch, long together, int frame, int i) {
		Standing into = null;
		for (Standing each : standing) {
			if (each.together == together && each.frame == frame && each.hatch.equals(hatch)) into = each;
		}
		if (into == null) {
			into = new Standing(hatch, together, frame, List.of());
			standing.add(into);
		}
		into.here.set(i);
		squares.put(hatch.at(i, frame).asLong(), into);
		setSlide(hatch.at(i, 0), hatch.slide().orElse(null));
		setDirty();
	}

	/** Square {@code i} of this hatch is there no longer; its slide goes with it. */
	void lose(Standing hatch, int i) {
		if (!hatch.here.get(i)) return;
		squares.remove(hatch.hatch.at(i, hatch.frame).asLong(), hatch);
		hatch.here.clear(i);
		setSlide(hatch.hatch.at(i, 0), null);
		if (hatch.isEmpty()) standing.remove(hatch);
		setDirty();
	}

	/** The trapdoor here is gone, whatever took it, and with it whatever was kept about it. */
	public void forget(BlockPos pos) {
		Standing hatch = at(pos);
		if (hatch == null) {
			setSlide(pos, null);
			return;
		}
		for (int i = 0; i < hatch.hatch.size(); i++) {
			if (hatch.has(i) && hatch.hatch.at(i, hatch.frame).equals(pos)) lose(hatch, i);
		}
	}
}
