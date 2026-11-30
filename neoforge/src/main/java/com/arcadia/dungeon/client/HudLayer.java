package com.arcadia.dungeon.client;

import com.arcadia.dungeon.client.fx.StaffChargeFx;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.RunHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * HUD de combat, en couche GUI. En haut à gauche : portrait de la classe, vie et énergie en jauges, puis
 * chrono, vies du groupe, salles et membres du groupe. À droite de la barre d'objets : deux emplacements
 * de compétence avec recharge circulaire et touche. Au centre : décompte de réapparition, jauge de charge du
 * bâton autour du viseur. La barre de
 * boss est dessinée par {@code BossFxHandlers}. Sortie immédiate hors partie.
 */
final class HudLayer implements LayeredDraw.Layer {

    private static final int MARGIN = 6;
    private static final int PORTRAIT = 28;
    private static final int GAUGE_W = 96;
    private static final int SLOT = 24;
    private static final int SKILL_SLOTS = 2;
    private static final float TAU = (float) (Math.PI * 2);

    private final Anim.Smooth health = new Anim.Smooth(Theme.SLOW);
    private final Anim.Smooth healthTrail = new Anim.Smooth(700);
    private final Anim.Smooth energy = new Anim.Smooth(Theme.NORMAL);
    private final int[] lastCooldown = new int[SKILL_SLOTS];
    private final long[] readyAt = {-10_000, -10_000};
    /** Moment où la charge du bâton est devenue pleine (éclat unique), et état précédent. */
    private long chargedAt = -10_000;
    private boolean charged;

    // Textes gardés tant que leurs valeurs ne changent pas : aucune allocation par image au repos.
    private static final Component DOWNED = Component.translatable("arcadia_dungeon.hud.downed");
    private static final String[] SECONDS = new String[100];
    private int respawnSeconds = -1;
    private Component respawnText;
    private String nameKey;
    private int nameLevel = -1;
    private Component nameText;
    private int numbersHp = -1;
    private int numbersMax = -1;
    private String numbersText;
    private int timeElapsed = -1;
    private int timeRemaining = -1;
    private Component timeText;
    private int roomsCleared = -1;
    private int roomsTotal = -1;
    private Component roomsText;
    private final java.util.Map<String, Component> mateNames = new java.util.HashMap<>();
    private final Object[] keyOf = new Object[SKILL_SLOTS];
    private final String[] keyLabel = new String[SKILL_SLOTS];
    private Object familiarKey;
    private String familiarLabel;

    static {
        for (int i = 0; i < SECONDS.length; i++) {
            SECONDS[i] = Integer.toString(i);
        }
    }

    private static String seconds(int value) {
        return value >= 0 && value < SECONDS.length ? SECONDS[value] : Integer.toString(value);
    }

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        RunHud hud = ClientState.INSTANCE.hud();
        LocalPlayer player = minecraft.player;
        if (hud == null || minecraft.options.hideGui || player == null) {
            return;
        }
        Font font = minecraft.font;
        HubState.ClassEntry entry = activeClass();
        String classId = entry == null ? null : entry.id();
        int color = Theme.classColor(classId);
        int bottom = renderFrame(g, font, hud, player, entry, classId, color);
        bottom = renderStatus(g, font, hud, bottom + 4);
        renderParty(g, font, hud, player, bottom + 4, g.guiHeight() / 2 + 40);
        renderSkills(g, font, hud, entry, color, g.guiWidth(), g.guiHeight());
        renderCharge(g, player, delta.getGameTimeDeltaPartialTick(false), color, g.guiWidth(), g.guiHeight());
        if (hud.respawnTicks() > 0) {
            int left = (hud.respawnTicks() + 19) / 20;
            if (left != respawnSeconds) {
                respawnSeconds = left;
                respawnText = Component.translatable("arcadia_dungeon.hud.respawn", left);
            }
            Draw.big(g, font, respawnText, g.guiWidth() / 2, g.guiHeight() / 2 - 30, 2, Theme.DANGER, 1);
        }
    }

    private static HubState.ClassEntry activeClass() {
        HubState state = ClientState.INSTANCE.hub();
        if (state == null) {
            return null;
        }
        for (HubState.ClassEntry entry : state.classes()) {
            if (entry.id().equals(state.selectedClass())) {
                return entry;
            }
        }
        return null;
    }

    /** Portrait, nom, vie et énergie. Rend le bas du cadre. */
    private int renderFrame(GuiGraphics g, Font font, RunHud hud, LocalPlayer player, HubState.ClassEntry entry,
                            String classId, int color) {
        int x = MARGIN;
        int y = MARGIN;
        Draw.portrait(g, classId, x, y, PORTRAIT, color);
        int gx = x + PORTRAIT + 4;
        Draw.glass(g, gx, y, GAUGE_W + 8, PORTRAIT, Theme.GLASS_HUD, Theme.COPPER_FAINT);
        int tx = gx + 4;
        Component name;
        if (entry == null) {
            name = player.getName();
        } else {
            if (!entry.nameKey().equals(nameKey) || entry.level() != nameLevel) {
                nameKey = entry.nameKey();
                nameLevel = entry.level();
                nameText = Component.translatable("arcadia_dungeon.hud.class_level",
                        Component.translatable(entry.nameKey()), entry.level());
            }
            name = nameText;
        }
        float max = Math.max(1, player.getMaxHealth());
        float hp = Math.max(0, Math.min(max, player.getHealth()));
        if (Math.round(hp) != numbersHp || Math.round(max) != numbersMax) {
            numbersHp = Math.round(hp);
            numbersMax = Math.round(max);
            numbersText = numbersHp + "/" + numbersMax;
        }
        String numbers = numbersText;
        int numbersW = font.width(numbers);
        Draw.lineShadow(g, font, name, tx, y + 3, GAUGE_W - numbersW - 4, color);
        g.drawString(font, numbers, tx + GAUGE_W - numbersW, y + 3, Theme.TEXT_DIM, true);
        float fraction = hp / max;
        float shown = health.update(fraction);
        // Le morceau perdu reste visible un instant, puis rattrape la vie.
        float trail = healthTrail.update(fraction);
        if (trail < shown) {
            healthTrail.snap(shown);
            trail = shown;
        }
        int hpColor = Theme.mix(Theme.DANGER, Theme.HEAL, Anim.clamp((shown - 0.2f) / 0.5f));
        Draw.gauge(g, tx, y + 13, GAUGE_W, 7, shown, trail, hpColor);
        float en = hud.maxEnergy() <= 0 ? 0 : hud.energy() / hud.maxEnergy();
        Draw.gauge(g, tx, y + 21, GAUGE_W, 5, energy.update(en), color);
        return y + PORTRAIT;
    }

    /** Chrono, vies partagées, salles. Rend le bas du panneau. */
    private int renderStatus(GuiGraphics g, Font font, RunHud hud, int y) {
        int x = MARGIN;
        int w = PORTRAIT + 4 + GAUGE_W + 8;
        int h = Theme.LINE * 2 + 6;
        Draw.glass(g, x, y, w, h, Theme.GLASS_HUD, Theme.COPPER_FAINT);
        int tx = x + 4;
        boolean late = hud.remainingTicks() < 60 * 20;
        if (hud.elapsedTicks() / 20 != timeElapsed || hud.remainingTicks() / 20 != timeRemaining) {
            timeElapsed = hud.elapsedTicks() / 20;
            timeRemaining = hud.remainingTicks() / 20;
            timeText = Component.translatable("arcadia_dungeon.hud.time", Draw.time(hud.elapsedTicks()),
                    Draw.time(hud.remainingTicks()));
        }
        Draw.line(g, font, timeText, tx, y + 3, w - 8, late ? Theme.DANGER : Theme.TEXT);
        int ly = y + 3 + Theme.LINE + 3;
        int maxLives = Math.min(10, Math.max(0, hud.maxLives()));
        int livesColor = hud.lives() <= 1 ? Theme.DANGER : Theme.WARM;
        for (int i = 0; i < maxLives; i++) {
            Draw.diamond(g, tx + 3 + i * 8, ly + 3, 3, i < hud.lives() ? livesColor : Theme.TEXT_FAINT, i < hud.lives());
        }
        if (hud.roomsCleared() != roomsCleared || hud.roomsTotal() != roomsTotal) {
            roomsCleared = hud.roomsCleared();
            roomsTotal = hud.roomsTotal();
            roomsText = Component.translatable("arcadia_dungeon.hud.rooms", roomsCleared, roomsTotal);
        }
        Draw.right(g, font, roomsText, x + w - 4, ly, Theme.TEXT_DIM);
        return y + h;
    }

    /** Les autres membres du groupe, une ligne chacun. */
    private void renderParty(GuiGraphics g, Font font, RunHud hud, LocalPlayer player, int y, int maxY) {
        String self = player.getGameProfile().getName();
        int x = MARGIN;
        int w = PORTRAIT + 4 + GAUGE_W + 8;
        for (RunHud.Mate mate : hud.party()) {
            if (mate.name().equals(self)) {
                continue;
            }
            if (y + 12 > maxY) {
                return;
            }
            g.fill(x, y, x + w, y + 12, Theme.alpha(Theme.INK, 0.45f));
            int nameW = w * 45 / 100;
            if (mateNames.size() > 32) {
                mateNames.clear();
            }
            Component mateName = mateNames.computeIfAbsent(mate.name(), Component::literal);
            Draw.lineShadow(g, font, mateName, x + 3, y + 2, nameW - 4,
                    mate.downed() ? Theme.TEXT_FAINT : Theme.TEXT);
            if (mate.downed()) {
                Draw.line(g, font, DOWNED, x + nameW, y + 2,
                        w - nameW - 3, Theme.DANGER);
            } else {
                float fraction = mate.maxHealth() <= 0 ? 0 : mate.health() / mate.maxHealth();
                int color = Theme.mix(Theme.DANGER, Theme.HEAL, Anim.clamp((fraction - 0.2f) / 0.5f));
                Draw.gauge(g, x + nameW, y + 3, w - nameW - 3, 6, fraction, color);
            }
            y += 13;
        }
    }

    /**
     * Jauge de charge du bâton autour du viseur (première personne) : anneau qui se remplit dans le sens horaire,
     * quatre crans ; pleine, elle passe à la couleur chaude avec un seul éclat puis une lueur calme.
     */
    private void renderCharge(GuiGraphics g, LocalPlayer player, float partial, int color, int width, int height) {
        float p = StaffChargeFx.progress(player, partial);
        boolean full = p >= 1;
        if (full && !charged) {
            chargedAt = Anim.now();
        }
        charged = full;
        if (p < 0 || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return;
        }
        float cx = width / 2f;
        float cy = height / 2f;
        float inner = 10;
        float outer = 12.5f;
        Draw.arc(g, cx, cy, inner - 1, outer + 1, 0, TAU, Theme.alpha(Theme.INK, 0.55f));
        Draw.arc(g, cx, cy, inner, outer, 0, TAU * p, Theme.alpha(full ? Theme.WARM : color, full ? 1 : 0.9f));
        for (int i = 0; i < 4; i++) {
            float at = TAU * i / 4;
            boolean passed = p * TAU >= at + 0.01f;
            Draw.arc(g, cx, cy, inner - 2, outer + 2, at - 0.03f, 0.06f, passed ? Theme.TEXT : Theme.TEXT_FAINT);
        }
        if (full) {
            float flash = 1 - Anim.easeOut(Anim.progress(chargedAt, Theme.SLOW));
            float glow = flash > 0 ? 0.8f * flash : 0.18f;
            Draw.arc(g, cx, cy, outer, outer + 2 + 4 * flash, 0, TAU, Theme.alpha(Theme.WARM, glow));
        }
    }

    private void renderSkills(GuiGraphics g, Font font, RunHud hud, HubState.ClassEntry entry, int color, int width,
                              int height) {
        boolean pet = hud.familiar().present();
        int total = SLOT * (SKILL_SLOTS + (pet ? 1 : 0)) + 6 * (pet ? 2 : 1);
        int x = width / 2 + 91 + 10;
        int y = height - SLOT - 2;
        if (x + total > width - 2) {
            // Écran trop étroit : au-dessus de la barre d'objets, à droite.
            x = width - total - 4;
            y = height - SLOT - 48;
        }
        int slots = Math.min(SKILL_SLOTS, Math.min(hud.cooldowns().size(), hud.cooldownMax().size()));
        for (int slot = 0; slot < slots; slot++) {
            int sx = x + slot * (SLOT + 6);
            int cooldown = hud.cooldowns().get(slot);
            int max = Math.max(1, hud.cooldownMax().get(slot));
            if (cooldown == 0 && lastCooldown[slot] > 0) {
                readyAt[slot] = Anim.now();
            }
            lastCooldown[slot] = cooldown;
            int cost = entry != null && slot < entry.skills().size() ? entry.skills().get(slot).cost() : 0;
            boolean starved = cost > hud.energy() + 1e-3f;
            renderSlot(g, font, sx, y, slot, cooldown, max, starved, color);
        }
        if (pet) {
            renderFamiliar(g, font, hud.familiar(), x + SKILL_SLOTS * (SLOT + 6), y);
        }
    }

    /**
     * Familier du Chasseur, à droite des compétences : empreinte, anneau de vie ; tombé, voile du délai de retour et
     * secondes ; rappelé, liseré chaud. Touche de commande au-dessus.
     */
    private void renderFamiliar(GuiGraphics g, Font font, RunHud.Familiar pet, int x, int y) {
        float cx = x + SLOT / 2f;
        float cy = y + SLOT / 2f;
        float r = SLOT / 2f;
        boolean down = pet.health() <= 0;
        int color = Theme.classColor("arcadia_dungeon:hunter");
        Draw.glass(g, x, y, SLOT, SLOT, Theme.GLASS_HUD, down ? Theme.COPPER_FAINT
                : pet.recalled() ? Theme.WARM : Theme.alpha(color, 0.9f));
        Draw.emblem(g, "arcadia_dungeon:hunter", x + (SLOT - Draw.EMBLEM) / 2, y + (SLOT - Draw.EMBLEM) / 2, 1,
                Theme.alpha(color, down ? 0.25f : 0.95f));
        if (down) {
            float left = pet.respawnTotal() <= 0 ? 1 : Math.min(1f, pet.respawnTicks() / (float) pet.respawnTotal());
            Draw.arc(g, cx, cy, 0, r - 2, TAU * (1 - left), TAU * left, 0x99000000);
            Draw.arc(g, cx, cy, r - 3, r - 1.5f, 0, TAU * (1 - left), Theme.alpha(color, 0.6f));
            String seconds = seconds((pet.respawnTicks() + 19) / 20);
            g.drawString(font, seconds, x + (SLOT - font.width(seconds)) / 2, y + (SLOT - 8) / 2, Theme.TEXT, true);
        } else {
            float life = Math.min(1f, pet.health() / Math.max(1f, pet.maxHealth()));
            Draw.arc(g, cx, cy, r - 3, r - 1.5f, 0, TAU * life,
                    Theme.alpha(life < 0.35f ? Theme.DANGER : color, 0.85f));
        }
        Object bound = Keys.FAMILIAR.getKey();
        if (bound != familiarKey || familiarLabel == null) {
            familiarKey = bound;
            familiarLabel = font.plainSubstrByWidth(Keys.FAMILIAR.getTranslatedKeyMessage().getString(), SLOT - 6);
        }
        int kw = font.width(familiarLabel) + 4;
        g.fill(x - 2, y - 4, x - 2 + kw, y + 6, Theme.alpha(Theme.INK, 0.85f));
        g.renderOutline(x - 2, y - 4, kw, 10, Theme.COPPER_DIM);
        g.drawString(font, familiarLabel, x, y - 3, down ? Theme.TEXT_DIM : Theme.WARM, false);
    }

    private void renderSlot(GuiGraphics g, Font font, int x, int y, int slot, int cooldown, int max, boolean starved,
                            int color) {
        float cx = x + SLOT / 2f;
        float cy = y + SLOT / 2f;
        float r = SLOT / 2f;
        Draw.glass(g, x, y, SLOT, SLOT, Theme.GLASS_HUD, cooldown > 0 || starved ? Theme.COPPER_FAINT
                : Theme.alpha(color, 0.9f));
        // Pastille de la classe au centre, éteinte pendant la recharge ou sans énergie.
        Draw.arc(g, cx, cy, 0, r - 5, 0, TAU, Theme.alpha(color, cooldown > 0 || starved ? 0.12f : 0.3f));
        if (cooldown > 0) {
            float left = Math.min(1f, cooldown / (float) max);
            // Voile qui se retire dans le sens horaire, anneau de progression autour.
            Draw.arc(g, cx, cy, 0, r - 2, TAU * (1 - left), TAU * left, 0x99000000);
            Draw.arc(g, cx, cy, r - 3, r - 1.5f, 0, TAU * (1 - left), Theme.alpha(color, 0.85f));
            String seconds = seconds((cooldown + 19) / 20);
            g.drawString(font, seconds, x + (SLOT - font.width(seconds)) / 2, y + (SLOT - 8) / 2, Theme.TEXT, true);
        } else {
            // Prête : un seul éclat qui s'éteint en 250 ms, rien de clignotant.
            float flash = 1 - Anim.easeOut(Anim.progress(readyAt[slot], Theme.SLOW));
            if (flash > 0) {
                Draw.arc(g, cx, cy, r - 3, r + 2 * flash, 0, TAU, Theme.alpha(Theme.WARM, 0.8f * flash));
            }
        }
        if (starved && cooldown == 0) {
            g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0x60000000);
        }
        Object bound = Keys.skill(slot).getKey();
        if (bound != keyOf[slot] || keyLabel[slot] == null) {
            keyOf[slot] = bound;
            keyLabel[slot] = font.plainSubstrByWidth(Keys.skill(slot).getTranslatedKeyMessage().getString(), SLOT - 6);
        }
        String key = keyLabel[slot];
        int kw = font.width(key) + 4;
        g.fill(x - 2, y - 4, x - 2 + kw, y + 6, Theme.alpha(Theme.INK, 0.85f));
        g.renderOutline(x - 2, y - 4, kw, 10, Theme.COPPER_DIM);
        g.drawString(font, key, x, y - 3, cooldown > 0 ? Theme.TEXT_DIM : Theme.WARM, false);
    }
}
