package justfatlard.moredoor.gametest;

import justfatlard.moredoor.DoorInteraction;
import justfatlard.moredoor.DoorLocks;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A locked door opens for no lever and no villager, one leaf or two; left open to everyone it does
 * again, and a locked iron door still answers redstone. A door placed where a locked one fell has
 * no lock of its own.
 */
public final class LocksHeedHands implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				DoorLocks locks = DoorLocks.get(level);
				Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				BlockPos at = player.blockPosition().above(12);

				for (int wide = 1; wide <= 2; wide++) {
					BlockPos foot = at.south(wide * 4);
					for (int i = 0; i < wide; i++) place(level, foot.east(i), Blocks.OAK_DOOR);
					String which = wide + " wide, ";
					locks.lock(player, level, foot, level.getBlockState(foot));
					power(level, foot, true);
					check(!open(level, foot), which + "a signal opened a locked door");
					power(level, foot, false);
					villages(level, villager, foot);
					check(!open(level, foot), which + "a villager opened a locked door");

					locks.publish(level, foot, level.getBlockState(foot), true);
					power(level, foot, true);
					check(open(level, foot), which + "a signal does not open a door left open to everyone");
				}

				BlockPos iron = at.south(12);
				place(level, iron, Blocks.IRON_DOOR);
				locks.lock(player, level, iron, level.getBlockState(iron));
				power(level, iron, true);
				check(open(level, iron), "a signal does not open a locked iron door, so nothing can");

				BlockPos fallen = at.south(16);
				place(level, fallen, Blocks.OAK_DOOR);
				locks.lock(player, level, fallen, level.getBlockState(fallen));
				level.setBlock(fallen.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(fallen, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				ItemStack door = new ItemStack(Items.OAK_DOOR);
				player.setItemInHand(InteractionHand.MAIN_HAND, door);
				player.gameMode.useItemOn(player, level, door, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(fallen.below()).add(0, 0.5, 0), Direction.UP, fallen.below(), false));
				check(level.getBlockState(fallen).is(Blocks.OAK_DOOR), "the new door was not placed: the scene is wrong");
				check(locks.lockAt(fallen) == null, "a new door is locked by the one that stood there before");
			});
			System.out.println("[moredoor test] PASSED LocksHeedHands");
		});
	}

	private static void place(ServerLevel level, BlockPos foot, Block block) {
		var door = block.defaultBlockState();
		level.setBlock(foot.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		level.setBlock(foot, door, Block.UPDATE_CLIENTS);
		level.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
	}

	private static void power(ServerLevel level, BlockPos foot, boolean on) {
		level.setBlockAndUpdate(foot.west(), (on ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
	}

	private static void villages(ServerLevel level, Villager villager, BlockPos foot) {
		((DoorBlock) level.getBlockState(foot).getBlock()).setOpen(villager, level, level.getBlockState(foot), foot, true);
	}

	private static boolean open(ServerLevel level, BlockPos foot) {
		return !(level.getBlockState(foot).getBlock() instanceof DoorBlock)
			|| justfatlard.moredoor.DoorSwing.isMoving(level, foot) || DoorInteraction.isOpen(level, foot, level.getBlockState(foot));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
