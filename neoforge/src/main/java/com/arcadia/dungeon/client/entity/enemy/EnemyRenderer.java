package com.arcadia.dungeon.client.entity.enemy;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Rendu des ennemis du mod : modèle généré (corps éclairé par le monde, passe émissive des os lumineux dont l'éclat
 * monte pendant l'anticipation), effondrement maison à la place de la bascule vanilla. Les zones et les traits n'ont
 * pas de modèle : le moteur d'effets les dessine. Client seulement.
 */
public final class EnemyRenderer<T extends EnemyEntity> extends MobRenderer<T, EnemyModel<T>> {

    private ResourceLocation texture;
    private final String id;
    private final EnemyPoses.Poser poser;
    /** Compteur du modèle vu à la dernière cuisson. */
    private int seen;
    /** Modèle et texture d'origine du type (ceux que {@link #refresh} tient à jour). */
    private EnemyModel<T> own;
    private ResourceLocation ownTexture;
    /** Modèles de l'Atelier portés par des ennemis de ce type (champ {@code model}), cuits à la demande. */
    private final java.util.Map<String, Dressed<T>> dressed = new java.util.HashMap<>();

    private static final class Dressed<T extends EnemyEntity> {
        EnemyModel<T> model;
        ResourceLocation texture;
        int seen;
    }

    private EnemyRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, String[] names,
                          boolean[] glow, Function<ModelPart, ModelPart[]> parts, EnemyPoses.Poser poser,
                          String id, float shadow) {
        // Registre des modèles : surcouche du serveur, donnée par défaut, ou géométrie compilée en repli.
        super(context, model(id, ModelLibrary.bake(id), poser), shadow);
        this.id = id;
        this.poser = poser;
        this.seen = ModelLibrary.generation(id);
        this.texture = ModelLibrary.texture(id);
        this.own = this.model;
        this.ownTexture = this.texture;
        addLayer(new GlowLayer<>(this));
    }

    /**
     * Modèle porté par cet ennemi : le sien, ou celui de l'Atelier que ses réglages lui donnent. Modèle absent ou
     * impossible à cuire : repli sur le modèle d'origine. Une recherche par image, rien d'alloué hors recuisson.
     */
    private void wear(T enemy) {
        String wear = enemy.modelId();
        if (wear.isEmpty() || wear.equals(this.id)) {
            this.model = this.own;
            this.texture = this.ownTexture;
            return;
        }
        Dressed<T> d = this.dressed.get(wear);
        int now = ModelLibrary.generation(wear) * 31 + this.seen;
        if (d == null || d.seen != now) {
            if (d == null) {
                if (this.dressed.size() >= 16) {
                    this.dressed.clear();
                }
                d = new Dressed<>();
                this.dressed.put(wear, d);
            }
            d.seen = now;
            ModelLibrary.Baked baked = ModelLibrary.bakeAs(this.id, wear);
            d.model = baked == null ? null : new EnemyModel<>(wear, baked.root(), baked.names(), baked.glow(),
                    baked.parts(), this.poser, false); // os manquants : vides à la cuisson, plus de pose figée
            d.texture = baked == null ? null : baked.texture();
        }
        this.model = d.model != null ? d.model : this.own;
        this.texture = d.model != null ? d.texture : this.ownTexture;
    }

    /** Modèle publié, retiré ou en aperçu depuis la dernière image : ce rendu seul recuit le sien. */
    private void refresh() {
        int now = ModelLibrary.generation(this.id);
        if (now != this.seen) {
            this.seen = now;
            this.own = model(this.id, ModelLibrary.bake(this.id), this.poser);
            this.ownTexture = ModelLibrary.texture(this.id);
        }
    }

    private static <T extends EnemyEntity> EnemyModel<T> model(String id, ModelLibrary.Baked baked, EnemyPoses.Poser poser) {
        return new EnemyModel<>(id, baked.root(), baked.names(), baked.glow(), baked.parts(), poser);
    }

    @Override
    public ResourceLocation getTextureLocation(T enemy) {
        return this.texture;
    }

    @Override
    protected float getFlipDegrees(T enemy) {
        return 0;
    }

    @Override
    public void render(T enemy, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        refresh();
        wear(enemy);
        this.model.glowPass(false);
        super.render(enemy, yaw, partial, pose, buffers, light);
    }

    /** Os lumineux, en pleine lumière, à l'intensité calculée par la pose. */
    private static final class GlowLayer<T extends EnemyEntity> extends RenderLayer<T, EnemyModel<T>> {
        private final EnemyRenderer<T> owner;

        GlowLayer(EnemyRenderer<T> parent) {
            super(parent);
            this.owner = parent;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T enemy, float swing, float amount,
                           float partial, float age, float headYaw, float headPitch) {
            EnemyModel<T> model = getParentModel();
            if (model.split) {
                // Lueur os par os (filons qui s'éteignent par vagues) : une passe par os encore allumé.
                for (int i = 0; i < model.parts.length; i++) {
                    if (model.glows(i) && model.partGlow[i] > 0) {
                        model.only(i);
                        pass(model, pose, buffers, model.glowLevel * model.partGlow[i]);
                    }
                }
                model.only(-1);
                return;
            }
            pass(model, pose, buffers, model.glowLevel);
        }

        private void pass(EnemyModel<T> model, PoseStack pose, MultiBufferSource buffers, float level) {
            int g = Math.round(Math.min(1, level) * 255);
            if (g <= 0) {
                return;
            }
            int tint = model.glowTint;
            int r = (tint >> 16 & 0xFF) * g / 255;
            int gr = (tint >> 8 & 0xFF) * g / 255;
            int b = (tint & 0xFF) * g / 255;
            model.glowPass(true);
            // Type de rendu mis en cache par le jeu : la texture suit le modèle en cours.
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(this.owner.texture)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    0xFF000000 | r << 16 | gr << 8 | b);
            model.glowPass(false);
        }
    }

    /** Entités sans modèle (zones, traits) : rien à dessiner ici. */
    private static final class Nothing<E extends Entity> extends EntityRenderer<E> {
        Nothing(EntityRendererProvider.Context context) {
            super(context);
            this.shadowRadius = 0;
        }

        @Override
        public ResourceLocation getTextureLocation(E entity) {
            return ArcadiaDungeon.id("textures/entity/sanctum_soldier.png");
        }
    }

    // ---------------------------------------------------------------- enregistrement

    private static ModelLayerLocation layer(String id) {
        return new ModelLayerLocation(ArcadiaDungeon.id(id), "main");
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            layerOf(event, "sanctum_soldier", SoldierGeometry::createBodyLayer);
            layerOf(event, "sanctum_marksman", MarksmanGeometry::createBodyLayer);
            layerOf(event, "sanctum_arcanist", ArcanistGeometry::createBodyLayer);
            layerOf(event, "sanctum_colossus", ColossusGeometry::createBodyLayer);
            layerOf(event, "sanctum_regent", RegentGeometry::createBodyLayer);
            layerOf(event, "peaks_squire", PeaksSquireGeometry::createBodyLayer);
            layerOf(event, "peaks_bulwark", PeaksBulwarkGeometry::createBodyLayer);
            layerOf(event, "peaks_pikeman", PeaksPikemanGeometry::createBodyLayer);
            layerOf(event, "peaks_hound", PeaksHoundGeometry::createBodyLayer);
            layerOf(event, "peaks_golem", PeaksGolemGeometry::createBodyLayer);
            layerOf(event, "peaks_captain", PeaksCaptainGeometry::createBodyLayer);
            layerOf(event, "peaks_banner", PeaksBannerGeometry::createBodyLayer);
            layerOf(event, "peaks_champion", PeaksChampionGeometry::createBodyLayer);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            renderer(event, ModEnemies.SOLDIER.get(), "sanctum_soldier", SoldierGeometry.NAMES, SoldierGeometry.GLOW,
                    SoldierGeometry::parts, EnemyPoses::soldier, 0.5F);
            renderer(event, ModEnemies.MARKSMAN.get(), "sanctum_marksman", MarksmanGeometry.NAMES,
                    MarksmanGeometry.GLOW, MarksmanGeometry::parts, EnemyPoses::marksman, 0.45F);
            renderer(event, ModEnemies.ARCANIST.get(), "sanctum_arcanist", ArcanistGeometry.NAMES,
                    ArcanistGeometry.GLOW, ArcanistGeometry::parts, EnemyPoses::arcanist, 0.45F);
            renderer(event, ModEnemies.COLOSSUS.get(), "sanctum_colossus", ColossusGeometry.NAMES,
                    ColossusGeometry.GLOW, ColossusGeometry::parts, EnemyPoses::colossus, 1.0F);
            renderer(event, ModEnemies.REGENT.get(), "sanctum_regent", RegentGeometry.NAMES, RegentGeometry.GLOW,
                    RegentGeometry::parts, EnemyPoses::regent, 1.2F);
            renderer(event, ModEnemies.PEAKS_SQUIRE.get(), "peaks_squire", PeaksSquireGeometry.NAMES, PeaksSquireGeometry.GLOW,
                    PeaksSquireGeometry::parts, PeaksPoses::squire, 0.5F);
            renderer(event, ModEnemies.PEAKS_BULWARK.get(), "peaks_bulwark", PeaksBulwarkGeometry.NAMES, PeaksBulwarkGeometry.GLOW,
                    PeaksBulwarkGeometry::parts, PeaksPoses::bulwark, 0.65F);
            renderer(event, ModEnemies.PEAKS_PIKEMAN.get(), "peaks_pikeman", PeaksPikemanGeometry.NAMES, PeaksPikemanGeometry.GLOW,
                    PeaksPikemanGeometry::parts, PeaksPoses::pikeman, 0.45F);
            renderer(event, ModEnemies.PEAKS_HOUND.get(), "peaks_hound", PeaksHoundGeometry.NAMES, PeaksHoundGeometry.GLOW,
                    PeaksHoundGeometry::parts, PeaksPoses::hound, 0.6F);
            renderer(event, ModEnemies.PEAKS_GOLEM.get(), "peaks_golem", PeaksGolemGeometry.NAMES, PeaksGolemGeometry.GLOW,
                    PeaksGolemGeometry::parts, PeaksPoses::golem, 1.1F);
            renderer(event, ModEnemies.PEAKS_CAPTAIN.get(), "peaks_captain", PeaksCaptainGeometry.NAMES, PeaksCaptainGeometry.GLOW,
                    PeaksCaptainGeometry::parts, PeaksPoses::captain, 0.6F);
            renderer(event, ModEnemies.PEAKS_BANNER.get(), "peaks_banner", PeaksBannerGeometry.NAMES, PeaksBannerGeometry.GLOW,
                    PeaksBannerGeometry::parts, PeaksPoses::banner, 0.3F);
            renderer(event, ModEnemies.PEAKS_CHAMPION.get(), "peaks_champion", PeaksChampionGeometry.NAMES, PeaksChampionGeometry.GLOW,
                    PeaksChampionGeometry::parts, PeaksBossPoses::champion, 1.2F);
            event.registerEntityRenderer(ModEnemies.PEAKS_ROCK.get(), PeaksRockRenderer::new);
            event.registerEntityRenderer(ModEnemies.HAZARD.get(), Nothing::new);
            event.registerEntityRenderer(ModEnemies.BOLT.get(), Nothing::new);
            // Ennemi générique : modèle et clips en données seulement.
            event.registerEntityRenderer(ModEnemies.CUSTOM.get(), CustomEnemyRenderer::new);
        });
    }

    private static void layerOf(EntityRenderersEvent.RegisterLayerDefinitions event, String id,
                                Supplier<LayerDefinition> layer) {
        event.registerLayerDefinition(layer(id), layer);
    }

    private static <T extends EnemyEntity> void renderer(EntityRenderersEvent.RegisterRenderers event,
                                                         EntityType<T> type, String id, String[] names,
                                                         boolean[] glow, Function<ModelPart, ModelPart[]> parts,
                                                         EnemyPoses.Poser poser, float shadow) {
        event.registerEntityRenderer(type,
                context -> new EnemyRenderer<>(context, layer(id), names, glow, parts, poser, id, shadow));
    }
}
