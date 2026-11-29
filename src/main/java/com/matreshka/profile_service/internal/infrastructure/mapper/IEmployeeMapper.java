package com.matreshka.profile_service.internal.infrastructure.mapper;

import com.matreshka.profile_service.delivery.http.dto.EmployeeRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.EmployeeResponseDTO;
import com.matreshka.profile_service.internal.infrastructure.persistence.EmployeeEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface IEmployeeMapper {

    @Mapping(target = "userEntity", ignore = true)
    @Mapping(target = "id", ignore = true)
    EmployeeEntity toEntity(EmployeeRequestDTO dto);

    EmployeeResponseDTO toResponseDTO(EmployeeEntity entity);
}

