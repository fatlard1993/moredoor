package justfatlard.moredoor.gametest;

import justfatlard.moredoor.DoorSwings;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Two single doors hung on opposite sides, meeting in the middle, are a double door: a click on
 * either opens both, and the next closes both.
 */
public final class PairOpensTogether implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.command("gamemode survival");
			for (DoorHingeSide first : DoorHingeSide.values()) {
				for (int clicked = 0; clicked < 2; clicked++) {
					int which = clicked;
					session.onServer(server -> {
						ServerPlayer player = session.player();
						ServerLevel level = server.overworld();
						BlockPos a = player.blockPosition().south(4).east(which * 4 + (first == DoorHingeSide.LEFT ? 0 : 10));
						BlockPos b = a.east();
						DoorHingeSide second = first == DoorHingeSide.LEFT ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT;
						placeDoor(level, a, first);
						placeDoor(level, b, second);
						String pair = first + "/" + second + ", clicking " + (which == 0 ? "the first" : "the second");
						BlockPos click = which == 0 ? a : b;
						use(player, level, click);
						check(open(level, a) && open(level, b), pair + ": opened " + open(level, a) + "/" + open(level, b));
						use(player, level, click);
						check(!open(level, a) && !open(level, b), pair + ": closed to " + open(level, a) + "/" + open(level, b));
					});
				}
			}
			// A leaf cut loose, then gone with nobody breaking it, and a new door placed by hand in
			// its spot: the new one is not the old one, and pairs.
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = server.overworld();
				BlockPos a = player.blockPosition().south(4).east(20);
				BlockPos b = a.east();
				placeDoor(level, a, DoorHingeSide.LEFT);
				placeDoor(level, b, DoorHingeSide.RIGHT);
				DoorSwings.get(level).setDetached(level, b, true);
				level.setBlock(b.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_DOOR));
				player.setShiftKeyDown(true);
				try {
					player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
						new BlockHitResult(Vec3.atCenterOf(b.below()).add(0, 0.5, 0), Direction.UP, b.below(), false));
				} finally {
					player.setShiftKeyDown(false);
				}
				check(level.getBlockState(b).is(Blocks.OAK_DOOR), "the replacement door was not placed");
				check(!DoorSwings.get(level).isDetached(b), "the replacement door came in cut loose");
				use(player, level, a);
				check(open(level, a) && open(level, b), "with a replacement: opened " + open(level, a) + "/" + open(level, b));
			});
			System.out.println("[moredoor test] PASSED PairOpensTogether");
		});
	}

	private static void placeDoor(ServerLevel level, BlockPos at, DoorHingeSide hinge) {
		BlockState door = Blocks.OAK_DOOR.defaultBlockState()
			.setValue(DoorBlock.FACING, Direction.NORTH)
			.setValue(DoorBlock.HINGE, hinge);
		level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(at.above(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(at, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_ALL);
		level.setBlock(at.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
	}

	private static boolean open(ServerLevel level, BlockPos at) {
		return level.getBlockState(at).getValue(DoorBlock.OPEN);
	}

	private static void use(ServerPlayer player, ServerLevel level, BlockPos door) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(door), Direction.NORTH, door, false));
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
