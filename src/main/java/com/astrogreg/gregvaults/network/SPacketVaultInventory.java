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

public record SPacketVaultInventory(int containerId, boolean reset, List<Entry> entries) {

    public record Entry(VaultStorage.StackKey key, long count) {}

    private static final int MAX_CHUNK_BYTES = 128 * 1024;

    public static List<SPacketVaultInventory> split(int containerId, boolean reset, List<Entry> entries) {
        List<SPacketVaultInventory> packets = new ArrayList<>();
        List<Entry> chunk = new ArrayList<>();
        int bytes = 0;
        boolean first = reset;

        for (Entry entry : entries) {
            int size = encodedSize(entry);
            if (!chunk.isEmpty() && bytes + size > MAX_CHUNK_BYTES) {
                packets.add(new SPacketVaultInventory(containerId, first, chunk));
                first = false;
                chunk = new ArrayList<>();
                bytes = 0;
            }
            chunk.add(entry);
            bytes += size;
        }
        if (!chunk.isEmpty() || first) packets.add(new SPacketVaultInventory(containerId, first, chunk));
        return packets;
    }

    private static int encodedSize(Entry entry) {
        if (entry.key().tag() == null) return 12;
        FriendlyByteBuf scratch = new FriendlyByteBuf(Unpooled.buffer(64));
        try {
            writeEntry(scratch, entry);
            return scratch.readableBytes();
        } finally {
            scratch.release();
        }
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
        buf.writeBoolean(msg.reset);
        buf.writeVarInt(msg.entries.size());
        for (Entry entry : msg.entries) writeEntry(buf, entry);
    }

    public static SPacketVaultInventory decode(FriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        boolean reset = buf.readBoolean();
        int size = buf.readVarInt();
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Item item = buf.readById(BuiltInRegistries.ITEM);
            long count = buf.readVarLong();
            CompoundTag tag = buf.readBoolean() ? buf.readNbt() : null;
            if (item == null || item == Items.AIR) continue;
            entries.add(new Entry(VaultStorage.StackKey.of(item, tag), count));
        }
        return new SPacketVaultInventory(containerId, reset, entries);
    }

    public static void handle(SPacketVaultInventory msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientVaultPacketHandlers.handleInventory(msg)));
        context.setPacketHandled(true);
    }
}
