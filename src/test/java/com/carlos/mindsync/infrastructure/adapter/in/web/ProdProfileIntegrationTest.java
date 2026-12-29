package com.carlos.mindsync.infrastructure.adapter.in.web;

import com.carlos.mindsync.TestcontainersConfiguration;
import com.carlos.mindsync.application.port.out.UserRepositoryPort;
import com.carlos.mindsync.domain.exception.EmailAlreadyExistsException;
import com.carlos.mindsync.domain.model.User;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The real "prod" profile on a real Tomcat. Only the certificate check is off: the test database has no TLS.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"DB_URL=replaced-by-testcontainers", "DB_USER=unused", "DB_PASSWORD=unused", "DB_SSLMODE=disable",
		"JWT_SECRET=${random.value}", "SWAGGER_ENABLED=false", "CLIENT_IP_HEADER=",
		"app.rate-limit.auth.limit=2", "app.rate-limit.auth.window=1h"})
@ActiveProfiles("prod")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ProdProfileIntegrationTest {

	@Value("${local.server.port}")
	private int port;
	@Autowired
	private UserRepositoryPort users;
	@Autowired
	private HikariDataSource dataSource;

	@Test
	void swaggerIsOffByDefault() throws Exception {
		assertThat(rawValue("application.yml", "springdoc.api-docs.enabled")).isEqualTo("${SWAGGER_ENABLED:false}");
		assertThat(rawValue("application.yml", "springdoc.swagger-ui.enabled")).isEqualTo("${SWAGGER_ENABLED:false}");
		assertThat(LiveHttp.get(port, "/v3/api-docs").statusCode()).isEqualTo(404);
		assertThat(LiveHttp.get(port, "/swagger-ui/index.html").statusCode()).isEqualTo(404);
	}

	@Test
	void livez_isPublic_andShowsNoDetails() throws Exception {
		HttpResponse<String> response = LiveHttp.get(port, "/livez");

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"status\":\"UP\"}");
	}

	@Test
	void databaseErrors_doNotWritePersonalDataToTheLog(CapturedOutput output) {
		users.save(User.register("Ana", "private-ana@example.com", "hash"));

		assertThatThrownBy(() -> users.save(User.register("Ana", "private-ana@example.com", "hash")))
				.isInstanceOf(EmailAlreadyExistsException.class);

		assertThat(output).contains("uq_users_email").doesNotContain("private-ana@example.com");
	}

	@Test
	void idleConnectionsAreClosedBeforeNeonSleeps_andNeverPinged() {
		assertThat(dataSource.getMinimumIdle()).isZero();
		assertThat(dataSource.getKeepaliveTime()).isZero();
		assertThat(dataSource.getIdleTimeout()).isLessThan(5 * 60 * 1000);
	}

	@Test
	void theCertificateIsVerifiedUnlessDisabledOnPurpose() throws Exception {
		assertThat(rawValue("application-prod.yml", "spring.datasource.hikari.data-source-properties.sslmode"))
				.isEqualTo("${DB_SSLMODE:verify-full}");
	}

	// Without CLIENT_IP_HEADER nobody guarantees these headers: a forged one must not give a new counter.
	@Test
	void withoutAConfiguredHeader_forgedClientIpsAreIgnored() throws Exception {
		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.1", "X-Forwarded-For", "203.0.113.1")).isEqualTo(401);
		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.2", "X-Forwarded-For", "203.0.113.2")).isEqualTo(401);
		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.3", "X-Forwarded-For", "203.0.113.3")).isEqualTo(429);
	}

	// The value before variables are replaced, so a developer's own .env cannot change the result.
	private static String rawValue(String file, String key) throws IOException {
		return String.valueOf(new YamlPropertySourceLoader().load(file, new ClassPathResource(file)).getFirst()
				.getProperty(key));
	}
}
