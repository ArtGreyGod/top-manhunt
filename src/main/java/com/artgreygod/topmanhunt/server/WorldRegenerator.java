package com.artgreygod.topmanhunt.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Turns a stopped world folder into a fresh world with a new seed: deletes every dimension's chunks,
 * player data and match leftovers, then rewrites level.dat so the next start generates new terrain and
 * picks a new spawn. Mod settings, teams, hosts (data/top-manhunt.dat) and the scoreboard are kept.
 *
 * <p>Only call this while the server is stopped: Minecraft must not hold any of these files open.
 */
public final class WorldRegenerator {
    /** Overworld data files that describe the old terrain (raids, forced chunks, maps, legacy structures). */
    private static final List<String> STALE_DATA_FILES = Arrays.asList(
            "raids.dat", "raids_end.dat", "chunks.dat", "idcounts.dat",
            "villages.dat", "villages_nether.dat", "villages_end.dat",
            "Fortress.dat", "Mineshaft.dat", "Monument.dat", "Stronghold.dat", "Temple.dat", "Village.dat",
            "EndCity.dat", "Mansion.dat"
    );

    private WorldRegenerator() {
    }

    /** What happened, for the log. */
    public static final class Result {
        public final List<String> deleted = new ArrayList<String>();
        public final List<String> errors = new ArrayList<String>();
        public boolean seedWritten = false;
    }

    public static Result regenerate(Path worldDir, long newSeed) {
        Result result = new Result();
        Path root = worldDir.toAbsolutePath().normalize();

        for (String dir : Arrays.asList("region", "poi", "DIM-1", "DIM1", "playerdata", "advancements", "stats")) {
            deleteTree(root.resolve(dir), root, result);
        }
        // Datapack/mod dimensions live in dimensions/<namespace>/<name>/.
        Path custom = root.resolve("dimensions");
        if (Files.isDirectory(custom)) {
            for (Path ns : listDirs(custom, result)) {
                for (Path dim : listDirs(ns, result)) {
                    deleteTree(dim.resolve("region"), root, result);
                    deleteTree(dim.resolve("poi"), root, result);
                    deleteTree(dim.resolve("data"), root, result);
                }
            }
        }
        Path data = root.resolve("data");
        if (Files.isDirectory(data)) {
            for (String name : STALE_DATA_FILES) {
                deleteTree(data.resolve(name), root, result);
            }
            try (DirectoryStream<Path> maps = Files.newDirectoryStream(data, "map_*.dat")) {
                for (Path map : maps) {
                    deleteTree(map, root, result);
                }
            } catch (IOException ex) {
                result.errors.add("list " + data + ": " + ex.getMessage());
            }
        }

        try {
            rewriteLevelDat(root.resolve("level.dat"), newSeed);
            result.seedWritten = true;
        } catch (IOException ex) {
            result.errors.add("level.dat: " + ex.getMessage());
        }
        return result;
    }

    static void rewriteLevelDat(Path levelDat, long newSeed) throws IOException {
        CompoundTag root;
        try (InputStream in = Files.newInputStream(levelDat)) {
            root = NbtIo.readCompressed(in);
        }
        CompoundTag data = root.getCompound("Data");
        applyFreshWorld(data, newSeed);
        root.put("Data", data);

        Path tmp = levelDat.resolveSibling("level.dat_top-manhunt");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            NbtIo.writeCompressed(root, out);
        }
        Files.move(tmp, levelDat, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Edits the level.dat "Data" compound in place. Package-private for tests. */
    static void applyFreshWorld(CompoundTag data, long newSeed) {
        if (data.contains("WorldGenSettings", 10)) {
            replaceSeeds(data.getCompound("WorldGenSettings"), newSeed);
        }
        // Single-player owner data; its position and inventory belong to the old world.
        data.remove("Player");
        // A new dragon fight in the new End.
        data.remove("DragonFight");
        data.remove("DimensionData");
        // Not initialized: on the next start Minecraft searches for a new spawn point.
        data.putBoolean("initialized", false);
        data.putLong("DayTime", 0L);
        data.putLong("Time", 0L);
        data.putBoolean("raining", false);
        data.putBoolean("thundering", false);
        data.putInt("rainTime", 0);
        data.putInt("thunderTime", 0);
        data.putInt("clearWeatherTime", 0);
    }

    /** Vanilla stores the seed once at the top and again in each dimension's generator and biome source. */
    private static void replaceSeeds(CompoundTag tag, long newSeed) {
        for (String key : tag.getKeys()) {
            Tag child = tag.get(key);
            if (child == null) {
                continue;
            }
            if ("seed".equals(key) && child.getType() == 4) {
                tag.putLong(key, newSeed);
            } else if (child instanceof CompoundTag) {
                replaceSeeds((CompoundTag) child, newSeed);
            }
        }
    }

    private static List<Path> listDirs(Path dir, Result result) {
        List<Path> out = new ArrayList<Path>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                if (Files.isDirectory(p)) {
                    out.add(p);
                }
            }
        } catch (IOException ex) {
            result.errors.add("list " + dir + ": " + ex.getMessage());
        }
        return out;
    }

    private static void deleteTree(Path target, Path root, final Result result) {
        Path normalized = target.toAbsolutePath().normalize();
        if (!normalized.startsWith(root) || normalized.equals(root) || !Files.exists(normalized)) {
            return;
        }
        try {
            Files.walkFileTree(normalized, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    if (exc != null) {
                        throw exc;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
            result.deleted.add(root.relativize(normalized).toString());
        } catch (IOException ex) {
            result.errors.add("delete " + normalized + ": " + ex.getMessage());
        }
    }
}
