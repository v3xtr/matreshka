package com.matreshka.profile_service.application;

import com.matreshka.profile_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.profile_service.delivery.broker.dto.UserUpdatedEvent;
import com.matreshka.profile_service.delivery.http.dto.EmployeeRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.EmployeeUpdateRequestDTO;
import com.matreshka.profile_service.delivery.http.dto.ReviewResponseDTO;
import com.matreshka.profile_service.delivery.http.dto.UserResponseDTO;
import com.matreshka.profile_service.delivery.http.dto.UserUpdateRequestDTO;
import com.matreshka.profile_service.internal.configs.JsonNullable;
import com.matreshka.profile_service.internal.infrastructure.exceptions.BadRequestException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.NotFoundException;
import com.matreshka.profile_service.internal.infrastructure.mapper.IEmployeeMapper;
import com.matreshka.profile_service.internal.infrastructure.mapper.IReviewMapper;
import com.matreshka.profile_service.internal.infrastructure.mapper.IUserMapper;
import com.matreshka.profile_service.internal.infrastructure.persistence.EmployeeEntity;
import com.matreshka.profile_service.internal.infrastructure.persistence.ROLE;
import com.matreshka.profile_service.internal.infrastructure.persistence.ReviewEntity;
import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.profile_service.internal.repo.IEmployeeRepo;
import com.matreshka.profile_service.internal.repo.IReviewRepo;
import com.matreshka.profile_service.internal.repo.IUserRepo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock
    private IUserRepo userRepository;
    @Mock
    private IEmployeeRepo employeeRepo;
    @Mock
    private IUserMapper userMapper;
    @Mock
    private IEmployeeMapper employeeMapper;
    @Mock
    private IReviewMapper reviewMapper;
    @Mock
    private IReviewRepo reviewRepo;

    @InjectMocks
    private ProfileService profileService;

    @Test
    void processUserMapsAndSavesEntity() {
        UserRegisteredEvent event = new UserRegisteredEvent("u1", "Ivan", "i@x.ru", "+7", "a.png", "Moscow");
        UserEntity entity = UserEntity.builder().id("u1").build();
        when(userMapper.toEntity(event)).thenReturn(entity);

        profileService.processUser(event);

        verify(userRepository).save(entity);
    }

    @Test
    void processUserSkipsUserThatAlreadyExists() {
        when(userRepository.existsById("u1")).thenReturn(true);

        profileService.processUser(new UserRegisteredEvent("u1", "Ivan", "i@x.ru", "+7", "a.png", "Moscow"));

        verify(userRepository, never()).save(any());
        verifyNoInteractions(userMapper);
    }

    @Test
    void updateProfileAppliesOnlyPresentFields() {
        UserEntity user = UserEntity.builder().id("u1").name("Old").city("Kazan").address("Street").build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        UserUpdatedEvent event = new UserUpdatedEvent("u1", "new.png", "New", "5.0");
        when(userMapper.toEvent(user)).thenReturn(event);
        UserUpdateRequestDTO dto = new UserUpdateRequestDTO(
                JsonNullable.of("New"), null, null, JsonNullable.of("desc"),
                JsonNullable.of("company"), JsonNullable.of("new.png"));

        UserUpdatedEvent result = profileService.updateProfile("u1", dto);

        assertThat(result).isEqualTo(event);
        assertThat(user.getName()).isEqualTo("New");
        assertThat(user.getDescription()).isEqualTo("desc");
        assertThat(user.getAvatarUrl()).isEqualTo("new.png");
        assertThat(user.getRole()).isEqualTo(ROLE.COMPANY);
        assertThat(user.getCity()).isEqualTo("Kazan");
        assertThat(user.getAddress()).isEqualTo("Street");
    }

    @Test
    void updateProfileClearsExplicitlyNulledFields() {
        UserEntity user = UserEntity.builder().id("u1").name("Old").city("Kazan").address("Street")
                .description("desc").avatarUrl("a.png").build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        UserUpdateRequestDTO dto = new UserUpdateRequestDTO(
                null, JsonNullable.of(null), JsonNullable.of(null), JsonNullable.of(null),
                null, JsonNullable.of(null));

        profileService.updateProfile("u1", dto);

        assertThat(user.getName()).isEqualTo("Old");
        assertThat(user.getAddress()).isNull();
        assertThat(user.getCity()).isNull();
        assertThat(user.getDescription()).isNull();
        assertThat(user.getAvatarUrl()).isNull();
    }

    @Test
    void updateProfileThrowsWhenUserMissing() {
        when(userRepository.findById("u1")).thenReturn(Optional.empty());
        UserUpdateRequestDTO dto = new UserUpdateRequestDTO(null, null, null, null, null, null);

        assertThatThrownBy(() -> profileService.updateProfile("u1", dto)).isInstanceOf(NotFoundException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void getProfileEnrichesReviewsWithAuthorAndMarksEditable() {
        UserEntity target = UserEntity.builder().id("u1").build();
        UserEntity author = UserEntity.builder().id("a1").name("Author").avatarUrl("a.png").build();
        ReviewEntity known = ReviewEntity.builder().authorId("a1").build();
        ReviewEntity anonymous = ReviewEntity.builder().authorId("gone").build();
        UUID productId = UUID.randomUUID();
        when(userRepository.findWithEmployeesById("u1")).thenReturn(Optional.of(target));
        when(reviewRepo.findAllByTargetUserId("u1")).thenReturn(List.of(known, anonymous));
        when(reviewMapper.toResponseDTO(known)).thenReturn(review("r1", "a1", productId));
        when(reviewMapper.toResponseDTO(anonymous)).thenReturn(review("r2", "gone", null));
        when(userRepository.findById("a1")).thenReturn(Optional.of(author));
        when(userRepository.findById("gone")).thenReturn(Optional.empty());
        UserResponseDTO response = new UserResponseDTO("u1", null, null, null, null, null, null, null, null, null, true, 5, null);
        ArgumentCaptor<List<ReviewResponseDTO>> reviews = ArgumentCaptor.captor();
        when(userMapper.toResponseDTO(eq(target), reviews.capture(), eq(true))).thenReturn(response);

        assertThat(profileService.getProfile("u1", "u1")).isEqualTo(response);

        assertThat(reviews.getValue()).extracting(ReviewResponseDTO::authorName, ReviewResponseDTO::authorAvatarUrl)
                .containsExactly(
                        tuple("Author", "a.png"),
                        tuple("Аноним", null));
        assertThat(reviews.getValue().getFirst().productId()).isEqualTo(productId);
    }

    @Test
    void getProfileIsNotEditableForOtherUser() {
        UserEntity target = UserEntity.builder().id("u1").build();
        when(userRepository.findWithEmployeesById("u1")).thenReturn(Optional.of(target));
        when(reviewRepo.findAllByTargetUserId("u1")).thenReturn(List.of());

        profileService.getProfile("u1", "u2");

        verify(userMapper).toResponseDTO(eq(target), anyList(), eq(false));
    }

    @Test
    void getProfileThrowsWhenUserMissing() {
        when(userRepository.findWithEmployeesById("u1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.getProfile("u1", null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void addEmployeeLinksUserAndSaves() {
        UserEntity user = UserEntity.builder().id("u1").build();
        EmployeeRequestDTO dto = new EmployeeRequestDTO("Petr", ROLE.PRIVATE_PERSON, "manager");
        EmployeeEntity employee = new EmployeeEntity();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(employeeMapper.toEntity(dto)).thenReturn(employee);

        profileService.addEmployee("u1", dto);

        assertThat(employee.getUserEntity()).isSameAs(user);
        verify(employeeRepo).save(employee);
    }

    @Test
    void addEmployeeThrowsWhenUserMissing() {
        when(userRepository.findById("u1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.addEmployee("u1", new EmployeeRequestDTO("P", null, null)))
                .isInstanceOf(NotFoundException.class);
        verify(employeeRepo, never()).save(any());
    }

    @Test
    void updateEmployeeAppliesChangesForOwner() {
        EmployeeEntity employee = employeeOwnedBy("u1");
        EmployeeUpdateRequestDTO dto = new EmployeeUpdateRequestDTO("7",
                JsonNullable.of("Petr"), JsonNullable.of(ROLE.COMPANY), JsonNullable.of("lead"));
        when(employeeRepo.findById(7L)).thenReturn(Optional.of(employee));

        profileService.updateEmployee("u1", dto);

        assertThat(employee.getName()).isEqualTo("Petr");
        assertThat(employee.getRole()).isEqualTo(ROLE.COMPANY);
        assertThat(employee.getPosition()).isEqualTo("lead");
    }

    @Test
    void updateEmployeeKeepsAbsentAndClearsNulledFields() {
        EmployeeEntity employee = employeeOwnedBy("u1");
        employee.setName("Petr");
        employee.setRole(ROLE.COMPANY);
        employee.setPosition("lead");
        when(employeeRepo.findById(7L)).thenReturn(Optional.of(employee));

        profileService.updateEmployee("u1", new EmployeeUpdateRequestDTO("7", null, null, JsonNullable.of(null)));

        assertThat(employee.getName()).isEqualTo("Petr");
        assertThat(employee.getRole()).isEqualTo(ROLE.COMPANY);
        assertThat(employee.getPosition()).isNull();
    }

    @Test
    void updateEmployeeRejectsForeignEmployee() {
        EmployeeEntity employee = employeeOwnedBy("other");
        when(employeeRepo.findById(7L)).thenReturn(Optional.of(employee));
        EmployeeUpdateRequestDTO dto = new EmployeeUpdateRequestDTO("7", JsonNullable.of("Petr"), null, null);

        assertThatThrownBy(() -> profileService.updateEmployee("u1", dto)).isInstanceOf(ForbiddenException.class);
        assertThat(employee.getName()).isNull();
    }

    @Test
    void updateEmployeeThrowsWhenMissing() {
        when(employeeRepo.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.updateEmployee("u1", new EmployeeUpdateRequestDTO("7", null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    private static EmployeeEntity employeeOwnedBy(String userId) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setUserEntity(UserEntity.builder().id(userId).build());
        return employee;
    }

    private static ReviewResponseDTO review(String id, String authorId, UUID productId) {
        return new ReviewResponseDTO(id, authorId, "u1", null, null, 5, "ok", null, false, null, productId);
    }

    @Test
    void updateProfileRejectsUnknownProfileType() {
        UserEntity user = UserEntity.builder().id("u1").build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        UserUpdateRequestDTO dto = new UserUpdateRequestDTO(
                null, null, null, null, JsonNullable.of("admin"), null);

        assertThatThrownBy(() -> profileService.updateProfile("u1", dto))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Некорректный тип профиля");
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateEmployeeWithMalformedIdIsBadRequest() {
        EmployeeUpdateRequestDTO dto = new EmployeeUpdateRequestDTO("abc", null, null, null);

        assertThatThrownBy(() -> profileService.updateEmployee("u1", dto))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Некорректный идентификатор сотрудника");
        verifyNoInteractions(employeeRepo);
    }

    @Test
    void missingUserIsReportedInRussian() {
        when(userRepository.findById("u1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.addEmployee("u1", new EmployeeRequestDTO("Petr", ROLE.COMPANY, "lead")))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Пользователь не найден");
    }
}
