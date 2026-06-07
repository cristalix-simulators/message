package dev.matswuuu.message.serializer.json;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.server.v1_12_R1.PacketDataSerializer;
import org.bukkit.craftbukkit.v1_12_R1.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

public class ItemStackJsonSerializer extends ValueSerializer<ItemStack> {

    @Override
    public void serialize(ItemStack value, JsonGenerator gen, SerializationContext ctxt) throws JacksonException {
        var nmsItem = CraftItemStack.asNMSCopy(value);

        ByteBuf buffer = Unpooled.buffer();
        PacketDataSerializer serializer = new PacketDataSerializer(buffer);
        serializer.a(nmsItem);

        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.getBytes(buffer.readerIndex(), bytes);
        gen.writeBinary(bytes);
    }

}
