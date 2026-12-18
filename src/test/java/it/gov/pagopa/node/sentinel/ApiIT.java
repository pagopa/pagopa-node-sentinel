package it.gov.pagopa.node.sentinel;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.github.tomakehurst.wiremock.WireMockServer;
import it.gov.pagopa.node.probe.ProbeController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the API integration tests: full context, MockMvc, the probe controller and a WireMock
 * server publishing the signing keys of {@link TestTokens}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ProbeController.class, PostgresTestConfiguration.class})
abstract class ApiIT {

  private static final WireMockServer JWKS_SERVER = startJwksServer();

  @Autowired protected MockMvc mvc;

  @DynamicPropertySource
  static void securityProperties(DynamicPropertyRegistry registry) {
    registry.add("sentinel.security.jwk-set-uri", () -> JWKS_SERVER.baseUrl() + "/keys");
  }

  protected static String bearer(String token) {
    return "Bearer " + token;
  }

  private static WireMockServer startJwksServer() {
    var server = new WireMockServer(options().dynamicPort());
    server.start();
    server.stubFor(get("/keys").willReturn(okJson(TestTokens.jwks())));
    Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    return server;
  }
}

