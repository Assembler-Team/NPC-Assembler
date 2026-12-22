package net.to0pa.npc_assembler.client.impl;

import com.google.common.hash.Hashing;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.InsecurePublicKeyException;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.properties.Property;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
//? if >=1.20.2 {
import com.mojang.authlib.SignatureState;
import com.mojang.authlib.minecraft.MinecraftProfileTextures;
import com.mojang.authlib.yggdrasil.ProfileResult;
//?} else {
/*import com.google.common.collect.Iterables;
import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
*///?}

// Lets skins (mannequin "Texture" skins, player heads...) load from any direct http(s) image link. Vanilla's
// authlib drops a textures payload whose url is not on textures.minecraft.net / mojang.com, so the skin manager
// gets a session service that reads such payloads itself when vanilla returned nothing. Only the skin manager's
// copy is wrapped (see MinecraftSkinUrlMixin); logins and profile lookups use the untouched one.
@ApiStatus.Internal
public final class AnySkinUrls implements MinecraftSessionService {
    private final MinecraftSessionService delegate;

    private AnySkinUrls(MinecraftSessionService delegate) {
        this.delegate = delegate;
    }

    public static MinecraftSessionService wrap(MinecraftSessionService service) {
        return service instanceof AnySkinUrls ? service : new AnySkinUrls(service);
    }

    // The payload's textures by type, when every url in it is http(s), else null.
    @Nullable
    static Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> decode(@Nullable String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            String json = new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            JsonObject textures = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures");
            if (textures == null) {
                return null;
            }
            Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> result = new EnumMap<>(MinecraftProfileTexture.Type.class);
            for (MinecraftProfileTexture.Type type : MinecraftProfileTexture.Type.values()) {
                JsonObject texture = textures.getAsJsonObject(type.name());
                if (texture == null || !texture.has("url")) {
                    continue;
                }
                String url = texture.get("url").getAsString();
                String scheme = URI.create(url).getScheme();
                if (scheme == null || !(scheme.toLowerCase(Locale.ROOT).equals("http") || scheme.toLowerCase(Locale.ROOT).equals("https"))) {
                    return null;
                }
                Map<String, String> metadata = new HashMap<>();
                JsonObject meta = texture.getAsJsonObject("metadata");
                if (meta != null) {
                    for (Map.Entry<String, JsonElement> entry : meta.entrySet()) {
                        metadata.put(entry.getKey(), entry.getValue().getAsString());
                    }
                }
                result.put(type, new LinkTexture(url, metadata));
            }
            return result.isEmpty() ? null : result;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // A texture from any link. Vanilla names the cached file after the url's last path part, which is empty or
    // shared for links like https://site/skin/Notch or .../download/; the whole url's hash is used instead.
    private static final class LinkTexture extends MinecraftProfileTexture {
        private final String hash;

        LinkTexture(String url, Map<String, String> metadata) {
            super(url, metadata);
            this.hash = Hashing.sha1().hashUnencodedChars(url).toString();
        }

        @Override
        public String getHash() {
            return this.hash;
        }
    }

    //? if >=1.20.2 {
    @Override
    public MinecraftProfileTextures unpackTextures(Property packedTextures) {
        MinecraftProfileTextures textures = this.delegate.unpackTextures(packedTextures);
        if (textures.skin() != null || textures.cape() != null || textures.elytra() != null) {
            return textures;
        }
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> own = decode(packedTextures.value());
        if (own == null) {
            return textures;
        }
        return new MinecraftProfileTextures(own.get(MinecraftProfileTexture.Type.SKIN), own.get(MinecraftProfileTexture.Type.CAPE),
                own.get(MinecraftProfileTexture.Type.ELYTRA), SignatureState.UNSIGNED);
    }

    @Override
    public void joinServer(UUID profileId, String authenticationToken, String serverId) throws com.mojang.authlib.exceptions.AuthenticationException {
        this.delegate.joinServer(profileId, authenticationToken, serverId);
    }

    @Override
    public ProfileResult hasJoinedServer(String profileName, String serverId, InetAddress address) throws com.mojang.authlib.exceptions.AuthenticationUnavailableException {
        return this.delegate.hasJoinedServer(profileName, serverId, address);
    }

    @Override
    public Property getPackedTextures(GameProfile profile) {
        return this.delegate.getPackedTextures(profile);
    }

    @Override
    public ProfileResult fetchProfile(UUID profileId, boolean requireSecure) {
        return this.delegate.fetchProfile(profileId, requireSecure);
    }
    //?} else {
    /*@Override
    public Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> getTextures(GameProfile profile, boolean requireSecure) throws InsecurePublicKeyException {
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> textures = this.delegate.getTextures(profile, requireSecure);
        if (!textures.isEmpty() || requireSecure) {
            return textures;
        }
        Property property = Iterables.getFirst(profile.getProperties().get("textures"), null);
        Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> own = property != null ? decode(property.getValue()) : null;
        return own != null ? own : textures;
    }

    @Override
    public void joinServer(GameProfile profile, String authenticationToken, String serverId) throws AuthenticationException {
        this.delegate.joinServer(profile, authenticationToken, serverId);
    }

    @Override
    public GameProfile hasJoinedServer(GameProfile user, String serverId, InetAddress address) throws AuthenticationUnavailableException {
        return this.delegate.hasJoinedServer(user, serverId, address);
    }

    @Override
    public GameProfile fillProfileProperties(GameProfile profile, boolean requireSecure) {
        return this.delegate.fillProfileProperties(profile, requireSecure);
    }
    *///?}

    @Override
    public String getSecurePropertyValue(Property property) throws InsecurePublicKeyException {
        return this.delegate.getSecurePropertyValue(property);
    }
}
