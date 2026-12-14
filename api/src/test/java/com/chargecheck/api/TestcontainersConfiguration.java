package com.chargecheck.api;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.mssqlserver.MSSQLServerContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	// Share one container set across all test ApplicationContexts to avoid exhausting CI runner memory.
	private static final KafkaContainer KAFKA =
			new KafkaContainer(DockerImageName.parse("apache/kafka-native:latest"));

	private static final GenericContainer<?> REDIS =
			new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

	private static final MSSQLServerContainer SQL_SERVER =
			new MSSQLServerContainer(DockerImageName.parse("mcr.microsoft.com/mssql/server:2022-latest"));

	static {
		Startables.deepStart(KAFKA, REDIS, SQL_SERVER).join();
	}

	@Bean(destroyMethod = "")
	@ServiceConnection
	KafkaContainer kafkaContainer() {
		return KAFKA;
	}

	@Bean(destroyMethod = "")
	@ServiceConnection(name = "redis")
	GenericContainer<?> redisContainer() {
		return REDIS;
	}

	@Bean(destroyMethod = "")
	@ServiceConnection
	MSSQLServerContainer sqlServerContainer() {
		return SQL_SERVER;
	}
}
