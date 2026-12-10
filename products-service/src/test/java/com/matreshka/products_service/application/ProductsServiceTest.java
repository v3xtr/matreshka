package com.matreshka.products_service.application;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.DeleteRequest;
import co.elastic.clients.elasticsearch.core.DeleteResponse;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.util.ObjectBuilder;
import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.dto.AdvertVideoReleasedEvent;
import com.matreshka.products_service.delivery.http.dto.AdvertCreateRequestDTO;
import com.matreshka.products_service.delivery.http.dto.AdvertGetAdvertResponseDTO;
import com.matreshka.products_service.delivery.http.dto.AdvertSearchRequestDTO;
import com.matreshka.products_service.delivery.http.dto.AdvertUpdateRequestDTO;
import com.matreshka.products_service.delivery.http.dto.FavoriteAdvertResponseDTO;
import com.matreshka.products_service.delivery.http.dto.UpdateVideoInAdvertRequestDTO;
import com.matreshka.products_service.internal.domain.AdvertDocument;
import com.matreshka.products_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.PictureEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.UserEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IAdvertEntityMapper;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IUserMapper;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import com.matreshka.products_service.internal.repo.IAdvertSearchRepo;
import com.matreshka.products_service.internal.repo.IMediaRepo;
import com.matreshka.products_service.internal.repo.IUserRepo;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductsServiceTest {

    @Mock IAdvertRepo advertRepo;
    @Mock IUserRepo userRepo;
    @Mock IUserMapper userMapper;
    @Mock IAdvertEntityMapper advertEntityMapper;
    @Mock ElasticsearchClient elasticsearchClient;
    @Mock IAdvertSearchRepo advertSearchRepo;
    @Mock IMediaRepo mediaRepo;
    @Mock ApplicationEventPublisher eventPublisher;
    @InjectMocks ProductsService service;

    private final UUID id = UUID.randomUUID();

    private AdvertEntity advert(String owner) {
        AdvertEntity advert = new AdvertEntity();
        advert.setId(id);
        advert.setUserId(owner);
        advert.setTitle("Bike");
        return advert;
    }

    @SuppressWarnings("unchecked")
    private Function<DeleteRequest.Builder, ObjectBuilder<DeleteRequest>> anyDelete() {
        return any(Function.class);
    }

    @Test
    void createLinksChildrenIndexesAndNotifiesOwner() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        AdvertEntity entity = advert(null);
        PictureEntity picture = new PictureEntity();
        entity.setPictures(new ArrayList<>(List.of(picture)));
        AdvertDocument document = new AdvertDocument();
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenReturn(entity);
        when(advertEntityMapper.toDocument(entity)).thenReturn(document);

        service.create("user-1", dto);

        assertThat(entity.getUserId()).isEqualTo("user-1");
        assertThat(picture.getAdvert()).isSameAs(entity);
        assertThat(entity.getIsInElastic()).isTrue();
        verify(advertSearchRepo).save(document);
        ArgumentCaptor<AdvertNotificationEvent> event = ArgumentCaptor.forClass(AdvertNotificationEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().receiverId()).isEqualTo("user-1");
        assertThat(event.getValue().message()).isEqualTo("Ваше объявление \"Bike\" опубликовано");
    }

    @Test
    void getOneIgnoresArchivedAdverts() {
        when(advertRepo.findByIdAndIsArchivedFalse(id)).thenReturn(Optional.empty());

        assertThat(service.getOne(id)).isEmpty();
        verify(advertRepo, never()).findById(any());
    }

    @Test
    void getOneMapsActiveAdvert() {
        AdvertEntity existing = advert("owner");
        AdvertGetAdvertResponseDTO dto = mock(AdvertGetAdvertResponseDTO.class);
        when(advertRepo.findByIdAndIsArchivedFalse(id)).thenReturn(Optional.of(existing));
        when(advertEntityMapper.toResponseDTO(existing)).thenReturn(dto);

        assertThat(service.getOne(id)).contains(dto);
    }

    @Test
    void getUserAdvertsQueriesOnlyActiveAdverts() {
        AdvertEntity existing = advert("user-1");
        AdvertGetAdvertResponseDTO dto = mock(AdvertGetAdvertResponseDTO.class);
        when(advertRepo.findAdvertsByUserIdAndIsArchivedFalse("user-1")).thenReturn(List.of(existing));
        when(advertEntityMapper.toResponseDTO(existing)).thenReturn(dto);

        assertThat(service.getUserAdverts("user-1")).containsExactly(dto);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchExcludesArchivedAdverts() throws IOException {
        AdvertSearchRequestDTO dto = mock(AdvertSearchRequestDTO.class);
        when(dto.take()).thenReturn(10);
        when(elasticsearchClient.search(any(Function.class), eq(AdvertDocument.class)))
                .thenReturn(SearchResponse.of(r -> r
                        .took(1)
                        .timedOut(false)
                        .shards(sh -> sh.total(1).successful(1).failed(0))
                        .hits(h -> h.hits(List.of()))));

        service.search(dto);

        ArgumentCaptor<Function<SearchRequest.Builder, ObjectBuilder<SearchRequest>>> fn = ArgumentCaptor.forClass(Function.class);
        verify(elasticsearchClient).search(fn.capture(), eq(AdvertDocument.class));
        SearchRequest request = fn.getValue().apply(new SearchRequest.Builder()).build();
        assertThat(request.query().bool().mustNot())
                .anySatisfy(q -> {
                    assertThat(q.term().field()).isEqualTo("isArchived");
                    assertThat(q.term().value().booleanValue()).isTrue();
                });
    }

    @Test
    void createPropagatesPersistenceFailure() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        AdvertEntity entity = advert(null);
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.create("user-1", dto)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(advertSearchRepo, eventPublisher);
    }

    @Test
    void updateByOwnerSavesAndReindexes() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        AdvertEntity existing = advert("user-1");
        AdvertDocument document = new AdvertDocument();
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(advertEntityMapper.toDocument(existing)).thenReturn(document);
        when(advertEntityMapper.toUpdateRequestDTO(existing)).thenReturn(dto);

        assertThat(service.update(dto, "user-1")).isSameAs(dto);

        verify(advertEntityMapper).toEntity(dto, existing);
        verify(advertRepo).save(existing);
        verify(advertSearchRepo).save(document);
    }

    @Test
    void updateByStrangerIsForbidden() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("owner")));

        assertThatThrownBy(() -> service.update(dto, "intruder")).isInstanceOf(ForbiddenException.class);
        verify(advertRepo, never()).save(any());
        verifyNoInteractions(advertSearchRepo);
    }

    @Test
    void updateMissingAdvertThrowsNotFound() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        when(advertRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(dto, "user-1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void deleteByOwnerRemovesFromPostgresAndElastic() throws IOException {
        AdvertEntity existing = advert("user-1");
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(elasticsearchClient.delete(anyDelete())).thenReturn(mock(DeleteResponse.class));

        service.delete(id, "user-1");

        var order = inOrder(advertRepo, elasticsearchClient);
        order.verify(advertRepo).delete(existing);
        order.verify(advertRepo).flush();
        order.verify(elasticsearchClient).delete(anyDelete());
    }

    @Test
    void deleteByStrangerIsForbiddenAndTouchesNothing() {
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("owner")));

        assertThatThrownBy(() -> service.delete(id, "intruder")).isInstanceOf(ForbiddenException.class);
        verify(advertRepo, never()).delete(any());
        verifyNoInteractions(elasticsearchClient);
    }

    @Test
    void deleteMissingAdvertThrowsNotFound() {
        when(advertRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(id, "user-1")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(elasticsearchClient);
    }

    @Test
    void deleteFailsWithUncheckedExceptionWhenElasticFailsSoTransactionRollsBack() throws IOException {
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("user-1")));
        when(elasticsearchClient.delete(anyDelete())).thenThrow(new IOException("es down"));

        assertThatThrownBy(() -> service.delete(id, "user-1"))
                .isInstanceOf(UncheckedIOException.class)
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void updateVideoIdMissingAdvertPropagatesNotFound() {
        UpdateVideoInAdvertRequestDTO dto = mock(UpdateVideoInAdvertRequestDTO.class);
        when(dto.id()).thenReturn(id);
        when(advertRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateVideoId(dto, "user-1")).isExactlyInstanceOf(NotFoundException.class);
    }

    @Test
    void updateVideoIdByStrangerPropagatesForbidden() {
        UpdateVideoInAdvertRequestDTO dto = mock(UpdateVideoInAdvertRequestDTO.class);
        when(dto.id()).thenReturn(id);
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("owner")));

        assertThatThrownBy(() -> service.updateVideoId(dto, "intruder")).isExactlyInstanceOf(ForbiddenException.class);
        verifyNoInteractions(mediaRepo);
    }

    @Test
    void updateVideoIdLinksBothSidesOfTheRelation() {
        AdvertEntity existing = advert("owner");
        MediaEntity media = MediaEntity.builder().id("m1").userId("owner").build();
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(media));

        service.updateVideoId(new UpdateVideoInAdvertRequestDTO(id, "m1"), "owner");

        assertThat(media.getAdvert()).isSameAs(existing);
        assertThat(existing.getVideo()).isSameAs(media);
    }

    @Test
    void addFavoriteAddsOnlyOnce() {
        AdvertEntity existing = advert("owner");
        UserEntity user = UserEntity.builder().id("user-1").build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));

        service.addFavorite("user-1", id);
        service.addFavorite("user-1", id);

        assertThat(user.getFavoriteAdverts()).containsExactly(existing);
        verify(userRepo, times(1)).save(user);
    }

    @Test
    void addFavoriteForUnknownUserThrows() {
        when(userRepo.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addFavorite("ghost", id)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void removeFavoriteRemovesPresentAdvert() {
        AdvertEntity existing = advert("owner");
        UserEntity user = UserEntity.builder().id("user-1").favoriteAdverts(new ArrayList<>(List.of(existing))).build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));

        service.removeFavorite("user-1", id);

        assertThat(user.getFavoriteAdverts()).isEmpty();
        verify(userRepo).save(user);
    }

    @Test
    void removeFavoriteOfAbsentAdvertDoesNotSave() {
        UserEntity user = UserEntity.builder().id("user-1").build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("owner")));

        service.removeFavorite("user-1", id);

        verify(userRepo, never()).save(any());
    }

    @Test
    void getFavoritesSkipsArchivedAdverts() {
        AdvertEntity active = advert("owner");
        AdvertEntity archived = advert("owner");
        archived.setIsArchived(true);
        FavoriteAdvertResponseDTO dto = mock(FavoriteAdvertResponseDTO.class);
        UserEntity user = UserEntity.builder().id("user-1").favoriteAdverts(List.of(active, archived)).build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(userMapper.toFavoriteAdvertResponseDTO(active)).thenReturn(dto);

        assertThat(service.getFavorites("user-1")).containsExactly(dto);
        verify(userMapper, never()).toFavoriteAdvertResponseDTO(archived);
    }

    @Test
    void getFavoritesMapsUserFavorites() {
        AdvertEntity existing = advert("owner");
        FavoriteAdvertResponseDTO dto = mock(FavoriteAdvertResponseDTO.class);
        UserEntity user = UserEntity.builder().id("user-1").favoriteAdverts(List.of(existing)).build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(userMapper.toFavoriteAdvertResponseDTO(existing)).thenReturn(dto);

        assertThat(service.getFavorites("user-1")).containsExactly(dto);
    }

    @Test
    void createWithOwnVideoLinksIt() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        when(dto.videoId()).thenReturn("m1");
        AdvertEntity entity = advert(null);
        MediaEntity media = MediaEntity.builder().id("m1").userId("user-1").build();
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenReturn(entity);
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(media));

        service.create("user-1", dto);

        assertThat(entity.getVideo()).isSameAs(media);
        assertThat(media.getAdvert()).isSameAs(entity);
    }

    @Test
    void createWithSomeoneElsesVideoIsForbidden() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        when(dto.videoId()).thenReturn("m1");
        AdvertEntity entity = advert(null);
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenReturn(entity);
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(MediaEntity.builder().id("m1").userId("victim").build()));

        assertThatThrownBy(() -> service.create("user-1", dto)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(advertSearchRepo, eventPublisher);
    }

    @Test
    void updateWithSomeoneElsesVideoIsForbiddenAndNothingIsSaved() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        when(dto.videoId()).thenReturn("m2");
        when(advertRepo.findById(id)).thenReturn(Optional.of(advert("user-1")));
        MediaEntity victimsVideo = MediaEntity.builder().id("m2").userId("victim").build();
        when(mediaRepo.findById("m2")).thenReturn(Optional.of(victimsVideo));

        assertThatThrownBy(() -> service.update(dto, "user-1")).isInstanceOf(ForbiddenException.class);
        assertThat(victimsVideo.getAdvert()).isNull();
        verify(advertRepo, never()).save(any());
    }

    @Test
    void updateWithoutVideoIdKeepsTheLinkedVideo() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        AdvertEntity existing = advert("user-1");
        MediaEntity video = MediaEntity.builder().id("m1").userId("user-1").advert(existing).build();
        existing.setVideo(video);
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));

        service.update(dto, "user-1");

        assertThat(existing.getVideo()).isSameAs(video);
        verifyNoInteractions(mediaRepo);
    }

    @Test
    void linkingAnotherVideoUnlinksThePreviousOne() {
        AdvertEntity existing = advert("owner");
        MediaEntity previous = MediaEntity.builder().id("m0").userId("owner").advert(existing).build();
        existing.setVideo(previous);
        MediaEntity next = MediaEntity.builder().id("m1").userId("owner").build();
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(mediaRepo.findById("m1")).thenReturn(Optional.of(next));

        service.updateVideoId(new UpdateVideoInAdvertRequestDTO(id, "m1"), "owner");

        assertThat(previous.getAdvert()).isNull();
        assertThat(existing.getVideo()).isSameAs(next);
    }

    @Test
    void deletingAnAdvertWithVideoReleasesTheVideo() throws IOException {
        AdvertEntity existing = advert("user-1");
        UUID videoId = UUID.randomUUID();
        existing.setVideo(MediaEntity.builder().id(videoId.toString()).userId("user-1").advert(existing).build());
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(elasticsearchClient.delete(anyDelete())).thenReturn(mock(DeleteResponse.class));

        service.delete(id, "user-1");

        verify(eventPublisher).publishEvent(new AdvertVideoReleasedEvent(videoId));
    }

    @Test
    void updateReplacesPicturesInPlaceSoHibernateKeepsTheCollection() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        AdvertEntity existing = advert("user-1");
        List<PictureEntity> managedPictures = new ArrayList<>(List.of(new PictureEntity()));
        existing.setPictures(managedPictures);
        PictureEntity replacement = new PictureEntity();
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(advertEntityMapper.mapPictures(any())).thenReturn(List.of(replacement));

        service.update(dto, "user-1");

        assertThat(existing.getPictures()).isSameAs(managedPictures).containsExactly(replacement);
        assertThat(replacement.getAdvert()).isSameAs(existing);
    }

    @Test
    void updateWithoutPicturesKeepsThem() {
        AdvertUpdateRequestDTO dto = mock(AdvertUpdateRequestDTO.class);
        when(dto.id()).thenReturn(id.toString());
        AdvertEntity existing = advert("user-1");
        PictureEntity picture = new PictureEntity();
        existing.setPictures(new ArrayList<>(List.of(picture)));
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(dto.pictures()).thenReturn(null);
        when(advertEntityMapper.mapPictures(null)).thenReturn(null);

        service.update(dto, "user-1");

        assertThat(existing.getPictures()).containsExactly(picture);
    }

    @Test
    void deleteUnlinksTheVideoBeforeDeletingTheAdvert() throws IOException {
        AdvertEntity existing = advert("user-1");
        MediaEntity video = MediaEntity.builder().id(UUID.randomUUID().toString()).userId("user-1").advert(existing).build();
        existing.setVideo(video);
        when(advertRepo.findById(id)).thenReturn(Optional.of(existing));
        when(elasticsearchClient.delete(anyDelete())).thenReturn(mock(DeleteResponse.class));

        service.delete(id, "user-1");

        assertThat(video.getAdvert()).isNull();
        assertThat(existing.getVideo()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchWithoutTakeUsesDefaultPageAndHugeTakeIsCapped() throws IOException {
        when(elasticsearchClient.search(any(Function.class), eq(AdvertDocument.class)))
                .thenReturn(SearchResponse.of(r -> r
                        .took(1)
                        .timedOut(false)
                        .shards(sh -> sh.total(1).successful(1).failed(0))
                        .hits(h -> h.hits(List.of()))));
        AdvertSearchRequestDTO noTake = mock(AdvertSearchRequestDTO.class);
        AdvertSearchRequestDTO hugeTake = mock(AdvertSearchRequestDTO.class);
        when(hugeTake.take()).thenReturn(1_000_000);

        service.search(noTake);
        service.search(hugeTake);

        ArgumentCaptor<Function<SearchRequest.Builder, ObjectBuilder<SearchRequest>>> fn = ArgumentCaptor.forClass(Function.class);
        verify(elasticsearchClient, times(2)).search(fn.capture(), eq(AdvertDocument.class));
        assertThat(fn.getAllValues().get(0).apply(new SearchRequest.Builder()).build().size()).isEqualTo(10);
        assertThat(fn.getAllValues().get(1).apply(new SearchRequest.Builder()).build().size()).isEqualTo(100);
    }
}
