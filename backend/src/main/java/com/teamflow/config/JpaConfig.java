package com.teamflow.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Enables JPA auditing for entity creation and modification timestamps.
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
