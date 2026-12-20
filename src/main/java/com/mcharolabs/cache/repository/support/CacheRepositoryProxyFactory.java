package com.mcharolabs.cache.repository.support;

import com.mcharolabs.cache.model.CacheEntity;
import com.mcharolabs.cache.repository.CacheRepository;
import com.mcharolabs.cache.service.CacheService;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Objects;

/**
 * Creates JDK dynamic proxies for {@link CacheRepository} interfaces.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public final class CacheRepositoryProxyFactory {

    private CacheRepositoryProxyFactory() {
    }

    @SuppressWarnings("unchecked")
    public static <ID, T extends CacheEntity, R extends CacheRepository<ID, T>> R createProxy(
            Class<R> repositoryInterface,
            CacheService cacheService,
            Class<T> entityType) {

        Objects.requireNonNull(repositoryInterface, "repositoryInterface must not be null");
        Objects.requireNonNull(cacheService, "cacheService must not be null");
        Objects.requireNonNull(entityType, "entityType must not be null");
        if (!repositoryInterface.isInterface()) {
            throw new IllegalArgumentException(repositoryInterface.getName() + " must be an interface");
        }

        InvocationHandler handler = new RepositoryInvocationHandler<>(repositoryInterface, cacheService, entityType);
        return (R) Proxy.newProxyInstance(
                repositoryInterface.getClassLoader(),
                new Class<?>[]{repositoryInterface},
                handler);
    }

    private record RepositoryInvocationHandler<ID, T extends CacheEntity>(
            Class<?> repositoryInterface,
            CacheService cacheService,
            Class<T> entityType
    ) implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return handleObjectMethod(proxy, method, args);
            }
            if (method.isDefault()) {
                return MethodHandles.privateLookupIn(method.getDeclaringClass(), MethodHandles.lookup())
                        .unreflectSpecial(method, method.getDeclaringClass())
                        .bindTo(proxy)
                        .invokeWithArguments(args);
            }

            @SuppressWarnings("unchecked")
            CacheRepository<ID, T> repository = (CacheRepository<ID, T>) proxy;
            String name = method.getName();

            if (name.equals("getKey")) {
                return defaultKey(requireId(args));
            }

            ID id = requireId(args);
            return switch (name) {
                case "save" -> {
                    T value = entityType.cast(args[1]);
                    if (value == null) {
                        throw new IllegalArgumentException("value must not be null");
                    }
                    yield cacheService.set(repository.getKey(id), value);
                }
                case "findById" -> cacheService.get(repository.getKey(id), entityType);
                case "deleteById" -> cacheService.delete(repository.getKey(id));
                case "existsById" -> cacheService.exists(repository.getKey(id));
                default -> throw new UnsupportedOperationException("Method " + name + " of "
                        + repositoryInterface.getName() + " has no implementation; declare it as a default method");
            };
        }

        private String defaultKey(ID id) {
            return entityType.getSimpleName() + ":" + id;
        }

        @SuppressWarnings("unchecked")
        private ID requireId(Object[] args) {
            if (args == null || args.length == 0 || args[0] == null) {
                throw new IllegalArgumentException("id must not be null");
            }
            return (ID) args[0];
        }

        private Object handleObjectMethod(Object proxy, Method method, Object[] args) {
            return switch (method.getName()) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> "CacheRepository proxy for " + repositoryInterface.getName();
                default -> throw new UnsupportedOperationException(method.getName());
            };
        }
    }
}
