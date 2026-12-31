package io.github.mfortunat.gerygone.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under {@code gerygone}.
 *
 * @param reportOnly        let everything through and only report violations, for measuring before enforcing
 * @param validateOnStartup check every annotated class in the application's packages when it starts
 */
@ConfigurationProperties("gerygone")
public record GerygoneProperties(
        @DefaultValue("false") boolean reportOnly, @DefaultValue("true") boolean validateOnStartup) {}
