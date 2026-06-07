package dev.matswuuu.message;

import com.google.gson.*;
import dev.xdark.clientapi.item.ItemStack;
import dev.xdark.clientapi.item.ItemTools;
import gg.cristalix.enginex.Enginex;
import gg.cristalix.enginex.JavaMod;
import io.netty.buffer.Unpooled;
import lombok.experimental.UtilityClass;

import java.io.*;
import java.time.Duration;
import java.util.Base64;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@UtilityClass
public class JsonUtils {

    private static final GsonBuilder BUILDER = new GsonBuilder();
    public static Gson GSON = BUILDER.create();
    public static final Gson PRETTY_GSON =
            new GsonBuilder().setPrettyPrinting().create();

    static {
        customize(gsonBuilder -> {
            gsonBuilder.registerTypeAdapter(ItemStack.class, (JsonDeserializer<ItemStack>) (jsonElement, type, context) -> {
                byte[] bytes = Base64.getDecoder().decode(jsonElement.getAsString());
                return ItemTools.read(Unpooled.copiedBuffer(bytes));
            });
            gsonBuilder.registerTypeAdapter(Duration.class, (JsonDeserializer<Duration>) (jsonElement, type, context) -> {
                String s = jsonElement.getAsString();
                return Duration.parse(s);
            });
        });
    }

    public void customize(Consumer<GsonBuilder> consumer) {
        consumer.accept(BUILDER);
        GSON = BUILDER.create();
    }

}
