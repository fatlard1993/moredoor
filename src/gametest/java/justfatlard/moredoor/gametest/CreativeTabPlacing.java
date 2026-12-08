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
 * Every wood's doors sit straight after its vanilla door in Building Blocks and its trapdoors after
 * its vanilla trapdoor; the oak ones also join Redstone Blocks, after the iron door and the iron
 * trapdoor, where vanilla shows its oak pair.
 */
public final class CreativeTabPlacing implements FabricClientGameTest {
	private static final String MOD_ID = "moredoor-justfatlard";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, MOD_ID, session -> {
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
		System.out.println("[moredoor test] PASSED CreativeTabPlacing");
	}

	private static Block[] doors(DoorMaterials material) {
		return Arrays.stream(DoorVariant.values()).map(v -> Moredoor.DOORS.get(v.doorName(material.name()))).toArray(Block[]::new);
	}

	private static Block[] trapdoors(DoorMaterials material) {
		return Arrays.stream(DoorVariant.values()).map(v -> Moredoor.TRAPDOORS.get(v.trapdoorName(material.name()))).toArray(Block[]::new);
	}
}
