package com.matreshka.chat_service.internal.components;

import com.matreshka.chat_service.internal.repo.port.IRoomPresenceRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
@RequiredArgsConstructor
public class RoomSubscriptionRegistry {

    static final Duration PRESENCE_TTL = Duration.ofSeconds(60);

    private final IRoomPresenceRepo presenceRepo;

    private final String instanceId = UUID.randomUUID().toString();

    private final Map<String, Subscription> subscriptions = new ConcurrentHashMap<>();

    public synchronized void subscribe(String sessionId, String subscriptionId, String roomId, String userId) {
        Subscription subscription = new Subscription(instanceId + "/" + sessionId + "/" + subscriptionId, sessionId, roomId, userId);
        Subscription previous = subscriptions.put(subscription.id(), subscription);
        if (previous != null && !previous.equals(subscription)) {
            removePresence(previous);
        }
        addPresence(subscription);
        log.debug("User {} subscribed to room {}", userId, roomId);
    }

    public synchronized void unsubscribe(String sessionId, String subscriptionId) {
        Subscription subscription = subscriptions.remove(instanceId + "/" + sessionId + "/" + subscriptionId);
        if (subscription != null) {
            removePresence(subscription);
            log.debug("User {} unsubscribed from room {}", subscription.userId(), subscription.roomId());
        }
    }

    public synchronized void unsubscribeSession(String sessionId) {
        subscriptions.values().removeIf(subscription -> {
            if (!subscription.sessionId().equals(sessionId)) {
                return false;
            }
            removePresence(subscription);
            return true;
        });
    }

    public boolean isUserSubscribedToRoom(String roomId, String userId) {
        try {
            return presenceRepo.isPresent(roomId, userId, Instant.now());
        } catch (DataAccessException e) {
            log.warn("Room presence unavailable, treating user {} as absent from room {}: {}", userId, roomId, e.getMessage());
            return false;
        }
    }

    @Scheduled(fixedRate = 20_000)
    public synchronized void refreshPresence() {
        subscriptions.values().forEach(this::addPresence);
    }

    private void addPresence(Subscription subscription) {
        try {
            presenceRepo.add(subscription.roomId(), subscription.userId(), subscription.id(), Instant.now().plus(PRESENCE_TTL));
        } catch (DataAccessException e) {
            log.warn("Failed to store presence of user {} in room {}: {}", subscription.userId(), subscription.roomId(), e.getMessage());
        }
    }

    private void removePresence(Subscription subscription) {
        try {
            presenceRepo.remove(subscription.roomId(), subscription.userId(), subscription.id());
        } catch (DataAccessException e) {
            log.warn("Failed to remove presence of user {} in room {}: {}", subscription.userId(), subscription.roomId(), e.getMessage());
        }
    }

    private record Subscription(String id, String sessionId, String roomId, String userId) {
    }
}
