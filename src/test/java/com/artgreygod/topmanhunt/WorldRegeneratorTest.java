package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.server.WorldRegenerator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldRegeneratorTest {
    @TempDir
    Path world;

    @Test
    void wipesTerrainAndPlayersButKeepsModData() throws IOException {
        touch("region/r.0.0.mca");
        touch("poi/r.0.0.mca");
        touch("DIM-1/region/r.0.0.mca");
        touch("DIM1/region/r.0.0.mca");
        touch("playerdata/abc.dat");
        touch("advancements/abc.json");
        touch("stats/abc.json");
        touch("dimensions/custom/moon/region/r.0.0.mca");
        touch("data/raids.dat");
        touch("data/map_3.dat");
        touch("data/idcounts.dat");
        touch("data/top-manhunt.dat");
        touch("data/scoreboard.dat");
        touch("datapacks/pack/pack.mcmeta");
        writeLevelDat(123L);

        WorldRegenerator.Result result = WorldRegenerator.regenerate(world, 987654321L);

        assertTrue(result.errors.isEmpty(), result.errors.toString());
        assertTrue(result.seedWritten);
        for (String gone : new String[]{"region", "poi", "DIM-1", "DIM1", "playerdata", "advancements", "stats",
                "dimensions/custom/moon/region", "data/raids.dat", "data/map_3.dat", "data/idcounts.dat"}) {
            assertFalse(Files.exists(world.resolve(gone)), gone + " should be deleted");
        }
        for (String kept : new String[]{"data/top-manhunt.dat", "data/scoreboard.dat", "datapacks/pack/pack.mcmeta"}) {
            assertTrue(Files.exists(world.resolve(kept)), kept + " should be kept");
        }

        CompoundTag data = readLevelDat().getCompound("Data");
        CompoundTag gen = data.getCompound("WorldGenSettings");
        assertEquals(987654321L, gen.getLong("seed"));
        CompoundTag overworld = gen.getCompound("dimensions").getCompound("minecraft:overworld").getCompound("generator");
        assertEquals(987654321L, overworld.getLong("seed"));
        assertEquals(987654321L, overworld.getCompound("biome_source").getLong("seed"));
        assertTrue(gen.getBoolean("generate_features"));
        assertFalse(data.getBoolean("initialized"));
        assertFalse(data.contains("Player"));
        assertFalse(data.contains("DragonFight"));
        assertEquals("Manhunt", data.getString("LevelName"));
    }

    @Test
    void missingFoldersAreFine() throws IOException {
        writeLevelDat(1L);
        WorldRegenerator.Result result = WorldRegenerator.regenerate(world, 2L);
        assertTrue(result.errors.isEmpty(), result.errors.toString());
        assertEquals(2L, readLevelDat().getCompound("Data").getCompound("WorldGenSettings").getLong("seed"));
    }

    private void touch(String rel) throws IOException {
        Path p = world.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.write(p, new byte[]{1});
    }

    private void writeLevelDat(long seed) throws IOException {
        CompoundTag biome = new CompoundTag();
        biome.putString("type", "minecraft:vanilla_layered");
        biome.putLong("seed", seed);
        CompoundTag generator = new CompoundTag();
        generator.putString("type", "minecraft:noise");
        generator.putLong("seed", seed);
        generator.put("biome_source", biome);
        CompoundTag overworld = new CompoundTag();
        overworld.put("generator", generator);
        CompoundTag dims = new CompoundTag();
        dims.put("minecraft:overworld", overworld);
        CompoundTag gen = new CompoundTag();
        gen.putLong("seed", seed);
        gen.putBoolean("generate_features", true);
        gen.put("dimensions", dims);

        CompoundTag data = new CompoundTag();
        data.put("WorldGenSettings", gen);
        data.putBoolean("initialized", true);
        data.putString("LevelName", "Manhunt");
        data.put("Player", new CompoundTag());
        data.put("DragonFight", new CompoundTag());
        CompoundTag root = new CompoundTag();
        root.put("Data", data);
        try (OutputStream out = Files.newOutputStream(world.resolve("level.dat"))) {
            NbtIo.writeCompressed(root, out);
        }
    }

    private CompoundTag readLevelDat() throws IOException {
        try (InputStream in = Files.newInputStream(world.resolve("level.dat"))) {
            return NbtIo.readCompressed(in);
        }
    }
}
