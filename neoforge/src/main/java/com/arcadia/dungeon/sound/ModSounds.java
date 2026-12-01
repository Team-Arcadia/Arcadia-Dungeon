package com.arcadia.dungeon.sound;

import com.arcadia.dungeon.ArcadiaDungeon;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sons du mod ({@code assets/arcadia_dungeon/sounds.json}) : bruitages en mono, musiques en flux. */
public final class ModSounds {

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, ArcadiaDungeon.MOD_ID);
    private static final List<DeferredHolder<SoundEvent, SoundEvent>> ALL_LIST = new ArrayList<>();
    /** Tous les sons, dans l'ordre de déclaration (contrôle des GameTests). */
    public static final List<DeferredHolder<SoundEvent, SoundEvent>> ALL = Collections.unmodifiableList(ALL_LIST);
    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> VOICE_MAP = new LinkedHashMap<>();
    /** Voix de dialogue par identifiant ({@code sage}, {@code mentor}, {@code merchant}, {@code boss}). */
    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> VOICES =
            Collections.unmodifiableMap(VOICE_MAP);

    public static final DeferredHolder<SoundEvent, SoundEvent> MAGE_CAST = sfx("mage_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAGE_IMPACT = sfx("mage_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> STAFF_CHARGE = sfx("staff_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> STAFF_RELEASE = sfx("staff_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUARDIAN_SLAM = sfx("guardian_slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWORD_SWING = sfx("sword_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> TURRET_DEPLOY = sfx("turret_deploy");
    public static final DeferredHolder<SoundEvent, SoundEvent> TURRET_SHOOT = sfx("turret_shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> SECRET_DOOR = sfx("secret_door");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARROW_TRAP = sfx("arrow_trap");
    public static final DeferredHolder<SoundEvent, SoundEvent> TELEGRAPH = sfx("telegraph");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLOSSUS_STEP = sfx("colossus_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLOSSUS_CHARGE = sfx("colossus_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> CASTER_CAST = sfx("caster_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_ROAR = sfx("boss_roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_SLAM = sfx("boss_slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOSS_PHASE2 = sfx("boss_phase2");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOOT_RARE = sfx("loot_rare");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOOT_LEGENDARY = sfx("loot_legendary");
    public static final DeferredHolder<SoundEvent, SoundEvent> LEVEL_UP = sfx("level_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> COINS = sfx("coins");
    public static final DeferredHolder<SoundEvent, SoundEvent> UI_CLICK = sfx("ui_click");
    // Chasseur et familier : composés depuis les sons existants (hauteur et volume dans sounds.json).
    public static final DeferredHolder<SoundEvent, SoundEvent> HUNTER_SHOT = sfx("hunter_shot");
    public static final DeferredHolder<SoundEvent, SoundEvent> HUNTER_VOLLEY = sfx("hunter_volley");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAMILIAR_BITE = sfx("familiar_bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAMILIAR_HOWL = sfx("familiar_howl");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAMILIAR_SUMMON = sfx("familiar_summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> FAMILIAR_DOWN = sfx("familiar_down");
    /**
     * Voix de baragouin des dialogues : {@code voice.<id>}, quatre syllabes ({@code sounds/voice/<id>_1..4.ogg}) tirées
     * au hasard. L'identifiant est celui du champ {@code voice.sound} des arbres de dialogue.
     */
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_SAGE = voice("sage");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_MENTOR = voice("mentor");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_MERCHANT = voice("merchant");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_BOSS = voice("boss");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DUNGEON = sfx("music.dungeon");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_BOSS1 = sfx("music.boss1");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_BOSS2 = sfx("music.boss2");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_HUB = sfx("music.hub");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_VICTORY = sfx("music.victory");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DEFEAT = sfx("music.defeat");

    /**
     * Voyage dans la brume (sceptre) : sons dédiés, branchés pour l'instant sur des sons existants du mod (hauteur
     * changée dans sounds.json) ; leurs propres fichiers iront dans {@code sounds/mist/}.
     */
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_CHARGE = sfx("mist.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_CHARGE_FULL = sfx("mist.charge_full");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_HEARTBEAT = sfx("mist.heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_RELEASE = sfx("mist.release");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_RISE = sfx("mist.rise");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_BREACH = sfx("mist.breach");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_ORB = sfx("mist.orb_ignite");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_TINT = sfx("mist.tint");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_DOOR = sfx("mist.door");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_DESCEND = sfx("mist.descend");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIST_AMBIENCE = sfx("mist.ambience");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_MIST = sfx("music.mist");
    // Les Cimes : sons dédiés, branchés provisoirement sur des bruitages existants (voir docs/CIMES.md).
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_STEP = sfx("peaks.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_ROCK_CRACK = sfx("peaks.rock_crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_ROCK_IMPACT = sfx("peaks.rock_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_ROCK_THROW = sfx("peaks.rock_throw");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_HOUND_GROWL = sfx("peaks.hound_growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_HOUND_BITE = sfx("peaks.hound_bite");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_SHIELD_WARD = sfx("peaks.shield_ward");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_BANNER_PLANT = sfx("peaks.banner_plant");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_BANNER_PULSE = sfx("peaks.banner_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_BANNER_BREAK = sfx("peaks.banner_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_CAPTAIN_RALLY = sfx("peaks.captain_rally");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_CHAMPION_ROAR = sfx("peaks.champion_roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_CHAMPION_SWORD = sfx("peaks.champion_sword");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_PILLAR_RISE = sfx("peaks.pillar_rise");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_PILLAR_BREAK = sfx("peaks.pillar_break");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_SHOCKWAVE = sfx("peaks.shockwave");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_COLLAPSE = sfx("peaks.collapse");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_CHAMPION_DEATH = sfx("peaks.champion_death");
    /** Éboulements (provisoires : sons existants) : poussière qui tombe, coup sur les gravats, gravats qui cèdent. */
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_DUST_FALL = sfx("peaks.dust_fall");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_RUBBLE_HIT = sfx("peaks.rubble_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_RUBBLE_CLEAR = sfx("peaks.rubble_clear");
    /** Lecture d'un fragment de récit (provisoire : son de porte secrète, grave). */
    public static final DeferredHolder<SoundEvent, SoundEvent> FRAGMENT_READ = sfx("fragment.read");
    /** Ambiance des Cimes (provisoire : sons existants) : vent d'altitude, forge lointaine, mine, chaîne, bannière. */
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_AMBIENT_WIND = sfx("peaks.ambient_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_AMBIENT_FORGE = sfx("peaks.ambient_forge");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_AMBIENT_MINE = sfx("peaks.ambient_mine");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_CHAIN_CREAK = sfx("peaks.chain_creak");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_BANNER_FLAP = sfx("peaks.banner_flap");
    /** Musique par acte des Cimes (provisoire : morceaux existants ; aucun choix par acte encore côté client). */
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_THRESHOLD = sfx("peaks.music.threshold");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_GALLERIES = sfx("peaks.music.galleries");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_HEART = sfx("peaks.music.heart");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_ASCENT = sfx("peaks.music.ascent");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_SUMMIT = sfx("peaks.music.summit");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEAKS_MUSIC_BOSS = sfx("peaks.music.boss");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> voice(String id) {
        DeferredHolder<SoundEvent, SoundEvent> holder = sfx("voice." + id);
        VOICE_MAP.put(id, holder);
        return holder;
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sfx(String name) {
        DeferredHolder<SoundEvent, SoundEvent> holder = SOUNDS.register(name, () ->
                SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ArcadiaDungeon.MOD_ID, name)));
        ALL_LIST.add(holder);
        return holder;
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
