package dev.facturo.api;

import org.springframework.boot.SpringApplication;

/**
 * Convenience entry point: starts the application with a throwaway PostgreSQL
 * container instead of the docker-compose one. Useful when you want to poke at
 * the API without a local database running.
 */
public class TestApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(ApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}
}
