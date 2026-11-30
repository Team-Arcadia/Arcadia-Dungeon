package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.dialogue.DialogueLine;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fichier {@code serverconfig/arcadia_dungeon-admin.json} du monde : réglages du menu d'administration
 * ({@link WorldOverrides}), relu au démarrage et sur demande, réécrit à chaque changement (fichier temporaire puis
 * remplacement). Fournit les surcouches appliquées aux quêtes et aux dialogues du datapack.
 */
public final class AdminStore {

    public static final String FILE = "arcadia_dungeon-admin.json";
    /** Clé absente des traductions : la réplique réécrite s'affiche par son texte de repli. */
    public static final String EDITED_LINE = "arcadia_dungeon_admin.line";

    private volatile WorldOverrides current = new WorldOverrides();

    public WorldOverrides current() {
        return current;
    }

    /** Copie modifiable des réglages en vigueur. */
    WorldOverrides copy() {
        return current.copy();
    }

    public static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("serverconfig").resolve(FILE);
    }

    /**
     * Relit le fichier (absent : réglages vides). Un fichier illisible laisse les réglages vides ; il est d'abord
     * copié à côté ({@code arcadia_dungeon-admin.json.illisible-<date>}), pour que la modification suivante, qui
     * réécrit le fichier, ne perde rien.
     *
     * @return problèmes rencontrés (quêtes écartées, fichier refusé)
     */
    List<String> load(MinecraftServer server) {
        Path file = path(server);
        List<String> problems = new ArrayList<>();
        if (!Files.isRegularFile(file)) {
            current = new WorldOverrides();
            return problems;
        }
        try {
            WorldOverrides.Loaded loaded = WorldOverrides.parse(Files.readString(file, StandardCharsets.UTF_8));
            problems.addAll(loaded.problems());
            current = loaded.overrides();
        } catch (IOException | DataException e) {
            problems.add(FILE + " : " + e.getMessage());
            problems.add(FILE + " : " + setAside(file));
            current = new WorldOverrides();
        }
        return problems;
    }

    /** Copie horodatée d'un fichier refusé, à côté de lui ; jamais écrasée. */
    static String setAside(Path file) {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path copy = file.resolveSibling(FILE + ".illisible-" + stamp);
        for (int i = 2; Files.exists(copy) && i < 100; i++) {
            copy = file.resolveSibling(FILE + ".illisible-" + stamp + "-" + i);
        }
        try {
            Files.copy(file, copy);
            ArcadiaDungeon.LOGGER.warn("admin event=set_aside_file file={} copy={}", file, copy);
            return "copie gardée dans " + copy.getFileName();
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("admin event=set_aside_failed file={} : {}", file, e.getMessage());
            return "copie impossible : " + e.getMessage();
        }
    }

    /** Écrit {@code next} puis le met en vigueur ; en cas d'échec, rien ne change. */
    void save(MinecraftServer server, WorldOverrides next) throws IOException {
        Path file = path(server);
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(FILE + ".tmp");
        Files.writeString(temp, next.write(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
        current = next;
    }

    void clear() {
        current = new WorldOverrides();
    }

    // ---------------------------------------------------------------- surcouches

    /** Quêtes du monde ajoutées ou à la place de celles du datapack ; quêtes retirées ôtées. */
    Map<ResourceLocation, QuestDefinition> quests(Map<ResourceLocation, QuestDefinition> pack) {
        WorldOverrides overrides = current;
        for (String id : overrides.removed()) {
            ResourceLocation location = ResourceLocation.tryParse(id);
            if (location != null) {
                pack.remove(location);
            }
        }
        overrides.quests().forEach((id, quest) -> {
            ResourceLocation location = ResourceLocation.tryParse(id);
            if (location != null) {
                pack.put(location, quest);
            }
        });
        return pack;
    }

    /** Répliques réécrites : clé {@link #EDITED_LINE} et texte de repli, expression gardée. */
    Map<ResourceLocation, DialogueTree> dialogues(Map<ResourceLocation, DialogueTree> pack) {
        Map<String, Map<String, Map<Integer, String>>> byTree = new HashMap<>();
        current.lines().forEach((ref, text) -> byTree.computeIfAbsent(ref.tree(), key -> new HashMap<>())
                .computeIfAbsent(ref.node(), key -> new HashMap<>()).put(ref.line(), text));
        byTree.forEach((treeId, nodes) -> {
            ResourceLocation location = ResourceLocation.tryParse(treeId);
            DialogueTree tree = location == null ? null : pack.get(location);
            if (tree == null) {
                return;
            }
            Map<String, DialogueNode> edited = new HashMap<>(tree.nodes());
            nodes.forEach((nodeId, lines) -> {
                DialogueNode node = edited.get(nodeId);
                if (node == null) {
                    return;
                }
                List<DialogueLine> replaced = new ArrayList<>(node.lines());
                lines.forEach((index, text) -> {
                    if (index < replaced.size()) {
                        replaced.set(index, new DialogueLine(EDITED_LINE, text, replaced.get(index).expression()));
                    }
                });
                edited.put(nodeId, new DialogueNode(node.id(), node.speaker(), node.name(), node.voice(), replaced,
                        node.choices(), node.next(), node.actions()));
            });
            pack.put(location, new DialogueTree(tree.id(), tree.speaker(), tree.name(), tree.voice(), tree.start(),
                    edited));
        });
        return pack;
    }

    static void log(List<String> problems) {
        for (String problem : problems) {
            ArcadiaDungeon.LOGGER.error("{} : {}", FILE, problem);
        }
    }
}
