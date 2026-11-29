package com.matreshka.products_service.internal.configs;

import com.matreshka.products_service.internal.domain.AdvertDocument;
import com.matreshka.products_service.internal.infrastructure.persistence.AdvertEntity;
import com.matreshka.products_service.internal.infrastructure.persistence.mapper.IAdvertEntityMapper;
import com.matreshka.products_service.internal.repo.IAdvertRepo;
import com.matreshka.products_service.internal.repo.IAdvertSearchRepo;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ElasticSyncWorkerTest {

    @Mock IAdvertRepo repository;
    @Mock IAdvertSearchRepo advertSearchRepo;
    @Mock IAdvertEntityMapper mapper;
    @Mock EntityManager entityManager;
    @InjectMocks ElasticSyncWorker worker;

    private AdvertEntity advert() {
        AdvertEntity advert = new AdvertEntity();
        advert.setId(UUID.randomUUID());
        return advert;
    }

    @Test
    void skipsWhenNothingToSync() {
        when(repository.findRecordsToSync(100)).thenReturn(List.of());

        worker.sync();

        verifyNoInteractions(advertSearchRepo, entityManager);
        verify(repository, never()).markAsSynced(any());
    }

    @Test
    void indexesBatchThenMarksSynced() {
        AdvertEntity first = advert();
        AdvertEntity second = advert();
        AdvertDocument firstDoc = new AdvertDocument();
        AdvertDocument secondDoc = new AdvertDocument();
        when(repository.findRecordsToSync(100)).thenReturn(List.of(first, second));
        when(mapper.toDocument(first)).thenReturn(firstDoc);
        when(mapper.toDocument(second)).thenReturn(secondDoc);

        worker.sync();

        var order = inOrder(advertSearchRepo, repository, entityManager);
        order.verify(advertSearchRepo).saveAll(List.of(firstDoc, secondDoc));
        order.verify(repository).markAsSynced(List.of(first.getId(), second.getId()));
        order.verify(entityManager).clear();
    }

    @Test
    void doesNotMarkSyncedWhenIndexingFails() {
        AdvertEntity entity = advert();
        when(repository.findRecordsToSync(100)).thenReturn(List.of(entity));
        when(mapper.toDocument(entity)).thenReturn(new AdvertDocument());
        when(advertSearchRepo.saveAll(any())).thenThrow(new IllegalStateException("es down"));

        assertThatThrownBy(worker::sync).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).markAsSynced(any());
    }
}
