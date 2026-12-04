package leona.styles;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Liest die Packs aus resourcepacks/ und baut daraus das Pack "LeonaStyles". */
public class Packs {
    public static final String OUTPUT = "LeonaStyles";
    private static final String ROOT = "assets/minecraft/";

    /** Ein Eintrag links im Menue. Pfade sind Anfaenge unterhalb von assets/minecraft/. */
    public record Entry(String name, String category, boolean popular, String preview, List<String> paths) {
        boolean matches(String file) {
            if (!file.startsWith(ROOT)) return false;
            String rest = file.substring(ROOT.length());
            return paths.stream().anyMatch(rest::startsWith);
        }
    }

    private static Entry item(String name, String category, boolean popular, String id) {
        String png = "textures/item/" + id + ".png";
        return new Entry(name, category, popular, png, List.of(png, png + ".mcmeta"));
    }

    private static Entry block(String name, String category, boolean popular, String id) {
        String png = "textures/block/" + id + ".png";
        return new Entry(name, category, popular, png, List.of(png, png + ".mcmeta"));
    }

    private static Entry folder(String name, String category, boolean popular, String preview, String... paths) {
        return new Entry(name, category, popular, preview, List.of(paths));
    }

    public static final List<Entry> ENTRIES = List.of(
            folder("End Crystal (Entity)", "Crystal Glow", true, "textures/entity/end_crystal/end_crystal.png", "textures/entity/end_crystal/"),
            item("End Crystal (Item)", "Crystal Glow", true, "end_crystal"),
            block("Obsidian", "Popular", true, "obsidian"),
            item("Ender Pearl", "Popular", true, "ender_pearl"),
            item("Totem", "Popular", true, "totem_of_undying"),
            block("Respawn Anchor", "Popular", true, "respawn_anchor_side"),
            block("Glowstone", "Popular", true, "glowstone"),
            item("Netherite Sword", "Weapons", true, "netherite_sword"),
            item("Diamond Sword", "Weapons", false, "diamond_sword"),
            item("Mace", "Weapons", true, "mace"),
            item("Netherite Axe", "Weapons", false, "netherite_axe"),
            item("Bow", "Weapons", false, "bow"),
            item("Crossbow", "Weapons", false, "crossbow_standby"),
            item("Trident", "Weapons", false, "trident"),
            folder("Netherite Armor", "Armor", false, "textures/item/netherite_chestplate.png",
                    "textures/entity/equipment/humanoid/netherite", "textures/entity/equipment/humanoid_leggings/netherite",
                    "textures/item/netherite_helmet", "textures/item/netherite_chestplate",
                    "textures/item/netherite_leggings", "textures/item/netherite_boots"),
            folder("Diamond Armor", "Armor", false, "textures/item/diamond_chestplate.png",
                    "textures/entity/equipment/humanoid/diamond", "textures/entity/equipment/humanoid_leggings/diamond",
                    "textures/item/diamond_helmet", "textures/item/diamond_chestplate",
                    "textures/item/diamond_leggings", "textures/item/diamond_boots"),
            folder("Glint", "Glint", false, "textures/misc/enchanted_glint_item.png", "textures/misc/enchanted_glint"),
            folder("Fire", "Customize", false, "textures/block/fire_0.png", "textures/block/fire_", "textures/block/soul_fire_"),
            folder("Shield", "Customize", false, "textures/entity/shield_base_nopattern.png", "textures/entity/shield_base", "textures/entity/shield/"),
            block("Cobweb", "Customize", false, "cobweb"),
            folder("Sounds", "Customize", false, "", "sounds/", "sounds.json"),
            folder("Sky", "Sky", false, "textures/environment/end_sky.png", "textures/environment/", "optifine/sky/"),
            folder("GUI", "GUI", false, "textures/gui/container/inventory.png", "textures/gui/")
    );

    public static Path dir() {
        return Minecraft.getInstance().getResourcePackDirectory();
    }

    public static List<String> list() {
        try (Stream<Path> s = Files.list(dir())) {
            return s.filter(p -> !p.getFileName().toString().equals(OUTPUT))
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")
                            || Files.exists(p.resolve("pack.mcmeta")))
                    .map(p -> p.getFileName().toString())
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private interface Visitor {
        void visit(Path root) throws IOException;
    }

    private static void open(String pack, Visitor visitor) throws IOException {
        Path path = dir().resolve(pack);
        if (Files.isDirectory(path)) {
            visitor.visit(path);
        } else {
            try (FileSystem fs = FileSystems.newFileSystem(path)) {
                visitor.visit(fs.getPath("/"));
            }
        }
    }

    /** Vorschaubild eines Eintrags aus einem Pack, null wenn das Pack es nicht hat. */
    public static byte[] preview(String pack, Entry entry) {
        byte[][] result = new byte[1][];
        try {
            open(pack, root -> {
                Path file = root.resolve(ROOT + entry.preview());
                if (!entry.preview().isEmpty() && Files.isRegularFile(file)) {
                    try (InputStream in = Files.newInputStream(file)) {
                        result[0] = in.readAllBytes();
                    }
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
        return result[0];
    }

    public static boolean has(String pack, Entry entry) {
        boolean[] found = new boolean[1];
        try {
            open(pack, root -> {
                Path assets = root.resolve(ROOT);
                if (!Files.isDirectory(assets)) return;
                try (Stream<Path> s = Files.walk(assets)) {
                    found[0] = s.filter(Files::isRegularFile)
                            .anyMatch(f -> entry.matches(root.relativize(f).toString().replace('\\', '/')));
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
        return found[0];
    }

    private static void delete(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (Stream<Path> s = Files.walk(path)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }

    public static void apply(Map<String, String> chosen) throws IOException {
        Path out = dir().resolve(OUTPUT);
        delete(out);
        Files.createDirectories(out);
        Files.writeString(out.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Leona styles\",\"min_format\":75,\"max_format\":75}}");
        for (Entry entry : ENTRIES) {
            String pack = chosen.get(entry.name());
            if (pack == null || !Files.exists(dir().resolve(pack))) continue;
            open(pack, root -> {
                try (Stream<Path> s = Files.walk(root)) {
                    for (Path file : s.filter(Files::isRegularFile).toList()) {
                        String relative = root.relativize(file).toString().replace('\\', '/');
                        if (!entry.matches(relative)) continue;
                        Path target = out.resolve(relative).normalize();
                        if (!target.startsWith(out)) continue;
                        Files.createDirectories(target.getParent());
                        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            });
        }

        Minecraft mc = Minecraft.getInstance();
        PackRepository repository = mc.getResourcePackRepository();
        repository.reload();
        String id = "file/" + OUTPUT;
        List<String> selected = new ArrayList<>(repository.getSelectedIds());
        selected.remove(id);
        selected.add(id); // zuletzt = hoechste Prioritaet
        repository.setSelected(selected);
        mc.options.resourcePacks.remove(id);
        mc.options.resourcePacks.add(id);
        mc.options.save();
        mc.reloadResourcePacks();
    }
}
