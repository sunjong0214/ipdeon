package com.ipdeon.auth;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.member.application.MemberLoginService;
import com.ipdeon.member.domain.Member;
import com.ipdeon.member.domain.MemberRepository;
import com.ipdeon.member.domain.Provider;
import com.ipdeon.member.domain.SocialIdentity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "KAKAO_CLIENT_ID=kakao-test", "KAKAO_CLIENT_SECRET=test",
        "GOOGLE_CLIENT_ID=google-test", "GOOGLE_CLIENT_SECRET=test"
})
@ActiveProfiles("oauth")
@EnabledIf("databaseAvailable")
class SocialLoginIntegrationTest extends MySqlTest {
    @TempDir static Path imageDirectory;
    private static HttpServer provider;
    private static RSAKey signingKey;
    private static volatile String kakaoInfo;
    private static volatile String googleToken;

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired MemberRepository members;
    private final HttpClient client = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("ipdeon.images.directory", () -> imageDirectory.toString());
        String prefix = "spring.security.oauth2.client.provider.";
        registry.add(prefix + "kakao.token-uri", () -> endpoint("/token"));
        registry.add(prefix + "kakao.user-info-uri", () -> endpoint("/user"));
        registry.add(prefix + "google.token-uri", () -> endpoint("/google"));
        registry.add(prefix + "google.jwk-set-uri", () -> endpoint("/keys"));
    }

    private static String endpoint(String path) {
        return "http://127.0.0.1:" + provider.getAddress().getPort() + path;
    }

    @BeforeAll
    static void startProvider() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("test").generate();
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/token", exchange -> respond(exchange, """
                {"access_token":"test","token_type":"bearer","expires_in":300}
                """));
        provider.createContext("/user", exchange -> respond(exchange, kakaoInfo));
        provider.createContext("/keys", exchange -> respond(exchange, new JWKSet(signingKey.toPublicJWK()).toString()));
        provider.createContext("/google", exchange -> respond(exchange, """
                {"access_token":"test","token_type":"bearer","expires_in":300,"id_token":"%s"}
                """.formatted(googleToken)));
        provider.start();
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        try (exchange) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    @AfterAll
    static void stopProvider() {
        if (provider != null) {
            provider.stop(0);
        }
    }

    @Test
    void firstLoginAndSubsequentLoginsUseOnlyProviderAndId() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        kakaoInfo = "{\"id\":" + id + ",\"email\":\"same@example.org\"}";
        String kakao = finish(start("kakao"));
        var me = get("/api/v1/me", kakao);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(header(me, "Cache-Control")).isEqualTo("no-store");
        assertThat(json.readTree(me.body()).get("provider").asString()).isEqualTo("KAKAO");
        assertThat(csrf(me)).isNotBlank();
        long kakaoId = memberId(Provider.KAKAO, id);
        var returning = finish(start("kakao"), false);
        assertThat(memberId(Provider.KAKAO, id)).isEqualTo(kakaoId);
        assertThat(json.readTree(get("/api/v1/clothes", returning).body()).get("items").size()).isZero();
        var google = google(id, "same@example.org");
        assertThat(json.readTree(get("/api/v1/me", google).body()).get("provider").asString()).isEqualTo("GOOGLE");
        long googleId = memberId(Provider.GOOGLE, id);
        assertThat(googleId).isNotEqualTo(kakaoId);
        returningGoogle(id, "changed@example.org");
        assertThat(memberId(Provider.GOOGLE, id)).isEqualTo(googleId);
        google("Ab" + id, "same@example.org");
        google("ab" + id, "same@example.org");
        assertThat(memberId(Provider.GOOGLE, "Ab" + id)).isNotEqualTo(memberId(Provider.GOOGLE, "ab" + id));
    }

    @Test
    void wardrobeRequiresAnActiveSessionAndUsesTheAuthenticatedMember() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        kakaoInfo = "{\"id\":" + id + "}";
        String kakao = finish(start("kakao"));
        var create = request("/api/v1/clothes", kakao)
                .header("X-CSRF-TOKEN", csrf(get("/api/v1/me", kakao)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"name":"회색 출근 니트","category":"TOP","brand":null,"sizeLabel":null,
                         "productUrl":null,"measurements":{},"fitStatus":"UNRATED","dissatisfactionReason":null}
                        """)).build();
        var created = client.send(create, HttpResponse.BodyHandlers.ofString());
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(header(created, "Location")).isEqualTo("/api/v1/clothes/" + json.readTree(created.body()).get("id").asLong());
        var list = get("/api/v1/clothes", kakao);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(list.body()).contains("회색 출근 니트");
        assertThat(logout(kakao, csrf(get("/api/v1/me", kakao))).statusCode()).isEqualTo(204);
        assertWardrobeUnauthorized(kakao);
        assertWardrobeUnauthorized(null);

        String google = google(id, "same@example.org");
        var empty = get("/api/v1/clothes", google);
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(json.readTree(empty.body()).get("items").size()).isZero();
        age(memberId(Provider.GOOGLE, id), 7);
        assertWardrobeUnauthorized(google);
    }

    @Test
    void returningMemberKeepsClothesWithoutSignupNotice() throws Exception {
        String id = UUID.randomUUID().toString();
        var first = google(id, "existing@example.org");
        var token = csrf(get("/api/v1/me", first));
        var create = request("/api/v1/clothes", first).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"가을 니트\",\"category\":\"TOP\"}")).build();
        assertThat(client.send(create, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(201);
        assertThat(logout(first, token).statusCode()).isEqualTo(204);
        var next = returningGoogle(id, "existing@example.org");
        assertThat(get("/api/v1/clothes", next).body()).contains("가을 니트");
    }

    @Test
    void clothingStaysDeletedAfterSigningInAgain() throws Exception {
        String id = UUID.randomUUID().toString();
        String cookie = google(id, "wardrobe@example.org");
        String token = csrf(get("/api/v1/me", cookie));
        var create = request("/api/v1/clothes", cookie).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"니트\",\"category\":\"TOP\"}")).build();
        String path = header(client.send(create, HttpResponse.BodyHandlers.ofString()), "Location");
        var patch = request(path, cookie).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"name\":\"겨울 니트\"}")).build();
        assertThat(client.send(patch, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);
        assertThat(get(path, cookie).body()).contains("겨울 니트");
        var delete = request(path, cookie).header("X-CSRF-TOKEN", token).DELETE().build();
        assertThat(client.send(delete, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(204);
        assertThat(logout(cookie, token).statusCode()).isEqualTo(204);
        String next = returningGoogle(id, "wardrobe@example.org");
        assertThat(get(path, next).statusCode()).isEqualTo(404);
        assertThat(json.readTree(get("/api/v1/clothes", next).body()).get("items").size()).isZero();
        String nextToken = csrf(get("/api/v1/me", next));
        age(memberId(Provider.GOOGLE, id), 7);
        assertThat(get(path, next).statusCode()).isEqualTo(401);
        for (String method : new String[]{"PATCH", "DELETE"}) {
            var expired = request(path, next).header("X-CSRF-TOKEN", nextToken)
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString("{}")).build();
            assertThat(client.send(expired, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        }
    }

    @Test
    void realMultipartLimitsAndAuthenticatedPhotoLifecycle() throws Exception {
        String cookie = google(UUID.randomUUID().toString(), "photo@example.org");
        String token = csrf(get("/api/v1/me", cookie));
        String list = "/api/v1/clothes";
        String data = "{\"name\":\"니트\",\"category\":\"TOP\"}";
        var encoded = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "jpg", encoded);
        byte[] photo = Arrays.copyOf(encoded.toByteArray(), 5 * 1024 * 1024);
        byte[] oversized = Arrays.copyOf(photo, photo.length + 1);
        var created = upload("POST", list, cookie, token, data, photo);
        assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
        String path = header(created, "Location");
        String url = path + "/image";
        assertThat(json.readTree(created.body()).get("imageUrl").asString()).isEqualTo(url);
        assertThat(get(list, cookie).body()).contains(url);
        var downloaded = client.send(request(url, cookie).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(downloaded.statusCode()).isEqualTo(200);
        assertThat(downloaded.body()).isEqualTo(photo);
        for (String target : List.of(list, path)) {
            String method = target.equals(list) ? "POST" : "PATCH";
            var tooLarge = upload(method, target, cookie, token, data, oversized);
            assertThat(tooLarge.statusCode()).as(tooLarge.body()).isEqualTo(413);
            assertThat(header(tooLarge, "Content-Type")).startsWith("application/problem+json");
            assertThat(json.readTree(tooLarge.body()).get("code").asString()).isEqualTo("IMAGE_TOO_LARGE");
            assertThat(upload(method, target, cookie, "invalid", data, encoded.toByteArray()).statusCode()).isEqualTo(403);
        }
        assertThat(upload("PATCH", path, cookie, token, "{}", encoded.toByteArray()).statusCode()).isEqualTo(200);
        assertThat(client.send(request(url, cookie).GET().build(), HttpResponse.BodyHandlers.ofByteArray()).body())
                .isEqualTo(encoded.toByteArray());
        assertThat(logout(cookie, token).statusCode()).isEqualTo(204);
        assertThat(get(url, cookie).statusCode()).isEqualTo(401);
        assertThat(upload("PATCH", path, cookie, token, "{}", encoded.toByteArray()).statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> upload(String method, String path, String cookie, String token,
                                        String data, byte[] photo) throws Exception {
        var body = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString("--testBoundary\r\nContent-Disposition: form-data; name=\"data\"\r\n"
                        + "Content-Type: application/json\r\n\r\n" + data + "\r\n--testBoundary\r\n"
                        + "Content-Disposition: form-data; name=\"image\"; filename=\"photo.jpg\"\r\n"
                        + "Content-Type: image/jpeg\r\n\r\n"),
                HttpRequest.BodyPublishers.ofByteArray(photo),
                HttpRequest.BodyPublishers.ofString("\r\n--testBoundary--\r\n"));
        var request = request(path, cookie).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "multipart/form-data; boundary=testBoundary").method(method, body).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void assertWardrobeUnauthorized(String cookie) throws Exception {
        var result = get("/api/v1/clothes", cookie);
        assertThat(result.statusCode()).isEqualTo(401);
        assertThat(json.readTree(result.body()).get("code").asString()).isEqualTo("AUTH_REQUIRED");
    }

    @Test
    void rejectsMissingOrMismatchedStateAndMissingIdentifier() throws Exception {
        var wrongProvider = start("google");
        String id = UUID.randomUUID().toString();
        sign(wrongProvider, id, "same@example.org");
        assertFailed(get("/login/oauth2/code/kakao?code=example&state=" + wrongProvider.state(), wrongProvider.cookie()));
        assertThat(members.find(new SocialIdentity(Provider.GOOGLE, id))).isEmpty();
        var flow = start("kakao");
        assertFailed(get(flow.callback() + "?code=example", flow.cookie()));
        assertFailed(get(flow.callback() + "?code=example&state=wrong", flow.cookie()));
        kakaoInfo = "{\"email\":\"same@example.org\"}";
        assertFailed(callback(flow, "code=example"));
        assertThat(get("/api/v1/me", flow.cookie()).statusCode()).isEqualTo(401);
        var google = start("google");
        sign(google, null, "same@example.org");
        assertFailed(callback(google, "code=example"));
        assertThat(get("/api/v1/me", google.cookie()).statusCode()).isEqualTo(401);
    }

    @Test
    void onlyExplicitUserCancellationWithValidStateIsSilent() throws Exception {
        var flow = start("kakao");
        String denial = "error=access_denied&error_description=User%20denied%20access";
        assertFailed(get(flow.callback() + "?state=wrong&" + denial, flow.cookie()));
        var redirect = location(callback(flow, denial));
        assertThat(redirect.getPath()).isEqualTo("/");
        assertThat(redirect.getQuery()).isNull();
        assertFailed(callback(start("google"), "error=access_denied"));
        assertFailed(callback(start("kakao"), "error=access_denied"));
    }

    @Test
    void onlyAuthenticatedRequestsRenewTheSessionAndExpiredCookiesCannotRestoreIt() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        String cookie = google(id, "login@example.org");
        long member = memberId(Provider.GOOGLE, id);
        age(member, 6);
        long beforeHealth = expiry(member);
        assertThat(get("/actuator/health", cookie).statusCode()).isEqualTo(200);
        assertThat(expiry(member)).isEqualTo(beforeHealth);
        var renewed = get("/api/v1/me", cookie);
        assertThat(renewed.statusCode()).isEqualTo(200);
        assertThat(header(renewed, "Set-Cookie")).contains(cookie, "Max-Age=604800", "HttpOnly", "SameSite=Lax");
        assertThat(expiry(member)).isGreaterThan(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(6));
        age(member, 7);
        var expired = get("/api/v1/me", cookie);
        assertThat(expired.statusCode()).isEqualTo(401);
        assertThat(expired.body()).contains("AUTH_REQUIRED");
        assertThat(expired.headers().allValues("Set-Cookie")).noneMatch(value -> value.contains("Max-Age=604800"));
    }

    @Test
    void csrfFailurePreservesSessionAndLogoutOnlyInvalidatesCurrentDevice() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        String pc = google(id, "test@example.org");
        String phone = returningGoogle(id, "test@example.org");
        assertThat(logout(null, null).statusCode()).isEqualTo(401);
        var forbidden = logout(pc, null);
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(forbidden.body()).contains("INVALID_CSRF");
        var current = get("/api/v1/me", pc);
        assertThat(current.statusCode()).isEqualTo(200);
        var result = logout(pc, csrf(current));
        assertThat(result.statusCode()).isEqualTo(204);
        assertThat(result.body()).isEmpty();
        assertThat(result.headers().allValues("Set-Cookie")).singleElement().asString().contains("Max-Age=0");
        assertThat(get("/api/v1/me", pc).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/me", phone).statusCode()).isEqualTo(200);
    }

    @ParameterizedTest
    @CsvSource({"KAKAO, 2", "GOOGLE, 2", "GOOGLE, 10"})
    void concurrentFirstSessionReadsUseTheTokenSavedByLogin(Provider provider, int count) throws Exception {
        // 로그아웃은 세션을 종료하므로 응답별로 독립된 로그인에서 유효성을 확인한다.
        for (int index = 0; index < count; index++) {
            String id = Long.toString(ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE));
            String cookie = switch (provider) {
                case KAKAO -> {
                    kakaoInfo = "{\"id\":" + id + "}";
                    yield finish(start("kakao"));
                }
                case GOOGLE -> google(id, "test@example.org");
            };
            long member = memberId(provider, id);
            byte[] before = storedCsrf(member);
            assertThat(before).isNotEmpty();

            var responses = concurrentSessionReads(cookie, count);
            for (var response : responses) {
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(json.readTree(response.body()).get("provider").asString()).isEqualTo(provider.name());
                assertThat(csrf(response)).isNotBlank();
            }
            assertThat(Arrays.equals(before, storedCsrf(member))).as("세션의 CSRF 속성 유지").isTrue();
            assertThat(logout(cookie, csrf(responses.get(index))).statusCode()).isEqualTo(204);
        }
    }

    private byte[] storedCsrf(long member) {
        // 테스트마다 새 회원을 사용한다. queryForObject는 정확히 한 행이어야 성공한다.
        return jdbc.queryForObject("""
                SELECT a.ATTRIBUTE_BYTES
                FROM SPRING_SESSION_ATTRIBUTES a
                JOIN SPRING_SESSION s ON s.PRIMARY_ID = a.SESSION_PRIMARY_ID
                WHERE s.PRINCIPAL_NAME = ? AND a.ATTRIBUTE_NAME = ?
                """, byte[].class, Long.toString(member), HttpSessionCsrfTokenRepository.class.getName() + ".CSRF_TOKEN");
    }

    private List<HttpResponse<String>> concurrentSessionReads(String cookie, int count) throws Exception {
        var ready = new CyclicBarrier(count);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var pending = new ArrayList<Future<HttpResponse<String>>>();
            for (int i = 0; i < count; i++) {
                pending.add(pool.submit(() -> {
                    ready.await(5, TimeUnit.SECONDS);
                    return get("/api/v1/me", cookie);
                }));
            }
            var results = new ArrayList<HttpResponse<String>>();
            for (var request : pending) {
                results.add(request.get(10, TimeUnit.SECONDS));
            }
            return results;
        }
    }

    @Test
    void reauthenticationReplacesThePreviousCsrfToken() throws Exception {
        String id = UUID.randomUUID().toString();
        String previous = google(id, "test@example.org");
        String oldToken = csrf(get("/api/v1/me", previous));
        var flow = start("google", previous);
        sign(flow, id, "test@example.org");
        String current = finish(flow, false);

        var forbidden = logout(current, oldToken);
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(forbidden.body()).contains("INVALID_CSRF");
        var me = get("/api/v1/me", current);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(logout(current, csrf(me)).statusCode()).isEqualTo(204);
    }

    @Test
    void concurrentFirstLoginsResolveTheSameCommittedMember() throws Exception {
        var identity = new SocialIdentity(Provider.GOOGLE, UUID.randomUUID().toString());
        var bothRead = new CyclicBarrier(2);
        var service = new MemberLoginService(new MemberRepository() {
            public Optional<Member> find(SocialIdentity key) {
                var existing = members.find(key);
                if (existing.isEmpty()) {
                    try {
                        bothRead.await(5, TimeUnit.SECONDS);
                    } catch (Exception ex) {
                        throw new AssertionError(ex);
                    }
                }
                return existing;
            }

            public Member create(SocialIdentity key) {
                return members.create(key);
            }
        });
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> service.login(identity));
            var second = pool.submit(() -> service.login(identity));
            var a = first.get();
            var b = second.get();
            assertThat(a.member()).isEqualTo(b.member());
            assertThat(a.created()).isNotEqualTo(b.created());
            assertThat(memberId(Provider.GOOGLE, identity.userId())).isEqualTo(a.member().id());
        }
    }

    private long expiry(long member) {
        return jdbc.queryForObject("SELECT EXPIRY_TIME FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?",
                Long.class, Long.toString(member));
    }

    private void age(long member, int days) {
        long last = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days);
        assertThat(jdbc.update("UPDATE SPRING_SESSION SET LAST_ACCESS_TIME=?, EXPIRY_TIME=? WHERE PRINCIPAL_NAME=?",
                last, last + TimeUnit.DAYS.toMillis(7), Long.toString(member))).isOne();
    }

    private long memberId(Provider provider, String id) {
        return jdbc.queryForObject("SELECT id FROM members WHERE provider=? AND provider_user_id=?",
                Long.class, provider.name(), id);
    }

    private record Login(String callback, String cookie, String state, String nonce) {
    }

    private Login start(String registration) throws Exception {
        return start(registration, null);
    }

    private Login start(String registration, String existingCookie) throws Exception {
        var start = get("/oauth2/authorization/" + registration, existingCookie);
        var parameters = UriComponentsBuilder.fromUri(location(start)).build().getQueryParams();
        String callback = "/login/oauth2/code/" + registration;
        assertThat(URLDecoder.decode(parameters.getFirst("redirect_uri"), StandardCharsets.UTF_8)).endsWith(callback);
        assertThat(parameters.getFirst("state")).isNotBlank();
        String session = start.headers().firstValue("Set-Cookie").isPresent() ? cookie(start) : existingCookie;
        assertThat(session).isNotBlank();
        return new Login(callback, session, parameters.getFirst("state"), parameters.getFirst("nonce"));
    }

    private String google(String id, String email) throws Exception {
        var flow = start("google");
        sign(flow, id, email);
        return finish(flow);
    }

    private String returningGoogle(String id, String email) throws Exception {
        var flow = start("google");
        sign(flow, id, email);
        return finish(flow, false);
    }

    private void sign(Login flow, String id, String email) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com")
                .audience("google-test").subject(id).claim("email", email).claim("nonce", flow.nonce())
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        googleToken = jwt.serialize();
    }

    private String finish(Login flow) throws Exception {
        return finish(flow, true);
    }

    private String finish(Login flow, boolean created) throws Exception {
        var result = callback(flow, "code=example");
        URI redirect = location(result);
        assertThat(redirect.getPath()).isEqualTo("/");
        assertThat(redirect.getQuery()).isEqualTo(created ? "login=created" : null);
        assertThat(cookie(result)).isNotEqualTo(flow.cookie());
        return cookie(result);
    }

    private HttpResponse<String> callback(Login flow, String query) throws Exception {
        return get(flow.callback() + "?state=" + flow.state() + "&" + query, flow.cookie());
    }

    private static void assertFailed(HttpResponse<String> result) {
        assertThat(location(result).getQuery()).isEqualTo("login=failed");
    }

    private static URI location(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(302);
        return URI.create(header(response, "Location"));
    }

    private static String header(HttpResponse<String> response, String name) {
        return response.headers().firstValue(name).orElseThrow();
    }

    private static String cookie(HttpResponse<String> response) {
        return header(response, "Set-Cookie").split(";")[0];
    }

    private String csrf(HttpResponse<String> me) {
        return json.readTree(me.body()).get("csrfToken").asString();
    }

    private HttpResponse<String> get(String path, String cookie) throws Exception {
        return client.send(request(path, cookie).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> logout(String cookie, String csrf) throws Exception {
        var request = request("/api/v1/logout", cookie);
        if (csrf != null) {
            request.header("X-CSRF-TOKEN", csrf);
        }
        return client.send(request.POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path, String cookie) {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        return cookie == null ? request : request.header("Cookie", cookie);
    }

    private HttpResponse<String> withdraw(String cookie, String token) throws Exception {
        var req = request("/api/v1/me", cookie).header("X-CSRF-TOKEN", token).DELETE().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test void S01() throws Exception {
        var pc = google(UUID.randomUUID().toString(), "pc@example.org");
        var result = withdraw(pc, csrf(get("/api/v1/me", pc)));
        assertThat(result.statusCode()).as(result.body()).isEqualTo(204);
        assertThat(result.body()).isEmpty();
        assertThat(result.headers().allValues("Set-Cookie")).singleElement().asString().contains("Max-Age=0");
    }

    @Test void S02() throws Exception {
        String id = UUID.randomUUID().toString();
        var pc = google(id, "pc@example.org");
        var phone = returningGoogle(id, "pc@example.org");
        assertThat(withdraw(pc, csrf(get("/api/v1/me", pc))).statusCode()).isEqualTo(204);
        for (var cookie : List.of(pc, phone)) {
            assertThat(get("/api/v1/me", cookie).statusCode()).isEqualTo(401);
            assertWardrobeUnauthorized(cookie);
            assertThat(get("/api/v1/saved-products", cookie).statusCode()).isEqualTo(401);
        }
    }

    @Test void S03() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        kakaoInfo = "{\"id\":" + id + ",\"email\":\"same@example.org\"}";
        var kakao = finish(start("kakao"));
        var google = google(id, "same@example.org");
        long other = memberId(Provider.GOOGLE, id);
        jdbc.update("INSERT INTO saved_products(member_id,name,category,created_at,updated_at) VALUES(?,'니트','TOP',NOW(),NOW())", other);
        assertThat(withdraw(kakao, csrf(get("/api/v1/me", kakao))).statusCode()).isEqualTo(204);
        assertThat(get("/api/v1/me", google).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/saved-products", google).body()).contains("니트");
    }

    @Test void S04() throws Exception {
        String id = UUID.randomUUID().toString();
        var first = google(id, "again@example.org");
        var token = csrf(get("/api/v1/me", first));
        assertThat(withdraw(first, token).statusCode()).isEqualTo(204);
        var second = google(id, "again@example.org");
        assertThat(withdraw(first, token).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/me", second).statusCode()).isEqualTo(200);
    }

    @Test void R01() throws Exception {
        String id = UUID.randomUUID().toString();
        var pc = google(id, "new@example.org");
        long old = memberId(Provider.GOOGLE, id);
        jdbc.update("INSERT INTO saved_products(member_id,name,category,created_at,updated_at) VALUES(?,'니트','TOP',NOW(),NOW())", old);
        assertThat(withdraw(pc, csrf(get("/api/v1/me", pc))).statusCode()).isEqualTo(204);
        var fresh = google(id, "new@example.org");
        assertThat(memberId(Provider.GOOGLE, id)).isNotEqualTo(old);
        for (String path : List.of("/api/v1/clothes", "/api/v1/saved-products")) {
            var response = get(path, fresh);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(json.readTree(response.body()).get("items").size()).isZero();
        }
    }

    @Test void R02() throws Exception {
        String id = Long.toString(System.currentTimeMillis());
        kakaoInfo = "{\"id\":" + id + "}";
        var pc = finish(start("kakao"));
        long old = memberId(Provider.KAKAO, id);
        var token = csrf(get("/api/v1/me", pc));
        var create = request("/api/v1/clothes", pc).header("X-CSRF-TOKEN", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"니트\",\"category\":\"TOP\"}")).build();
        var path = header(client.send(create, HttpResponse.BodyHandlers.ofString()), "Location");
        assertThat(withdraw(pc, token).statusCode()).isEqualTo(204);
        var fresh = finish(start("kakao"));
        assertThat(memberId(Provider.KAKAO, id)).isNotEqualTo(old);
        assertThat(get(path, fresh).statusCode()).isEqualTo(404);
    }

    @Test void C02() throws Exception {
        var pc = google(UUID.randomUUID().toString(), "twice@example.org");
        var token = csrf(get("/api/v1/me", pc));
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> call = () -> {
                barrier.await(5, TimeUnit.SECONDS);
                return withdraw(pc, token).statusCode();
            };
            var first = pool.submit(call);
            var second = pool.submit(call);
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 401);
        }
    }

    @MockitoSpyBean
    ImageStorage files;

    @Test void C03() throws Exception {
        String id = UUID.randomUUID().toString();
        var pc = google(id, "upload@example.org");
        var phone = returningGoogle(id, "upload@example.org");
        var token = csrf(get("/api/v1/me", pc));
        var otherToken = csrf(get("/api/v1/me", phone));
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var encoded = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "jpg", encoded);
        var key = new AtomicReference<String>();
        doAnswer(call -> {
            key.set(call.getArgument(0));
            entered.countDown();
            if (!resume.await(8, TimeUnit.SECONDS)) throw new IllegalStateException();
            return call.callRealMethod();
        }).when(files).save(anyString(), any());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var upload = pool.submit(() -> upload("POST", "/api/v1/clothes", pc, token,
                    "{\"name\":\"옷\",\"category\":\"TOP\"}", encoded.toByteArray()));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            var deletion = pool.submit(() -> withdraw(phone, otherToken));
            try {
                assertThatThrownBy(() -> deletion.get(250, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
            } finally {
                resume.countDown();
            }
            assertThat(upload.get().statusCode()).isEqualTo(201);
            assertThat(deletion.get().statusCode()).isEqualTo(204);
            assertThat(imageDirectory.resolve(key.get())).doesNotExist();
        }
    }

    @Test void C04() throws Exception {
        String id = UUID.randomUUID().toString();
        var pc = google(id, "race@example.org");
        var phone = returningGoogle(id, "race@example.org");
        var token = csrf(get("/api/v1/me", pc));
        var otherToken = csrf(get("/api/v1/me", phone));
        long member = memberId(Provider.GOOGLE, id);
        String key = UUID.randomUUID().toString().replace("-", "") + ".jpg";
        jdbc.update("INSERT INTO clothes(member_id,name,category,fit_status,image_key,created_at,updated_at) VALUES(?,'옷','TOP','LIKE',?,NOW(),NOW())", member, key);
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            if (!resume.await(8, TimeUnit.SECONDS)) throw new IllegalStateException();
            return call.callRealMethod();
        }).when(files).quarantine(key);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var deletion = pool.submit(() -> withdraw(pc, token));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            var create = request("/api/v1/clothes", phone).header("X-CSRF-TOKEN", otherToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"옷\",\"category\":\"TOP\"}")).build();
            var write = pool.submit(() -> client.send(create, HttpResponse.BodyHandlers.ofString()));
            try {
                assertThatThrownBy(() -> write.get(250, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
            } finally {
                resume.countDown();
            }
            assertThat(deletion.get().statusCode()).isEqualTo(204);
            assertThat(write.get().statusCode()).isEqualTo(401);
        }
    }
}
