package justfatlard.moredoor;

import java.util.UUID;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.WorkRightsApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Door locks hold against workers (a copper golem, an NPC) as against their owner, asked by the
 * owner's id. Doors swing for any mob that asks, so without this a worker walks through every
 * locked door. A worker nobody owns opens only a public lock and breaks no locked door.
 */
public final class WorkerLocks {
	private WorkerLocks() {}

	public static void register() {
		PandoricalApi.workRights().register(new WorkRightsApi.Rights() {
			@Override
			public boolean refusesDoor(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
				return refuses(level, owner, pos, state, DoorLocks.Use.OPEN);
			}

			@Override
			public boolean refusesBreaking(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state) {
				return refuses(level, owner, pos, state, DoorLocks.Use.ALTER);
			}
		});
	}

	private static boolean refuses(ServerLevel level, @Nullable UUID owner, BlockPos pos, BlockState state, DoorLocks.Use use) {
		DoorLocks locks = DoorLocks.get(level);
		for (BlockPos leaf : DoorBank.leavesOf(level, pos, state)) {
			DoorLocks.Lock lock = locks.lockAt(leaf);
			if (lock == null) continue;
			if (owner == null ? use != DoorLocks.Use.OPEN || !lock.isPublic() : !lock.permits(owner, use)) return true;
		}
		return false;
	}
}
