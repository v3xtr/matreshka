package com.matreshka.products_service.application;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.DeleteRequest;
import co.elastic.clients.elasticsearch.core.DeleteResponse;
import co.elastic.clients.util.ObjectBuilder;
import com.matreshka.products_service.delivery.broker.dto.AdvertNotificationEvent;
import com.matreshka.products_service.delivery.broker.port.IBrokerProducer;
import com.matreshka.products_service.delivery.http.dto.AdvertCreateRequestDTO;
import com.matreshka.products_service.delivery.http.dto.AdvertUpdateRequestDTO;
import com.matreshka.products_service.delivery.http.dto.FavoriteAdvertResponseDTO;
import com.matreshka.products_service.internal.domain.AdvertDocument;
import com.matreshka.products_service.internal.infrastructure.exception.ForbiddenException;
import com.matreshka.products_service.internal.infrastructure.exception.NotFoundException;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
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
    @Mock IBrokerProducer brokerProducer;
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
        verify(brokerProducer).publishAdvertNotification(event.capture());
        assertThat(event.getValue().receiverId()).isEqualTo("user-1");
        assertThat(event.getValue().message()).contains("Bike");
    }

    @Test
    void createSurvivesNotificationFailure() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        AdvertEntity entity = advert(null);
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenReturn(entity);
        doThrow(new IllegalStateException("kafka down")).when(brokerProducer).publishAdvertNotification(any());

        service.create("user-1", dto);

        assertThat(entity.getIsInElastic()).isTrue();
    }

    @Test
    void createWrapsPersistenceFailure() {
        AdvertCreateRequestDTO dto = mock(AdvertCreateRequestDTO.class);
        AdvertEntity entity = advert(null);
        when(advertEntityMapper.toEntity(dto)).thenReturn(entity);
        when(advertRepo.save(entity)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.create("user-1", dto))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        verifyNoInteractions(advertSearchRepo, brokerProducer);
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
    void getFavoritesMapsUserFavorites() {
        AdvertEntity existing = advert("owner");
        FavoriteAdvertResponseDTO dto = mock(FavoriteAdvertResponseDTO.class);
        UserEntity user = UserEntity.builder().id("user-1").favoriteAdverts(List.of(existing)).build();
        when(userRepo.findById("user-1")).thenReturn(Optional.of(user));
        when(userMapper.toFavoriteAdvertResponseDTO(existing)).thenReturn(dto);

        assertThat(service.getFavorites("user-1")).containsExactly(dto);
    }
}
