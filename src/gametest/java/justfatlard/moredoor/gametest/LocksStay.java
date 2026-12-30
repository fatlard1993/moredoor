package justfatlard.moredoor.gametest;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import justfatlard.moredoor.DoorLocks;
import justfatlard.moredoor.DoorSwings;
import justfatlard.moredoor.Swing;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A door's lock is its owner's to change, on every leaf, and a wide locked door that slides stays
 * locked, slid open and slid shut, whichever way it goes.
 */
public final class LocksStay implements FabricClientGameTest {
	private static final int WIDE = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				ServerPlayer owner = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "DoorOwner"));
				ServerPlayer other = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "SomebodyElse"));
				BlockPos a = session.player().blockPosition().above(10);
				BlockPos b = a.east();
				place(level, a);
				DoorLocks locks = DoorLocks.get(level);
				locks.lock(owner, level, a, level.getBlockState(a));
				place(level, b);
				for (String said : new String[] {"doors lock", "doors unlock", "doors allow SomebodyElse"}) {
					command(server, other, b, said);
					check(owns(locks, a, owner) && locks.lockAt(a).allowed().isEmpty() && locks.lockAt(b) == null, "after somebody else said " + said + " at the leaf beside it: "
						+ locks.lockAt(a) + " and " + locks.lockAt(b));
				}
				for (String said : new String[] {"doors lock", "doors unlock", "doors allow SomebodyElse"}) {
					command(server, other, a, said);
					check(owns(locks, a, owner) && locks.lockAt(a).allowed().isEmpty(), "after somebody else said " + said + " at the locked leaf: " + locks.lockAt(a));
				}
				command(server, owner, b, "doors lock");
				check(owns(locks, a, owner) && owns(locks, b, owner), "its owner could not lock the new leaf too: " + locks.lockAt(b));
				command(server, owner, a, "doors unlock");
				check(locks.lockAt(a) == null && locks.lockAt(b) == null, "its owner could not unlock it");
			});

			for (Swing slide : new Swing[] {Swing.SLIDE_LEFT, Swing.SLIDE_RIGHT}) {
				BlockPos[] first = new BlockPos[1];
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					ServerPlayer player = session.player();
					BlockPos at = first[0] = player.blockPosition().south(3).above(slide == Swing.SLIDE_LEFT ? 0 : 5);
					for (int i = 0; i < WIDE; i++) {
						place(level, at.east(i));
						DoorSwings.get(level).setSetting(level, at.east(i), slide);
					}
					DoorLocks.get(level).lock(player, level, at, level.getBlockState(at));
					check(count(level, at) == WIDE, slide + ": " + count(level, at) + " locks on " + WIDE + " leaves to begin with");
					use(player, level, at);
				});
				context.waitTicks(60);
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					check(!level.getBlockState(first[0]).is(Blocks.OAK_DOOR) || !level.getBlockState(first[0].east(WIDE - 1)).is(Blocks.OAK_DOOR), slide + ": the door never slid: the scene is wrong");
					check(count(level, first[0]) == WIDE, slide + ": slid open, " + count(level, first[0]) + " locks on " + WIDE + " leaves");
					for (int x = -WIDE; x < WIDE * 2; x++) {
						BlockPos foot = first[0].east(x);
						if (level.getBlockState(foot).is(Blocks.OAK_DOOR)) {
							use(session.player(), level, foot);
							break;
						}
					}
				});
				context.waitTicks(60);
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					for (int i = 0; i < WIDE; i++) {
						check(level.getBlockState(first[0].east(i)).is(Blocks.OAK_DOOR), slide + ": leaf " + i + " never came back: the scene is wrong");
						check(DoorLocks.get(level).lockAt(first[0].east(i)) != null, slide + ": leaf " + i + " is shut again without its lock");
					}
				});
			}
			System.out.println("[moredoor test] PASSED LocksStay");
		});
	}

	/** Said by this player, standing in front of the door and looking at it. */
	private static void command(net.minecraft.server.MinecraftServer server, ServerPlayer player, BlockPos door, String said) {
		player.snapTo(door.getX() + 0.5, door.getY(), door.getZ() - 1.5, 0, 0);
		player.setYHeadRot(0); // a stand-in's head starts turned any way at all, and it looks where its head does
		HitResult seen = player.pick(5, 1, false);
		check(seen instanceof BlockHitResult hit && (hit.getBlockPos().equals(door) || hit.getBlockPos().equals(door.above())), "the player is not looking at the door: the scene is wrong");
		server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), said);
	}

	private static boolean owns(DoorLocks locks, BlockPos foot, ServerPlayer player) {
		return locks.lockAt(foot) != null && locks.lockAt(foot).owner().equals(player.getUUID());
	}

	/** The locks on doors along this row, wherever along it they have slid to. */
	private static int count(ServerLevel level, BlockPos first) {
		int locked = 0;
		for (int x = -WIDE; x < WIDE * 2; x++) {
			BlockPos foot = first.east(x);
			if (level.getBlockState(foot).is(Blocks.OAK_DOOR) && DoorLocks.get(level).lockAt(foot) != null) locked++;
		}
		return locked;
	}

	private static void place(ServerLevel level, BlockPos foot) {
		var door = Blocks.OAK_DOOR.defaultBlockState();
		level.setBlock(foot.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		level.setBlock(foot, door, Block.UPDATE_CLIENTS);
		level.setBlock(foot.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
	}

	private static void use(ServerPlayer player, ServerLevel level, BlockPos door) {
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(door), Direction.NORTH, door, false));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
