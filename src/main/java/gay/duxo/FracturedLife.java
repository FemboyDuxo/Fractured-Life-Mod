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
		ModItems.init();
		ModSounds.init();
		FracturedConfig.load();
		ModEffects.init();
		SicknessManager.register();
		LOGGER.info("Fractured Life loaded");
	}
}