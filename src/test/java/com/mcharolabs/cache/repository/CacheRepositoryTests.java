package com.mcharolabs.cache.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mcharolabs.cache.repository.support.EnableCacheRepositories;
import com.mcharolabs.cache.service.CacheService;
import com.mcharolabs.cache.support.InMemoryCacheService;
import com.mcharolabs.cache.support.sample.DefaultKeyRepository;
import com.mcharolabs.cache.support.sample.UserSession;
import com.mcharolabs.cache.support.sample.UserSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class CacheRepositoryTests {

    @Configuration
    @EnableCacheRepositories(basePackages = "com.mcharolabs.cache.support.sample")
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withBean(CacheService.class, InMemoryCacheService::new);

    @Test
    void savesFindsAndDeletesUsingCustomKey() {
        runner.run(context -> {
            UserSessionRepository repository = context.getBean(UserSessionRepository.class);
            InMemoryCacheService cache = (InMemoryCacheService) context.getBean(CacheService.class);

            repository.save("abc", UserSession.builder().userId("42").role("admin").build());

            assertThat(cache.store).containsKey("session:abc");
            assertThat(repository.existsById("abc")).isTrue();
            assertThat(repository.findById("abc")).get().extracting(UserSession::getUserId).isEqualTo("42");
            assertThat(repository.deleteById("abc")).isTrue();
            assertThat(repository.findById("abc")).isEmpty();
        });
    }

    @Test
    void generatesKeyWhenGetKeyIsNotOverridden() {
        runner.run(context -> {
            DefaultKeyRepository repository = context.getBean(DefaultKeyRepository.class);
            assertThat(repository.getKey(7L)).isEqualTo("UserSession:7");
            repository.save(7L, new UserSession());
            assertThat(((InMemoryCacheService) context.getBean(CacheService.class)).store).containsKey("UserSession:7");
        });
    }

    @Test
    void rejectsNullIdAndValue() {
        runner.run(context -> {
            UserSessionRepository repository = context.getBean(UserSessionRepository.class);
            assertThatThrownBy(() -> repository.findById(null)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> repository.save("x", null)).isInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    void proxyHasSensibleObjectMethods() {
        runner.run(context -> {
            UserSessionRepository repository = context.getBean(UserSessionRepository.class);
            assertThat(repository).isEqualTo(repository);
            assertThat(repository.toString()).contains("UserSessionRepository");
            assertThat(repository.hashCode()).isEqualTo(System.identityHashCode(repository));
        });
    }
}
