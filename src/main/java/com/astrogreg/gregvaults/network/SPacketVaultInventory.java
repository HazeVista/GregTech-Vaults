package com.astrogreg.gregvaults.network;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import com.astrogreg.gregvaults.client.ClientVaultPacketHandlers;
import com.astrogreg.gregvaults.common.data.storage.VaultStorage;
import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * One chunk of an EMI inventory snapshot or delta.
 * <p>
 * Packets built by {@link #split} carry their entries already encoded (each entry is serialized
 * exactly once, while measuring). Packets built by {@link #decode} carry decoded entries.
 * {@code epoch} identifies the snapshot: a reset chunk starts a new epoch, and the client drops
 * any non-reset chunk whose epoch is not the current one.
 */
public final class SPacketVaultInventory {

    public record Entry(VaultStorage.StackKey key, long count) {}

    private static final int MAX_CHUNK_BYTES = 128 * 1024;
    private static final int MAX_ENTRIES_PER_CHUNK = 8192;

    private final int containerId;
    private final int epoch;
    private final boolean reset;
    private final List<Entry> entries; // decoded side; empty on the sending side
    private final int entryCount;
    private final byte[] payload; // sending side; null once decoded

    private SPacketVaultInventory(int containerId, int epoch, boolean reset, List<Entry> entries,
                                  int entryCount, byte[] payload) {
        this.containerId = containerId;
        this.epoch = epoch;
        this.reset = reset;
        this.entries = entries;
        this.entryCount = entryCount;
        this.payload = payload;
    }

    public int containerId() {
        return containerId;
    }

    public int epoch() {
        return epoch;
    }

    public boolean reset() {
        return reset;
    }

    public List<Entry> entries() {
        return entries;
    }

    public static List<SPacketVaultInventory> split(int containerId, int epoch, boolean reset,
                                                    List<Entry> entries) {
        List<SPacketVaultInventory> packets = new ArrayList<>();
        FriendlyByteBuf chunk = new FriendlyByteBuf(Unpooled.buffer(1024));
        FriendlyByteBuf scratch = new FriendlyByteBuf(Unpooled.buffer(256));
        int chunkEntries = 0;
        boolean first = reset;
        try {
            for (Entry entry : entries) {
                scratch.clear();
                writeEntry(scratch, entry);
                int size = scratch.readableBytes();
                if (chunkEntries > 0 &&
                        (chunkEntries >= MAX_ENTRIES_PER_CHUNK || chunk.readableBytes() + size > MAX_CHUNK_BYTES)) {
                    packets.add(finish(containerId, epoch, first, chunkEntries, chunk));
                    first = false;
                    chunkEntries = 0;
                }
                chunk.writeBytes(scratch);
                chunkEntries++;
            }
            if (chunkEntries > 0 || first) packets.add(finish(containerId, epoch, first, chunkEntries, chunk));
        } finally {
            chunk.release();
            scratch.release();
        }
        return packets;
    }

    private static SPacketVaultInventory finish(int containerId, int epoch, boolean reset, int count,
                                                FriendlyByteBuf chunk) {
        byte[] bytes = new byte[chunk.readableBytes()];
        chunk.readBytes(bytes);
        chunk.clear();
        return new SPacketVaultInventory(containerId, epoch, reset, List.of(), count, bytes);
    }

    private static void writeEntry(FriendlyByteBuf buf, Entry entry) {
        buf.writeId(BuiltInRegistries.ITEM, entry.key().item());
        buf.writeVarLong(entry.count());
        CompoundTag tag = entry.key().tag();
        buf.writeBoolean(tag != null);
        if (tag != null) buf.writeNbt(tag);
    }

    public static void encode(SPacketVaultInventory msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.epoch);
        buf.writeBoolean(msg.reset);
        if (msg.payload != null) {
            buf.writeVarInt(msg.entryCount);
            buf.writeBytes(msg.payload);
        } else {
            buf.writeVarInt(msg.entries.size());
            for (Entry entry : msg.entries) writeEntry(buf, entry);
        }
    }

    public static SPacketVaultInventory decode(FriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int epoch = buf.readVarInt();
        boolean reset = buf.readBoolean();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES_PER_CHUNK || size > buf.readableBytes()) {
            throw new IllegalArgumentException("Invalid vault inventory chunk size: " + size);
        }

        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Item item = buf.readById(BuiltInRegistries.ITEM);
            long count = buf.readVarLong();
            CompoundTag tag = buf.readBoolean() ? buf.readNbt() : null;
            if (item == null || item == Items.AIR) continue;
            entries.add(new Entry(VaultStorage.StackKey.ofOwned(item, tag), Math.max(0L, count)));
        }
        return new SPacketVaultInventory(containerId, epoch, reset, List.copyOf(entries), entries.size(), null);
    }

    public static void handle(SPacketVaultInventory msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientVaultPacketHandlers.handleInventory(msg)));
        context.setPacketHandled(true);
    }
}
