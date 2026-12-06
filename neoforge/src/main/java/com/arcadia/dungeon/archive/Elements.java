package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableOverrides;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestWriter;
import com.arcadia.dungeon.creator.CreatorSetup;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;

/**
 * État d'un élément réglable du monde, en texte canonique (même élément, même texte) : {@code ""} absent du monde
 * (celui du datapack sert), {@code {"set": …}} écrit au format du datapack, {@code {"removed": true}} retiré. Sert à
 * l'historique (avant / après) et à l'annulation, qui remet un état par les services habituels (mêmes contrôles).
 */
final class Elements {

    private Elements() {}

    static String read(String kind, String target) {
        try {
            return switch (kind) {
                case ChangeLog.QUEST -> quest(target);
                case ChangeLog.LINE -> line(target);
                case ChangeLog.SETTING -> setting(target);
                case ChangeLog.LOOT -> loot(target);
                case ChangeLog.ENEMY -> enemy(target);
                case ChangeLog.DUNGEON -> dungeon(target);
                case ChangeLog.CUSTOM_ENEMY -> customEnemy(target);
                case ChangeLog.CREATED -> created(target);
                case ChangeLog.NPC -> npc(target);
                default -> "";
            };
        } catch (RuntimeException e) {
            return "";
        }
    }

    static boolean undoable(String kind, String target) {
        return switch (kind) {
            case ChangeLog.QUEST, ChangeLog.LINE, ChangeLog.LOOT, ChangeLog.ENEMY, ChangeLog.DUNGEON,
                 ChangeLog.CUSTOM_ENEMY, ChangeLog.CREATED, ChangeLog.NPC -> true;
            case ChangeLog.SETTING -> target.equals("reset_hour") || target.equals("daily_count");
            default -> false;
        };
    }

    private static String set(JsonElement json) {
        JsonObject o = new JsonObject();
        o.add("set", json);
        return o.toString();
    }

    private static final String REMOVED = "{\"removed\":true}";

    private static String quest(String id) {
        WorldOverrides world = ArcadiaDungeon.admin().store().current();
        QuestDefinition quest = world.quests().get(id);
        if (quest != null) {
            return set(QuestWriter.json(quest));
        }
        return world.removed().contains(id) ? REMOVED : "";
    }

    private static String line(String target) {
        WorldOverrides.LineRef ref = lineRef(target);
        String text = ref == null ? null : ArcadiaDungeon.admin().store().current().lines().get(ref);
        return text == null ? "" : text;
    }

    /** Cible d'une réplique : {@code arbre nœud rang}. */
    static WorldOverrides.LineRef lineRef(String target) {
        String[] parts = target.split(" ");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new WorldOverrides.LineRef(parts[0], parts[1], Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String setting(String target) {
        WorldOverrides world = ArcadiaDungeon.admin().store().current();
        return switch (target) {
            case "reset_hour" -> Integer.toString(world.resetHour());
            case "daily_count" -> Integer.toString(world.dailyCount());
            case "generation" -> Integer.toString(world.generation());
            default -> "";
        };
    }

    private static String loot(String id) {
        ChestTableOverrides world = ArcadiaDungeon.lootAdmin().tables().current();
        ChestTable table = world.tables().get(id);
        if (table != null) {
            return set(ChestTableJson.tree(table));
        }
        return world.removed().contains(id) ? REMOVED : "";
    }

    private static String enemy(String id) {
        EnemyDefinition enemy = ArcadiaDungeon.content().store().current().enemies().get(id);
        return enemy == null ? "" : set(EnemyWriter.json(enemy));
    }

    private static String dungeon(String id) {
        DungeonDefinition dungeon = ArcadiaDungeon.content().store().current().dungeons().get(id);
        return dungeon == null ? "" : set(DungeonWriter.json(dungeon));
    }

    private static String customEnemy(String id) {
        com.google.gson.JsonObject json = ArcadiaDungeon.content().store().current()
                .raw(ContentOverrides.Kind.CUSTOM_ENEMY, id);
        return json == null ? "" : set(json);
    }

    private static String npc(String role) {
        com.arcadia.dungeon.core.sanctuary.NpcLook look = com.arcadia.dungeon.sanctuary.NpcLooks.all().get(role);
        return look == null ? "" : set(look.toJson());
    }

    private static String created(String id) {
        CreatedDungeon dungeon = CreatorSetup.service() == null ? null : CreatorSetup.service().store().all().get(id);
        return dungeon == null ? "" : set(dungeon.toJson());
    }

    // ---------------------------------------------------------------- remise d'un état

    /** Remet l'élément dans {@code state} par les services habituels. {@code null} si fait, sinon la raison. */
    static String restore(MinecraftServer server, String kind, String target, String state, String by) {
        JsonObject parsed = state.isEmpty() || !state.startsWith("{") ? null
                : JsonParser.parseString(state).getAsJsonObject();
        String json = parsed != null && parsed.has("set") ? parsed.get("set").toString() : null;
        boolean removed = parsed != null && parsed.has("removed");
        AdminService admin = ArcadiaDungeon.admin();
        return switch (kind) {
            case ChangeLog.QUEST -> {
                AdminService.Result result;
                if (json != null) {
                    result = admin.saveQuest(server, target, json, by);
                } else if (removed) {
                    result = admin.deleteQuest(server, target, by);
                } else if (ArcadiaDungeon.quests().definitions().base(target).isPresent()) {
                    result = admin.restoreQuest(server, target, by);
                } else {
                    result = admin.deleteQuest(server, target, by);
                }
                yield result.ok() ? null : result.message();
            }
            case ChangeLog.LINE -> {
                WorldOverrides.LineRef ref = lineRef(target);
                if (ref == null) {
                    yield Problem.of("admin_line_unknown");
                }
                AdminService.Result result = admin.setLine(server, ref.tree(), ref.node(), ref.line(), state, by);
                yield result.ok() ? null : result.message();
            }
            case ChangeLog.SETTING -> {
                int value = Integer.parseInt(state);
                AdminService.Result result = target.equals("reset_hour") ? admin.resetHour(server, value, by)
                        : admin.dailyCount(server, value, by);
                yield result.ok() ? null : result.message();
            }
            case ChangeLog.LOOT -> ArcadiaDungeon.lootAdmin().setTable(server, target, json, removed, by);
            case ChangeLog.ENEMY, ChangeLog.DUNGEON -> {
                ContentOverrides.Kind which = kind.equals(ChangeLog.ENEMY) ? ContentOverrides.Kind.ENEMY
                        : ContentOverrides.Kind.DUNGEON;
                AdminService.Result result;
                if (json != null) {
                    result = which == ContentOverrides.Kind.ENEMY
                            ? ArcadiaDungeon.content().saveEnemy(server, target, json, by)
                            : ArcadiaDungeon.content().saveDungeon(server, target, json, by);
                } else {
                    result = ArcadiaDungeon.content().restore(server, which, target, by);
                }
                yield result.ok() ? null : result.message();
            }
            case ChangeLog.CUSTOM_ENEMY -> {
                if (!ArcadiaDungeon.content().mayEditCustom(server, by)) {
                    yield Problem.of("content_custom_denied");
                }
                AdminService.Result result = json != null
                        ? ArcadiaDungeon.content().saveCustom(server, target, json, by)
                        : ArcadiaDungeon.content().restore(server, ContentOverrides.Kind.CUSTOM_ENEMY, target, by);
                yield result.ok() ? null : result.message();
            }
            case ChangeLog.CREATED -> CreatorSetup.service().setCreated(server, target,
                    json == null ? null : CreatedDungeon.fromJson(JsonParser.parseString(json).getAsJsonObject()), by,
                    "save");
            case ChangeLog.NPC -> {
                String problem = json != null ? com.arcadia.dungeon.sanctuary.NpcLooks.save(target, json, by)
                        : com.arcadia.dungeon.sanctuary.NpcLooks.restore(target, by);
                yield problem.isEmpty() ? null : problem;
            }
            default -> Problem.of("undo_no_undo");
        };
    }
}
