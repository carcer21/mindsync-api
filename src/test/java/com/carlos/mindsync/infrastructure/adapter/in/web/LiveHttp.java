package com.carlos.mindsync.infrastructure.adapter.in.web;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

// Real HTTP requests: MockMvc skips Tomcat, and the client IP is resolved inside Tomcat.
final class LiveHttp {

	private static final HttpClient CLIENT = HttpClient.newHttpClient();

	private LiveHttp() {
	}

	static HttpResponse<String> get(int port, String path) throws Exception {
		return CLIENT.send(HttpRequest.newBuilder(uri(port, path)).build(), HttpResponse.BodyHandlers.ofString());
	}

	// Unknown user: 401 while under the limit, 429 over it.
	static int login(int port, String... headers) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(uri(port, "/api/auth/login"))
				.header("Content-Type", "application/json").headers(headers)
				.POST(HttpRequest.BodyPublishers.ofString(
						"{\"email\":\"nobody@example.com\",\"password\":\"s3cret-Passw0rd\"}"))
				.build();
		return CLIENT.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
	}

	private static URI uri(int port, String path) {
		return URI.create("http://127.0.0.1:" + port + path);
	}
}
