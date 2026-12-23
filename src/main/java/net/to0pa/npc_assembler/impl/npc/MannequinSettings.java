package net.to0pa.npc_assembler.impl.npc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.block.MannequinPose;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

// Reads/sets a mannequin NPC's skin and pose through its own saved data (like /data merge).
// The skin is either a player name (the client looks up that player's skin) or a texture not tied to any
// player: a profile with the nil id and a "textures" property, like
// /data merge entity @n[type=npc_assembler:mannequin] {profile:{id:[I;0,0,0,0],properties:[{name:"textures",value:"..."}]}}
@ApiStatus.Internal
public final class MannequinSettings {
    private static final String PROFILE = "profile";
    private static final String TEXTURES = "textures";
    private static final Pattern HASH = Pattern.compile("[0-9a-fA-F]{40,80}");
    private static final Pattern QUOTED_VALUE = Pattern.compile("(?i)\\bvalue\\s*[:=]\\s*\"([^\"]+)\"");

    private MannequinSettings() {}

    public static void fill(Mannequin mannequin, NpcInfo info) {
        CompoundTag data = EntityAccess.save(mannequin);
        info.mannequinSkin = skinName(data);
        info.mannequinTexture = skinTexture(data);
        info.mannequinUseTexture = !info.mannequinTexture.isEmpty();
        info.mannequinPose = MannequinPose.of(mannequin.getPose());
        info.hasMannequin = true;
    }

    public static void apply(Mannequin mannequin, NpcInfo info) {
        mannequin.setPose(info.mannequinPose.pose());
        CompoundTag data = EntityAccess.save(mannequin);
        CompoundTag profile;
        if (info.mannequinUseTexture) {
            String texture = textureValue(info.mannequinTexture);
            if (texture.isEmpty() || texture.equals(skinTexture(data))) {
                return;
            }
            profile = textureProfile(texture);
        } else {
            String skin = info.mannequinSkin.trim();
            if (skin.isEmpty() || (skin.equals(skinName(data)) && skinTexture(data).isEmpty())) {
                return;
            }
            // a name-only profile: the client looks up that player's skin
            profile = new CompoundTag();
            profile.putString("name", skin);
        }
        data.put(PROFILE, profile);
        EntityAccess.load(mannequin, data);
    }

    /**
     * The base64 "textures" property value for what was typed in the Skin texture field, or empty. Accepts the
     * base64 value itself, a whole /data or /summon command holding value:"...", a textures.minecraft.net skin
     * URL, or just the skin's hash.
     */
    public static String textureValue(String input) {
        String text = input.trim();
        if (text.isEmpty()) {
            return "";
        }
        Matcher quoted = QUOTED_VALUE.matcher(text);
        if (quoted.find()) {
            text = quoted.group(1);
        }
        text = text.replaceAll("^[\"']+|[\"']+$", "").trim();
        String url = null;
        if (text.startsWith("http://") || text.startsWith("https://")) {
            url = text;
        } else if (HASH.matcher(text).matches()) {
            url = "http://textures.minecraft.net/texture/" + text.toLowerCase();
        }
        if (url != null) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url.replace("\\", "").replace("\"", "") + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        return text.replaceAll("\\s+", "");
    }

    // A profile with the nil id and only the given textures property, in this version's saved form.
    private static CompoundTag textureProfile(String value) {
        CompoundTag profile = new CompoundTag();
        //? if >=1.20.5 {
        NbtAccess.putUuid(profile, "id", Util.NIL_UUID);
        CompoundTag property = new CompoundTag();
        property.putString("name", TEXTURES);
        property.putString("value", value);
        ListTag properties = new ListTag();
        properties.add(property);
        profile.put("properties", properties);
        //?} else {
        /*NbtAccess.putUuid(profile, "Id", Util.NIL_UUID);
        CompoundTag property = new CompoundTag();
        property.putString("Value", value);
        ListTag textures = new ListTag();
        textures.add(property);
        CompoundTag properties = new CompoundTag();
        properties.put(TEXTURES, textures);
        profile.put("Properties", properties);
        *///?}
        return profile;
    }

    // The saved skin profile's player name ("name" from 1.20.5, "Name" before), or empty.
    private static String skinName(CompoundTag data) {
        if (NbtAccess.hasString(data, PROFILE)) {
            return NbtAccess.string(data, PROFILE);
        }
        CompoundTag profile = NbtAccess.compound(data, PROFILE);
        return NbtAccess.hasString(profile, "name") ? NbtAccess.string(profile, "name") : NbtAccess.string(profile, "Name");
    }

    // The saved skin profile's "textures" property value, or empty. Reads the list form
    // (properties:[{name,value}], 1.20.5+) and the map form (Properties:{textures:[{Value}]}, before).
    private static String skinTexture(CompoundTag data) {
        CompoundTag profile = NbtAccess.compound(data, PROFILE);
        if (NbtAccess.hasList(profile, "properties")) {
            ListTag properties = NbtAccess.compounds(profile, "properties");
            for (int i = 0; i < properties.size(); i++) {
                CompoundTag property = NbtAccess.compound(properties, i);
                if (TEXTURES.equals(NbtAccess.string(property, "name"))) {
                    return NbtAccess.string(property, "value");
                }
            }
        }
        CompoundTag map = NbtAccess.hasCompound(profile, "properties")
                ? NbtAccess.compound(profile, "properties") : NbtAccess.compound(profile, "Properties");
        ListTag textures = NbtAccess.compounds(map, TEXTURES);
        if (!textures.isEmpty()) {
            CompoundTag property = NbtAccess.compound(textures, 0);
            return NbtAccess.hasString(property, "Value") ? NbtAccess.string(property, "Value") : NbtAccess.string(property, "value");
        }
        return "";
    }
}
