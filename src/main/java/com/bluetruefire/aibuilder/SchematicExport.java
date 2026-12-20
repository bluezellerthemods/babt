package com.bluetruefire.aibuilder;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Writes origin-relative air-stripped .babt-schem manifests for archival and tooling. */
final class SchematicExport {
    private SchematicExport() {}
    record Cell(int x, int y, int z, String blockId) {}

    static Path exportPlanned(Path folder, String name, Map<BlockPos, BlockState> blocks, BlockPos origin) throws IOException {
        Files.createDirectories(folder);
        List<Cell> cells = new ArrayList<>();
        int minX=Integer.MAX_VALUE,minY=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE;
        int maxX=Integer.MIN_VALUE,maxY=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE;
        for (var e : blocks.entrySet()) {
            BlockPos p = e.getKey();
            String id = Registries.BLOCK.getId(e.getValue().getBlock()).toString();
            if (id.equals("minecraft:air") || id.equals("minecraft:cave_air") || id.equals("minecraft:void_air")) continue;
            int x = p.getX() - origin.getX();
            int y = p.getY() - origin.getY();
            int z = p.getZ() - origin.getZ();
            cells.add(new Cell(x, y, z, id));
            minX=Math.min(minX,x); minY=Math.min(minY,y); minZ=Math.min(minZ,z);
            maxX=Math.max(maxX,x); maxY=Math.max(maxY,y); maxZ=Math.max(maxZ,z);
        }
        cells.sort(Comparator.comparingInt((Cell c) -> c.y).thenComparingInt(c -> c.z).thenComparingInt(c -> c.x));
        Path out = folder.resolve(sanitize(name) + ".babt-schem");
        StringBuilder sb = new StringBuilder();
        sb.append("# BABT schematic manifest v1\n");
        sb.append("name=").append(name).append('\n');
        sb.append("origin=front_center_ground\n");
        sb.append("format=relative_blocks\n");
        if (!cells.isEmpty()) sb.append("size=").append(maxX-minX+1).append('x').append(maxY-minY+1).append('x').append(maxZ-minZ+1).append('\n');
        sb.append("count=").append(cells.size()).append('\n');
        sb.append("# x,y,z,block\n");
        for (Cell c : cells) sb.append(c.x).append(',').append(c.y).append(',').append(c.z).append(',').append(c.blockId).append('\n');
        Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
        return out;
    }

    private static String sanitize(String name) {
        String s = name == null ? "build" : name.toLowerCase().replaceAll("[^a-z0-9._-]+", "_");
        return s.isBlank() ? "build" : s.substring(0, Math.min(48, s.length()));
    }
}
