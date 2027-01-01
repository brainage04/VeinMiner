package io.github.brainage04.vein_miner.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

/**
 * Fails a load instead of dropping keys that no field takes, since the next save would lose them.
 */
public final class UnknownKeyRejector implements TypeAdapterFactory {
    private static final String OWN_PACKAGES = "io.github.brainage04.";

    @Override
    public <T> TypeAdapter<T> create(final Gson gson, final TypeToken<T> type) {
        final Class<? super T> rawType = type.getRawType();
        // isEnum() is false for a constant with its own body.
        if (Enum.class.isAssignableFrom(rawType) || !rawType.getName().startsWith(OWN_PACKAGES)) {
            return null;
        }
        final TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
        final Set<String> keys =
                Set.copyOf(
                        delegate.toJsonTree(delegate.fromJsonTree(new JsonObject()))
                                .getAsJsonObject()
                                .keySet());
        return new TypeAdapter<>() {
            @Override
            public void write(final JsonWriter writer, final T value) throws IOException {
                delegate.write(writer, value);
            }

            @Override
            public T read(final JsonReader reader) {
                final JsonElement element = JsonParser.parseReader(reader);
                if (element instanceof JsonObject object) {
                    final Set<String> unknown = new TreeSet<>(object.keySet());
                    unknown.removeAll(keys);
                    if (!unknown.isEmpty()) {
                        throw new JsonParseException("Unknown keys: " + String.join(", ", unknown));
                    }
                }
                return delegate.fromJsonTree(element);
            }
        };
    }
}
