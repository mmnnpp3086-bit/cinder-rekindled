package local.chunkchallenge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Persistent challenge state, stored with the overworld (data/chunk_challenge.dat). */
public class ChallengeData extends SavedData {
    public boolean running;
    public long ticks;
    /** "dimension|chunkPosLong" of every chunk that was already converted. */
    public final Set<String> converted = new HashSet<>();
    /** chunk key → UUID of its still living challenge mob; the chunk's border exists only while this is set. */
    public final Map<String, UUID> mobs = new HashMap<>();

    public static ChallengeData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ChallengeData::new, ChallengeData::load, null), ChunkChallenge.MOD_ID);
    }

    private static ChallengeData load(CompoundTag tag, HolderLookup.Provider registries) {
        ChallengeData data = new ChallengeData();
        data.running = tag.getBoolean("running");
        data.ticks = tag.getLong("ticks");
        ListTag list = tag.getList("converted", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            data.converted.add(list.getString(i));
        }
        CompoundTag mobs = tag.getCompound("mobs");
        for (String key : mobs.getAllKeys()) {
            if (mobs.hasUUID(key)) data.mobs.put(key, mobs.getUUID(key));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("running", running);
        tag.putLong("ticks", ticks);
        ListTag list = new ListTag();
        for (String key : converted) list.add(StringTag.valueOf(key));
        tag.put("converted", list);
        CompoundTag mobTag = new CompoundTag();
        mobs.forEach(mobTag::putUUID);
        tag.put("mobs", mobTag);
        return tag;
    }
}
