# spring-cache

A small Spring Boot 4 library that stores your objects in Redis as JSON and gives you typed,
Spring Data–style repositories for them. Declare an interface, inject it, done: no implementation
class, no `RedisTemplate` code.

```java
public interface UserSessionRepository extends CacheRepository<String, UserSession> { }

sessionRepository.save("abc123", session);                 // stored under "<prefix>:UserSession:abc123"
Optional<UserSession> found = sessionRepository.findById("abc123");
```

## Requirements

| | Version |
|---|---|
| Java | 26 (see `java.version` in `pom.xml`) |
| Spring Boot | 4.2.x |
| Redis | any version supported by Lettuce 7 |
| JSON | Jackson 3 (`tools.jackson`), the Spring Boot 4 default |

## Installation

The library is published to GitHub Packages, which needs a classic GitHub token with
`read:packages` even for downloads. Add this server to `~/.m2/settings.xml`:

```xml
<servers>
    <server>
        <id>github</id>
        <username>${env.GITHUB_ACTOR}</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

```bash
# ~/.zshrc
export GITHUB_ACTOR=your-github-username
export GITHUB_TOKEN=ghp_xxxxxxxxxxxxxxxxxxxx
```

Then add the repository and the dependency to your project:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/mcharolabs/spring-cache</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.mcharolabs</groupId>
    <artifactId>spring-cache</artifactId>
    <version>0.1.0</version>
</dependency>
```

## Quick start

### 1. Point Spring at Redis

```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379
      password: ${REDIS_PASSWORD}   # never commit the password itself
      ssl:
        enabled: true               # recommended for any Redis reached over a network

mcharolabs:
  cache:
    prefix: my-app                  # strongly recommended, see "Security notes"
    default-ttl-seconds: 3600
```

### 2. Create an entity

Extend `CacheEntity`. It adds `ttlSeconds`, `createdAt` and `updatedAt`; the timestamps are filled in
for you on every save.

```java
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor               // Jackson needs a no-args constructor
public class UserSession extends CacheEntity {
    private String userId;
    private String role;
}
```

### 3. Declare a repository

```java
public interface UserSessionRepository extends CacheRepository<String, UserSession> {

    // Optional. Without it the key is "UserSession:<id>".
    @Override
    default String getKey(String sessionId) {
        return "session:" + sessionId;
    }
}
```

Repositories in the package of your `@SpringBootApplication` class (and below) are found
automatically. For repositories elsewhere, add `@EnableCacheRepositories(basePackages = "com.example.cache")`
to a configuration class.

### 4. Use it

```java
@Service
@RequiredArgsConstructor
public class SessionService {

    private final UserSessionRepository sessions;

    public void login(String sessionId, String userId) {
        sessions.save(sessionId, UserSession.builder()
                .userId(userId)
                .role("user")
                .ttlSeconds(1800L)       // this entry only; null uses default-ttl-seconds
                .build());
    }

    public Optional<UserSession> current(String sessionId) {
        return sessions.findById(sessionId);
    }

    public void logout(String sessionId) {
        sessions.deleteById(sessionId);
    }
}
```

## Repository methods

| Method | What it does |
|---|---|
| `T save(ID id, T value)` | Writes the value. Keeps the original `createdAt` if the key exists, sets `updatedAt` to now. |
| `Optional<T> findById(ID id)` | Reads the value, or empty if missing or expired. |
| `boolean existsById(ID id)` | Checks the key without reading or parsing the value. |
| `boolean deleteById(ID id)` | Deletes the key; `true` if something was deleted. |
| `String getKey(ID id)` | Builds the key. Override it as a `default` method to choose your own layout. |

You can add your own `default` methods to a repository interface; they are called normally.

## Using `CacheService` directly

For keys that don't fit a repository, inject `CacheService`. Keys are relative; the prefix is added for you.

```java
cacheService.set("feature-flags", flags);
cacheService.get("feature-flags", FeatureFlags.class);
cacheService.exists("feature-flags");
cacheService.delete("feature-flags");
long removed = cacheService.clear();   // deletes every key under the prefix
```

To customise behaviour (for example a different JSON mapper), define your own `CacheService` bean
and the default one backs off:

```java
@Bean
CacheService cacheService(StringRedisTemplate redis, RedisCacheProperties properties) {
    return new RedisCacheService(redis, JsonMapper.builder().build(), properties);
}
```

## Configuration

All properties live under `mcharolabs.cache`. Your IDE autocompletes them.

| Property | Default | Description |
|---|---|---|
| `prefix` | *(empty)* | Namespace added to every key (`my-app` → `my-app:session:abc`). Must not contain whitespace or `* ? [ ] \`. |
| `default-ttl-seconds` | `3600` | TTL used when an entity's `ttlSeconds` is `null`. `0` means never expire. Negative values fail at startup. |
| `max-key-length` | `512` | Longest key accepted, prefix included. |
| `allow-clear-without-prefix` | `false` | Allows `clear()` with no prefix. With no prefix it deletes **every key in the Redis database**. |

## Errors

All exceptions extend `com.mcharolabs.cache.exception.CacheException` (a `RuntimeException`).

| Exception | When |
|---|---|
| `InvalidCacheKeyException` | Key is null, blank, longer than `max-key-length`, or contains whitespace or control characters. |
| `CacheSerializationException` | A value cannot be written to or read from JSON. The message names the key but never includes the value, so it is safe to log. |
| `IllegalArgumentException` | `null` id or value, or a negative `ttlSeconds`. |
| `IllegalStateException` | Invalid configuration at startup, or `clear()` without a prefix. |

## Security notes

- **No polymorphic deserialization.** Values are read as the exact class you ask for. Jackson
  "default typing" is never enabled, so data in Redis cannot choose which Java class is created.
- **The library's JSON mapper is private.** It is not a Spring bean, so adding this library never
  replaces or changes your application's own Jackson configuration.
- **`clear()` is safe for shared Redis.** It uses `SCAN` + `UNLINK` in batches instead of `KEYS`, so it
  does not block Redis, and it only touches keys under your prefix. Without a prefix it refuses to run
  unless you explicitly set `allow-clear-without-prefix=true`.
- **Keys are validated.** Whitespace and control characters (such as `\r\n`) are rejected, and key
  length is capped.
- **Every entry expires by default** (1 hour). Use `0` only for data that must never expire.
- **Unknown JSON fields are ignored**, so renaming or removing a field does not break reads of old
  entries. An entry that can no longer be read is overwritten on the next save.
- **Protect Redis itself.** Use a password or ACL user, TLS (`spring.data.redis.ssl.enabled=true`),
  and keep secrets in environment variables, not in `application.yml`. Do not cache data (tokens,
  personal data) that you would not store unencrypted.

### Dependency vulnerability scan

The build has an OWASP Dependency-Check profile that fails on any dependency with a CVSS score of 7 or more:

```bash
export NVD_API_KEY=...    # free key from https://nvd.nist.gov/developers/request-an-api-key
./mvnw -Psecurity verify
```

## Building and testing

```bash
./mvnw verify
```

The integration test (`RedisCacheIntegrationTests`) runs against a real Redis started with
Testcontainers when Docker is available, and is skipped otherwise. To run it against a Redis you
already have:

```bash
./mvnw verify -Dit.redis.host=localhost -Dit.redis.port=6379
```

## Project layout

```
com.mcharolabs.cache
├── config        RedisCacheAutoConfiguration, RedisCacheProperties
├── exception     CacheException, CacheSerializationException, InvalidCacheKeyException
├── model         CacheEntity (base class for everything you store)
├── repository    CacheRepository (extend this)
│   └── support   EnableCacheRepositories and the proxy machinery
└── service       CacheService, RedisCacheService
```

## Upgrading from 0.0.x

0.1.0 renames several classes. Update your imports:

| 0.0.x | 0.1.0 |
|---|---|
| `dto.CacheDataDto` | `model.CacheEntity` |
| `service.impl.CacheServiceImpl` | `service.RedisCacheService` |
| `config.CacheProperties` | `config.RedisCacheProperties` |
| `config.CacheAutoConfiguration` | `config.RedisCacheAutoConfiguration` |
| `repository.support.CacheRepositorySupportConfig` | removed (it was unused) |

Other changes:

- `CacheService.clear()` now returns the number of deleted keys (`long`) and refuses to run without a prefix by default.
- `CacheService.exists(key)` is new; `existsById` uses it instead of reading the whole value.
- `getKey` no longer has to be overridden.
- JSON is handled by Jackson 3. Entries written by 0.0.x are still readable.
- The `cacheObjectMapper` bean is gone; if you relied on it, declare your own `ObjectMapper`/`JsonMapper` bean.

## Releasing

- [DEPLOY.md](DEPLOY.md): cut a version and publish it to GitHub Packages.
- [PUBLISH_MAVEN_CENTRAL.md](PUBLISH_MAVEN_CENTRAL.md): publish to Maven Central (future).

## License

Not specified yet.
