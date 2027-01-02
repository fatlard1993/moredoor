package justfatlard.moredoor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** What everything that moves its blocks here shares: doors, gates and hatches. */
final class Sweep {
	private Sweep() {}

	/** Told to clients, no shape updates: squares in mid-move must not be judged half a door. */
	static final int MOVE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** How long something that hit a block stays against it before it comes back. */
	static final int HIT_TICKS = 6;

	/**
	 * The inside of the quarter circle a leaf turns through about {@code hinge}, from lying along
	 * {@code back} to standing along {@code out}, its outermost block {@code reach} blocks off.
	 */
	static List<BlockPos> quarter(BlockPos hinge, Direction back, Direction out, int reach) {
		List<BlockPos> swept = new ArrayList<>();
		for (int a = 1; a <= reach; a++) {
			for (int f = 1; f <= reach; f++) {
				if (a * a + f * f <= reach * reach) swept.add(hinge.relative(back, a).relative(out, f));
			}
		}
		return swept;
	}

	/**
	 * The knock and the chips off the block, and nothing in words. Something stopped against a
	 * block is as often somebody's mechanism, a slide held shut to close itself again, as it is a
	 * door in trouble, and a mechanism that narrates itself every cycle is worse than one that
	 * says nothing.
	 */
	static void struck(ServerLevel level, BlockPos at) {
		BlockState wall = level.getBlockState(at);
		wall.getSounds(level).hitSound().ifPresent(sound -> level.playSound(null, at, sound.value(), SoundSource.BLOCKS, 1.0F, 0.8F));
		if (!wall.isAir()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wall),
				at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
		}
	}
}
