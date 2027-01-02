package justfatlard.moredoor.gametest;

import static justfatlard.moredoor.gametest.Hatches.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import justfatlard.moredoor.HatchCarry;
import justfatlard.moredoor.TrapBank;
import justfatlard.moredoor.TrapSwings;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * A hatch picked up and set down elsewhere, as a ship does with its own, still knows its way home and
 * its slide whichever way it is turned, and leaves neither behind. Aboard a ship under way, where there
 * is no land, a trapdoor is the game's own to turn.
 */
public final class HatchesCarried implements FabricClientGameTest {
	private static final BlockState SOUTH_LOW = trapdoor(Blocks.OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, "moredoor-justfatlard", session -> {
			for (Rotation turned : Rotation.values()) {
				session.onServer(server -> open(session.player(), turned));
				session.onServer(server -> shutButSliding(session.player(), turned));
			}
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos sea = new BlockPos(20_000_000, 100, 20_000_000);
				check(level.getChunkSource().getChunkNow(sea.getX() >> 4, sea.getZ() >> 4) == null, "there is land where there should be none: the scene is wrong");
				check(!TrapBank.toggled(level, sea, SOUTH_LOW, session.player()), "a trapdoor used aboard a ship under way was kept from opening");
				check(!TrapBank.powerChanged(level, sea, SOUTH_LOW), "a signal to a trapdoor aboard a ship under way was kept from it");
			});
			System.out.println("[moredoor test] PASSED HatchesCarried");
		});
	}

	/** A leaf standing open, two wide and three deep, lands turned and lies down where it would have lain. */
	private static void open(ServerPlayer player, Rotation turned) {
		ServerLevel level = player.level();
		BlockPos at = clear(player);
		Set<BlockPos> laid = lay(level, at, 2, 3, SOUTH_LOW);
		use(player, at);
		stands(level, at, wall(at, 2, 3), true, "a leaf, opened before it is carried");
		carry(level, at, turned);
		stands(level, at, turned(at, wall(at, 2, 3), turned), true, "an open leaf set down " + turned);
		use(player, turned(at, at.above(2), turned));
		stands(level, at, turned(at, laid, turned), false, "an open leaf set down " + turned + " and shut");
	}

	private static void shutButSliding(ServerPlayer player, Rotation turned) {
		ServerLevel level = player.level();
		BlockPos at = clear(player);
		for (BlockPos each : lay(level, at, 2, 1, SOUTH_LOW)) TrapSwings.get(level).setSlide(each, Direction.EAST);
		carry(level, at, turned);
		for (BlockPos square : new BlockPos[] {at, at.east()}) {
			BlockPos now = turned(at, square, turned);
			Direction slide = TrapSwings.get(level).slideOf(now);
			check(slide == turned.rotate(Direction.EAST), "a sliding hatch set down " + turned + " slides " + slide);
			HatchCarry.lay(level, now, null);
			check(TrapSwings.get(level).slideOf(now) == null, "a trapdoor carrying nothing took what was kept for the spot");
		}
	}

	/** All of them up, each asked first, and then all down about the same corner. */
	private static void carry(ServerLevel level, BlockPos at, Rotation turned) {
		List<BlockPos> from = new ArrayList<>(standing(level, at));
		List<CompoundTag> carried = new ArrayList<>();
		List<BlockState> states = new ArrayList<>();
		for (BlockPos pos : from) {
			carried.add(HatchCarry.lift(level, pos));
			check(carried.getLast() != null, "nothing was lifted off a trapdoor of a hatch that slides or stands open");
			states.add(level.getBlockState(pos));
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			check(TrapSwings.get(level).at(pos) == null && TrapSwings.get(level).slideOf(pos) == null, "a hatch carried off left something behind");
		}
		for (int i = 0; i < from.size(); i++) {
			BlockPos to = turned(at, from.get(i), turned);
			level.setBlock(to, states.get(i).rotate(turned), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			HatchCarry.lay(level, to, carried.get(i));
		}
	}

	private static BlockPos turned(BlockPos about, BlockPos pos, Rotation turned) {
		return about.offset(pos.subtract(about).rotate(turned));
	}

	private static Set<BlockPos> turned(BlockPos about, Set<BlockPos> squares, Rotation turned) {
		Set<BlockPos> out = new LinkedHashSet<>();
		for (BlockPos square : squares) out.add(turned(about, square, turned));
		return out;
	}
}
