package net.to0pa.npc_assembler.client.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import org.jetbrains.annotations.ApiStatus;

// Playing sound packs needs the client sound manager, so it lives here and not in the common SoundPacks.
@ApiStatus.Internal
public final class SoundPackAudio {
    private SoundPackAudio() {}

    public static void typed(SoundPacks.SoundPack pack, int before, int after) {
        if (pack.sound().isPresent()) {
            int group = after / pack.every();
            if (group != before / pack.every()) {
                // pitch wobbles over 5 sounds, like a voice going up and down
                float step = (group % 5) / 4.0F - 0.5F;
                play(pack, pack.pitch() + step * pack.pitchRange());
            }
        }
    }

    public static void play(SoundPacks.SoundPack pack, float atPitch) {
        if (pack.sound().isPresent()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvent.createVariableRangeEvent(pack.sound().get()), Mth.clamp(atPitch, 0.5F, 2.0F), pack.volume()));
        }
    }
}
