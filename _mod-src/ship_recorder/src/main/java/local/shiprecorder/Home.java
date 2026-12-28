package local.shiprecorder;

import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Where a ship was parked before its mission. Kept in ship_missions/&lt;name&gt;.home.nbt of the world until the ship is
 * back and saved there, so that it also gets home after a crash.
 *
 * @param point a point in the coordinates of its blocks, @param position where that point is in the world
 */
record Home(Vector3d point, Vector3d position, Quaterniond orientation) {
    static Home of(ServerSubLevel ship) {
        Pose3dc pose = ship.logicalPose();
        return new Home(new Vector3d(pose.rotationPoint()), new Vector3d(pose.position()), new Quaterniond(pose.orientation()));
    }

    /** The centre of mass moves when blocks are lost, and it is what a ship is positioned by. */
    Vector3d positionFor(ServerSubLevel ship) {
        return orientation.transform(new Vector3d(ship.logicalPose().rotationPoint()).sub(point)).add(position);
    }

    private static Path file(MinecraftServer server, String mission) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ship_missions").resolve(mission + ".home.nbt");
    }

    @Nullable
    static Home read(MinecraftServer server, String mission) throws IOException {
        Path file = file(server, mission);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        return new Home(vector(tag, "point"), vector(tag, "position"),
            new Quaterniond(tag.getDouble("qx"), tag.getDouble("qy"), tag.getDouble("qz"), tag.getDouble("qw")).normalize());
    }

    void write(MinecraftServer server, String mission) throws IOException {
        CompoundTag tag = new CompoundTag();
        put(tag, "point", point);
        put(tag, "position", position);
        tag.putDouble("qx", orientation.x);
        tag.putDouble("qy", orientation.y);
        tag.putDouble("qz", orientation.z);
        tag.putDouble("qw", orientation.w);
        Path file = file(server, mission);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        NbtIo.writeCompressed(tag, temporary);
        Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    static void delete(MinecraftServer server, String mission) {
        try {
            Files.deleteIfExists(file(server, mission));
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not delete the parking position of mission {}", mission, e);
        }
    }

    private static Vector3d vector(CompoundTag tag, String key) {
        return new Vector3d(tag.getDouble(key + "_x"), tag.getDouble(key + "_y"), tag.getDouble(key + "_z"));
    }

    private static void put(CompoundTag tag, String key, Vector3d value) {
        tag.putDouble(key + "_x", value.x);
        tag.putDouble(key + "_y", value.y);
        tag.putDouble(key + "_z", value.z);
    }
}
