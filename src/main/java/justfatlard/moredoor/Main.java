package justfatlard.moredoor;

import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main implements ModInitializer {
	public static final String MOD_ID = "moredoor-justfatlard";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		justfatlard.pandorical.api.PandoricalApi.commandHelp().describe("/doors", "Lock the door you are looking at, and let other players through it or not");
		Moredoor.register();
		DoorInteraction.register();
		DoorSwing.init();
		WorkerLocks.register();
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents.LOAD.register(
			(server, level) -> {
				DoorSwings.get(level).remark(level);
				GateSwings.get(level).remark(level);
			});

		net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
			(dispatcher, registry, environment) -> DoorCommands.register(dispatcher));

		if (PandoricalApi.isAvailable()) {
			syncClientAssets();
			// The door under the crosshair is still under it with the menu open; letting people
			// through asks who by face.
			// The same words and pictures as the chest's and the ship's locks: the thing itself to
			// ask who has it, chain and hook to lock and unlock, a head and a skull for who.
			PandoricalApi.actionMenus().suggestMenu(MOD_ID + ":door", "Door", java.util.List.of(
				justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:oak_door", "Who has it", "doors list"),
				justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:chain", "Lock", "doors lock"),
				justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:tripwire_hook", "Unlock", "doors unlock"),
				justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:player_head", "Share", "doors allow {players}"),
				justfatlard.pandorical.api.ActionMenuApi.Button.runs("minecraft:skeleton_skull", "Unshare", "doors deny {players}")));
		}

		LOGGER.info("Loaded");
	}

	/**
	 * Hand the client everything it needs to draw all this.
	 *
	 * <p>The eight door shapes are vanilla's own, rebuilt with depth and served above vanilla's
	 * copy. Overriding those rather than shipping sixty-six of our own is what gives the game's
	 * twenty-two doors depth too, and what keeps a resource pack's door retexture working on
	 * every one of them.
	 */
	private static void syncClientAssets() {
		for (String name : new String[] {"door_bottom_left", "door_bottom_left_open",
				"door_bottom_right", "door_bottom_right_open", "door_top_left",
				"door_top_left_open", "door_top_right", "door_top_right_open"}) {
			shipOverride("minecraft/models/block/" + name + ".json");
		}

		// Each stands in as its own wood's vanilla door or trapdoor, not oak's: the stand-in is what
		// its player hears stepping on, hitting and breaking it, and what sets the open and close
		// sounds, so an oak stand-in made every cherry, bamboo and nether door sound like oak.
		for (var door : Moredoor.DOORS.entrySet()) {
			PandoricalApi.content().registerBlock(MOD_ID + ":" + door.getKey(),
				new BlockRegistration().baseBlock(Moredoor.vanillaOf(door.getValue()))
					// The server answers every click on a door: the bank, the lock, the turn. A
					// client left to guess predicted placing whatever it held against the door
					// while the server swung the door instead, and the held item vanished from
					// the hotbar until the next inventory sync.
					.interactive()
					.model(MOD_ID + ":block/" + door.getKey() + "_bottom_left"));
			PandoricalApi.content().registerItem(MOD_ID + ":" + door.getKey(),
				new ItemRegistration().model(MOD_ID + ":item/" + door.getKey()));
		}
		for (var trap : Moredoor.TRAPDOORS.entrySet()) {
			PandoricalApi.content().registerBlock(MOD_ID + ":" + trap.getKey(),
				new BlockRegistration().baseBlock(Moredoor.vanillaOf(trap.getValue()))
					.interactive()
					.model(MOD_ID + ":block/" + trap.getKey() + "_bottom"));
			PandoricalApi.content().registerItem(MOD_ID + ":" + trap.getKey(),
				new ItemRegistration().model(MOD_ID + ":item/" + trap.getKey()));
		}

		PandoricalApi.content().registerModAssets(MOD_ID);
	}

	/** One of our minecraft-namespace overrides, which registerModAssets does not scan for. */
	private static void shipOverride(String path) {
		try (java.io.InputStream in = Main.class.getClassLoader().getResourceAsStream("assets/" + path)) {
			if (in == null) {
				LOGGER.error("[{}] Missing bundled asset {}; doors stay flat", MOD_ID, path);
				return;
			}
			PandoricalApi.content().registerAsset(path, in.readAllBytes());
		} catch (java.io.IOException e) {
			LOGGER.error("[{}] Could not read bundled asset {}: {}", MOD_ID, path, e.getMessage());
		}
	}
}
