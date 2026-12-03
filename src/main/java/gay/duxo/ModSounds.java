package gay.duxo;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
    public static final SoundEvent VOID_MUSIC = register("music.void");

    private static SoundEvent register(String name) {
        Identifier id = FracturedLife.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    /** Forces class loading so the sound registers during mod init. */
    public static void init() {}
}