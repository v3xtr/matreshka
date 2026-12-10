package com.matreshka.profile_service.application;

import com.matreshka.profile_service.application.port.IProfileService;
import com.matreshka.profile_service.delivery.broker.dto.UserRegisteredEvent;
import com.matreshka.profile_service.delivery.broker.dto.UserUpdatedEvent;
import com.matreshka.profile_service.delivery.http.dto.*;
import com.matreshka.profile_service.internal.configs.JsonNullable;
import com.matreshka.profile_service.internal.infrastructure.exceptions.BadRequestException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.ForbiddenException;
import com.matreshka.profile_service.internal.infrastructure.exceptions.NotFoundException;
import com.matreshka.profile_service.internal.infrastructure.mapper.IEmployeeMapper;
import com.matreshka.profile_service.internal.infrastructure.mapper.IReviewMapper;
import com.matreshka.profile_service.internal.infrastructure.mapper.IUserMapper;
import com.matreshka.profile_service.internal.infrastructure.persistence.EmployeeEntity;
import com.matreshka.profile_service.internal.infrastructure.persistence.ROLE;
import com.matreshka.profile_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.profile_service.internal.repo.IEmployeeRepo;
import com.matreshka.profile_service.internal.repo.IReviewRepo;
import com.matreshka.profile_service.internal.repo.IUserRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService implements IProfileService {

    private final IUserRepo userRepository;
    private final IEmployeeRepo employeeRepo;
    private final IUserMapper userMapper;
    private final IEmployeeMapper employeeMapper;
    private final IReviewMapper reviewMapper;
    private final IReviewRepo reviewRepo;

    @Override
    public void processUser(UserRegisteredEvent userRegisteredEvent) {
        if (userRepository.existsById(userRegisteredEvent.id())) {
            log.info("User {} already exists, skipping user.created event", userRegisteredEvent.id());
            return;
        }
        UserEntity entity = userMapper.toEntity(userRegisteredEvent);
        userRepository.save(entity);
    }

    @Override
    @Transactional
    public UserUpdatedEvent updateProfile(String userId, UserUpdateRequestDTO dto) {
        log.info("Updating profile of user {}", userId);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));

        if (isSet(dto.name())) user.setName(dto.name().get());
        if (isSet(dto.address())) user.setAddress(dto.address().get());
        if (isSet(dto.city())) user.setCity(dto.city().get());
        if (isSet(dto.description())) user.setDescription(dto.description().get());

        if (isSet(dto.type())) {
            user.setRole(parseRole(dto.type().get()));
        }

        if (isSet(dto.avatarUrl())) user.setAvatarUrl(dto.avatarUrl().get());

        UserEntity savedUser = userRepository.save(user);
        log.info("Profile of user {} updated", userId);

        return userMapper.toEvent(savedUser);
    }

    private boolean isSet(JsonNullable<?> field) {
        return field != null;
    }

    @Override
    public UserResponseDTO getProfile(String targetUserId, String currentUserId) {
        UserEntity user = userRepository.findWithEmployeesById(targetUserId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));

        boolean editable = Objects.equals(targetUserId, currentUserId);

        List<ReviewResponseDTO> reviewDTOs = reviewRepo.findAllByTargetUserId(targetUserId).stream()
                .map(review -> {
                    ReviewResponseDTO dto = reviewMapper.toResponseDTO(review);

                    UserEntity author = userRepository.findById(review.getAuthorId()).orElse(null);
                    String authorName = (author != null) ? author.getName() : "Аноним";
                    String authorAvatar = (author != null) ? author.getAvatarUrl() : null;

                    return new ReviewResponseDTO(
                            dto.id(),
                            dto.targetUserId(),
                            dto.authorId(),
                            authorName,
                            authorAvatar,
                            dto.rating(),
                            dto.comment(),
                            dto.ownerReply(),
                            dto.isReplied(),
                            dto.createdAt(),
                            dto.productId()
                    );
                })
                .toList();

        return userMapper.toResponseDTO(user, reviewDTOs, editable);
    }

    @Override
    public void addEmployee(String userId, EmployeeRequestDTO dto) {
        UserEntity userEntity = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));

        EmployeeEntity employee = employeeMapper.toEntity(dto);

        employee.setUserEntity(userEntity);

        employeeRepo.save(employee);
        log.info("User {} added employee {}", userId, employee.getId());
    }

    @Override
    @Transactional
    public void updateEmployee(String userId, EmployeeUpdateRequestDTO dto) {
        EmployeeEntity existingEmployee = employeeRepo.findById(parseEmployeeId(dto.id()))
                .orElseThrow(() -> new NotFoundException("Сотрудник не найден"));

        if (!existingEmployee.getUserEntity().getId().equals(userId)) {
            throw new ForbiddenException("Доступ запрещён");
        }

        if (isSet(dto.name())) existingEmployee.setName(dto.name().get());
        if (isSet(dto.role())) existingEmployee.setRole(dto.role().get());
        if (isSet(dto.position())) existingEmployee.setPosition(dto.position().get());
        log.info("User {} updated employee {}", userId, existingEmployee.getId());
    }

    private static Long parseEmployeeId(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new BadRequestException("Некорректный идентификатор сотрудника");
        }
    }

    private static ROLE parseRole(String type) {
        try {
            return ROLE.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Некорректный тип профиля");
        }
    }
}
