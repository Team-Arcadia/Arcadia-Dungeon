package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.BbAnim;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sorties de l'onglet « Animer » : publication d'un clip et retour au code, export et import {@code .bbmodel},
 * brouillons de travail sur disque (écrits à la fermeture et régulièrement, relus à l'ouverture).
 */
final class AtelierAnimFiles {

    private final AtelierAnimClip ed;

    AtelierAnimFiles(AtelierAnimClip ed) {
        this.ed = ed;
    }

    void publish() {
        List<String> problems = AnimJson.problems(ed.clip);
        if (!problems.isEmpty()) {
            ed.screen.status(com.arcadia.dungeon.model.Problems.text(problems.get(0)), AtelierTheme.DANGER);
            return;
        }
        if (ModelClient.sending()) {
            ed.screen.say("busy", AtelierTheme.AMBER);
            return;
        }
        ed.clip.model = ed.doc.id;
        // Le brouillon et son fichier de travail restent jusqu'à la réponse : un refus du serveur ne perd rien.
        ModelClient.publishClip(ed.doc.id, ed.state, AnimJson.write(ed.clip).getBytes(StandardCharsets.UTF_8));
        ed.screen.say("publishing", AtelierTheme.AMBER);
    }

    /**
     * Publication acceptée par le serveur : le brouillon de l'état et son fichier de travail partent, sauf si le
     * clip a été retouché depuis l'envoi ({@code sent} : le JSON envoyé).
     */
    void published(String state, byte[] sent) {
        // Écran rouvert avant la réponse : l'état n'était ni publié ni encore relu du dossier de travail, il doit
        // rester dans la liste puisqu'il est maintenant publié.
        if (!ed.states.contains(state) && ed.states.size() < AnimJson.MAX_STATES) {
            ed.states.add(state);
        }
        AnimClip current = ed.edited.get(state);
        if (current == null) {
            dropWork(state);
        } else if (sent != null
                && java.util.Arrays.equals(AnimJson.write(current).getBytes(StandardCharsets.UTF_8), sent)) {
            ed.edited.remove(state);
            dropWork(state);
            unsaved.remove(state);
        }
    }

    /** État pour lequel « revenir au code » attend son second clic, et le tick du premier. */
    private String armed = "";
    private int armedAt;

    /**
     * « Revenir au code » depuis l'interface : l'action efface le brouillon, vide l'annulation et retire le clip
     * publié pour tous les joueurs, donc elle demande un second clic sur le même état (dans les dix secondes).
     */
    void backToCode() {
        String target = ed.state;
        boolean confirmed = target.equals(armed) && ed.screen.ticks - armedAt <= 200;
        String problem = backToCode(confirmed);
        // Envoi en cours : une confirmation déjà donnée reste acquise, il suffit de recliquer.
        armed = problem.equals("anim.to_code_confirm") || problem.equals("busy") && confirmed ? target : "";
        armedAt = ed.screen.ticks;
        if (problem.isEmpty()) {
            ed.screen.say("publishing", AtelierTheme.AMBER);
        } else {
            ed.screen.say(problem, AtelierTheme.AMBER, target);
        }
    }

    /**
     * Retire le clip publié : l'état revient à l'animation codée.
     *
     * @param confirmed faux : refusé ({@code anim.to_code_confirm}) s'il y a un brouillon ou un clip publié à perdre
     * @return clé du message de refus, vide si le retrait est parti
     */
    String backToCode(boolean confirmed) {
        if (ModelClient.sending()) {
            // Un envoi est en file : le retirer ou le doubler décalerait les réponses attendues.
            return "busy";
        }
        boolean loses = ed.edited.containsKey(ed.state) || ClipLibrary.published(ed.doc.id, ed.state) != null;
        if (loses && !confirmed) {
            return "anim.to_code_confirm";
        }
        ModelClient.resetClip(ed.doc.id, ed.state);
        unsaved.remove(ed.state);
        ed.edited.remove(ed.state);
        dropWork(ed.state);
        ClipLibrary.draft(ed.doc.id, ed.state, null);
        ed.clip = new AnimClip();
        ed.clip.model = ed.doc.id;
        ed.clip.length = ed.serverLength > 0 ? ed.serverLength : 40;
        ed.undo.clear();
        ed.redo.clear();
        ed.selected.clear();
        ed.changed(false);
        return "";
    }

    /** Clips en cours, pour l'export {@code .bbmodel}. */
    Map<String, AnimClip> clips() {
        Map<String, AnimClip> out = new LinkedHashMap<>();
        for (String name : ed.states) {
            AnimClip c = ed.edited.containsKey(name) ? ed.edited.get(name) : ClipLibrary.clip(ed.doc.id, name);
            if (c != null && c.keyCount() > 0) {
                out.put(name, c);
            }
        }
        return out;
    }

    /** Travaux lourds en cours (lecture, analyse, cuisson) : l'interface montre « en cours ». */
    int jobs;

    /** Travail hors du fil de rendu, résultat appliqué sur le fil du client ({@code null} : échec). */
    <T> void job(java.util.function.Supplier<T> work, java.util.function.Consumer<T> apply) {
        jobs++;
        AtelierIo.ask(work, result -> {
            jobs--;
            apply.accept(result);
        });
    }

    /**
     * Écrit {@code export/<id>-anim.bbmodel} (le modèle et ses clips) et, au format Bedrock,
     * {@code export/<id>.animation.json} avec sa géométrie {@code export/<id>.geo.json} ; l'encodage et l'écriture
     * se font hors du fil de rendu, sur une copie des clips.
     */
    Path export() {
        String id = ed.doc.id;
        var model = ed.doc.model();
        int[] pixels = ed.doc.pixels().clone();
        Path folder = AtelierClient.dir("export"), file = folder.resolve(id + "-anim.bbmodel");
        Map<String, AnimClip> clips = new LinkedHashMap<>();
        clips().forEach((name, c) -> clips.put(name, c.copy()));
        // m44 : un canal dont le budget de cuisson est épuisé n'est qu'approché dans le fichier Bedrock ; on le dit.
        List<String> notes = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        double tolerance = AtelierPrefs.get().bakeTolerance();
        job(() -> {
            write(file, BbAnim.attach(com.arcadia.dungeon.core.model.BbModel.write(id, model,
                    AtelierView.png(pixels, model.textureWidth(), model.textureHeight())), id, clips));
            write(folder.resolve(id + ".animation.json"), com.arcadia.dungeon.core.anim.BedrockAnim.write(id, clips,
                    tolerance, notes));
            write(folder.resolve(id + ".geo.json"), com.arcadia.dungeon.core.model.BedrockGeo.write(id, model));
            return file;
        }, done -> {
            if (!notes.isEmpty()) {
                ArcadiaDungeon.LOGGER.warn("atelier event=anim_export_approx model={} : {}", id, notes);
                ed.screen.say("anim.bake_approx", AtelierTheme.AMBER, notes.size());
            }
        });
        return file;
    }

    /** Résultat d'une lecture d'import : les clips, ou la raison de l'échec. */
    private record Read(Map<String, AnimClip> clips, String problem) {}

    /**
     * Animations d'un {@code .bbmodel} ou d'un {@code .animation.json} (Bedrock) du dossier d'import (4 Mio au
     * plus) : lues et analysées hors du fil de rendu ; celles qui portent un nom d'état deviennent des clips en
     * cours, et la barre d'état dit combien.
     */
    void importFile(String name) {
        Path file = AtelierClient.dir("import").resolve(name).normalize();
        if (!file.startsWith(AtelierClient.dir("import"))) {
            ed.screen.say("anim.imported", AtelierTheme.TEXT_DIM, 0);
            return;
        }
        ed.screen.say("anim.working", AtelierTheme.AMBER);
        this.<Read>job(() -> {
            try {
                if (Files.size(file) > 4 * 1024 * 1024) {
                    return new Read(Map.of(), "too_big");
                }
                String text = Files.readString(file);
                return new Read(name.endsWith(".animation.json") ? com.arcadia.dungeon.core.anim.BedrockAnim.read(text)
                        : BbAnim.read(text), null);
            } catch (IOException | RuntimeException e) {
                // Le détail (phrase de core, non traduite) va au journal ; l'écran dit l'échec dans sa langue.
                ArcadiaDungeon.LOGGER.warn("atelier event=anim_import_failed file={} : {}", name, e.toString());
                return new Read(Map.of(), "unreadable");
            }
        }, read -> {
            if (read != null && "too_big".equals(read.problem())) {
                ed.screen.say("anim.import_too_big", AtelierTheme.DANGER, name);
            } else if (read == null || read.problem() != null) {
                ed.screen.say("anim.import_failed", AtelierTheme.DANGER);
            } else {
                ed.screen.say("anim.imported", AtelierTheme.TEXT_DIM, adopt(read.clips()));
            }
        });
    }

    /** Clips déjà lus (fichier d'import, contenu passé par un assistant) : ceux d'un état connu et valides sont pris. */
    int adopt(Map<String, AnimClip> read) {
        int n = 0;
        for (Map.Entry<String, AnimClip> e : read.entrySet()) {
            if (ed.states.contains(e.getKey()) && AnimJson.problems(e.getValue()).isEmpty()) {
                e.getValue().model = ed.doc.id;
                ed.edited.put(e.getKey(), e.getValue());
                unsaved.add(e.getKey());
                n++;
            }
        }
        if (n > 0) {
            ed.doc.dirty = true;
            ed.state(ed.state);
        }
        return n;
    }

    private Path work(String name) {
        return AtelierClient.dir("anim").resolve(ed.doc.id).resolve(name + ".json");
    }

    private static void later(Runnable task) {
        AtelierIo.later(task);
    }

    void dropWork(String name) {
        Path file = work(name);
        later(() -> {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // Fichier de travail resté : il sera relu comme brouillon.
            }
        });
    }

    /** États dont le clip a changé depuis sa dernière écriture ; les autres ne sont pas réécrits. */
    final java.util.Set<String> unsaved = new java.util.HashSet<>();

    /** Écriture régulière : seuls les clips changés depuis leur dernière écriture. */
    void saveWork() {
        saveWork(false);
    }

    /**
     * Brouillons des clips : écrits à la fermeture ({@code all}) et régulièrement, relus à l'ouverture. L'encodage
     * et l'écriture se font hors du fil de rendu, sur une copie du clip.
     */
    void saveWork(boolean all) {
        ed.edited.forEach((name, c) -> {
            if (!all && !unsaved.contains(name)) {
                return;
            }
            Path file = work(name);
            AnimClip copy = c.copy();
            later(() -> write(file, AnimJson.write(copy)));
        });
        unsaved.clear();
    }

    /**
     * Relit les brouillons de clips du dossier de travail, hors du fil de rendu et après les écritures en attente ;
     * à l'arrivée, les états libres retrouvés s'ajoutent et un clip déjà retouché entre-temps n'est pas écrasé.
     */
    void loadWork() {
        Path folder = AtelierClient.dir("anim").resolve(ed.doc.id);
        this.<Map<String, AnimClip>>job(() -> {
            Map<String, AnimClip> found = new LinkedHashMap<>();
            try (java.util.stream.Stream<Path> list = Files.list(folder)) {
                for (Path path : list.limit(4L * AnimJson.MAX_STATES).toList()) {
                    String file = path.getFileName().toString();
                    String name = file.endsWith(".json") ? file.substring(0, file.length() - 5) : "";
                    try {
                        if (AnimJson.validState(name) && Files.isRegularFile(path)
                                && Files.size(path) <= AnimJson.MAX_JSON_BYTES) {
                            found.put(name, AnimJson.parse(Files.readAllBytes(path)));
                        }
                    } catch (IOException | RuntimeException e) {
                        ArcadiaDungeon.LOGGER.warn("atelier event=anim_draft_unreadable state={} : {}", name,
                                e.toString());
                    }
                }
            } catch (IOException | RuntimeException e) {
                // Pas encore de dossier de travail pour ce modèle.
            }
            return found;
        }, found -> {
            boolean current = false;
            for (Map.Entry<String, AnimClip> e : found == null ? Map.<String, AnimClip>of().entrySet()
                    : found.entrySet()) {
                String name = e.getKey();
                if (!ed.states.contains(name) && ed.states.size() < AnimJson.MAX_STATES) {
                    ed.states.add(name);
                }
                // Brouillon relu alors que sa publication vient d'être acceptée : identique au clip publié, il n'est
                // plus un brouillon (son fichier est déjà retiré).
                AnimClip pub = ClipLibrary.published(ed.doc.id, name);
                if (pub != null && AnimJson.write(pub).equals(AnimJson.write(e.getValue()))) {
                    continue;
                }
                if (ed.states.contains(name) && !ed.edited.containsKey(name)) {
                    ed.edited.put(name, e.getValue());
                    current |= name.equals(ed.state);
                }
            }
            if (current) {
                ed.state(ed.state);
            }
        });
    }

    /** Écriture atomique d'un fichier local de l'atelier (à appeler hors du fil de rendu). */
    static void write(Path file, String text) {
        try {
            AtelierIo.write(file, text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("atelier event=write_failed file={} : {}", file, e.toString());
        }
    }
}
