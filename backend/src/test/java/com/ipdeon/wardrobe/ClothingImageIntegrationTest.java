package com.ipdeon.wardrobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageDeletionService;
import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.image.infrastructure.ImageDeletionScheduler;
import com.ipdeon.image.infrastructure.PendingImageDeletionEntity;
import com.ipdeon.image.infrastructure.PendingImageDeletionRepository;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class ClothingImageIntegrationTest extends MySqlTest {
    private static final String LIST = "/api/v1/clothes";
    private static final String CREATE = "{\"name\":\"회색 니트\",\"category\":\"TOP\",\"brand\":\"입던\",\"measurements\":{\"lengthCm\":66}}";
    private static final String REMOVE = "{\"removeImage\":true}";
    @TempDir static Path directory;

    @DynamicPropertySource
    static void images(DynamicPropertyRegistry registry) {
        registry.add("ipdeon.images.directory", () -> directory.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    private ImageDeletionScheduler scheduler;
    @Autowired ImageDeletionService deletions;
    @MockitoSpyBean ImageStorage storage;
    @MockitoSpyBean PendingImageDeletionRepository pending;

    private long member;
    private long other;
    private long id;
    private String path;
    private String url;

    @BeforeEach
    void setUp() {
        member = addMember();
        other = addMember();
        // 다른 검증 프로세스의 대기 행을 이 테스트의 임시 저장소에서 처리하지 않는다.
        var scopedDeletions = mock(ImageDeletionService.class);
        doAnswer(call -> {
            long task = call.getArgument(0);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM pending_image_deletions WHERE id=? AND member_id=?",
                    Integer.class, task, member) == 1) {
                deletions.attempt(task);
            }
            return null;
        }).when(scopedDeletions).attempt(anyLong());
        scheduler = new ImageDeletionScheduler(pending, scopedDeletions, jdbc);
        jdbc.update("""
                INSERT INTO clothes(member_id,name,category,brand,created_at,updated_at)
                VALUES (?, '회색 니트', 'TOP', '입던', '2025-01-01', '2025-01-01')
                """, member);
        id = jdbc.queryForObject("SELECT id FROM clothes WHERE member_id=?", Long.class, member);
        jdbc.update("INSERT INTO clothing_measurements(clothing_id,part,method,value_cm) VALUES (?,'LENGTH','LENGTH',66)", id);
        path = LIST + "/" + id;
        url = path + "/image";
    }

    private long addMember() {
        String uid = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES ('GOOGLE',?,NOW(),NOW())", uid);
        return jdbc.queryForObject("SELECT id FROM members WHERE provider_user_id=?", Long.class, uid);
    }

    @AfterEach
    void cleanup() throws IOException {
        jdbc.update("DELETE FROM pending_image_deletions WHERE member_id IN (?,?)", member, other);
        jdbc.update("DELETE FROM clothing_measurements WHERE clothing_id IN (SELECT id FROM clothes WHERE member_id IN (?,?))", member, other);
        jdbc.update("DELETE FROM clothes WHERE member_id IN (?,?)", member, other);
        jdbc.update("DELETE FROM members WHERE id IN (?,?)", member, other);
        try (var files = Files.list(directory)) {
            for (Path file : files.toList()) Files.delete(file);
        }
    }

    private RequestPostProcessor as(long owner) {
        return oauth2Login().attributes(attributes -> attributes.put("memberId", owner));
    }

    private static byte[] photo(String type) throws IOException {
        if (type.equals("webp")) {
            // 4 × 3 WebP
            return Base64.getDecoder().decode("UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoEAAMAAUAmJaACdLoB+AADsAD+82mX/mwIGaH0wf+mkeNI8aR8poAA");
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), type, bytes);
        return bytes.toByteArray();
    }

    private static MockPart data(String body) {
        return new MockPart("data", null, body.getBytes(UTF_8), MediaType.APPLICATION_JSON);
    }

    private static MockPart file(String type, byte[] content) {
        return new MockPart("image", "same-name.jpg", content, MediaType.parseMediaType("image/" + type));
    }

    private ResultActions parts(long owner, String target, MockPart... parts) throws Exception {
        var method = target.equals(LIST) ? HttpMethod.POST : HttpMethod.PATCH;
        return mvc.perform(multipart(method, target).part(parts).with(as(owner)).with(csrf().asHeader()));
    }

    private ResultActions replace(String type) throws Exception {
        return parts(member, path, data("{}"), file(type, photo(type)));
    }

    private ResultActions update(String body) throws Exception {
        return mvc.perform(patch(path).contentType(MediaType.APPLICATION_JSON).content(body)
                .with(as(member)).with(csrf().asHeader()));
    }

    private ResultActions remove() throws Exception {
        return mvc.perform(delete(path).with(as(member)).with(csrf().asHeader()));
    }

    private Map<String, Object> row() {
        return jdbc.queryForMap("SELECT * FROM clothes WHERE id=?", id);
    }

    private String key() {
        return (String) row().get("image_key");
    }

    private String attach() throws Exception {
        replace("png").andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url));
        assertThat(tasks()).isEmpty();
        return key();
    }

    private List<String> tasks() {
        return jdbc.queryForList("SELECT image_key FROM pending_image_deletions WHERE member_id=? ORDER BY id",
                String.class, member);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "webp"})
    void uploadReturnsPrivatePathAndOnlyImageGetReadsFile(String type) throws Exception {
        byte[] bytes = photo(type);
        var response = parts(member, LIST, data(CREATE), file(type, bytes)).andExpect(status().isCreated());
        String item = response.andReturn().getResponse().getHeader("Location");
        response.andExpect(jsonPath("$.imageUrl").value(item + "/image"));
        mvc.perform(get(LIST).with(as(member))).andExpect(jsonPath("$.items[0].imageUrl").value(item + "/image"));
        mvc.perform(get(item).with(as(member))).andExpect(jsonPath("$.imageUrl").value(item + "/image"))
                .andExpect(jsonPath("$.imageKey").doesNotHaveJsonPath());
        verify(storage, never()).read(anyString());
        mvc.perform(get(item + "/image").with(as(member))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().contentType("image/" + type))
                .andExpect(content().bytes(bytes));
        assertThat(directory).isDirectoryContaining(p -> !p.endsWith("same-name.jpg"));
        assertThat(tasks()).isEmpty();
    }

    static Stream<Arguments> invalidFiles() throws IOException {
        return Stream.of(
                arguments("gif", photo("gif")), arguments("heic", "....ftypheic".getBytes(UTF_8)),
                arguments("jpeg", "text".getBytes(UTF_8)), arguments("jpeg", photo("png")),
                arguments("jpeg", Arrays.copyOf(photo("jpeg"), photo("jpeg").length - 2)),
                arguments("png", Arrays.copyOf(photo("png"), photo("png").length - 1)),
                arguments("png", Arrays.copyOf(photo("png"), 20)), arguments("webp", Arrays.copyOf(photo("webp"), 22)));
    }

    @ParameterizedTest
    @MethodSource("invalidFiles")
    void invalidImageDoesNotModifyClothing(String type, byte[] bytes) throws Exception {
        String first = attach();
        var before = row();
        parts(member, path, data("{\"name\":\"겨울\"}"), file(type, bytes)).andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        assertThat(row()).isEqualTo(before);
        assertThat(directory.resolve(first)).exists();
    }

    @Test
    void rejectsMalformedPartsAndConflictingChanges() throws Exception {
        var img = file("png", photo("png"));
        var info = data("{}");
        var before = row();
        for (MockPart[] invalid : List.of(new MockPart[]{info}, new MockPart[]{img},
                new MockPart[]{info, file("png", new byte[0])}, new MockPart[]{info, img, img},
                new MockPart[]{info, info, img}, new MockPart[]{info, img, new MockPart("extra", new byte[1])},
                new MockPart[]{data("{"), img}, new MockPart[]{data(REMOVE), img},
                new MockPart[]{data("{\"measurements\":{\"lengthCm\":54.55}}"), img})) {
            parts(member, path, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        parts(member, path, new MockPart("data", null, "{}".getBytes(UTF_8), MediaType.TEXT_PLAIN), img)
                .andExpect(status().isUnsupportedMediaType());
        update("{\"removeImage\":null}").andExpect(status().isBadRequest());
        update("{\"removeImage\":\"true\"}").andExpect(status().isBadRequest());
        update(REMOVE).andExpect(status().isOk());
        assertThat(row()).isEqualTo(before);
        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void patchKeepsReplacesAndDetachesPhotosIndependently() throws Exception {
        String first = attach();
        var before = row();
        update("{}").andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url));
        update("{\"removeImage\":false}").andExpect(status().isOk());
        assertThat(row()).isEqualTo(before);
        update("{\"name\":\"겨울\"}").andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url));
        assertThat(key()).isEqualTo(first);
        jdbc.update("UPDATE clothes SET updated_at='2025-01-01' WHERE id=?", id);
        replace("jpeg").andExpect(status().isOk()).andExpect(jsonPath("$.name").value("겨울"));
        assertThat(row().get("updated_at")).isNotEqualTo(row().get("created_at"));
        String second = key();
        assertThat(directory.resolve(first)).doesNotExist();
        assertThat(directory.resolve(second)).exists();
        parts(member, path, data("{\"name\":\"봄\",\"brand\":null}"), file("png", photo("png")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.brand").value(nullValue()))
                .andExpect(jsonPath("$.measurements.lengthCm").value(66.0));
        assertThat(directory.resolve(second)).doesNotExist();
        update("{\"name\":\"가을\",\"removeImage\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(nullValue())).andExpect(jsonPath("$.name").value("가을"));
        assertThat(key()).isNull();
        assertThat(directory).isEmptyDirectory();
        assertThat(tasks()).isEmpty();
        mvc.perform(get(url).with(as(member))).andExpect(status().isNotFound());
    }

    @Test
    void onlyActiveOwnerCanReadOrModifyPhotos() throws Exception {
        var img = file("png", photo("png"));
        mvc.perform(get(url).with(as(member))).andExpect(status().isNotFound());
        String first = attach();
        clearInvocations(storage);
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        for (String bad : List.of("0", "-1", "abc")) {
            mvc.perform(get(LIST + "/" + bad + "/image").with(as(member))).andExpect(status().isBadRequest());
        }
        mvc.perform(patch(path).content(REMOVE).contentType(MediaType.APPLICATION_JSON).with(as(member)))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PATCH, path).part(data("{}"), img).with(as(member)))
                .andExpect(status().isForbidden());
        for (String target : List.of(path, LIST + "/" + Long.MAX_VALUE)) {
            mvc.perform(get(target + "/image").with(as(other))).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
            parts(other, target, data("{}"), img).andExpect(status().isNotFound());
            mvc.perform(patch(target).with(as(other)).with(csrf().asHeader()).content(REMOVE)
                    .contentType(MediaType.APPLICATION_JSON)).andExpect(status().isNotFound());
        }
        verifyNoInteractions(storage);
        remove().andExpect(status().isNoContent());
        assertThat(row().get("deleted_at")).isNotNull();
        assertThat(key()).isNull();
        assertThat(directory.resolve(first)).doesNotExist();
        mvc.perform(get(url).with(as(member))).andExpect(status().isNotFound());
        replace("jpeg").andExpect(status().isNotFound());
        verify(storage, never()).save(anyString(), any());
        verify(storage, never()).read(anyString());
    }

    @Test
    void readRechecksConnectionOnStorageFailure() throws Exception {
        String first = attach();
        doAnswer(call -> {
            jdbc.update("UPDATE clothes SET image_key = NULL WHERE id=?", id);
            throw new IOException();
        }).when(storage).read(first);
        mvc.perform(get(url).with(as(member))).andExpect(status().isNotFound());
        String second = attach();
        String next = "a".repeat(32) + ".jpg";
        storage.save(next, photo("jpeg"));
        doAnswer(call -> {
            jdbc.update("UPDATE clothes SET image_key=? WHERE id=?", next, id);
            throw new IOException();
        }).when(storage).read(second);
        mvc.perform(get(url).with(as(member))).andExpect(status().isOk()).andExpect(content().bytes(photo("jpeg")));
        Files.delete(directory.resolve(next));
        mvc.perform(get(url).with(as(member))).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(next))));
    }

    @Test
    void sameFilenameForTwoClothesAndLegacyReferencesAreIndependent() throws Exception {
        String first = attach();
        parts(member, LIST, data(CREATE), file("png", photo("png"))).andExpect(status().isCreated());
        String second = jdbc.queryForObject("SELECT image_key FROM clothes WHERE member_id=? AND id<>?",
                String.class, member, id);
        assertThat(second).isNotEqualTo(first);
        update(REMOVE).andExpect(status().isOk());
        assertThat(directory.resolve(second)).exists();
        jdbc.update("UPDATE clothes SET deleted_at=NOW(), image_key=? WHERE id=?", second, id);
        scheduler.run(null);
        assertThat(directory.resolve(second)).exists();
        assertThat(tasks()).isEmpty();
        var task = pending.save(new PendingImageDeletionEntity(member, second, LocalDateTime.now().minusMinutes(1)));
        deletions.attempt(task.id());
        assertThat(tasks()).containsExactly(second);
        assertThat(directory.resolve(second)).exists();
    }

    @Test
    void uploadExceptionAndPendingInsertFailureRollBackFileAndFields() throws Exception {
        String first = attach();
        var before = row();
        doAnswer(call -> {
            call.callRealMethod();
            throw new IOException("incomplete write");
        }).doCallRealMethod().when(storage).save(anyString(), any());
        replace("jpeg").andExpect(status().isInternalServerError());
        assertThat(row()).isEqualTo(before);
        doThrow(new IllegalStateException("insert failed")).when(pending).save(any());
        replace("jpeg").andExpect(status().isInternalServerError());
        assertThat(row()).isEqualTo(before);
        assertThat(tasks()).isEmpty();
        assertThat(directory.resolve(first)).exists();
        assertThat(directory).isDirectoryContaining(p -> p.endsWith(first)).isDirectoryNotContaining(p -> !p.endsWith(first));
    }

    @Test
    void rollbackCleansNewFileAndQueuesItIfCleanupFails() throws Exception {
        String first = attach();
        var transaction = transactions.getTransaction(new DefaultTransactionDefinition());
        try {
            parts(member, LIST, data(CREATE), file("jpeg", photo("jpeg"))).andExpect(status().isCreated());
        } finally {
            transactions.rollback(transaction);
        }
        assertThat(directory).isDirectoryNotContaining(p -> !p.endsWith(first));
        doThrow(new IOException()).when(storage).delete(anyString());
        transaction = transactions.getTransaction(new DefaultTransactionDefinition());
        try {
            replace("jpeg").andExpect(status().isOk());
        } finally {
            transactions.rollback(transaction);
        }
        assertThat(key()).isEqualTo(first);
        assertThat(tasks()).hasSize(1).doesNotContain(first);
        assertThat(directory.resolve(tasks().getFirst())).exists();
        assertThat(directory.resolve(first)).exists();
    }

    private void makeDue() {
        jdbc.update("UPDATE pending_image_deletions SET next_attempt_at='2001-01-01' WHERE member_id=?", member);
    }

    @Test
    void batchIsLimitedToFiftyInDueTimeAndIdOrder() {
        var now = LocalDateTime.of(2000, 1, 1, 0, 0);
        var expected = new java.util.ArrayList<Long>();
        pending.save(new PendingImageDeletionEntity(member, "later", now.plusSeconds(1)));
        for (int i = 0; i < 50; i++) {
            expected.add(pending.save(new PendingImageDeletionEntity(member, "due-" + i, now)).id());
        }
        long first = pending.save(new PendingImageDeletionEntity(member, "earlier", now.minusSeconds(1))).id();
        expected.addFirst(first);
        assertThat(pending.findTop50ByNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(now))
                .extracting(PendingImageDeletionRepository.Task::id)
                .containsExactlyElementsOf(expected.subList(0, 50));
    }

    @Test
    void retriesOnlyDueOldKeysAndPreservesTheCurrentImage() throws Exception {
        String first = attach();
        doThrow(new AccessDeniedException("unavailable")).when(storage).delete(anyString());
        replace("jpeg").andExpect(status().isOk());
        String second = key();
        replace("webp").andExpect(status().isOk());
        String current = key();
        assertThat(tasks()).containsExactly(first, second);
        assertThat(jdbc.queryForObject("SELECT MIN(retry_count) FROM pending_image_deletions WHERE member_id=?",
                Integer.class, member)).isEqualTo(1);
        clearInvocations(storage);
        scheduler.retry();
        verifyNoInteractions(storage);
        makeDue();
        doCallRealMethod().when(storage).delete(anyString());
        scheduler.retry();
        var ordered = inOrder(storage);
        ordered.verify(storage).delete(first);
        ordered.verify(storage).delete(second);
        assertThat(tasks()).isEmpty();
        assertThat(directory.resolve(current)).exists();
        assertThat(directory.resolve(first)).doesNotExist();
        assertThat(directory.resolve(second)).doesNotExist();
    }

    @Test
    void successSurvivesBothDeleteTimeoutAndFailureToAcknowledgeMissingFile() throws Exception {
        String first = attach();
        doThrow(new IOException("timeout")).doCallRealMethod().when(storage).delete(first);
        remove().andExpect(status().isNoContent());
        mvc.perform(get(url).with(as(member))).andExpect(status().isNotFound());
        assertThat(tasks()).containsExactly(first);
        makeDue();
        doThrow(new IllegalStateException()).when(pending).delete(any());
        scheduler.retry();
        assertThat(directory.resolve(first)).doesNotExist();
        assertThat(tasks()).containsExactly(first);
        reset(pending);
        scheduler.retry();
        assertThat(tasks()).isEmpty();
    }

    @Test
    void duplicateWorkersHandleOnePendingFile() throws Exception {
        String first = attach();
        doThrow(new IOException()).doCallRealMethod().when(storage).delete(first);
        update(REMOVE).andExpect(status().isOk());
        makeDue();
        long task = jdbc.queryForObject("SELECT id FROM pending_image_deletions WHERE member_id=?", Long.class, member);
        clearInvocations(storage);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var direct = pool.submit(() -> deletions.attempt(task));
            var scheduled = pool.submit(scheduler::retry);
            direct.get(5, TimeUnit.SECONDS);
            scheduled.get(5, TimeUnit.SECONDS);
        }
        verify(storage, times(1)).delete(first);
        assertThat(tasks()).isEmpty();
    }

    @Test
    void delayIsRelativeToEachFailureAndStaysCapped() {
        var now = LocalDateTime.of(2026, 12, 27, 10, 0);
        var task = new PendingImageDeletionEntity(member, "first", now);
        for (int minutes : new int[]{1, 5, 15, 60, 60}) {
            task.failed(now);
            now = now.plusMinutes(minutes);
            assertThat(task.due(now.minusSeconds(1))).isFalse();
            assertThat(task.due(now)).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"replace-replace", "delete-replace", "replace-delete", "rename-replace"})
    void imageWritesFollowTheClothingLock(String scenario) throws Exception {
        String first = attach();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var tx = transactions.getTransaction(new DefaultTransactionDefinition());
            try {
                if (scenario.startsWith("delete")) remove().andExpect(status().isNoContent());
                else if (scenario.startsWith("rename")) update("{\"name\":\"겨울\"}").andExpect(status().isOk());
                else replace("jpeg").andExpect(status().isOk());
                var started = new CountDownLatch(1);
                var next = executor.submit(() -> {
                    started.countDown();
                    return scenario.endsWith("delete") ? remove() : replace("webp");
                });
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> next.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                transactions.commit(tx);
                int expected = scenario.startsWith("delete") ? 404 : scenario.endsWith("delete") ? 204 : 200;
                next.get(5, TimeUnit.SECONDS).andExpect(status().is(expected));
            } finally {
                if (!tx.isCompleted()) transactions.rollback(tx);
            }
        }
        assertThat(tasks()).isEmpty();
        assertThat(directory.resolve(first)).doesNotExist();
        if (scenario.contains("delete")) {
            assertThat(key()).isNull();
            assertThat(directory).isEmptyDirectory();
        } else {
            assertThat(key()).endsWith(".webp");
            assertThat(directory.resolve(key())).exists();
            assertThat(directory).isDirectoryNotContaining(p -> !p.endsWith(key()));
            if (scenario.startsWith("rename")) assertThat(row().get("name")).isEqualTo("겨울");
        }
    }
}
