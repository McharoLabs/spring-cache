package com.mcharolabs.cache.repository.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/**
 * Optional: scans extra packages for {@code CacheRepository} interfaces.
 *
 * <p>You only need this when your repositories live outside the package of your
 * {@code @SpringBootApplication} class, which is scanned automatically.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(CacheRepositoriesRegistrar.class)
public @interface EnableCacheRepositories {

    /** Packages to scan. Defaults to the package of the annotated class. */
    String[] basePackages() default {};
}
