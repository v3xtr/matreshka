package com.matreshka.media_service.internal.infrastructure.persistence.mapper;

import com.matreshka.media_service.delivery.http.dto.MediaCreateRequestDTO;
import com.matreshka.media_service.delivery.http.dto.MediaResponseDTO;
import com.matreshka.media_service.internal.domain.MEDIA_TYPE;
import com.matreshka.media_service.internal.infrastructure.persistence.MediaEntity;
import com.matreshka.media_service.internal.infrastructure.persistence.UserEntity;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IMediaMapperTest {

    private final IMediaMapper mapper = Mappers.getMapper(IMediaMapper.class);

    @Test
    void toEntityMapsRenamedFields() {
        MediaEntity entity = mapper.toEntity(new MediaCreateRequestDTO(
                "a.mp4", "k", "https://cdn/a.mp4", "video/mp4", "VIDEOS", "t", "d", "mp4", "ad1"));

        assertThat(entity.getFileName()).isEqualTo("a.mp4");
        assertThat(entity.getFileExtension()).isEqualTo("mp4");
        assertThat(entity.getCdnUrl()).isEqualTo("https://cdn/a.mp4");
        assertThat(entity.getType()).isEqualTo(MEDIA_TYPE.VIDEOS);
        assertThat(entity.getAdvertId()).isEqualTo("ad1");
    }

    @Test
    void toResponseDtoFlattensUserAndExtension() {
        UUID id = UUID.randomUUID();
        MediaEntity entity = new MediaEntity();
        entity.setId(id);
        entity.setFileExtension("mp4");
        entity.setType(MEDIA_TYPE.VIDEOS);
        entity.setUser(new UserEntity("u1", null));

        MediaResponseDTO dto = mapper.toResponseDTO(entity);

        assertThat(dto.id()).isEqualTo(id.toString());
        assertThat(dto.userId()).isEqualTo("u1");
        assertThat(dto.extension()).isEqualTo("mp4");
        assertThat(dto.type()).isEqualTo("VIDEOS");
    }
}
