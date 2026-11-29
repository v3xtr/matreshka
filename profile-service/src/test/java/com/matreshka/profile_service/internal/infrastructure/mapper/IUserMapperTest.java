package com.matreshka.profile_service.internal.infrastructure.mapper;

import com.matreshka.profile_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.profile_service.delivery.broker.dto.UserUpdatedEvent;
import com.matreshka.profile_service.delivery.http.dto.ReviewResponseDTO;
import com.matreshka.profile_service.delivery.http.dto.UserResponseDTO;
import com.matreshka.profile_service.internal.infrastructure.persistence.EmployeeEntity;
import com.matreshka.profile_service.internal.infrastructure.persistence.ROLE;
import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IUserMapperTest {

    private final IUserMapper mapper = mapper();

    @Test
    void toEntityMapsRegisteredEventIncludingAvatarAndCity() {
        UserEntity entity = mapper.toEntity(new UserRegisteredEvent("u1", "Ivan", "i@x.ru", "+7", "a.png", "Moscow"));

        assertThat(entity.getId()).isEqualTo("u1");
        assertThat(entity.getName()).isEqualTo("Ivan");
        assertThat(entity.getEmail()).isEqualTo("i@x.ru");
        assertThat(entity.getPhone()).isEqualTo("+7");
        assertThat(entity.getAvatarUrl()).isEqualTo("a.png");
        assertThat(entity.getCity()).isEqualTo("Moscow");
        assertThat(entity.getRating()).isEqualTo(5.0);
        assertThat(entity.getRatingsCount()).isZero();
        assertThat(entity.getRole()).isNull();
    }

    @Test
    void toEventMapsIdAvatarAndRating() {
        UserEntity user = UserEntity.builder().id("u1").name("Ivan").avatarUrl("a.png").rating(4.2).build();

        assertThat(mapper.toEvent(user)).isEqualTo(new UserUpdatedEvent("u1", "a.png", "Ivan", "4.2"));
    }

    @Test
    void toEventDefaultsMissingRating() {
        UserEntity user = UserEntity.builder().id("u1").rating(null).build();

        assertThat(mapper.toEvent(user).rating()).isEqualTo("5.0");
    }

    @Test
    void toResponseDtoCombinesReviewsEditableAndEmployees() {
        EmployeeEntity employee = new EmployeeEntity(3L, "Petr", null, "lead", ROLE.COMPANY);
        UserEntity user = UserEntity.builder().id("u1").name("Ivan").city("Moscow").avatarUrl("a.png")
                .role(ROLE.COMPANY).rating(4.0).employeeEntities(List.of(employee)).build();
        List<ReviewResponseDTO> reviews = List.of(
                new ReviewResponseDTO("r1", "a1", "u1", "A", null, 4, "ok", null, false, null, null));

        UserResponseDTO dto = mapper.toResponseDTO(user, reviews, true);

        assertThat(dto.id()).isEqualTo("u1");
        assertThat(dto.city()).isEqualTo("Moscow");
        assertThat(dto.avatarUrl()).isEqualTo("a.png");
        assertThat(dto.role()).isEqualTo(ROLE.COMPANY);
        assertThat(dto.rating()).isEqualTo(4);
        assertThat(dto.editable()).isTrue();
        assertThat(dto.reviews()).isEqualTo(reviews);
        assertThat(dto.employees()).singleElement()
                .satisfies(e -> {
                    assertThat(e.id()).isEqualTo("3");
                    assertThat(e.name()).isEqualTo("Petr");
                    assertThat(e.position()).isEqualTo("lead");
                });
    }

    private static IUserMapper mapper() {
        IUserMapper mapper = Mappers.getMapper(IUserMapper.class);
        ReflectionTestUtils.setField(mapper, "iEmployeeMapper", Mappers.getMapper(IEmployeeMapper.class));
        return mapper;
    }
}
