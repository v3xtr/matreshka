package com.matreshka.profile_service.internal.configs;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ValueDeserializer;

public class JsonNullableDeserializer extends ValueDeserializer<JsonNullable<?>> {

    private final JavaType valueType;

    public JsonNullableDeserializer() {
        this(null);
    }

    private JsonNullableDeserializer(JavaType valueType) {
        this.valueType = valueType;
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctx, BeanProperty property) {
        JavaType type = property != null ? property.getType().containedType(0) : null;
        return new JsonNullableDeserializer(type);
    }

    @Override
    public JsonNullable<?> deserialize(JsonParser p, DeserializationContext ctx) {
        if (valueType == null) {
            return JsonNullable.of(p.getValueAsString());
        }
        return JsonNullable.of(ctx.readValue(p, valueType));
    }

    @Override
    public JsonNullable<?> getNullValue(DeserializationContext ctx) {
        return JsonNullable.of(null);
    }

    @Override
    public Object getAbsentValue(DeserializationContext ctx) {
        return null;
    }
}
