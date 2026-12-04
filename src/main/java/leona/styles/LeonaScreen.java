package leona.styles;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class LeonaScreen extends Screen {
    private static final String[] TABS = {"Popular", "Weapons", "Armor", "Crystal Glow", "Glint", "Customize", "Sky", "GUI", "All"};

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private record Texture(Identifier id, int width, int height) {}

    private final Config config = Config.load();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Texture> textures = new HashMap<>();
    private List<String> packs = List.of();
    private final List<String> cards = new ArrayList<>();
    private Packs.Entry entry = Packs.ENTRIES.get(0);
    private String tab = "Popular";
    private String search = "";
    private String status = "Eintrag links waehlen, Style anklicken, dann Apply";
    private boolean settings, presets;
    private int scroll, sidebarScroll, textureCounter;
    private int slider = -1;
    private EditBox searchBox, imageBox, accentBox, backgroundBox, presetBox;

    public LeonaScreen() {
        super(Component.literal("Leona styles"));
    }

    @Override
    protected void init() {
        packs = Packs.list();
        searchBox = box(width - 230, 8, 150, "Search ...", search);
        searchBox.setResponder(s -> {
            search = s;
            scroll = 0;
            refreshCards();
        });
        searchBox.visible = !settings;

        int half = width / 2;
        accentBox = box(20, 62, 70, "Hex", config.accent);
        accentBox.setResponder(s -> {
            if (s.matches("[0-9a-fA-F]{6}")) config.accent = s;
        });
        backgroundBox = box(half, 62, 70, "Hex", config.background);
        backgroundBox.setResponder(s -> {
            if (s.matches("[0-9a-fA-F]{6}")) config.background = s;
        });
        imageBox = box(20, 110, half - 40, "Pfad oder Bild reinziehen", "");
        accentBox.visible = backgroundBox.visible = imageBox.visible = settings;

        presetBox = box(130, 80, Math.max(80, width - 240), "Preset Name", "");
        presetBox.visible = !settings && presets;
        refreshCards();
    }

    private EditBox box(int x, int y, int w, String hint, String value) {
        EditBox box = new EditBox(font, x, y, w, 18, Component.literal(hint));
        box.setMaxLength(500);
        box.setHint(Component.literal(hint));
        box.setValue(value);
        return addRenderableWidget(box);
    }

    private void refreshCards() {
        cards.clear();
        cards.add(null); // Default
        String q = search.toLowerCase(Locale.ROOT);
        for (String pack : packs) {
            if (pack.toLowerCase(Locale.ROOT).contains(q) && Packs.has(pack, entry)) cards.add(pack);
        }
    }

    private List<Packs.Entry> tabEntries() {
        return Packs.ENTRIES.stream().filter(e -> tab.equals("All")
                || (tab.equals("Popular") ? e.popular() : e.category().equals(tab))).toList();
    }

    private void select(Packs.Entry e) {
        entry = e;
        presets = false;
        scroll = 0;
        refreshCards();
        rebuildWidgets();
    }

    // ---------- Zeichnen ----------

    private static int color(String hex, double alpha) {
        return ((int) (alpha * 255) << 24) | Integer.parseInt(hex, 16);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Texture image = background();
        if (image != null) {
            draw(g, image, 0, 0, width, height, image.height());
            g.fill(0, 0, width, height, color("000000", config.dim));
        }
        // Deckkraft-Regler: nie ganz durchsichtig und nie ganz deckend
        g.fill(0, 0, width, height, color(config.background, 0.15 + config.opacity * (image == null ? 0.6 : 0.4)));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        hits.clear();
        g.fill(10, 10, 12, 24, color(config.accent, 1));
        g.drawString(font, "LEONA | STYLES", 18, 13, 0xFFFFFFFF);
        button(g, width - 72, 7, 64, "Settings", settings, mouseX, mouseY, () -> {
            settings = !settings;
            config.save();
            rebuildWidgets();
        });
        g.fill(0, 32, width, 33, 0xFF30303A);
        g.fill(0, height - 30, width, height - 29, 0xFF30303A);

        if (settings) renderSettings(g, mouseX, mouseY);
        else renderStyles(g, mouseX, mouseY);

        button(g, width - 50, height - 23, 42, "Done", false, mouseX, mouseY, this::onClose);
        button(g, width - 148, height - 23, 94, "Apply & Reload", true, mouseX, mouseY, this::applyStyles);
        button(g, width - 204, height - 23, 52, "Rescan", false, mouseX, mouseY, () -> {
            packs = Packs.list();
            clearTextures();
            refreshCards();
        });
        g.drawString(font, font.plainSubstrByWidth(status + " (" + config.chosen.size() + " chosen)", width - 220),
                8, height - 19, 0xFFAAAAAA);
        super.render(g, mouseX, mouseY, delta);
    }

    private void button(GuiGraphics g, int x, int y, int w, String text, boolean active, int mx, int my, Runnable action) {
        Hit hit = new Hit(x, y, w, 16, action);
        hits.add(hit);
        panel(g, x, y, w, 16, active ? color(config.accent, 0.85) : hit.contains(mx, my) ? 0xB0505060 : 0x90202028);
        g.drawCenteredString(font, font.plainSubstrByWidth(text, w - 4), x + w / 2, y + 4, 0xFFFFFFFF);
    }

    private static ItemStack icon(Packs.Entry e) {
        Item item = switch (e.name()) {
            case "End Crystal (Entity)", "End Crystal (Item)" -> Items.END_CRYSTAL;
            case "Obsidian" -> Items.OBSIDIAN;
            case "Ender Pearl" -> Items.ENDER_PEARL;
            case "Totem" -> Items.TOTEM_OF_UNDYING;
            case "Respawn Anchor" -> Items.RESPAWN_ANCHOR;
            case "Glowstone" -> Items.GLOWSTONE;
            case "Netherite Sword" -> Items.NETHERITE_SWORD;
            case "Diamond Sword" -> Items.DIAMOND_SWORD;
            case "Mace" -> Items.MACE;
            case "Netherite Axe" -> Items.NETHERITE_AXE;
            case "Bow" -> Items.BOW;
            case "Crossbow" -> Items.CROSSBOW;
            case "Trident" -> Items.TRIDENT;
            case "Netherite Armor" -> Items.NETHERITE_CHESTPLATE;
            case "Diamond Armor" -> Items.DIAMOND_CHESTPLATE;
            case "Glint" -> Items.ENCHANTED_BOOK;
            case "Fire" -> Items.FLINT_AND_STEEL;
            case "Shield" -> Items.SHIELD;
            case "Cobweb" -> Items.COBWEB;
            case "Sounds" -> Items.NOTE_BLOCK;
            case "Sky" -> Items.ENDER_EYE;
            default -> Items.CHEST;
        };
        return new ItemStack(item);
    }

    /** Item-Bild, vergroessert um den Faktor scale. */
    private static void drawItem(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.renderItem(stack, 0, 0);
        g.pose().popMatrix();
    }

    /** Flaeche mit abgerundeten Ecken. */
    private static void panel(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x, y + 1, x + w, y + h - 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
    }

    private void renderStyles(GuiGraphics g, int mx, int my) {
        // Reiter, bei schmalem Fenster mit Zeilenumbruch
        int x = 40, y = 38;
        for (String name : TABS) {
            int w = font.width(name) + 12;
            if (x + w > width - 4) {
                x = 40;
                y += 18;
            }
            button(g, x, y, w, name, tab.equals(name), mx, my, () -> {
                tab = name;
                sidebarScroll = 0;
                select(tabEntries().get(0));
            });
            x += w + 4;
        }
        int top = y + 22;

        List<Packs.Entry> entries = tabEntries();
        int rows = Math.max(1, (height - 68) / 26);
        sidebarScroll = Math.max(0, Math.min(sidebarScroll, entries.size() - rows));
        g.fill(36, 33, 37, height - 30, 0xFF30303A);
        String tooltip = null;
        int tooltipY = 0;
        for (int i = sidebarScroll; i < Math.min(entries.size(), sidebarScroll + rows); i++) {
            Packs.Entry e = entries.get(i);
            int ey = 38 + (i - sidebarScroll) * 26;
            Hit hit = new Hit(7, ey, 24, 24, () -> select(e));
            hits.add(hit);
            boolean active = e == entry && !presets;
            panel(g, 7, ey, 24, 24, active ? color(config.accent, 1) : hit.contains(mx, my) ? 0xB0505060 : 0x90202028);
            if (active) g.fill(2, ey + 2, 4, ey + 22, color(config.accent, 1));
            drawItem(g, icon(e), 11, ey + 4, 1);
            if (hit.contains(mx, my)) {
                tooltip = e.name();
                tooltipY = ey + 8;
            }
        }

        button(g, width - 62, top, 56, "Presets", presets, mx, my, () -> {
            presets = !presets;
            rebuildWidgets();
        });
        if (presets) {
            renderPresets(g, mx, my);
            return;
        }
        g.drawString(font, entry.name().toUpperCase(Locale.ROOT) + "  " + (cards.size() - 1) + " Styles", 40, top + 4, 0xFFFFFFFF);

        int gridTop = top + 20;
        int columns = Math.max(2, Math.min(5, (width - 46) / 70));
        int cardW = (width - 46) / columns - 6;
        int cardH = cardW + 24;
        int maxScroll = Math.max(0, ((cards.size() + columns - 1) / columns) * (cardH + 6) - (height - 34 - gridTop));
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        g.enableScissor(40, gridTop, width, height - 32);
        for (int i = 0; i < cards.size(); i++) {
            int cx = 40 + (i % columns) * (cardW + 6);
            int cy = gridTop + (i / columns) * (cardH + 6) - scroll;
            if (cy + cardH < gridTop || cy > height - 32) continue;
            String pack = cards.get(i);
            boolean selected = Objects.equals(config.chosen.get(entry.name()), pack);
            panel(g, cx, cy, cardW, cardH, selected ? color(config.accent, 0.85) : 0x90202028);
            panel(g, cx + 6, cy + 6, cardW - 12, cardW - 12, 0x900E0E12);
            Texture t = pack == null ? null : preview(pack);
            if (t != null) {
                // Animationen (z. B. Feuer) liegen als Bilderstreifen untereinander
                boolean animated = t.height() > t.width() && t.height() % t.width() == 0;
                int frame = animated ? t.width() : t.height();
                int v = animated ? (int) ((System.currentTimeMillis() / 100) % (t.height() / frame)) * frame : 0;
                g.blit(RenderPipelines.GUI_TEXTURED, t.id(), cx + cardW / 4, cy + cardW / 4, 0, v, cardW / 2, cardW / 2,
                        t.width(), frame, t.width(), t.height());
            } else {
                drawItem(g, icon(entry), cx + cardW / 4, cy + cardW / 4, cardW / 32f);
            }
            String label = pack == null ? "Default" : pack.replaceAll("(?i)\\.zip$", "");
            g.drawCenteredString(font, font.plainSubstrByWidth(label, cardW - 4), cx + cardW / 2, cy + cardW - 1, 0xFFFFFFFF);
            g.drawCenteredString(font, selected ? "Selected" : "Click to use", cx + cardW / 2, cy + cardW + 11,
                    selected ? 0xFF55FF88 : 0xFF888899);
            int hy = Math.max(cy, gridTop);
            int hh = Math.min(cy + cardH, height - 32) - hy;
            hits.add(new Hit(cx, hy, cardW, hh, () -> {
                if (pack == null) config.chosen.remove(entry.name());
                else config.chosen.put(entry.name(), pack);
                config.save();
            }));
        }
        g.disableScissor();
        drawTooltip(g, tooltip, tooltipY);
    }

    private void drawTooltip(GuiGraphics g, String text, int y) {
        if (text == null) return;
        panel(g, 40, y - 4, font.width(text) + 8, 16, 0xFF101014);
        g.drawString(font, text, 44, y, 0xFFFFFFFF);
    }

    private void renderPresets(GuiGraphics g, int mx, int my) {
        g.drawString(font, "PRESETS", 40, presetBox.getY() + 5, 0xFFFFFFFF);
        presetBox.setY(80);
        button(g, width - 100, 81, 90, "Save preset", false, mx, my, () -> {
            String name = presetBox.getValue().trim();
            if (name.isEmpty()) return;
            config.presets.put(name, new LinkedHashMap<>(config.chosen));
            config.save();
        });
        int y = 106 - scroll;
        for (String name : new ArrayList<>(config.presets.keySet())) {
            if (y >= 104 && y < height - 48) {
                button(g, 40, y, width - 110, name + "  (" + config.presets.get(name).size() + " entries)", false, mx, my, () -> {
                    config.chosen = new LinkedHashMap<>(config.presets.get(name));
                    config.save();
                    status = "Preset geladen: " + name;
                });
                button(g, width - 64, y, 54, "Delete", false, mx, my, () -> {
                    config.presets.remove(name);
                    config.save();
                });
            }
            y += 20;
        }
        scroll = Math.max(0, Math.min(scroll, config.presets.size() * 20 - 20));
    }

    private void renderSettings(GuiGraphics g, int mx, int my) {
        int half = width / 2;
        g.drawString(font, "SETTINGS", 20, 40, 0xFFFFFFFF);
        g.drawString(font, "Accent", 20, 52, 0xFFAAAAAA);
        g.drawString(font, "Background", half, 52, 0xFFAAAAAA);
        g.fill(96, 62, 114, 80, color(config.accent, 1));
        g.fill(half + 76, 62, half + 94, 80, color(config.background, 1));

        g.drawString(font, "BACKGROUND IMAGE: " + (config.image.isEmpty() ? "none" : "set"), 20, 94, 0xFFFFFFFF);
        button(g, 20, 132, 50, "Load", false, mx, my, () -> setImage(imageBox.getValue()));
        button(g, 74, 132, 56, "Remove", false, mx, my, () -> {
            config.image = "";
            config.save();
        });
        slider(g, 0, "Dim image", config.dim, 156);
        slider(g, 1, "Opacity", config.opacity, 172);

        g.drawString(font, "Recent", 20, 192, 0xFFAAAAAA);
        for (int i = 0; i < config.recent.size(); i++) {
            String path = config.recent.get(i);
            int x = 70 + i * 52;
            Texture t = image(path);
            g.fill(x, 188, x + 48, 216, 0xFF0E0E12);
            if (t != null) draw(g, t, x, 188, 48, 28, t.height());
            hits.add(new Hit(x, 188, 48, 28, () -> setImage(path)));
        }
    }

    private void slider(GuiGraphics g, int index, String name, double value, int y) {
        g.drawString(font, name, 20, y + 2, 0xFFAAAAAA);
        g.fill(90, y + 4, 210, y + 7, 0xFF0E0E12);
        int knob = 90 + (int) (value * 116);
        g.fill(knob, y, knob + 4, y + 11, 0xFFFFFFFF);
        g.drawString(font, Math.round(value * 100) + "%", 218, y + 2, 0xFFFFFFFF);
        hits.add(new Hit(90, y, 121, 12, () -> slider = index));
    }

    private void moveSlider(double mx) {
        double value = Math.max(0, Math.min(1, (mx - 90) / 120));
        if (slider == 0) config.dim = value;
        if (slider == 1) config.opacity = value;
    }

    // ---------- Bilder ----------

    private void setImage(String path) {
        String clean = path.trim().replace("\"", "");
        if (clean.isEmpty() || image(clean) == null) {
            status = "Bild konnte nicht geladen werden";
            return;
        }
        config.image = clean;
        config.recent.remove(clean);
        config.recent.add(0, clean);
        while (config.recent.size() > 3) config.recent.remove(config.recent.size() - 1);
        config.save();
        status = "Hintergrundbild gesetzt";
    }

    private Texture background() {
        return config.image.isEmpty() ? null : image(config.image);
    }

    private Texture image(String path) {
        String key = "image:" + path;
        if (!textures.containsKey(key)) {
            byte[] bytes = null;
            try {
                bytes = Files.readAllBytes(Path.of(path));
            } catch (Exception e) {
                e.printStackTrace();
            }
            textures.put(key, register(bytes));
        }
        return textures.get(key);
    }

    private Texture preview(String pack) {
        String key = entry.name() + ":" + pack;
        if (!textures.containsKey(key)) textures.put(key, register(Packs.preview(pack, entry)));
        return textures.get(key);
    }

    /** PNG und JPG: alles wird nach PNG umgewandelt, weil Minecraft nur PNG liest. */
    private Texture register(byte[] bytes) {
        if (bytes == null) return null;
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            NativeImage pixels = NativeImage.read(new ByteArrayInputStream(out.toByteArray()));
            Identifier id = Identifier.fromNamespaceAndPath("leona-styles", "dynamic/" + textureCounter++);
            minecraft.getTextureManager().register(id, new DynamicTexture(id::toString, pixels));
            return new Texture(id, pixels.getWidth(), pixels.getHeight());
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private void draw(GuiGraphics g, Texture t, int x, int y, int w, int h, int sourceHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0, 0, w, h, t.width(), sourceHeight, t.width(), t.height());
    }

    private void clearTextures() {
        for (Texture t : textures.values()) {
            if (t != null) minecraft.getTextureManager().release(t.id());
        }
        textures.clear();
    }

    // ---------- Eingaben ----------

    private void applyStyles() {
        config.save();
        try {
            Packs.apply(config.chosen);
            status = "Angewendet!";
        } catch (Exception e) {
            e.printStackTrace();
            status = "Fehler: " + e.getMessage();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (Hit hit : new ArrayList<>(hits)) {
                if (hit.contains(event.x(), event.y())) {
                    hit.action().run();
                    if (slider >= 0) moveSlider(event.x());
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (slider >= 0) {
            moveSlider(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (slider >= 0) {
            slider = -1;
            config.save();
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (mx < 38) sidebarScroll -= (int) Math.signum(vertical);
        else scroll -= (int) (vertical * 20);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (settings && !files.isEmpty()) setImage(files.get(0).toString());
    }

    @Override
    public void removed() {
        config.save();
        clearTextures();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
