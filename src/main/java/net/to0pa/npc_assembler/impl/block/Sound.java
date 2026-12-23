package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
//? if >=1.21.11 {
/*import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
*///?}
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;

@ApiStatus.Internal
public final class Sound extends Program {
    public static final float MAX_VOLUME = 10.0F;
    public static final float MIN_PITCH = 0.5F;
    public static final float MAX_PITCH = 2.0F;

    public enum Target implements StringRepresentable {
        PLAYER, EVERYONE;

        public static final Codec<Target> CODEC = StringRepresentable.fromEnum(Target::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.sound_target." + getSerializedName();
        }
    }

    // Heard by is a choice no value block gives
    public static final ExternalSetting<String> SOUND_SETTING =
            new ExternalSetting<>("sound", "npc_assembler.editor.line.sound", ValueType.TEXT);
    public static final ExternalSetting<Double> VOLUME_SETTING =
            new ExternalSetting<>("volume", "npc_assembler.editor.line.sound_volume", ValueType.NUMBER);
    public static final ExternalSetting<Double> PITCH_SETTING =
            new ExternalSetting<>("pitch", "npc_assembler.editor.line.sound_pitch", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(SOUND_SETTING, VOLUME_SETTING, PITCH_SETTING);

    public String sound;
    public float volume;
    public float pitch;
    public Target target;

    public Sound(String id, String sound, float volume, float pitch, Target target) {
        super(id);
        this.sound = sound;
        this.volume = clampVolume(volume);
        this.pitch = clampPitch(pitch);
        this.target = target;
    }

    public static Sound createDefault() {
        return new Sound(null, "entity.villager.yes", 1.0F, 1.0F, Target.PLAYER);
    }

    public static float clampVolume(float volume) {
        return Float.isNaN(volume) ? 1.0F : Mth.clamp(volume, 0.0F, MAX_VOLUME);
    }

    public static float clampPitch(float pitch) {
        return Float.isNaN(pitch) ? 1.0F : Mth.clamp(pitch, MIN_PITCH, MAX_PITCH);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == SOUND_SETTING) {
            return sound;
        } else if (setting == VOLUME_SETTING) {
            return (double) volume;
        } else if (setting == PITCH_SETTING) {
            return (double) pitch;
        }
        return null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == SOUND_SETTING && value instanceof String text) {
            sound = text.trim();
        } else if (setting == VOLUME_SETTING && value instanceof Double number) {
            volume = clampVolume(number.floatValue());
        } else if (setting == PITCH_SETTING && value instanceof Double number) {
            pitch = clampPitch(number.floatValue());
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.SOUND;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("sound", sound);
        if (volume != 1.0F) {
            output.putFloat("volume", volume);
        }
        if (pitch != 1.0F) {
            output.putFloat("pitch", pitch);
        }
        if (target != Target.PLAYER) {
            output.store("target", Target.CODEC, target);
        }
    }

    static Sound read(String id, ValueInput input) {
        Target target = input.read("target", Target.CODEC).orElse(Target.PLAYER);
        return new Sound(id, input.getStringOr("sound", ""),
                input.getFloatOr("volume", 1.0F),
                input.getFloatOr("pitch", 1.0F), target);
    }

    @Override
    public Sound copy() {
        return copyExternals(new Sound(id, sound, volume, pitch, target));
    }

    public static void play(BlockContext context, String sound, float volumeGiven, float pitchGiven, Target target) {
        float volume = clampVolume(volumeGiven);
        float pitch = clampPitch(pitchGiven);
        ResourceLocation key = sound == null ? null : ResourceLocation.tryParse(sound.trim().toLowerCase(Locale.ROOT));
        if (key == null) {
            return;
        }
        // sounds only listed in a sounds.json have no registered event: make one for the id
        SoundEvent event;
        if (BuiltInRegistries.SOUND_EVENT.containsKey(key)) {
            event = BuiltInRegistries.SOUND_EVENT.get(key);
        } else {
            event = SoundEvent.createVariableRangeEvent(key);
        }
        if (target == Target.EVERYONE) {
            Entity source = context.source();
            context.level().playSound(null, source.getX(), source.getY(), source.getZ(), event,
                    SoundSource.NEUTRAL, volume, pitch);
        } else {
            //? if >=1.21.11 {
            /*ServerPlayer player = context.player();
            player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event), SoundSource.NEUTRAL,
                    player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
            *///?} else {
            context.player().playNotifySound(event, SoundSource.NEUTRAL, volume, pitch);
            //?}
        }
    }

}
