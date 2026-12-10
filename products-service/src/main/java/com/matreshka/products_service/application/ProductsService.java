package com.matreshka.products_service.application;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.transport.TransportException;
import com.matreshka.products_service.application.port.IProductsService;
import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.dto.AdvertVideoReleasedEvent;
import com.matreshka.products_service.delivery.http.dto.*;
import com.matreshka.products_service.internal.domain.AdvertDocument;
import com.matreshka.products_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IAdvertEntityMapper;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IUserMapper;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import com.matreshka.products_service.internal.repo.IAdvertSearchRepo;
import com.matreshka.products_service.internal.repo.IMediaRepo;
import com.matreshka.products_service.internal.repo.IUserRepo;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;


@Service
@RequiredArgsConstructor
@Slf4j
public class ProductsService implements IProductsService {

    private static final int DEFAULT_SEARCH_PAGE_SIZE = 10;
    private static final int MAX_SEARCH_PAGE_SIZE = 100;

    private final IAdvertRepo advertRepo;
    private final IUserRepo userRepo;
    private final IUserMapper userMapper;
    private final IAdvertEntityMapper advertEntityMapper;
    private final ElasticsearchClient elasticsearchClient;
    private final IAdvertSearchRepo advertSearchRepo;
    private final IMediaRepo mediaRepo;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void create(String userId, AdvertCreateRequestDTO advertRequestDTO) {
        AdvertEntity advert = advertEntityMapper.toEntity(advertRequestDTO);
        advert.setUserId(userId);

        if (advert.getPictures() != null) {
            advert.getPictures().forEach(picture -> picture.setAdvert(advert));
        }
        if (advert.getServices() != null) {
            advert.getServices().forEach(service -> service.setAdvert(advert));
        }
        if (advert.getWorkSchedule() != null) {
            advert.getWorkSchedule().forEach(schedule -> schedule.setAdvert(advert));
        }

        AdvertEntity savedAdvert = advertRepo.save(advert);
        if (StringUtils.hasText(advertRequestDTO.videoId())) {
            attachVideo(savedAdvert, advertRequestDTO.videoId(), userId);
        }

        advertSearchRepo.save(advertEntityMapper.toDocument(savedAdvert));
        savedAdvert.setIsInElastic(true);
        log.info("Advert {} created by user {}", savedAdvert.getId(), userId);

        eventPublisher.publishEvent(new AdvertNotificationEvent(
                UUID.randomUUID().toString(),
                savedAdvert.getUserId(),
                "Ваше объявление \"" + savedAdvert.getTitle() + "\" опубликовано",
                LocalDateTime.now()
        ));
    }

    @Override
    public Optional<AdvertGetAdvertResponseDTO> getOne(UUID id) {
        return advertRepo.findByIdAndIsArchivedFalse(id)
                .map(advertEntityMapper::toResponseDTO);
    }

    @Override
    @Transactional
    public AdvertUpdateRequestDTO update(AdvertUpdateRequestDTO advertRequestDTO, String userId) {

        AdvertEntity existing = advertRepo.findById(UUID.fromString(advertRequestDTO.id()))
                .orElseThrow(() -> new NotFoundException("Объявление не найдено"));

        if (!existing.getUserId().equals(userId)) {
            throw new ForbiddenException("Нет прав на это действие");
        }

        advertEntityMapper.toEntity(advertRequestDTO, existing);
        replaceChildren(existing.getPictures(), existing::setPictures, advertEntityMapper.mapPictures(advertRequestDTO.pictures()));
        replaceChildren(existing.getServices(), existing::setServices, advertEntityMapper.mapServices(advertRequestDTO.services()));
        replaceChildren(existing.getWorkSchedule(), existing::setWorkSchedule,
                advertEntityMapper.mapWorkSchedule(advertRequestDTO.workSchedule()));
        if (StringUtils.hasText(advertRequestDTO.videoId())) {
            attachVideo(existing, advertRequestDTO.videoId(), userId);
        }

        if (existing.getPictures() != null) {
            existing.getPictures().forEach(picture -> picture.setAdvert(existing));
        }
        if (existing.getServices() != null) {
            existing.getServices().forEach(service -> service.setAdvert(existing));
        }
        if (existing.getWorkSchedule() != null) {
            existing.getWorkSchedule().forEach(schedule -> schedule.setAdvert(existing));
        }

        AdvertDocument advertDocument = advertEntityMapper.toDocument(existing);
        advertRepo.save(existing);
        advertSearchRepo.save(advertDocument);
        existing.setIsInElastic(true);

        log.info("Advert {} updated by user {}", existing.getId(), userId);
        return advertEntityMapper.toUpdateRequestDTO(existing);
    }

    @Override
    public List<AdvertSearchResponseDTO> search(@NonNull AdvertSearchRequestDTO dto) throws IOException {
        List<Query> filters = Stream.of(
                        term("category", dto.category()),
                        term("subCategory", dto.subCategory()),
                        term("employment", dto.employment()),
                        term("workFormat", dto.workFormat()),
                        term("userId", dto.userId()),
                        term("hasParking", dto.hasParking()),
                        term("hasElevator", dto.hasElevator()),
                        term("hasBalcony", dto.hasBalcony()),
                        term("propertyType", dto.propertyType()),
                        term("vehicleKpp", dto.vehicleKpp()),
                        range("yearOfManufacture", dto.yearOfManufactureFrom(), dto.yearOfManufactureTo()),
                        range("engineCapacity", dto.engineCapacityFrom(), dto.engineCapacityTo()),
                        range("horsePower", dto.horsePowerFrom(), dto.horsePowerTo()),
                        range("totalArea", dto.totalAreaFrom(), dto.totalAreaTo())
                )
                .filter(Objects::nonNull)
                .toList();

        int page = dto.page() != null && dto.page() > 0 ? dto.page() : 0;
        int size = dto.take() != null && dto.take() > 0 ? Math.min(dto.take(), MAX_SEARCH_PAGE_SIZE) : DEFAULT_SEARCH_PAGE_SIZE;
        int from = page * size;

        try {
            SearchResponse<AdvertDocument> response = elasticsearchClient.search(s -> s
                            .index("adverts")
                            .from(from)
                            .size(size)
                            .sort(sort -> sort.field(f -> f.field("createdAt").order(SortOrder.Desc)))
                            .query(q -> q.bool(b -> {
                                if (dto.query() != null) {
                                    b.must(m -> m.multiMatch(mm -> mm
                                            .query(dto.query())
                                            .fields("title", "description")
                                            .fuzziness("AUTO")
                                    ));
                                }
                                b.mustNot(mn -> mn.term(t -> t.field("isArchived").value(true)));
                                return b.filter(filters);
                            })),
                    AdvertDocument.class
            );

            return response.hits().hits().stream()
                    .map(Hit::source)
                    .map(advertEntityMapper::toSearchResponseDTO)
                    .toList();

        } catch (TransportException e) {
            log.error("Elasticsearch failed to decode/execute search response", e);
            throw new IOException("Ошибка выполнения поиска", e);
        } catch (IOException e) {
            log.error("Elasticsearch IO error during search", e);
            throw new IOException("Неверные данные", e);
        }
    }

    @Override
    @Transactional
    public void addFavorite(String userId, UUID advertId) {
        UserEntity user = userRepo.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));

        AdvertEntity advert = advertRepo.findById(advertId)
                .orElseThrow(() -> new EntityNotFoundException("Advert not found with id: " + advertId));

        if (!user.getFavoriteAdverts().contains(advert)) {
            user.getFavoriteAdverts().add(advert);
            userRepo.save(user);
            log.info("User {} added advert {} to favorites", userId, advertId);
        }
    }

    @Override
    @Transactional
    public List<AdvertGetAdvertResponseDTO> getUserAdverts(String userId) {
        List<AdvertEntity> advertEntities = advertRepo.findAdvertsByUserIdAndIsArchivedFalse(userId);
        return advertEntities.stream().map(advertEntityMapper::toResponseDTO).toList();
    }

    @Override
    @Transactional
    public void removeFavorite(String userId, UUID advertId) {
        UserEntity user = userRepo.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));

        AdvertEntity advert = advertRepo.findById(advertId)
                .orElseThrow(() -> new EntityNotFoundException("Advert not found with id: " + advertId));

        if (user.getFavoriteAdverts().contains(advert)) {
            user.getFavoriteAdverts().remove(advert);
            userRepo.save(user);
            log.info("User {} removed advert {} from favorites", userId, advertId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<FavoriteAdvertResponseDTO> getFavorites(String userId) {
        UserEntity user = userRepo.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));

        return user.getFavoriteAdverts().stream()
                .filter(advert -> !Boolean.TRUE.equals(advert.getIsArchived()))
                .map(userMapper::toFavoriteAdvertResponseDTO)
                .toList();
    }

    @Override
    @Transactional
    public void delete(UUID id, String userId) {
        AdvertEntity advert = advertRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("Объявление не найдено"));

        if (!advert.getUserId().equals(userId)) {
            throw new ForbiddenException("Нет прав на это действие");
        }

        MediaEntity video = advert.getVideo();
        String videoId = video != null ? video.getId() : null;
        if (video != null) {
            // The media row is owned by media-service and outlives the advert; unlink it before deleting.
            video.setAdvert(null);
            advert.setVideo(null);
        }

        advertRepo.delete(advert);
        advertRepo.flush();

        try {
            elasticsearchClient.delete(d -> d
                    .index("adverts")
                    .id(id.toString())
            );
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось удалить объявление из поиска", e);
        }

        log.info("Advert {} deleted by user {}", id, userId);
        if (videoId != null) {
            eventPublisher.publishEvent(new AdvertVideoReleasedEvent(UUID.fromString(videoId)));
        }
    }

    @Override
    @Transactional
    public void updateVideoId(UpdateVideoInAdvertRequestDTO updateVideoInAdvertRequestDTO, String userId) {
        AdvertEntity advertEntity = advertRepo.findById(updateVideoInAdvertRequestDTO.id())
                .orElseThrow(() -> new NotFoundException("Объявление не найдено"));

        if (!advertEntity.getUserId().equals(userId)) {
            throw new ForbiddenException("Нет доступа к редактированию объявления");
        }

        attachVideo(advertEntity, updateVideoInAdvertRequestDTO.videoId(), userId);
    }

    /** Replaces a child collection's contents in place; a collection that was not sent is kept. */
    private static <T> void replaceChildren(List<T> current, Consumer<List<T>> setter, List<T> replacement) {
        if (replacement == null) {
            return;
        }
        if (current == null) {
            setter.accept(new ArrayList<>(replacement));
            return;
        }
        current.clear();
        current.addAll(replacement);
    }

    /**
     * Links one of the user's own videos to the advert. The video must exist and belong to the same user;
     * a previously linked video is unlinked (media-service still owns it).
     */
    private void attachVideo(AdvertEntity advert, String videoId, String userId) {
        MediaEntity media = mediaRepo.findById(videoId)
                .orElseThrow(() -> new NotFoundException("Видео не найдено"));

        if (!userId.equals(media.getUserId())) {
            throw new ForbiddenException("Нет доступа к редактированию видео");
        }

        MediaEntity current = advert.getVideo();
        if (current != null && !current.getId().equals(media.getId())) {
            current.setAdvert(null);
        }

        media.setAdvert(advert);
        advert.setVideo(media);
        log.info("Video {} linked to advert {}", media.getId(), advert.getId());
    }

    private Query term(String field, Object value) {
        if (value == null) {
            return null;
        }
        String strValue = value instanceof Enum<?> e ? e.name() : String.valueOf(value);
        return Query.of(q -> q.term(t -> t.field(field).value(strValue)));
    }

    private Query range(String field, Number from, Number to) {
        if (from == null && to == null) {
            return null;
        }
        return Query.of(q -> q.range(r -> r.number(n -> {
            n.field(field);
            if (from != null) {
                n.gte(from.doubleValue());
            }
            if (to != null) {
                n.lte(to.doubleValue());
            }
            return n;
        })));
    }
}