package com.matreshka.profile_service.delivery.http.dto;

import com.matreshka.profile_service.internal.configs.JsonNullable;
import com.matreshka.profile_service.internal.infrastructure.persistence.ROLE;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

public record EmployeeUpdateRequestDTO(
        @NotBlank(message = "Идентификатор сотрудника не может быть пустым") String id,
        JsonNullable<String> name,
        JsonNullable<ROLE> role,
        JsonNullable<String> position
) {
    @AssertTrue(message = "Имя сотрудника не может быть пустым")
    public boolean isNameValid() {
        return name == null || (name.get() != null && !name.get().isBlank());
    }

    @AssertTrue(message = "Роль сотрудника не может быть пустой")
    public boolean isRoleValid() {
        return role == null || role.get() != null;
    }
}
