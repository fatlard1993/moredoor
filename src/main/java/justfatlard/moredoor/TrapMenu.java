package justfatlard.moredoor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * The menu behind a sneaking right-click on a trapdoor: which edge it hangs from, which way it
 * slides instead, and whether it sits at the top of its block or the bottom.
 *
 * <p>The edge and the half are things a trapdoor already has and neither can be changed once it is
 * placed. Vanilla decides the edge from where you were standing and the half from where on the
 * block you clicked, and if it guesses wrong the only fix is to break it and try the approach
 * again, which for a hatch of six means breaking six and getting all six right.
 *
 * <p>So it is set here instead, for the whole hatch at once. The edges are shown as the
 * player sees them rather than as compass directions, the same way the door menu shows its
 * corners: the near edge is the one by your feet. A slide goes near, far, left or right; standing
 * open against a wall, as a shutter does, its plane is the wall, and far and near are up and down.
 */
public final class TrapMenu {
	private TrapMenu() {}

	public static final String TYPE = "moredoor:trapdoor";

	private static final String NEAR = "hatch_near";
	private static final String FAR = "hatch_far";
	private static final String LEFT = "hatch_left";
	private static final String RIGHT = "hatch_right";
	private static final String[] EDGES = {LEFT, FAR, RIGHT, NEAR};

	private static final String[] SLIDES = {"hatch_slide_left", "hatch_slide_far", "hatch_slide_right", "hatch_slide_near"};

	private static final String TOP = "hatch_top";
	private static final String BOTTOM = "hatch_bottom";
	private static final String[] HALVES = {TOP, BOTTOM};

	private static final String AUTOCONNECT = "autoconnect";

	private static final int BUTTON = 24;
	private static final int GAP = 4;
	private static final int WIDTH = 176;
	private static final int EDGE_Y = 8;
	private static final int SLIDE_Y = EDGE_Y + BUTTON + GAP;
	private static final int HALF_Y = SLIDE_Y + BUTTON + GAP;
	private static final int LINK_Y = HALF_Y + BUTTON + 8;
	private static final int ROW = 20;
	private static final int HEIGHT = HALF_Y + BUTTON + 8;
	private static final int HEIGHT_LINKED = LINK_Y + ROW + 8;

	/** What a player has open: where the trapdoor lives, the way they look at it, and whether it stands against a wall. */
	private record Target(BlockPos pos, Direction toward, boolean upright, String screenId) {}

	private static final Map<UUID, Target> target = new ConcurrentHashMap<>();

	public static void register() {
		for (String edge : EDGES) {
			PandoricalApi.screens().onAction(TYPE, edge, (player, data) -> chooseEdge(player, edge));
		}
		for (String slide : SLIDES) {
			PandoricalApi.screens().onAction(TYPE, slide, (player, data) -> chooseSlide(player, slide));
		}
		for (String half : HALVES) {
			PandoricalApi.screens().onAction(TYPE, half, (player, data) -> chooseHalf(player, half));
		}
		PandoricalApi.screens().onAction(TYPE, AUTOCONNECT, (player, data) -> autoconnect(player));
		PandoricalApi.screens().onClose(TYPE, player -> target.remove(player.getUUID()));
		// A menu is only closed by its own close button: one still open when its player leaves,
		// or when the server stops, is forgotten here rather than kept.
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
			(handler, server) -> target.remove(handler.getPlayer().getUUID()));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
			server -> target.clear());
	}

	public static void open(ServerPlayer player, BlockPos pos, BlockState state) {
		ServerLevel level = player.level();
		// An open hatch is asked about where it lives, which is where its settings are kept.
		TrapSwings.Standing standing = TrapSwings.get(level).at(pos);
		BlockPos home = pos;
		boolean upright = standing != null ? standing.hatch.upright() : state.getValue(TrapDoorBlock.OPEN);
		if (standing != null) {
			int i = standing.hatch.squares(standing.frame()).indexOf(pos);
			if (i >= 0) home = standing.hatch.at(i, 0);
		}
		Direction toward = upright ? towardWall(player, pos, state) : player.getDirection();

		// Only where there is something to bring in: a trapdoor of the same kind touching this one
		// that is not already part of the same hatch. On a lone shutter the button would be a
		// button for nothing.
		boolean loose = false;
		if (standing == null) {
			Set<BlockPos> touching = TrapBank.touchingOf(level, pos, state), hung = hung(level, pos, state);
			if (touching == null || hung == null) return;
			loose = touching.size() > hung.size();
		}
		int height = loose ? HEIGHT_LINKED : HEIGHT;

		ScreenBuilder screen = new ScreenBuilder(TYPE).size(WIDTH, height).title("Trapdoor");
		screen.panel("frame", 0, 0, WIDTH, height, Map.of());

		Direction slide = TrapSwings.get(level).slideOf(home);
		String litEdge = slide == null ? edgeIdOf(state.getValue(TrapDoorBlock.FACING), toward) : null;
		int x = (WIDTH - EDGES.length * BUTTON - (EDGES.length - 1) * GAP) / 2;
		for (String edge : EDGES) {
			screen.button(edge, x, EDGE_Y, BUTTON, BUTTON, props(edge, edge.equals(litEdge)));
			x += BUTTON + GAP;
		}

		x = (WIDTH - SLIDES.length * BUTTON - (SLIDES.length - 1) * GAP) / 2;
		for (String each : SLIDES) {
			screen.button(each, x, SLIDE_Y, BUTTON, BUTTON, slideProps(each, upright, slide == wayOf(each, toward, upright)));
			x += BUTTON + GAP;
		}

		String litHalf = state.getValue(TrapDoorBlock.HALF) == Half.TOP ? TOP : BOTTOM;
		x = (WIDTH - HALVES.length * BUTTON - (HALVES.length - 1) * GAP) / 2;
		for (String half : HALVES) {
			screen.button(half, x, HALF_Y, BUTTON, BUTTON, props(half, half.equals(litHalf)));
			x += BUTTON + GAP;
		}

		if (loose) {
			screen.button(AUTOCONNECT, 8, LINK_Y, WIDTH - 16, ROW, Map.of(
				ComponentType.PROP_LABEL_KEY, "moredoor-justfatlard.trapdoor.autoconnect",
				ComponentType.PROP_TOOLTIP_KEY, "moredoor-justfatlard.trapdoor.autoconnect_tip"));
		}

		target.put(player.getUUID(), new Target(home, toward, upright, screen.screenId()));
		PandoricalApi.screens().open(player, screen.build());
	}

	private static Map<String, String> props(String id, boolean lit) {
		return Map.of(
			ComponentType.PROP_ICON, "moredoor-justfatlard:swing/" + id + (lit ? "_lit" : ""),
			ComponentType.PROP_STYLE, lit ? "pressed" : "default",
			ComponentType.PROP_TOOLTIP_KEY, "moredoor-justfatlard.trapdoor.set." + id);
	}

	/** A slide's picture; up a wall is drawn as far is, and down it as near. */
	private static Map<String, String> slideProps(String id, boolean upright, boolean lit) {
		return Map.of(
			ComponentType.PROP_ICON, "moredoor-justfatlard:swing/" + id + (lit ? "_lit" : ""),
			ComponentType.PROP_STYLE, lit ? "pressed" : "default",
			ComponentType.PROP_TOOLTIP_KEY, slideKey(id, upright));
	}

	private static String slideKey(String id, boolean upright) {
		String seen = upright ? id.replace("far", "up").replace("near", "down") : id;
		return "moredoor-justfatlard.trapdoor.set." + seen;
	}

	private static Direction wayOf(String slide, Direction toward, boolean upright) {
		return switch (slide) {
			case "hatch_slide_far" -> upright ? Direction.UP : toward;
			case "hatch_slide_near" -> upright ? Direction.DOWN : toward.getOpposite();
			case "hatch_slide_right" -> toward.getClockWise();
			default -> toward.getCounterClockWise();
		};
	}

	/**
	 * The way from the player to a trapdoor standing against a wall, square on to the wall: read from
	 * where they stand, so a glance along it does not turn the pictures round.
	 */
	private static Direction towardWall(ServerPlayer player, BlockPos pos, BlockState state) {
		Direction facing = state.getValue(TrapDoorBlock.FACING);
		double along = (pos.getX() + 0.5 - player.getX()) * facing.getStepX()
			+ (pos.getZ() + 0.5 - player.getZ()) * facing.getStepZ();
		return along >= 0 ? facing : facing.getOpposite();
	}

	/**
	 * A trapdoor hangs from the edge its facing points away from: a trapdoor facing north
	 * swings down from the south edge. Named here as the player sees it, with the near edge
	 * the one by their feet.
	 */
	private static String edgeIdOf(Direction facing, Direction toward) {
		Direction hangs = facing.getOpposite();
		if (hangs == toward) return FAR;
		if (hangs == toward.getOpposite()) return NEAR;
		return hangs == toward.getClockWise() ? RIGHT : LEFT;
	}

	private static Direction facingFor(String edge, Direction toward) {
		Direction hangs = switch (edge) {
			case FAR -> toward;
			case NEAR -> toward.getOpposite();
			case RIGHT -> toward.getClockWise();
			default -> toward.getCounterClockWise();
		};
		return hangs.getOpposite();
	}

	private static void chooseEdge(ServerPlayer player, String edge) {
		Target now = target.get(player.getUUID());
		if (now == null) return;
		apply(player, now, facingFor(edge, now.toward()), null);
	}

	private static void chooseHalf(ServerPlayer player, String half) {
		Target now = target.get(player.getUUID());
		if (now == null) return;
		apply(player, now, null, half.equals(TOP) ? Half.TOP : Half.BOTTOM);
	}

	/**
	 * Set which way the hatch slides, or, pressed on the one that is lit, hang it on its hinge again.
	 * It stays as it is, flat or against its wall, since that is the plane it slides in.
	 */
	private static void chooseSlide(ServerPlayer player, String slide) {
		Target now = target.get(player.getUUID());
		if (now == null || !settle(player, now)) return;
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(now.pos());
		if (!(state.getBlock() instanceof TrapDoorBlock)) return;
		Direction way = wayOf(slide, now.toward(), now.upright());
		if (state.getValue(TrapDoorBlock.OPEN) != now.upright()) return;
		Set<BlockPos> hatch = hung(level, now.pos(), state);
		if (hatch == null) return;
		TrapSwings swings = TrapSwings.get(level);
		boolean off = swings.slideOf(now.pos()) == way;
		for (BlockPos each : hatch) swings.setSlide(each, off ? null : way);
		level.playSound(null, now.pos(), SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 0.8F, 1.0F);
		player.sendOverlayMessage(Component.translatable(off
			? "moredoor-justfatlard.trapdoor.set." + edgeIdOf(state.getValue(TrapDoorBlock.FACING), now.toward())
			: slideKey(slide, now.upright())));
		refresh(player, now);
	}

	/** The trapdoors a choice is for: the leaf this one moves with, or what is hung the way it is and touches it. */
	private static Set<BlockPos> hung(ServerLevel level, BlockPos pos, BlockState state) {
		TrapBank.Bank bank = TrapBank.at(level, pos, state);
		if (bank == null) return null;
		for (TrapHatch leaf : bank.leaves()) {
			List<BlockPos> squares = leaf.squares(0);
			if (squares.contains(pos)) return new java.util.LinkedHashSet<>(squares);
		}
		return state.getValue(TrapDoorBlock.OPEN) ? TrapBank.drawnWith(level, pos, state) : TrapBank.bankOf(level, pos, state);
	}

	/** An open hatch is brought home before it is hung any other way: how it comes back must not change while it is out. */
	private static boolean settle(ServerPlayer player, Target now) {
		ServerLevel level = player.level();
		for (TrapSwings.Standing standing : TrapSwings.get(level).standing()) {
			if (!standing.hatch.squares(0).contains(now.pos())) continue;
			for (TrapSwings.Standing each : TrapSwings.get(level).with(standing)) {
				if (TrapMove.home(level, each)) continue;
				player.sendOverlayMessage(Component.translatable("moredoor-justfatlard.swing.blocked"));
				return false;
			}
			break;
		}
		return true;
	}

	/** Hang every trapdoor touching this one the way this one hangs, so they are one hatch. */
	private static void autoconnect(ServerPlayer player) {
		Target now = target.get(player.getUUID());
		if (now == null || !settle(player, now)) return;
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(now.pos());
		if (!(state.getBlock() instanceof TrapDoorBlock)) return;
		Set<BlockPos> touching = TrapBank.touchingOf(level, now.pos(), state);
		if (touching == null) return;

		TrapSwings swings = TrapSwings.get(level);
		Direction facing = state.getValue(TrapDoorBlock.FACING), slide = swings.slideOf(now.pos());
		Half half = state.getValue(TrapDoorBlock.HALF);
		int brought = 0;
		for (BlockPos each : touching) {
			BlockState there = level.getBlockState(each);
			if (there.getValue(TrapDoorBlock.FACING) == facing
					&& there.getValue(TrapDoorBlock.HALF) == half && swings.slideOf(each) == slide) continue;
			swings.setSlide(each, slide);
			level.setBlock(each, there
				.setValue(TrapDoorBlock.OPEN, false)
				.setValue(TrapDoorBlock.FACING, facing)
				.setValue(TrapDoorBlock.HALF, half), Block.UPDATE_ALL);
			brought++;
		}

		level.playSound(null, now.pos(), SoundEvents.ITEM_FRAME_ROTATE_ITEM,
			SoundSource.BLOCKS, 0.8F, 1.0F);
		player.sendOverlayMessage(Component.translatable(brought == 0
			? "moredoor-justfatlard.trapdoor.autoconnect_none"
			: "moredoor-justfatlard.trapdoor.autoconnected", brought));
		PandoricalApi.screens().close(player, TYPE);
	}

	/**
	 * Re-hang the hatch, closed.
	 *
	 * <p>Closed because an open trapdoor stands where its new edge is about to be, and a
	 * hatch that changed edge while open would be half in the floor and half out of it.
	 *
	 * <p>One half of a pair of cellar doors is hung by itself from either side of the gap the pair
	 * closes. An edge across that gap, or the other half of the block, would leave the two drawn as
	 * one hatch and hung as no hatch is, so those are for both.
	 */
	private static void apply(ServerPlayer player, Target now, Direction facing, Half half) {
		if (!settle(player, now)) return;
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(now.pos());
		if (!(state.getBlock() instanceof TrapDoorBlock)) return;

		TrapBank.Bank bank = TrapBank.at(level, now.pos(), state);
		if (bank == null) return;
		boolean whole = !bank.leaves().isEmpty()
			&& (facing == null || facing.getAxis() != state.getValue(TrapDoorBlock.FACING).getAxis());
		Set<BlockPos> hatch = whole ? bank.squares() : hung(level, now.pos(), state);
		if (hatch == null) return;
		TrapSwings swings = TrapSwings.get(level);
		for (BlockPos each : hatch) {
			BlockState there = level.getBlockState(each);
			if (!(there.getBlock() instanceof TrapDoorBlock)) continue;
			there = there.setValue(TrapDoorBlock.OPEN, false);
			if (facing != null) {
				there = there.setValue(TrapDoorBlock.FACING, facing);
				swings.setSlide(each, null);
			}
			if (half != null) there = there.setValue(TrapDoorBlock.HALF, half);
			level.setBlock(each, there, Block.UPDATE_ALL);
		}

		level.playSound(null, now.pos(), SoundEvents.ITEM_FRAME_ROTATE_ITEM,
			SoundSource.BLOCKS, 0.8F, 1.0F);

		BlockState after = level.getBlockState(now.pos());
		player.sendOverlayMessage(Component.translatable("moredoor-justfatlard.trapdoor.set." + (facing != null
			? edgeIdOf(after.getValue(TrapDoorBlock.FACING), now.toward())
			: after.getValue(TrapDoorBlock.HALF) == Half.TOP ? TOP : BOTTOM)));
		// Laid down off its wall, it slides the ways a floor has.
		Target then = new Target(now.pos(), now.toward(), false, now.screenId());
		target.put(player.getUUID(), then);
		refresh(player, then);
	}

	/** Light what the hatch is now. */
	private static void refresh(ServerPlayer player, Target now) {
		ServerLevel level = player.level();
		BlockState state = level.getBlockState(now.pos());
		if (!(state.getBlock() instanceof TrapDoorBlock)) return;
		Direction slide = TrapSwings.get(level).slideOf(now.pos());
		String litEdge = slide == null ? edgeIdOf(state.getValue(TrapDoorBlock.FACING), now.toward()) : null;
		String litHalf = state.getValue(TrapDoorBlock.HALF) == Half.TOP ? TOP : BOTTOM;
		List<ComponentUpdate> updates = new ArrayList<>();
		for (String edge : EDGES) updates.add(new ComponentUpdate(edge, props(edge, edge.equals(litEdge))));
		for (String each : SLIDES) {
			updates.add(new ComponentUpdate(each, slideProps(each, now.upright(), slide == wayOf(each, now.toward(), now.upright()))));
		}
		for (String h : HALVES) updates.add(new ComponentUpdate(h, props(h, h.equals(litHalf))));
		PandoricalApi.screens().update(player, now.screenId(), updates);
	}
}
