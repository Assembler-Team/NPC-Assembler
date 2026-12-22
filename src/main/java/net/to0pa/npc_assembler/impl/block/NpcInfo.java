package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.Codecs;
import net.to0pa.npc_assembler.impl.util.ValueCodecs;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;
import java.util.TreeMap;

@ApiStatus.Internal
public final class NpcInfo {
    public String name = "NPC";
    public int nameColor = 0x3F3F3F;
    public int textScale = 100;
    public int modelOffsetX = 0;
    public int modelOffsetY = 0;
    public int modelScale = 100;
    // Height of the dialog box's text area in GUI pixels: the tallest page of the program, measured when saving.
    public int boxHeight = 0;
    public float typingSpeed = 1.0F;
    public String soundPack = "npc_assembler:classic";
    public String theme = "npc_assembler:default";
    public String customSound = "";
    public float customVolume = 0.6F;
    public float customPitch = 1.0F;
    public float customPitchRange = 0.2F;
    public int customEvery = 2;
    public int cooldownSeconds = 1;
    // What starts the chat that runs the blocks under the NPC block (Trigger blocks add more ways).
    public ChatTrigger trigger = new ChatTrigger();
    public boolean freezePlayer = true;
    public boolean disableAi = true;
    public LookMode lookMode = LookMode.HEAD;
    public NameDisplay nameDisplay = NameDisplay.NONE;
    public boolean lockCamera = true;
    public boolean allowExit = false;
    public boolean invulnerable = true;
    // The entity makes no sounds (vanilla's Silent tag).
    public boolean silent = false;
    public boolean hasHome;
    public int homeX;
    public int homeY;
    public int homeZ;
    // Walks back home when away and nobody is talking to it.
    public boolean returnHome = true;
    // Walk positions are offsets from the home, saved as an offset from the entity, so copied NPCs keep their routines.
    public boolean relative;
    // Default armor/held items, put on the NPC whenever it is saved from the editor.
    public boolean hasEquipment;
    public Equipment equipment = new Equipment();
    // A mannequin NPC's skin and pose, put on it whenever it is saved from the editor.
    public boolean hasMannequin;
    public String mannequinSkin = "";
    // Skin from a texture (base64 "textures" value, skin URL or hash) instead of a player name.
    public boolean mannequinUseTexture;
    public String mannequinTexture = "";
    public MannequinPose mannequinPose = MannequinPose.STANDING;
    // Settings that addons keep on the NPC (for example its AI personality), by namespaced key like "mymod:thing".
    // Saved with the NPC, copied with it, and part of undo, like the built-in settings. Empty values are not kept.
    public final Map<String, String> addonSettings = new TreeMap<>();
    private static final Codec<Map<String, String>> ADDON_SETTINGS_CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING);

    /**
     * An addon's setting on this NPC, or {@code fallback} when it has none.
     */
    public String addonSetting(String key, String fallback) {
        return addonSettings.getOrDefault(key, fallback);
    }

    /**
     * Sets an addon's setting on this NPC; an empty value removes it.
     */
    public void setAddonSetting(String key, String value) {
        if (value == null || value.isEmpty()) {
            addonSettings.remove(key);
        } else {
            addonSettings.put(key, value);
        }
    }

    public void setHome(int x, int y, int z) {
        hasHome = true;
        homeX = x;
        homeY = y;
        homeZ = z;
    }

    public static final Codec<NpcInfo> CODEC = ValueCodecs.bridged(NpcInfo::write, NpcInfo::read);

    private static final NpcInfo DEFAULTS = new NpcInfo();

    public void write(ValueOutput output) {
        if (!name.equals(DEFAULTS.name)) {
            output.putString("name", name);
        }
        if (nameColor != DEFAULTS.nameColor) {
            output.putInt("name_color", nameColor);
        }
        if (textScale != DEFAULTS.textScale) {
            output.putInt("text_scale", textScale);
        }
        if (modelOffsetX != 0 || modelOffsetY != 0) {
            output.store("model_offset", Codecs.POS2_CODEC, new int[]{modelOffsetX, modelOffsetY});
        }
        if (modelScale != DEFAULTS.modelScale) {
            output.putInt("model_scale", modelScale);
        }
        if (boxHeight != 0) {
            output.putInt("box_height", boxHeight);
        }
        if (typingSpeed != DEFAULTS.typingSpeed) {
            output.putFloat("typing_speed", typingSpeed);
        }
        if (!soundPack.equals(DEFAULTS.soundPack)) {
            output.putString("sound_pack", soundPack);
        }
        if (!theme.equals(DEFAULTS.theme)) {
            output.putString("theme", theme);
        }
        if (!customSound.isEmpty()) {
            ValueOutput custom = output.child("custom_sound");
            custom.putString("sound", customSound);
            custom.putFloat("volume", customVolume);
            custom.putFloat("pitch", customPitch);
            custom.putFloat("pitch_range", customPitchRange);
            custom.putInt("every", customEvery);
        }
        if (cooldownSeconds != DEFAULTS.cooldownSeconds) {
            output.putInt("cooldown", cooldownSeconds);
        }
        if (!trigger.isDefault()) {
            trigger.write(output.child("trigger"));
        }
        if (!freezePlayer) {
            output.putBoolean("freeze", false);
        }
        if (!disableAi) {
            output.putBoolean("disable_ai", false);
        }
        if (lookMode != LookMode.HEAD) {
            output.store("look", LookMode.CODEC, lookMode);
        }
        if (nameDisplay != NameDisplay.NONE) {
            output.store("name_display", NameDisplay.CODEC, nameDisplay);
        }
        if (!invulnerable) {
            output.putBoolean("invulnerable", false);
        }
        if (silent) {
            output.putBoolean("silent", true);
        }
        if (!lockCamera) {
            output.putBoolean("lock_camera", false);
        }
        if (allowExit) {
            output.putBoolean("allow_exit", true);
        }
        if (hasHome) {
            output.store("home", BlockPos.CODEC, new BlockPos(homeX, homeY, homeZ));
        }
        if (!returnHome) {
            output.putBoolean("return_home", false);
        }
        if (relative) {
            output.putBoolean("relative", true);
        }
        if (hasEquipment) {
            output.store("equipment", Equipment.CODEC, equipment);
        }
        if (hasMannequin) {
            ValueOutput mannequin = output.child("mannequin");
            mannequin.putString("skin", mannequinSkin);
            if (mannequinUseTexture) {
                mannequin.putBoolean("use_texture", true);
            }
            if (!mannequinTexture.isEmpty()) {
                mannequin.putString("texture", mannequinTexture);
            }
            mannequin.store("pose", MannequinPose.CODEC, mannequinPose);
        }
        if (!addonSettings.isEmpty()) {
            output.store("addons", ADDON_SETTINGS_CODEC, addonSettings);
        }
    }

    public static NpcInfo read(ValueInput input) {
        NpcInfo info = new NpcInfo();
        info.name = input.getStringOr("name", info.name);
        info.nameColor = input.getIntOr("name_color", info.nameColor);
        info.textScale = Mth.clamp(input.getIntOr("text_scale", info.textScale), 50, 300);
        input.read("model_offset", Codecs.POS2_CODEC).ifPresent(offset -> {
            info.modelOffsetX = offset[0];
            info.modelOffsetY = offset[1];
        });
        info.modelScale = Mth.clamp(input.getIntOr("model_scale", info.modelScale), 10, 400);
        info.boxHeight = Mth.clamp(input.getIntOr("box_height", info.boxHeight), 0, 1000);
        info.typingSpeed = Math.max(0.05F, input.getFloatOr("typing_speed", info.typingSpeed));
        info.soundPack = input.getStringOr("sound_pack", info.soundPack);
        info.theme = input.getStringOr("theme", info.theme);
        input.child("custom_sound").ifPresent(custom -> {
            info.customSound = custom.getStringOr("sound", info.customSound);
            info.customVolume = Mth.clamp(custom.getFloatOr("volume", info.customVolume), 0, 1);
            info.customPitch = Mth.clamp(custom.getFloatOr("pitch", info.customPitch), 0.5F, 2);
            info.customPitchRange = Mth.clamp(custom.getFloatOr("pitch_range", info.customPitchRange), 0, 1.5F);
            info.customEvery = Mth.clamp(custom.getIntOr("every", info.customEvery), 1, 20);
        });
        info.cooldownSeconds = Math.max(0, input.getIntOr("cooldown", info.cooldownSeconds));
        input.child("trigger").ifPresent(trigger -> info.trigger = ChatTrigger.read(trigger));
        info.freezePlayer = input.getBooleanOr("freeze", info.freezePlayer);
        info.disableAi = input.getBooleanOr("disable_ai", info.disableAi);
        info.lookMode = input.read("look", LookMode.CODEC).orElse(LookMode.HEAD);
        info.nameDisplay = input.read("name_display", NameDisplay.CODEC).orElse(NameDisplay.NONE);
        info.invulnerable = input.getBooleanOr("invulnerable", info.invulnerable);
        info.silent = input.getBooleanOr("silent", info.silent);
        info.lockCamera = input.getBooleanOr("lock_camera", info.lockCamera);
        info.allowExit = input.getBooleanOr("allow_exit", info.allowExit);
        input.read("home", BlockPos.CODEC).ifPresent(home -> info.setHome(home.getX(), home.getY(), home.getZ()));
        info.returnHome = input.getBooleanOr("return_home", info.returnHome);
        info.relative = input.getBooleanOr("relative", info.relative);
        input.read("equipment", Equipment.CODEC).ifPresent(equipment -> {
            info.hasEquipment = true;
            info.equipment = equipment;
        });
        input.child("mannequin").ifPresent(mannequin -> {
            info.hasMannequin = true;
            info.mannequinSkin = mannequin.getStringOr("skin", info.mannequinSkin);
            info.mannequinUseTexture = mannequin.getBooleanOr("use_texture", false);
            info.mannequinTexture = mannequin.getStringOr("texture", "");
            info.mannequinPose = mannequin.read("pose", MannequinPose.CODEC).orElse(MannequinPose.STANDING);
        });
        input.read("addons", ADDON_SETTINGS_CODEC).ifPresent(info.addonSettings::putAll);
        return info;
    }

    public BlockPos resolve(int x, int y, int z, BlockPos fallback) {
        if (!relative) {
            return new BlockPos(x, y, z);
        }
        BlockPos anchor = hasHome ? new BlockPos(homeX, homeY, homeZ) : fallback;
        return anchor.offset(x, y, z);
    }

}
