package local.shiprecorder;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Keeps the blocks of a ship in ship_missions/&lt;name&gt;.nbt of the world and builds copies from them. */
final class ShipCopy {
    /** @param offset from the blocks of the original to those of the copy */
    record Copy(ServerSubLevel ship, Vec3i offset) {
    }

    /** Whether a mission flies a copy instead of the ship itself. */
    static boolean isWanted(MinecraftServer server, String name) {
        return Files.exists(switchFile(server, name));
    }

    static void setWanted(MinecraftServer server, String name, boolean wanted) throws IOException {
        Path file = switchFile(server, name);
        if (wanted) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "This mission flies a copy of its ship. /shiprec mission ship " + name + " original\n");
        } else {
            Files.deleteIfExists(file);
        }
    }

    private static Path switchFile(MinecraftServer server, String name) {
        return file(server, name).resolveSibling(name + ".copy");
    }

    private static Path file(MinecraftServer server, String name) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ship_missions").resolve(name + ".nbt");
    }

    static boolean exists(MinecraftServer server, String name) {
        return Files.isRegularFile(file(server, name));
    }

    static void save(MinecraftServer server, String name, ServerSubLevel ship) throws IOException {
        Path file = file(server, name);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(name + ".nbt.tmp");
        NbtIo.writeCompressed(ship.getPlot().save(), temporary);
        Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    static Copy build(ServerSubLevelContainer container, String name, Vector3d position, Quaterniond orientation) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file(container.getLevel().getServer(), name), NbtAccounter.unlimitedHeap());
        ServerSubLevel ship = (ServerSubLevel) container.allocateNewSubLevel(
            new Pose3d(new Vector3d(position), new Quaterniond(orientation), new Vector3d(), new Vector3d(1.0)));
        int plotBlocks = 16 << tag.getInt("log_size");
        int originX = container.getOrigin().x * plotBlocks;
        int originZ = container.getOrigin().y * plotBlocks;
        int oldX = originX + tag.getInt("plot_x") * plotBlocks;
        int oldZ = originZ + tag.getInt("plot_z") * plotBlocks;
        Vec3i offset = new Vec3i(ship.getPlot().plotPos.x * plotBlocks - oldX, 0, ship.getPlot().plotPos.z * plotBlocks - oldZ);
        // block entities and scheduled ticks know their absolute positions, which are others in the plot of the copy
        Mover mover = new Mover(oldX, oldZ, plotBlocks, offset);
        CompoundTag chunks = tag.getCompound("chunks");
        for (String key : chunks.getAllKeys()) {
            CompoundTag chunk = chunks.getCompound(key);
            for (String part : new String[] {"block_entities", "block_ticks", "fluid_ticks"}) {
                if (chunk.contains(part)) {
                    chunk.put(part, mover.move(chunk.get(part)));
                }
            }
        }
        ship.getPlot().load(tag);
        ship.updateLastPose();
        return new Copy(ship, offset);
    }

    /** Moves every block position inside the old plot. Plots are 20 million blocks out, so nothing else looks like one. */
    private record Mover(int minX, int minZ, int size, Vec3i offset) {
        boolean inside(double x, double z) {
            return x >= minX && x < minX + size && z >= minZ && z < minZ + size;
        }

        Tag move(Tag tag) {
            if (tag instanceof CompoundTag compound) {
                for (String key : compound.getAllKeys().toArray(String[]::new)) {
                    compound.put(key, move(compound.get(key)));
                }
                moveXZ(compound, "x", "z");
                moveXZ(compound, "X", "Z");
                return compound;
            }
            if (tag instanceof ListTag list) {
                if (list.size() == 3 && list.getElementType() == Tag.TAG_DOUBLE && inside(list.getDouble(0), list.getDouble(2))) {
                    list.set(0, net.minecraft.nbt.DoubleTag.valueOf(list.getDouble(0) + offset.getX()));
                    list.set(2, net.minecraft.nbt.DoubleTag.valueOf(list.getDouble(2) + offset.getZ()));
                    return list;
                }
                if (list.size() == 3 && list.getElementType() == Tag.TAG_INT && inside(list.getInt(0), list.getInt(2))) {
                    list.set(0, net.minecraft.nbt.IntTag.valueOf(list.getInt(0) + offset.getX()));
                    list.set(2, net.minecraft.nbt.IntTag.valueOf(list.getInt(2) + offset.getZ()));
                    return list;
                }
                for (int i = 0; i < list.size(); i++) {
                    list.set(i, move(list.get(i)));
                }
                return list;
            }
            if (tag instanceof IntArrayTag array && array.size() == 3) {
                int[] at = array.getAsIntArray();
                return inside(at[0], at[2]) ? new IntArrayTag(new int[] {at[0] + offset.getX(), at[1], at[2] + offset.getZ()}) : tag;
            }
            if (tag instanceof LongTag packed) {
                BlockPos at = BlockPos.of(packed.getAsLong());
                return inside(at.getX(), at.getZ()) ? LongTag.valueOf(at.offset(offset).asLong()) : tag;
            }
            return tag;
        }

        private void moveXZ(CompoundTag tag, String x, String z) {
            if (tag.contains(x, Tag.TAG_INT) && tag.contains(z, Tag.TAG_INT) && inside(tag.getInt(x), tag.getInt(z))) {
                tag.putInt(x, tag.getInt(x) + offset.getX());
                tag.putInt(z, tag.getInt(z) + offset.getZ());
            } else if (tag.contains(x, Tag.TAG_DOUBLE) && tag.contains(z, Tag.TAG_DOUBLE) && inside(tag.getDouble(x), tag.getDouble(z))) {
                tag.putDouble(x, tag.getDouble(x) + offset.getX());
                tag.putDouble(z, tag.getDouble(z) + offset.getZ());
            }
        }
    }

    private ShipCopy() {
    }
}
