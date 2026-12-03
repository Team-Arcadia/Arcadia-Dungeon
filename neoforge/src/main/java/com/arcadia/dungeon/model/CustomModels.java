package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.model.ModelLimits;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Modèles personnalisés : créés de zéro dans l'Atelier, sous un identifiant libre ({@link ModelLimits#custom}). Ils
 * suivent le chemin des modèles par défaut modifiés (mêmes vérifications, plafonds, fichiers, historique, synchro,
 * export) ; ce qui leur est propre vit ici : leur nombre, leur lecture au démarrage, qui les porte, et le refus de
 * les supprimer tant qu'un ennemi s'en sert.
 */
public final class CustomModels {

    private CustomModels() {}

    /** Nombre de modèles personnalisés publiés sur ce monde (thread serveur). */
    public static int count() {
        int count = 0;
        for (ModelStore.Entry entry : ModelStore.all()) {
            if (ModelLimits.custom(entry.id())) {
                count++;
            }
        }
        return count;
    }

    /** Identifiants proposés par les commandes : modèles par défaut, puis personnalisés publiés. */
    public static List<String> allIds() {
        List<String> out = new ArrayList<>(ModelLimits.IDS);
        for (ModelStore.Entry entry : ModelStore.all()) {
            if (ModelLimits.custom(entry.id())) {
                out.add(entry.id());
            }
        }
        return out;
    }

    /**
     * Identifiants à relire dans le dossier du monde : les modèles par défaut, puis les fichiers {@code <id>.json}
     * et les dossiers de clips dont le nom est un identifiant personnalisé valide ({@link ModelLimits#MAX_CUSTOM} au
     * plus, par ordre alphabétique ; le surplus est signalé). Hors du thread serveur.
     */
    public static List<String> ids(Path directory) {
        List<String> out = new ArrayList<>(ModelLimits.IDS);
        TreeSet<String> custom = new TreeSet<>();
        try (Stream<Path> list = Files.list(directory)) {
            list.forEach(path -> {
                String name = path.getFileName().toString();
                String id = name.endsWith(".json") ? name.substring(0, name.length() - 5) : name;
                if (ModelLimits.custom(id) && (name.endsWith(".json") || Files.isDirectory(path))) {
                    custom.add(id);
                }
            });
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("models event=folder_unreadable : {}", e.getMessage());
        }
        int kept = 0;
        for (String id : custom) {
            if (kept++ >= ModelLimits.MAX_CUSTOM) {
                ArcadiaDungeon.LOGGER.warn("models event=file_refused id={} : plus de {} modèles personnalisés", id,
                        ModelLimits.MAX_CUSTOM);
                continue;
            }
            out.add(id);
        }
        return out;
    }

    /** Ennemis (réglages en vigueur : datapack et monde) habillés de ce modèle. */
    public static List<String> users(String id) {
        List<String> npcs = com.arcadia.dungeon.sanctuary.NpcLooks.users(id);
        if (!npcs.isEmpty()) {
            List<String> all = new java.util.ArrayList<>(enemyUsers(id));
            all.addAll(npcs);
            return all;
        }
        return enemyUsers(id);
    }

    private static List<String> enemyUsers(String id) {
        List<String> out = new ArrayList<>();
        for (EnemyDefinition enemy : ArcadiaDungeon.enemies().all()) {
            if (enemy.model().equals(id)) {
                out.add(enemy.id());
            }
        }
        return out;
    }

    /**
     * Raison de refuser le retrait d'un modèle, vide s'il est permis : un modèle personnalisé porté par un ennemi ne
     * se supprime pas (l'ennemi retomberait sans prévenir sur son modèle d'origine). Un modèle par défaut revient
     * toujours à son origine.
     */
    public static String deleteProblem(String id) {
        if (!ModelLimits.custom(id)) {
            return "";
        }
        List<String> users = users(id);
        if (users.isEmpty()) {
            return "";
        }
        // Un argument est court : les deux premiers porteurs, puis le nombre des autres.
        String first = String.join(", ", users.subList(0, Math.min(2, users.size())));
        return users.size() > 2 ? com.arcadia.dungeon.core.model.Problem.of("model_in_use_more", first, users.size() - 2)
                : com.arcadia.dungeon.core.model.Problem.of("model_in_use", first);
    }

    /** Bilan d'un détachement : porteurs rendus à leur modèle d'origine, porteurs refusés (avec la raison). */
    public record Detached(int count, List<String> refused) {}

    /**
     * Rend son modèle d'origine à chaque porteur de {@code id} : ennemis (réglage du monde, par le configurateur) et
     * personnages du lieu central. Chaque porteur passe par son service habituel : mêmes contrôles, une entrée
     * d'historique annulable par porteur. Thread serveur ; l'appelant a jugé la permission.
     */
    public static Detached detach(net.minecraft.server.MinecraftServer server, String id, String by) {
        int count = 0;
        List<String> refused = new ArrayList<>();
        for (String enemy : enemyUsers(id)) {
            EnemyDefinition current = ArcadiaDungeon.enemies().all().stream()
                    .filter(e -> e.id().equals(enemy)).findFirst().orElse(null);
            if (current == null) {
                continue;
            }
            com.arcadia.dungeon.admin.AdminService.Result result = ArcadiaDungeon.content().saveEnemy(server, enemy,
                    com.arcadia.dungeon.core.enemy.EnemyWriter.json(current.withModel("")).toString(), by);
            if (result.ok()) {
                count++;
            } else {
                refused.add(enemy + " : " + result.message());
            }
        }
        for (String role : com.arcadia.dungeon.sanctuary.NpcLooks.users(id)) {
            String problem = com.arcadia.dungeon.sanctuary.NpcLooks.restore(role, by);
            if (problem.isEmpty()) {
                count++;
            } else {
                refused.add(role + " : " + problem);
            }
        }
        ArcadiaDungeon.LOGGER.info("models event=detached id={} by={} users={} refused={}", id, by, count,
                refused.size());
        com.arcadia.dungeon.archive.ChangeLog.note(com.arcadia.dungeon.archive.ChangeLog.MODEL, id, "detach", by,
                "", "users=" + count);
        return new Detached(count, List.copyOf(refused));
    }
}
