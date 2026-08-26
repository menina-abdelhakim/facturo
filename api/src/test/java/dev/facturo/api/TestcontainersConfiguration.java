package dev.facturo.api;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Integration tests run against a real PostgreSQL in a container, pinned to the
 * same major version as production. An in-memory database would accept SQL that
 * PostgreSQL rejects, so the tests would pass on code that cannot deploy.
 *
 * {@code @ServiceConnection} wires the container's JDBC URL into the context,
 * so no test needs to know the port Docker happened to allocate.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer<?> postgresContainer() {
		return new PostgreSQLContainer<>(DockerImageName.parse("postgres:17-alpine"));
	}
}
