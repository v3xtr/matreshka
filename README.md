# vk-oauth

> "Sign in with VK" for the Matreshka platform.

Part of the [matreshka](../) microservices monorepo. Recently rewritten from TypeScript to Java/Spring Boot to match the rest of the platform's stack.

Implements **VK ID** (`id.vk.ru`) — VK's current OAuth 2.1 + PKCE protocol, not the legacy `oauth.vk.com` flow. The old `com.vk.api:sdk` Java SDK only supports the legacy flow and is no longer used for the OAuth exchange itself (kept as an unused dependency for now).

## Responsibilities

- OAuth 2.1 + PKCE exchange with VK ID
- User creation/linking
- JWT issuance after successful auth

## Stack

| Concern | Technology |
|---|---|
| Language / framework | Java, Spring Boot |
| Persistence | PostgreSQL |
| Cache | Redis (token cache) |
| Messaging | Kafka |
| Auth | JWT (issues access/refresh tokens) |

## Architecture

```
delivery/    → HTTP controllers, DTOs, Kafka producer
application/ → OAuth flow orchestration
internal/    → domain entities, repositories, mappers, JWT/config
```

## OAuth flow

1. Frontend calls `GET /api/oauth/vk-url` → backend generates `state` + a PKCE pair (`code_verifier`/`code_challenge`), caches `code_verifier` in Redis for 5 minutes keyed by `state`, and returns the `id.vk.ru/authorize` URL.
2. User authenticates on VK, gets redirected back to `VK_OAUTH_REDIRECT_URI` with `code`, `device_id`, `state` in the query string.
3. Whatever handles that redirect must call `GET /api/oauth/vk-authenticate?code=...&device_id=...&state=...` — **all three params are required**, VK ID's token exchange needs `device_id` and the original `state` to look up the cached `code_verifier`.
4. Backend exchanges the code at `id.vk.ru/oauth2/auth`, fetches the profile from `id.vk.ru/oauth2/user_info`, creates/links the user, issues JWTs.

`VK_OAUTH_CLIENT_ID` must be the numeric **App ID** from the VK ID app's "Параметры приложения" page — not the "Защищённый ключ" (that one goes in `VK_OAUTH_CLIENT_SECRET`). `VK_OAUTH_REDIRECT_URI` must match, character-for-character, an entry in the app's trusted redirect URI list in the VK ID console (id.vk.ru/about/business) — including whether the domain is punycode or Unicode there.

Known gap: the frontend also runs VK ID's client-side Widget SDK (One Tap button) on the login modal, initialized independently of this backend's flow with its own `redirect_uri` (currently just the site origin, no callback path) — that's a separate, not-yet-fixed frontend config, not something this service controls.

## Events

| Topic | Direction | Purpose |
|---|---|---|
| `user.created` | produce | published after successful VK auth, consumed by products/feed/profile/chat services |

## Running locally

Needs Postgres, Redis and Kafka reachable, plus VK ID app credentials, all via env vars (see `application.yaml`).

## Deployment

Deployed to Kubernetes via `deployment.sh`. The k8s deployment manifest is not version-controlled (carries plaintext credentials) — it lives only on the deploying machine.
