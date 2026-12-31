package justfatlard.moredoor.gametest;

import java.util.Arrays;
import justfatlard.moredoor.DoorMaterials;
import justfatlard.moredoor.DoorVariant;
import justfatlard.moredoor.Moredoor;
import justfatlard.pandorical.gametest.CreativePlacing;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * This mod loads, its mixins bind, and a world comes up with it installed.
 *
 * <p>The showcase used to be the only test here, and so the only thing that ever brought a world up
 * with this mod in it. It builds its scene only for a pictures run now, so this is what an
 * ordinary run reaches a world with. Anything worth watching this mod do with a player in hand
 * belongs in the body of {@link Smoke#run}.
 */
public final class SmokeTest implements FabricClientGameTest {
	private static final String MOD_ID = "moredoor-justfatlard";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "moredoor-justfatlard", session -> {
			CreativePlacing placing = CreativePlacing.check(session, MOD_ID);
			if (Moredoor.materials.isEmpty()) throw new AssertionError("no door materials registered");
			for (DoorMaterials material : Moredoor.materials) {
				placing.after(CreativeModeTabs.BUILDING_BLOCKS, material.door(), doors(material))
					.after(CreativeModeTabs.BUILDING_BLOCKS, material.trapdoor(), trapdoors(material));
				if (material.door() == Blocks.OAK_DOOR) {
					placing.after(CreativeModeTabs.REDSTONE_BLOCKS, Items.IRON_DOOR, doors(material))
						.after(CreativeModeTabs.REDSTONE_BLOCKS, Items.IRON_TRAPDOOR, trapdoors(material));
				}
			}
			placing.verify();
		});
	}

	private static Block[] doors(DoorMaterials material) {
		return Arrays.stream(DoorVariant.values()).map(v -> Moredoor.DOORS.get(v.doorName(material.name()))).toArray(Block[]::new);
	}

	private static Block[] trapdoors(DoorMaterials material) {
		return Arrays.stream(DoorVariant.values()).map(v -> Moredoor.TRAPDOORS.get(v.trapdoorName(material.name()))).toArray(Block[]::new);
	}
}
