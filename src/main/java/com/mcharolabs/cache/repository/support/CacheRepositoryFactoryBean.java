package com.mcharolabs.cache.repository.support;

import com.mcharolabs.cache.model.CacheEntity;
import com.mcharolabs.cache.repository.CacheRepository;
import com.mcharolabs.cache.service.CacheService;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;

/**
 * Spring {@link FactoryBean} that creates the proxy for one {@link CacheRepository} interface.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class CacheRepositoryFactoryBean<ID, T extends CacheEntity, R extends CacheRepository<ID, T>>
        implements FactoryBean<R>, BeanFactoryAware {

    private final Class<R> repositoryInterface;
    private final Class<T> entityType;
    private BeanFactory beanFactory;

    public CacheRepositoryFactoryBean(Class<R> repositoryInterface, Class<T> entityType) {
        this.repositoryInterface = Objects.requireNonNull(repositoryInterface, "repositoryInterface must not be null");
        this.entityType = Objects.requireNonNull(entityType, "entityType must not be null");
    }

    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Override
    public R getObject() {
        CacheService cacheService = beanFactory.getBean(CacheService.class);
        return CacheRepositoryProxyFactory.createProxy(repositoryInterface, cacheService, entityType);
    }

    @Override
    public Class<?> getObjectType() {
        return repositoryInterface;
    }
}
