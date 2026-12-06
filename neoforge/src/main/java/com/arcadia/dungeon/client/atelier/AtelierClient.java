package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.net.ModelHistoryList;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Entrées de l'Atelier côté client : ouverture (outil d'ArcadiaBuild, commande), réception de l'historique, et les fichiers locaux
 * de {@code config/arcadia_dungeon/atelier/} : brouillons ({@code drafts/}, écrits hors du fil de rendu), imports
 * ({@code import/*.bbmodel}) et exports ({@code export/<id>.bbmodel} et {@code .png}).
 */
public final class AtelierClient {

    private static ModelHistoryList history;

    private AtelierClient() {}

    public static Path dir(String sub) {
        return FMLPaths.CONFIGDIR.get().resolve(ArcadiaDungeon.MOD_ID).resolve("atelier").resolve(sub);
    }

    /** Ouvre l'éditeur sur un modèle, ou la liste des modèles ({@link AtelierListScreen}) si l'identifiant est vide. */
    public static void open(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (id == null || !ModelLimits.usable(id)) {
            mc.setScreen(new AtelierListScreen());
            return;
        }
        AtelierDoc open = AtelierTabs.find(id);
        if (open != null) {
            mc.setScreen(new AtelierScreen(open));
            return;
        }
        // Brouillon (géométrie, image, calques) lu et décodé hors du fil de rendu, derrière les écritures en file :
        // l'écran s'ouvre quand il est prêt. Une autre ouverture demandée entre-temps l'emporte.
        int ticket = ++opening;
        AtelierIo.ask(() -> java.util.Optional.ofNullable(draft(id)), read -> {
            if (ticket != opening) {
                return;
            }
            AtelierDoc doc = read == null ? null : read.orElse(null);
            if (doc != null) {
                doc.dirty = true;
            } else {
                doc = current(id);
            }
            if (doc != null) {
                mc.setScreen(new AtelierScreen(doc));
            }
        });
    }

    /** Numéro de la dernière ouverture demandée (fil du client seulement). */
    private static int opening;

    public static void history(ModelHistoryList list) {
        history = list;
    }

    public static ModelHistoryList history() {
        return history;
    }

    public static void forgetHistory() {
        history = null;
    }

    // ---------------------------------------------------------------- documents

    /** Brouillon local s'il existe, sinon le modèle en cours (publié ou par défaut) avec sa texture. */
    public static AtelierDoc load(String id) {
        AtelierDoc draft = draft(id);
        if (draft != null) {
            draft.dirty = true;
            return draft;
        }
        return current(id);
    }

    /** Modèle en cours chez ce client (surcouche du serveur, sinon défaut). */
    public static AtelierDoc current(String id) {
        ModelDefinition model = ModelLibrary.definition(id);
        if (model == null) {
            return null;
        }
        byte[] png = ModelLibrary.overrideTexture(id);
        int[] pixels = AtelierView.pixels(png, model.textureWidth(), model.textureHeight());
        if (pixels == null) {
            pixels = defaultPixels(id, model);
        }
        AtelierDoc doc = new AtelierDoc(id, model, pixels);
        doc.base = ModelLibrary.fingerprint(id);
        doc.displayName = ModelLibrary.label(id);
        return doc;
    }

    /** Modèle par défaut du mod (pour « revenir au défaut » et « nouveau à partir de »). */
    public static AtelierDoc defaults(String id) {
        ModelDefinition model = ModelLibrary.defaultDefinition(id);
        return model == null ? null : new AtelierDoc(id, model, defaultPixels(id, model));
    }

    private static int[] defaultPixels(String id, ModelDefinition model) {
        try (InputStream in = Minecraft.getInstance().getResourceManager()
                .getResourceOrThrow(ModelLibrary.defaultTexture(id)).open()) {
            int[] pixels = AtelierView.pixels(in.readAllBytes(), model.textureWidth(), model.textureHeight());
            if (pixels != null) {
                return pixels;
            }
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("atelier event=texture_missing id={} : {}", id, e.toString());
        }
        return new int[model.textureWidth() * model.textureHeight()];
    }

    // ---------------------------------------------------------------- brouillons

    /** Brouillon lu sur le disque, sans rien toucher du jeu : peut tourner hors du fil de rendu (vignettes). */
    static AtelierDoc readDraft(String id) {
        return draft(id);
    }

    private static AtelierDoc draft(String id) {
        Path json = dir("drafts").resolve(id + ".json");
        Path png = dir("drafts").resolve(id + ".png");
        try {
            if (!Files.isRegularFile(json) || !Files.isRegularFile(png)
                    || Files.size(json) > ModelLimits.MAX_JSON_BYTES || Files.size(png) > 4 * ModelLimits.MAX_PNG_BYTES) {
                return null;
            }
            byte[] text = Files.readAllBytes(json);
            ModelDefinition model = ModelJson.parse(text);
            int[] pixels = AtelierView.pixels(Files.readAllBytes(png), model.textureWidth(), model.textureHeight());
            if (pixels == null) {
                return null;
            }
            AtelierDoc doc = new AtelierDoc(id, model, pixels);
            doc.displayName = ModelJson.label(text);
            // Version publiée dont partait le brouillon : sans elle, il est tenu pour parti du modèle par défaut.
            Path base = dir("drafts").resolve(id + ".base");
            try {
                if (Files.isRegularFile(base) && Files.size(base) <= 32) {
                    doc.base = Long.parseUnsignedLong(Files.readString(base).strip(), 16);
                }
            } catch (IOException | RuntimeException e) {
                // Repère illisible : le brouillon lui-même est bon, il ne doit pas être écarté puis écrasé.
                ArcadiaDungeon.LOGGER.warn("atelier event=draft_base_unreadable id={} : {}", id, e.toString());
            }
            // Calques de l'éditeur d'image (bornés) ; illisibles : l'image aplatie suffit.
            Path layers = dir("drafts").resolve(id + ".layers");
            if (Files.isRegularFile(layers) && Files.size(layers) <= com.arcadia.dungeon.core.image.Layers.MAX_SAVED_BYTES) {
                doc.layers = com.arcadia.dungeon.core.image.Layers.load(Files.readAllBytes(layers), model.textureWidth(),
                        model.textureHeight());
            }
            return doc;
        } catch (IOException | RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("atelier event=draft_unreadable id={} : {}", id, e.toString());
            return null;
        }
    }

    private static final java.util.concurrent.atomic.AtomicInteger DRAFT_CHANGES =
            new java.util.concurrent.atomic.AtomicInteger();

    /** Compteur des brouillons écrits ou retirés : les listes ne relisent le dossier que s'il a bougé. */
    public static int draftChanges() {
        return DRAFT_CHANGES.get();
    }

    private static java.util.Set<String> draftIds = java.util.Set.of();
    private static int draftIdsAt = -1;
    /** Fichiers du dossier des brouillons regardés au plus (quatre fichiers par modèle). */
    private static final int MAX_DRAFT_FILES = 4096;

    /**
     * Identifiants qui ont un brouillon. Le dossier n'est relu que si un brouillon a été écrit ou retiré depuis la
     * dernière lecture ({@link #draftChanges}) : les écrans peuvent le demander à chaque image ou à chaque touche.
     */
    static synchronized java.util.Set<String> draftIds() {
        int now = DRAFT_CHANGES.get();
        if (now != draftIdsAt) {
            java.util.Set<String> found = new java.util.TreeSet<>();
            try (Stream<Path> list = Files.list(dir("drafts"))) {
                list.limit(MAX_DRAFT_FILES).forEach(path -> {
                    String name = path.getFileName().toString();
                    if (name.endsWith(".json")) {
                        found.add(name.substring(0, name.length() - 5));
                    }
                });
            } catch (IOException | RuntimeException e) {
                // Pas encore de dossier de brouillons.
            }
            draftIds = found;
            draftIdsAt = now;
        }
        return draftIds;
    }

    /** Oublie la liste des brouillons (ouverture d'un écran : un fichier a pu être posé ou retiré à la main). */
    static void rescanDrafts() {
        DRAFT_CHANGES.incrementAndGet();
    }

    public static boolean hasDraft(String id) {
        return draftIds().contains(id);
    }

    /** Écrit le brouillon hors du fil de rendu, en file et sans demi-fichier (modèle immuable, image copiée). */
    public static void saveDraft(AtelierDoc doc) {
        ModelDefinition model = doc.model();
        int[] pixels = doc.pixels().clone();
        String id = doc.id;
        long base = doc.base;
        String label = doc.displayName;
        com.arcadia.dungeon.core.image.Layers layers = doc.layers == null ? null : doc.layers.snapshot();
        AtelierIo.later(() -> {
            try {
                Path folder = dir("drafts");
                byte[] saved = layers == null || layers.size() < 2 ? null : layers.save();
                if (saved == null) {
                    Files.deleteIfExists(folder.resolve(id + ".layers"));
                } else {
                    AtelierIo.write(folder.resolve(id + ".layers"), saved);
                }
                // La géométrie en dernier : c'est elle qui annonce un brouillon ; la paire est toujours entière.
                AtelierIo.write(folder.resolve(id + ".base"),
                        Long.toHexString(base).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                AtelierIo.write(folder.resolve(id + ".png"),
                        AtelierView.png(pixels, model.textureWidth(), model.textureHeight()));
                AtelierIo.write(folder.resolve(id + ".json"), ModelJson.bytes(model, label));
                DRAFT_CHANGES.incrementAndGet();
            } catch (IOException | RuntimeException e) {
                ArcadiaDungeon.LOGGER.warn("atelier event=draft_failed id={} : {}", id, e.toString());
            }
        });
    }

    /**
     * Modèles personnalisés visibles de ce client : ceux publiés sur le serveur, puis les brouillons locaux pas
     * encore publiés (créés par l'assistant « Nouveau modèle »), par ordre alphabétique, sans doublon.
     */
    public static List<String> customIds() {
        java.util.TreeSet<String> out = new java.util.TreeSet<>(ModelLibrary.customIds());
        for (String id : draftIds()) {
            if (ModelLimits.custom(id) && !AtelierFxTry.motifId(id) && out.size() < 2 * ModelLimits.MAX_CUSTOM) {
                out.add(id);
            }
        }
        return new ArrayList<>(out);
    }

    /**
     * Ce qu'un modèle personnalisé donnera une fois attribué : pour les ennemis qui le portent vraiment (table de
     * contenu reçue), sinon pour tous les ennemis, prêt ou les os qui manquent (os vides, immobiles). Texte d'une
     * ligne pour la barre d'état : au plus trois hôtes incomplets sont nommés.
     */
    public static String compat(String id, ModelDefinition model) {
        java.util.Map<String, List<String>> missing = com.arcadia.dungeon.client.model.ModelHosts.missing(id, model);
        StringBuilder out = new StringBuilder();
        int ready = 0;
        int shown = 0;
        for (java.util.Map.Entry<String, List<String>> e : missing.entrySet()) {
            if (e.getValue().isEmpty()) {
                ready++;
            } else if (shown++ < 3) {
                out.append(out.isEmpty() ? "" : "  ·  ").append(net.minecraft.client.resources.language.I18n.get(
                        "arcadia_dungeon.atelier.compat.missing", e.getKey(), String.join(", ", e.getValue())));
            }
        }
        String head = net.minecraft.client.resources.language.I18n.get("arcadia_dungeon.atelier.compat.ready",
                ready, missing.size());
        return out.isEmpty() ? head : head + "  ·  " + out;
    }

    /** Retire le brouillon ; même file que les écritures : une écriture demandée avant ne lui survit pas. */
    public static void dropDraft(String id) {
        AtelierIo.later(() -> {
            try {
                Files.deleteIfExists(dir("drafts").resolve(id + ".json"));
                Files.deleteIfExists(dir("drafts").resolve(id + ".png"));
                Files.deleteIfExists(dir("drafts").resolve(id + ".base"));
                Files.deleteIfExists(dir("drafts").resolve(id + ".layers"));
                DRAFT_CHANGES.incrementAndGet();
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("atelier event=draft_kept id={} : {}", id, e.toString());
            }
        });
    }

    // ---------------------------------------------------------------- import, export

    /** Modèles proposés à l'import : {@code .bbmodel} et géométries Bedrock {@code .geo.json} (64 au plus). */
    public static List<String> imports() {
        return imports(".bbmodel", ".geo.json");
    }

    /** Animations proposées à l'import : {@code .bbmodel} et {@code .animation.json} Bedrock (64 au plus). */
    public static List<String> animImports() {
        return imports(".bbmodel", ".animation.json");
    }

    private static List<String> imports(String first, String second) {
        Path folder = dir("import");
        try {
            Files.createDirectories(folder);
            try (Stream<Path> list = Files.list(folder)) {
                return new ArrayList<>(list.map(p -> p.getFileName().toString())
                        .filter(n -> n.endsWith(first) || n.endsWith(second)).sorted().limit(64).toList());
            }
        } catch (IOException e) {
            return List.of();
        }
    }

    /**
     * Lit un {@code .bbmodel} ou un {@code .geo.json} du dossier d'import ; rend le problème, ou une chaîne vide si
     * le document a changé. Une géométrie Bedrock n'embarque pas de texture : image vide, à peindre ou à importer.
     */
    public static String importFile(AtelierDoc doc, String name) {
        ImportRead read = readImport(name);
        if (read.problem().isEmpty()) {
            doc.replace(read.model(), read.pixels());
        }
        return read.problem();
    }

    /** Fichier d'import lu : le problème (vide si tout va bien), sinon le modèle et son image. */
    record ImportRead(String problem, ModelDefinition model, int[] pixels) {}

    /**
     * Comme {@link #importFile}, mais lecture, analyse et décodage hors du fil de rendu ; {@code done} reçoit le
     * problème (vide si le document a changé) sur le fil du client. Chemin des gestes de l'interface.
     */
    static void importFileLater(AtelierDoc doc, String name, java.util.function.Consumer<String> done) {
        AtelierIo.ask(() -> readImport(name), read -> {
            if (read == null) {
                done.accept(refused(name));
                return;
            }
            if (read.problem().isEmpty()) {
                doc.replace(read.model(), read.pixels());
            }
            done.accept(read.problem());
        });
    }

    /** Lit et vérifie un fichier d'import sans toucher au document : peut tourner hors du fil de rendu. */
    static ImportRead readImport(String name) {
        Path file = dir("import").resolve(name).normalize();
        try {
            if (!file.startsWith(dir("import")) || !Files.isRegularFile(file) || Files.size(file) > BbModel.MAX_FILE_BYTES) {
                return new ImportRead(net.minecraft.client.resources.language.I18n.get(
                        "arcadia_dungeon.atelier.status.import_missing", name), null, null);
            }
            boolean bedrock = name.endsWith(".geo.json");
            BbModel.Imported imported = bedrock ? null : BbModel.read(Files.readAllBytes(file));
            ModelDefinition model = bedrock ? com.arcadia.dungeon.core.model.BedrockGeo.read(Files.readAllBytes(file))
                    .model() : imported.model();
            List<String> problems = com.arcadia.dungeon.core.model.ModelValidator.problems(model);
            if (!problems.isEmpty()) {
                return new ImportRead(refused(com.arcadia.dungeon.model.Problems.text(problems.get(0))), null, null);
            }
            int[] pixels = bedrock ? null
                    : AtelierView.pixels(imported.texture(), model.textureWidth(), model.textureHeight());
            if (pixels == null) {
                // Texture non embarquée ou d'une autre taille : image vide aux dimensions du modèle.
                pixels = new int[model.textureWidth() * model.textureHeight()];
            }
            return new ImportRead("", model, pixels);
        } catch (IOException | RuntimeException e) {
            return new ImportRead(refused(e.getMessage() == null ? e.toString()
                    : com.arcadia.dungeon.model.Problems.text(e.getMessage())), null, null);
        }
    }

    /** Phrase d'import refusé dans la langue du jeu ; le détail vient de l'analyse du fichier (core). */
    private static String refused(String detail) {
        return net.minecraft.client.resources.language.I18n.get("arcadia_dungeon.atelier.status.import_refused", detail);
    }

    /** Écrit {@code export/<nom>.bbmodel}, {@code <nom>.geo.json} (Bedrock) et {@code <nom>.png} hors du fil de rendu. */
    public static Path export(AtelierDoc doc, String name) {
        ModelDefinition model = doc.model();
        byte[] png = AtelierView.png(doc.pixels(), model.textureWidth(), model.textureHeight());
        Path folder = dir("export");
        Util.ioPool().execute(() -> {
            try {
                Files.createDirectories(folder);
                Files.write(folder.resolve(name + ".bbmodel"),
                        BbModel.write(name, model, png).getBytes(StandardCharsets.UTF_8));
                Files.write(folder.resolve(name + ".png"), png);
                Files.write(folder.resolve(name + ".geo.json"),
                        com.arcadia.dungeon.core.model.BedrockGeo.write(name, model).getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                ArcadiaDungeon.LOGGER.warn("atelier event=export_failed name={} : {}", name, e.toString());
            }
        });
        return folder.resolve(name + ".bbmodel");
    }

    /** Remplace la texture par {@code import/<id>.png} s'il a les dimensions du modèle. */
    public static boolean importPng(AtelierDoc doc) {
        int[] pixels = readPng(doc.id, doc.width(), doc.height());
        if (pixels != null) {
            doc.replace(doc.model(), pixels);
        }
        return pixels != null;
    }

    /**
     * Comme {@link #importPng}, mais lecture et décodage hors du fil de rendu ; {@code done} reçoit le résultat sur
     * le fil du client. Sans effet (faux) si le modèle a changé de dimensions de texture entre-temps.
     */
    static void importPngLater(AtelierDoc doc, java.util.function.Consumer<Boolean> done) {
        int w = doc.width(), h = doc.height();
        AtelierIo.ask(() -> java.util.Optional.ofNullable(readPng(doc.id, w, h)), read -> {
            int[] pixels = read == null ? null : read.orElse(null);
            boolean ok = pixels != null && doc.width() == w && doc.height() == h;
            if (ok) {
                doc.replace(doc.model(), pixels);
            }
            done.accept(ok);
        });
    }

    /** Pixels de {@code import/<id>.png} aux dimensions demandées, ou {@code null} : sans effet sur le jeu. */
    private static int[] readPng(String id, int w, int h) {
        try {
            Path file = dir("import").resolve(id + ".png");
            if (!Files.isRegularFile(file) || Files.size(file) > 4 * ModelLimits.MAX_PNG_BYTES) {
                return null;
            }
            return AtelierView.pixels(Files.readAllBytes(file), w, h);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
