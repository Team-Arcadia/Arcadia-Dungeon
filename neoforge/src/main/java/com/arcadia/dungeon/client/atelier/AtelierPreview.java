package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.chest.DungeonChestRenderer;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Aperçu animé : le brouillon remplace le modèle chez ce client seul ({@link ModelLibrary#preview}) et une vraie
 * entité, hors du monde, est dessinée par son rendu habituel avec les animations du code (repos, marche, chaque
 * attaque, mort ; ouverture pour un coffre). Vitesse et pause règlent l'horloge de l'aperçu ; un geste d'attaque se
 * joue à la vitesse du jeu.
 */
public final class AtelierPreview {

    public final String id;
    public final List<String> anims = new ArrayList<>();
    public int anim;
    public float speed = 1f;
    public boolean paused;
    private Entity entity;
    private ChestStyle chest;
    private float clock;
    private int shownVersion = -1;
    private boolean active;
    /** Nombre d'états du type en tête de {@link #anims} ; les suivants sont des états libres ajoutés à la demande. */
    private int base;

    public AtelierPreview(String id) {
        this.id = id;
        build();
        base = anims.size();
    }

    private void build() {
        Minecraft mc = Minecraft.getInstance();
        anims.add("idle");
        for (ChestStyle style : ChestStyle.values()) {
            if (("chest_" + style.id()).equals(id)) {
                chest = style;
                anims.add("open");
                return;
            }
        }
        if (mc.level == null) {
            return;
        }
        for (TrapKind kind : TrapKind.values()) {
            if (("trap_" + kind.id()).equals(id)) {
                TrapCoreEntity core = ModEntities.TRAP_CORE.get().create(mc.level);
                if (core != null) {
                    core.setup(kind, TrapTrigger.PROXIMITY, 2, 4, 3, 3, 3F, null);
                }
                entity = core;
                return;
            }
        }
        for (String name : new String[] {id, id.replace("hunter_", ""), id.replace("engineer_", "")}) {
            EntityType<?> type = EntityType.byString(ArcadiaDungeon.MOD_ID + ":" + name).orElse(null);
            if (type != null) {
                entity = type.create(mc.level);
                break;
            }
        }
        if (entity == null && com.arcadia.dungeon.core.model.ModelLimits.custom(id)) {
            // Modèle personnalisé : montré sur un soldat qui le porte (animations codées si les os requis existent).
            EnemyEntity host = com.arcadia.dungeon.entity.enemy.ModEnemies.SOLDIER.get().create(mc.level);
            if (host != null) {
                host.dress(id);
                entity = host;
            }
        }
        // États propres au type, joués par un clip en données (repli : l'animation codée).
        if (id.startsWith("trap_")) {
            anims.addAll(java.util.List.of("warn", "trigger", "off"));
        } else if (id.equals("hunter_familiar")) {
            anims.addAll(java.util.List.of("bite", "pounce", "recall"));
        } else if (id.equals("engineer_turret")) {
            anims.addAll(java.util.List.of("deploy", "fold", "shoot"));
        } else if (entity instanceof com.arcadia.dungeon.sanctuary.SanctuaryNpc) {
            anims.add("talk");
        }
        if (entity instanceof LivingEntity living) {
            living.setYRot(180F);
            living.yRotO = 180F;
            living.yBodyRot = living.yBodyRotO = 180F;
            living.yHeadRot = living.yHeadRotO = 180F;
            anims.add("walk");
            if (entity instanceof EnemyEntity enemy) {
                for (int i = 1; i <= enemy.moveCount(); i++) {
                    anims.add("attack" + i);
                    String named = com.arcadia.dungeon.core.anim.ClipNames.attackState(enemy.attackName(i));
                    if (!named.isEmpty()) {
                        anims.add(named);
                    }
                }
            }
            anims.add("death");
        }
    }

    public Entity entity() {
        return entity;
    }

    public boolean available() {
        return entity != null || chest != null;
    }

    public boolean active() {
        return active;
    }

    /** Montre le brouillon sur l'entité ; à rappeler quand le modèle change (les rendus sont alors reconstruits). */
    public void show(AtelierDoc doc) {
        if (!active || shownVersion != doc.modelVersion) {
            active = true;
            shownVersion = doc.modelVersion;
            ModelLibrary.preview(id, doc.model(), AtelierView.TEXTURE);
        }
    }

    /** Rang de l'état dans la liste de l'aperçu ; un état libre y est ajouté. */
    public int indexOf(String state) {
        if (!anims.contains(state)) {
            anims.add(state);
        }
        return anims.indexOf(state);
    }

    /** Retire un état libre de la liste (état renommé ou supprimé) ; les états du type restent. */
    public void forget(String state) {
        int at = anims.indexOf(state);
        if (at < base) {
            return;
        }
        boolean current = at == anim;
        anims.remove(at);
        if (current) {
            play(0);
        } else if (anim > at) {
            anim--;
        }
    }

    /**
     * Numéro du geste d'un état {@code attack1} à {@code attack16} ({@code attack} suivi de chiffres seulement, comme
     * {@code ClipLibrary.slot}) ; 0 pour tout autre nom, états libres {@code attack_spin} ou {@code attackx} compris.
     */
    public static int attackMove(String name) {
        if (!name.startsWith("attack") || name.length() < 7 || name.length() > 8) {
            return 0;
        }
        for (int i = 6; i < name.length(); i++) {
            if (name.charAt(i) < '0' || name.charAt(i) > '9') {
                return 0;
            }
        }
        int n = Integer.parseInt(name.substring(6));
        return n >= 1 && n <= 16 ? n : 0;
    }

    /** Numéro du geste d'un état d'attaque : numéroté ({@code attack2}) ou nommé d'après l'attaque de cet ennemi ({@code attack_slam}). */
    public static int attackMove(String name, EnemyEntity enemy) {
        int n = attackMove(name);
        return n > 0 || enemy == null ? n : enemy.moveOfState(name);
    }

    /** Nom affiché d'un état : « Attaque N », le nom traduit d'un état du type, sinon le nom tel quel (état libre). */
    public static net.minecraft.network.chat.Component label(String name, boolean free) {
        int move = attackMove(name);
        if (move > 0) {
            return net.minecraft.network.chat.Component.translatable(AtelierScreen.K + "anim.attack",
                    String.valueOf(move));
        }
        String key = AtelierScreen.K + "anim." + name;
        return !free && net.minecraft.client.resources.language.I18n.exists(key)
                ? net.minecraft.network.chat.Component.translatable(key)
                : net.minecraft.network.chat.Component.literal(name);
    }

    /** Nom affiché de l'état joué par l'aperçu. */
    public net.minecraft.network.chat.Component label() {
        return label(anims.get(anim), anim >= base);
    }

    private static boolean coded(String name, EnemyEntity enemy) {
        return name.equals("idle") || name.equals("walk") || name.equals("death") || attackMove(name, enemy) > 0;
    }

    /**
     * Os d'un modèle de coffre ({@code chest_*}) que le rendu va chercher par leur nom : {@code root} à la racine,
     * {@code coin} et {@code fly_gear} directement sous {@code root}. Rend ceux qui manquent ou sont déplacés
     * (vide : rien à redire, ou pas un coffre) ; les publier ferait planter le rendu du coffre chez tous.
     */
    public static List<String> chestProblems(String id, com.arcadia.dungeon.core.model.ModelDefinition model) {
        List<String> out = new ArrayList<>();
        if (!id.startsWith("chest_") || com.arcadia.dungeon.core.model.ModelLimits.custom(id)) {
            return out;
        }
        com.arcadia.dungeon.core.model.ModelDefinition.Bone root = model.bone("root");
        if (root == null || root.parent() != null && !root.parent().isEmpty()) {
            out.add("root");
        }
        for (String name : new String[] {"coin", "fly_gear"}) {
            com.arcadia.dungeon.core.model.ModelDefinition.Bone bone = model.bone(name);
            if (bone == null || !"root".equals(bone.parent())) {
                out.add(name);
            }
        }
        return out;
    }

    public void stop() {
        com.arcadia.dungeon.client.anim.ClipLibrary.force(id, "");
        if (entity instanceof EnemyEntity enemy) {
            enemy.playState("");
        }
        if (active) {
            active = false;
            ModelLibrary.preview(id, null, null);
            ModelLibrary.tick();
        }
    }

    public void play(int index) {
        anim = Math.max(0, Math.min(anims.size() - 1, index));
        clock = 0;
        if (entity instanceof LivingEntity living) {
            living.deathTime = 0;
            living.walkAnimation.setSpeed(0);
        }
        String name = anims.get(anim);
        if (entity instanceof EnemyEntity enemy) {
            enemy.previewMove(attackMove(name, enemy));
            // État libre : joué par son nom, comme le mannequin de la commande.
            enemy.playState(coded(name, enemy) ? "" : name);
        } else {
            // Autres rendus : l'état nommé est forcé chez ce client ; sans clip, l'animation codée continue.
            com.arcadia.dungeon.client.anim.ClipLibrary.force(id, name);
        }
    }

    /** Un tick client : l'horloge avance selon la vitesse, l'état de l'entité suit l'animation choisie. */
    public void tick() {
        if (paused || !active) {
            return;
        }
        clock += speed;
        String name = anims.get(anim);
        if (entity instanceof LivingEntity living) {
            living.tickCount = (int) clock;
            if (name.equals("walk")) {
                living.walkAnimation.update(0.7f * speed, 0.4f);
            } else if (name.equals("death")) {
                int length = entity instanceof EnemyEntity enemy ? enemy.deathLength() : 20;
                living.deathTime = (int) Math.min(length, clock % (length + 30));
            } else if (entity instanceof EnemyEntity enemy && attackMove(name, enemy) > 0
                    && enemy.moveAge(0) > enemy.moveLength() + 12) {
                enemy.previewMove(attackMove(name, enemy));
            }
        } else if (entity != null) {
            entity.tickCount = (int) clock;
        }
    }

    /** Dessine l'entité à l'origine de la vue (repère en blocs, face vers -z comme le modèle édité). */
    public void render(GuiGraphics g, PoseStack pose, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float part = paused ? 0 : partial;
        if (chest != null) {
            pose.pushPose();
            pose.translate(-0.5F, 0, -0.5F);
            int age = anims.get(anim).equals("open") ? (int) (clock % 140) : -1;
            RenderSystem.runAsFancy(() -> DungeonChestRenderer.preview(chest, clock, age, pose, g.bufferSource()));
            pose.popPose();
        } else if (entity != null) {
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            try {
                RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0, 0, 0, 180F, part, pose, g.bufferSource(),
                        LightTexture.FULL_BRIGHT));
            } finally {
                dispatcher.setRenderShadow(true);
            }
        }
    }
}
