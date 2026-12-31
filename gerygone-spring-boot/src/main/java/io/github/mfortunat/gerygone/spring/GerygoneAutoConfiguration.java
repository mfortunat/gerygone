package io.github.mfortunat.gerygone.spring;

import io.github.mfortunat.gerygone.LoggingViolationListener;
import io.github.mfortunat.gerygone.ViolationListener;
import io.github.mfortunat.gerygone.jackson3.GerygoneModule;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ResourceLoader;
import tools.jackson.databind.json.JsonMapper;

/** Adds Gerygone to the application's {@link JsonMapper}. Declare a {@link ViolationListener} bean to replace logging. */
@AutoConfiguration(before = JacksonAutoConfiguration.class)
@EnableConfigurationProperties(GerygoneProperties.class)
public class GerygoneAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ViolationListener.class)
    LoggingViolationListener gerygoneLoggingListener() {
        return new LoggingViolationListener();
    }

    @Bean
    @ConditionalOnMissingBean
    @Order(Ordered.LOWEST_PRECEDENCE)
    GerygoneModule gerygoneModule(GerygoneProperties properties, ObjectProvider<ViolationListener> listeners) {
        return new GerygoneModule(properties.reportOnly(), listeners.orderedStream().toList());
    }

    @Bean
    @ConditionalOnBooleanProperty(name = "gerygone.validate-on-startup", matchIfMissing = true)
    StartupValidator gerygoneStartupValidator(
            BeanFactory beans, ResourceLoader resources, GerygoneModule module, ObjectProvider<JsonMapper> mapper) {
        var packages = AutoConfigurationPackages.has(beans) ? AutoConfigurationPackages.get(beans) : java.util.List.<String>of();
        return new StartupValidator(packages, resources, module, mapper);
    }
}
