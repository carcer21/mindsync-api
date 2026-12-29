package com.carlos.mindsync.infrastructure.adapter.in.web;

import com.carlos.mindsync.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

// Same settings as on Render. The test plays the proxy: it connects from 127.0.0.1, a private address.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"DB_URL=replaced-by-testcontainers", "DB_USER=unused", "DB_PASSWORD=unused", "DB_SSLMODE=disable",
		"JWT_SECRET=${random.value}", "CLIENT_IP_HEADER=CF-Connecting-IP",
		"app.rate-limit.auth.limit=2", "app.rate-limit.auth.window=1h"})
@ActiveProfiles("prod")
@Import(TestcontainersConfiguration.class)
class ClientIpBehindCloudflareTest {

	@Value("${local.server.port}")
	private int port;

	@Test
	void eachClientHasItsOwnLimit() throws Exception {
		LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.10");
		LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.10");

		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.10")).isEqualTo(429);
		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.11")).isEqualTo(401);
	}

	@Test
	void aForgedForwardedForDoesNotGiveANewCounter() throws Exception {
		LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.20", "X-Forwarded-For", "198.51.100.1");
		LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.20", "X-Forwarded-For", "198.51.100.2");

		assertThat(LiveHttp.login(port, "CF-Connecting-IP", "203.0.113.20", "X-Forwarded-For", "198.51.100.3"))
				.isEqualTo(429);
	}

	// Fails safe: if the header is missing, everybody shares the counter of the proxy.
	@Test
	void withoutTheHeader_theAddressOfTheConnectionIsUsed() throws Exception {
		LiveHttp.login(port, "X-Forwarded-For", "198.51.100.1");
		LiveHttp.login(port, "X-Forwarded-For", "198.51.100.2");

		assertThat(LiveHttp.login(port, "X-Forwarded-For", "198.51.100.3")).isEqualTo(429);
	}
}
