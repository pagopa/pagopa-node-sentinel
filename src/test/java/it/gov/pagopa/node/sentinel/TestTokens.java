package it.gov.pagopa.node.sentinel;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/** Signed Entra-like access tokens for integration tests; keys are generated per JVM. */
final class TestTokens {

  static final String ISSUER = "https://login.microsoftonline.com/test-tenant/v2.0";
  static final String AUDIENCE = "api://pagopa-node-sentinel-test";
  private static final String KEY_ID = "test-key";
  private static final RSAKey KEY = generate();
  private static final RSAKey FORGED_KEY = generate();

  private TestTokens() {}

  static String jwks() {
    return new JWKSet(KEY.toPublicJWK()).toString();
  }

  static String valid(String... roles) {
    return sign(claims(roles).build(), KEY);
  }

  static String withAudience(String audience, String... roles) {
    return sign(claims(roles).audience(audience).build(), KEY);
  }

  static String withIssuer(String issuer, String... roles) {
    return sign(claims(roles).issuer(issuer).build(), KEY);
  }

  static String expired(String... roles) {
    Instant past = Instant.now().minusSeconds(3600);
    return sign(
        claims(roles)
            .issueTime(Date.from(past.minusSeconds(600)))
            .expirationTime(Date.from(past))
            .build(),
        KEY);
  }

  static String forged(String... roles) {
    return sign(claims(roles).build(), FORGED_KEY);
  }

  private static JWTClaimsSet.Builder claims(String... roles) {
    Instant now = Instant.now();
    return new JWTClaimsSet.Builder()
        .issuer(ISSUER)
        .audience(AUDIENCE)
        .subject("operator-subject")
        .claim("oid", "00000000-0000-0000-0000-000000000001")
        .claim("roles", List.of(roles))
        .issueTime(Date.from(now))
        .expirationTime(Date.from(now.plusSeconds(600)));
  }

  private static String sign(JWTClaimsSet claims, RSAKey key) {
    try {
      var jwt =
          new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY_ID).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  private static RSAKey generate() {
    try {
      return new RSAKeyGenerator(2048).keyID(KEY_ID).generate();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }
}

