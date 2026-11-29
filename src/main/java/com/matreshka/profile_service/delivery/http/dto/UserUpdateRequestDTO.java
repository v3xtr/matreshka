package com.matreshka.profile_service.delivery.http.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matreshka.profile_service.internal.configs.JsonNullable;
import jakarta.validation.constraints.AssertTrue;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserUpdateRequestDTO(
        JsonNullable<String> name,
        JsonNullable<String> address,
        JsonNullable<String> city,
        JsonNullable<String> description,
        JsonNullable<String> type,
        JsonNullable<String> avatarUrl
) {
    @AssertTrue(message = "Имя не может быть пустым")
    public boolean isNameValid() {
        return name == null || (name.get() != null && !name.get().isBlank());
    }

    @AssertTrue(message = "Тип профиля не может быть пустым")
    public boolean isTypeValid() {
        return type == null || type.get() != null;
    }
}