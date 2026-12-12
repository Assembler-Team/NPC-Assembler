package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
//? if >=1.20.3 {
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreAccess;
//?} else {
/*import net.minecraft.world.scores.Score;
*///?}

// The scoreboard calls of the Scoreboard blocks, written once for every version (scores are keyed by ScoreHolder
// since 1.20.3, by the entity's scoreboard name before). An entity's score is the one /scoreboard players gives it:
// a player's under their name, any other entity's under its UUID.
@ApiStatus.Internal
public final class Scoreboards {
    // longest objective name typed in the menu
    public static final int MAX_OBJECTIVE_LENGTH = 64;
    // objectives made by a block have names this short at most (older versions refuse longer ones)
    private static final int MAX_CREATED_LENGTH = 16;

    private Scoreboards() {}

    // Whether a block may make an objective of this name (what /scoreboard objectives add takes on every version).
    public static boolean isValidObjective(String name) {
        if (name.isEmpty() || name.length() > MAX_CREATED_LENGTH) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            if (!validChar(name.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    // the characters an objective name typed in /scoreboard may use (StringReader.isAllowedInUnquotedString)
    private static boolean validChar(char c) {
        return c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
                || c == '_' || c == '-' || c == '.' || c == '+';
    }

    // The entity's score in the objective, null when the objective doesn't exist or the entity has no score in it.
    public static @Nullable Integer get(MinecraftServer server, Entity entity, String objectiveName) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(objectiveName);
        if (objective == null) {
            return null;
        }
        //? if >=1.20.3 {
        ReadOnlyScoreInfo info = scoreboard.getPlayerScoreInfo(entity, objective);
        return info == null ? null : info.value();
        //?} else {
        /*String holder = entity.getScoreboardName();
        if (!scoreboard.hasPlayerScore(holder, objective)) {
            return null;
        }
        return scoreboard.getOrCreatePlayerScore(holder, objective).getScore();
        *///?}
    }

    // The objective, made (dummy criteria, named like it) when it doesn't exist yet and `create` is set.
    // Null when it doesn't exist, or when its scores can't be changed (read-only criteria like health).
    public static @Nullable Objective writable(MinecraftServer server, String objectiveName, boolean create) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(objectiveName);
        if (objective == null) {
            if (!create || !isValidObjective(objectiveName)) {
                return null;
            }
            //? if >=1.20.3 {
            objective = scoreboard.addObjective(objectiveName, ObjectiveCriteria.DUMMY, Component.literal(objectiveName),
                    ObjectiveCriteria.RenderType.INTEGER, false, null);
            //?} else {
            /*objective = scoreboard.addObjective(objectiveName, ObjectiveCriteria.DUMMY, Component.literal(objectiveName),
                    ObjectiveCriteria.RenderType.INTEGER);
            *///?}
        }
        return objective.getCriteria().isReadOnly() ? null : objective;
    }

    public static void set(MinecraftServer server, Entity entity, Objective objective, int value) {
        //? if >=1.20.3 {
        server.getScoreboard().getOrCreatePlayerScore(entity, objective).set(value);
        //?} else {
        /*server.getScoreboard().getOrCreatePlayerScore(entity.getScoreboardName(), objective).setScore(value);
        *///?}
    }

    public static void add(MinecraftServer server, Entity entity, Objective objective, int amount) {
        //? if >=1.20.3 {
        ScoreAccess score = server.getScoreboard().getOrCreatePlayerScore(entity, objective);
        score.add(amount);
        //?} else {
        /*Score score = server.getScoreboard().getOrCreatePlayerScore(entity.getScoreboardName(), objective);
        score.add(amount);
        *///?}
    }

    public static void reset(MinecraftServer server, Entity entity, Objective objective) {
        //? if >=1.20.3 {
        server.getScoreboard().resetSinglePlayerScore(entity, objective);
        //?} else {
        /*server.getScoreboard().resetPlayerScore(entity.getScoreboardName(), objective);
        *///?}
    }
}
