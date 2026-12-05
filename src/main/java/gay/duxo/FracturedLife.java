package gay.duxo;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FracturedLife implements ModInitializer {
	public static final String MOD_ID = "fracturedlastlife";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		FracturedVirusVeryEvil.register();
		VoidCommand.register();
		ReturnManager.register();
		ChainManager.register();
		ModItems.init();
		ModSounds.init();
		FracturedConfig.load();
		ModEffects.init();
		SicknessManager.register();
		LOGGER.info("Fractured Life loaded");

		org.spongepowered.asm.mixin.Mixins.getConfigs()
				.forEach(c -> LOGGER.info("[Fractured Life] mixin config registered: {}", c.getName()));
	}
}