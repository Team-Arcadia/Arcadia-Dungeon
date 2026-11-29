package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.core.kit.KitManifest;
import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Datapack du monde où l'éditeur de salles écrit les kits modifiés ({@code <monde>/datapacks/arcadia_dungeon_kits}).
 * Un datapack du monde passe devant les ressources du mod : le jar n'est jamais réécrit. Chaque fichier
 * est écrit à côté puis déplacé, pour ne jamais laisser un fichier à moitié écrit.
 */
public final class KitPack {

    public static final String FOLDER = "arcadia_dungeon_kits";

    private KitPack() {}

    /** Chemin du manifeste d'un kit dans un dossier de ressources ({@code data/...}). */
    public static Path manifest(Path root, ResourceLocation kit) {
        return root.resolve("data").resolve(kit.getNamespace()).resolve("dungeon_kit").resolve(kit.getPath() + ".json");
    }

    /** Chemin d'une structure dans un dossier de ressources. */
    public static Path structure(Path root, ResourceLocation structure) {
        return root.resolve("data").resolve(structure.getNamespace()).resolve("structure")
                .resolve(structure.getPath() + ".nbt");
    }

    /** Écrit le pack (pack.mcmeta s'il manque), le manifeste et la structure. */
    public static void write(Path pack, ResourceLocation kit, JsonObject manifest,
                             ResourceLocation structure, CompoundTag template) throws IOException {
        Path meta = pack.resolve("pack.mcmeta");
        if (!Files.exists(meta)) {
            int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
            writeText(meta, "{\n  \"pack\": {\n    \"pack_format\": " + format
                    + ",\n    \"description\": \"Arcadia Dungeon : kits modifiés par l'éditeur de salles\"\n  }\n}\n");
        }
        writeSources(pack, kit, manifest, structure, template);
    }

    /** Manifeste et structure seuls, dans un dossier de ressources (datapack ou sources du mod). */
    public static void writeSources(Path root, ResourceLocation kit, JsonObject manifest,
                                    ResourceLocation structure, CompoundTag template) throws IOException {
        writeText(manifest(root, kit), KitManifest.format(manifest));
        Path nbt = structure(root, structure);
        Files.createDirectories(nbt.getParent());
        Path temp = nbt.resolveSibling(nbt.getFileName() + ".tmp");
        NbtIo.writeCompressed(template, temp);
        Files.move(temp, nbt, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void writeText(Path path, String text) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
    }
}
