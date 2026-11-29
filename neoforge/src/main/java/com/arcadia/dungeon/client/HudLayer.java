package com.arcadia.dungeon.client;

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
 * de compétence avec recharge circulaire et touche. Au centre : décompte de réapparition. La barre de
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
        if (hud.respawnTicks() > 0) {
            Component text = Component.translatable("arcadia_dungeon.hud.respawn", (hud.respawnTicks() + 19) / 20);
            Draw.big(g, font, text, g.guiWidth() / 2, g.guiHeight() / 2 - 30, 2, Theme.DANGER, 1);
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
        Component name = entry == null ? player.getName()
                : Component.translatable("arcadia_dungeon.hud.class_level", Component.translatable(entry.nameKey()),
                entry.level());
        float max = Math.max(1, player.getMaxHealth());
        float hp = Math.max(0, Math.min(max, player.getHealth()));
        String numbers = Math.round(hp) + "/" + Math.round(max);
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
    private static int renderStatus(GuiGraphics g, Font font, RunHud hud, int y) {
        int x = MARGIN;
        int w = PORTRAIT + 4 + GAUGE_W + 8;
        int h = Theme.LINE * 2 + 6;
        Draw.glass(g, x, y, w, h, Theme.GLASS_HUD, Theme.COPPER_FAINT);
        int tx = x + 4;
        boolean late = hud.remainingTicks() < 60 * 20;
        Draw.line(g, font, Component.translatable("arcadia_dungeon.hud.time", Draw.time(hud.elapsedTicks()),
                Draw.time(hud.remainingTicks())), tx, y + 3, w - 8, late ? Theme.DANGER : Theme.TEXT);
        int ly = y + 3 + Theme.LINE + 3;
        int maxLives = Math.min(10, Math.max(0, hud.maxLives()));
        int livesColor = hud.lives() <= 1 ? Theme.DANGER : Theme.WARM;
        for (int i = 0; i < maxLives; i++) {
            Draw.diamond(g, tx + 3 + i * 8, ly + 3, 3, i < hud.lives() ? livesColor : Theme.TEXT_FAINT, i < hud.lives());
        }
        Component rooms = Component.translatable("arcadia_dungeon.hud.rooms", hud.roomsCleared(), hud.roomsTotal());
        Draw.right(g, font, rooms, x + w - 4, ly, Theme.TEXT_DIM);
        return y + h;
    }

    /** Les autres membres du groupe, une ligne chacun. */
    private static void renderParty(GuiGraphics g, Font font, RunHud hud, LocalPlayer player, int y, int maxY) {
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
            Draw.lineShadow(g, font, Component.literal(mate.name()), x + 3, y + 2, nameW - 4,
                    mate.downed() ? Theme.TEXT_FAINT : Theme.TEXT);
            if (mate.downed()) {
                Draw.line(g, font, Component.translatable("arcadia_dungeon.hud.downed"), x + nameW, y + 2,
                        w - nameW - 3, Theme.DANGER);
            } else {
                float fraction = mate.maxHealth() <= 0 ? 0 : mate.health() / mate.maxHealth();
                int color = Theme.mix(Theme.DANGER, Theme.HEAL, Anim.clamp((fraction - 0.2f) / 0.5f));
                Draw.gauge(g, x + nameW, y + 3, w - nameW - 3, 6, fraction, color);
            }
            y += 13;
        }
    }

    private void renderSkills(GuiGraphics g, Font font, RunHud hud, HubState.ClassEntry entry, int color, int width,
                              int height) {
        int total = SLOT * SKILL_SLOTS + 6;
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
            String seconds = Integer.toString((cooldown + 19) / 20);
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
        String key = font.plainSubstrByWidth(Keys.skill(slot).getTranslatedKeyMessage().getString(), SLOT - 6);
        int kw = font.width(key) + 4;
        g.fill(x - 2, y - 4, x - 2 + kw, y + 6, Theme.alpha(Theme.INK, 0.85f));
        g.renderOutline(x - 2, y - 4, kw, 10, Theme.COPPER_DIM);
        g.drawString(font, key, x, y - 3, cooldown > 0 ? Theme.TEXT_DIM : Theme.WARM, false);
    }
}
