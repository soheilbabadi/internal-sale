package com.nicico.internal.sales.config;

import com.nicico.copper.core.config.CoreConfig;
import com.nicico.copper.core.config.security.SecurityProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.client.OAuth2RestTemplate;
import org.springframework.security.oauth2.common.OAuth2AccessToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Reads the token that copper-core's {@code CoreConfig#interSystemCall} bean holds.
 * <p>
 * The bean is an {@link OAuth2RestTemplate} for the {@code sys_<spring.application.name>}
 * principal, so it can be used from background threads that have no HTTP request. This test only
 * asks whether that bean ends up with an access token.
 */
class CopperInterSystemCallTokenTest {

	private static final String APP_NAME = "internal-sales";
	private static final String SYSTEM_USER = "sys_" + APP_NAME;
	private static final String STUB_TOKEN = "stub-access-token";

	private HttpServer tokenEndpoint;
	private final AtomicReference<String> requestedGrant = new AtomicReference<>();
	private final AtomicReference<String> requestedUsername = new AtomicReference<>();

	@BeforeEach
	void startStubTokenEndpoint() throws IOException {
		tokenEndpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		tokenEndpoint.createContext("/oauth/token", exchange -> {
			String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requestedGrant.set(extract(form, "grant_type"));
			requestedUsername.set(extract(form, "username"));
			respond(exchange, "{\"access_token\":\"" + STUB_TOKEN + "\",\"token_type\":\"bearer\",\"expires_in\":3600}");
		});
		tokenEndpoint.start();
	}

	@AfterEach
	void stopStubTokenEndpoint() {
		if (tokenEndpoint != null) {
			tokenEndpoint.stop(0);
		}
	}

	@Test
	void interSystemCallBeanHoldsAnAccessToken() {
		OAuth2RestTemplate restTemplate = coreConfig().interSystemCall();

		OAuth2AccessToken token = restTemplate.getAccessToken();

		System.out.println("### interSystemCall principal = " + requestedUsername.get());
		System.out.println("### interSystemCall token     = " + (token == null ? null : token.getValue()));

		assertThat(requestedGrant.get()).isEqualTo("password");
		assertThat(requestedUsername.get()).isEqualTo(SYSTEM_USER);
		assertThat(token).as("access token held by the copper interSystemCall bean").isNotNull();
		assertThat(token.getValue()).isEqualTo(STUB_TOKEN);
	}

	private CoreConfig coreConfig() {
		SecurityProperties securityProperties = mock(SecurityProperties.class);
		when(securityProperties.getSysPassword()).thenReturn("sys-secret");

		CoreConfig coreConfig = new CoreConfig(mock(Environment.class), securityProperties);
		ReflectionTestUtils.setField(coreConfig, "accessTokenUri", baseUrl() + "/oauth/token");
		ReflectionTestUtils.setField(coreConfig, "clientId", APP_NAME);
		ReflectionTestUtils.setField(coreConfig, "clientSecret", "client-secret");
		ReflectionTestUtils.setField(coreConfig, "appName", APP_NAME);
		return coreConfig;
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + tokenEndpoint.getAddress().getPort();
	}

	private static String extract(String form, String key) {
		for (String pair : form.split("&")) {
			int idx = pair.indexOf('=');
			if (idx > 0 && key.equals(pair.substring(0, idx))) {
				return java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
			}
		}
		return null;
	}

	private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(200, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}
}
