package com.matreshka.profile_service.internal.configs;

import com.matreshka.profile_service.delivery.http.dto.EmployeeUpdateRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.UserUpdateRequestDTO;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CustomOpenApiTest {

    private final ModelConverters converters = new ModelConverters();

    {
        converters.addConverter(new CustomOpenApi().jsonNullableConverter());
    }

    @Test
    void jsonNullableFieldsAreDocumentedAsTheirInnerType() {
        Map<String, Schema> schemas = converters.readAll(UserUpdateRequestDTO.class);
        Map<String, Schema> properties = schemas.get("UserUpdateRequestDTO").getProperties();

        assertThat(properties.get("name").getType()).isEqualTo("string");
        assertThat(properties.get("avatarUrl").getType()).isEqualTo("string");
    }

    @Test
    void jsonNullableEnumFieldIsDocumentedAsEnum() {
        Map<String, Schema> schemas = converters.readAll(EmployeeUpdateRequestDTO.class);
        Schema role = (Schema) schemas.get("EmployeeUpdateRequestDTO").getProperties().get("role");

        assertThat(role.getEnum()).hasSize(2);
    }
}
