package com.mcharolabs.cache.repository.support;

import com.mcharolabs.cache.model.CacheEntity;
import com.mcharolabs.cache.repository.CacheRepository;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

/**
 * Finds {@link CacheRepository} interfaces and registers a proxy bean for each one.
 *
 * <p>Packages come from {@link EnableCacheRepositories#basePackages()} when present, otherwise from the
 * application's auto-configuration packages (the package of the {@code @SpringBootApplication} class).
 * A repository that is already registered, for example because it is found by both mechanisms, is
 * registered only once.
 *
 * @author godfrey.steven
 * @since 0.1.0
 */
public class CacheRepositoriesRegistrar
        implements ImportBeanDefinitionRegistrar, EnvironmentAware, BeanFactoryAware, BeanClassLoaderAware {

    private static final Logger log = LoggerFactory.getLogger(CacheRepositoriesRegistrar.class);

    private Environment environment;
    private BeanFactory beanFactory;
    private ClassLoader classLoader = ClassUtils.getDefaultClassLoader();

    @Override
    public void setEnvironment(@NonNull Environment environment) {
        this.environment = environment;
    }

    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    @Override
    public void setBeanClassLoader(@NonNull ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    @Override
    public void registerBeanDefinitions(@NonNull AnnotationMetadata importingClassMetadata,
                                        @NonNull BeanDefinitionRegistry registry) {
        ClassPathScanningCandidateComponentProvider scanner = createScanner();
        for (String basePackage : resolveBasePackages(importingClassMetadata)) {
            for (BeanDefinition candidate : scanner.findCandidateComponents(basePackage)) {
                registerRepository(candidate.getBeanClassName(), registry);
            }
        }
    }

    private Set<String> resolveBasePackages(AnnotationMetadata importingClassMetadata) {
        Set<String> packages = new LinkedHashSet<>();
        Map<String, Object> attributes =
                importingClassMetadata.getAnnotationAttributes(EnableCacheRepositories.class.getName());
        boolean annotated = attributes != null;
        if (annotated && attributes.get("basePackages") instanceof String[] configured) {
            Arrays.stream(configured).filter(StringUtils::hasText).map(String::trim).forEach(packages::add);
        }
        if (!annotated && beanFactory != null && AutoConfigurationPackages.has(beanFactory)) {
            packages.addAll(AutoConfigurationPackages.get(beanFactory));
        }
        if (packages.isEmpty() && annotated) {
            packages.add(ClassUtils.getPackageName(importingClassMetadata.getClassName()));
        }
        return packages;
    }

    private ClassPathScanningCandidateComponentProvider createScanner() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false, environment) {
                    @Override
                    protected boolean isCandidateComponent(@NonNull AnnotatedBeanDefinition beanDefinition) {
                        AnnotationMetadata metadata = beanDefinition.getMetadata();
                        return metadata.isIndependent() && metadata.isInterface();
                    }
                };
        scanner.addIncludeFilter(new AssignableTypeFilter(CacheRepository.class));
        return scanner;
    }

    private void registerRepository(String className, BeanDefinitionRegistry registry) {
        if (className == null) {
            return;
        }
        Class<?> repositoryInterface;
        try {
            repositoryInterface = ClassUtils.forName(className, classLoader);
        } catch (ClassNotFoundException | LinkageError ex) {
            throw new IllegalStateException("Failed to load cache repository interface " + className, ex);
        }
        if (repositoryInterface == CacheRepository.class
                || !CacheRepository.class.isAssignableFrom(repositoryInterface)) {
            return;
        }

        String beanName = StringUtils.uncapitalize(repositoryInterface.getSimpleName());
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }

        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .genericBeanDefinition(CacheRepositoryFactoryBean.class)
                .addConstructorArgValue(repositoryInterface)
                .addConstructorArgValue(resolveEntityType(repositoryInterface))
                .getBeanDefinition();
        definition.setAttribute(FactoryBean.OBJECT_TYPE_ATTRIBUTE, repositoryInterface);
        registry.registerBeanDefinition(beanName, definition);
        log.debug("Registered cache repository '{}' for {}", beanName, className);
    }

    private static Class<?> resolveEntityType(Class<?> repositoryInterface) {
        Class<?> entityType = ResolvableType.forClass(repositoryInterface)
                .as(CacheRepository.class)
                .getGeneric(1)
                .resolve();
        if (entityType == null || !CacheEntity.class.isAssignableFrom(entityType)) {
            throw new IllegalStateException("Cannot resolve the entity type of " + repositoryInterface.getName()
                    + ": declare it with a concrete CacheEntity subclass, e.g. CacheRepository<String, UserSession>");
        }
        return entityType;
    }
}
