package com.matreshka.products_service.delivery.broker.dto;

import java.util.UUID;

/** The advert that owned this video was deleted, so media-service should delete the video too. */
public record AdvertVideoReleasedEvent(UUID videoId) {
}
