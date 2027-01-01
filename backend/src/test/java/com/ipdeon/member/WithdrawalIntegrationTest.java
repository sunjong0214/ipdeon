package com.ipdeon.member;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ipdeon.MySqlTest;
import com.ipdeon.image.application.ImageOperations;
import com.ipdeon.image.application.ImageStorage;
import com.ipdeon.image.application.ImageUploadService;
import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.member.infrastructure.WithdrawalRepository;
import com.ipdeon.sizechart.application.DailyQuota;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class WithdrawalIntegrationTest extends MySqlTest {
    @TempDir static Path directory;
    static final String ME = "/api/v1/me";
    @DynamicPropertySource
    static void images(DynamicPropertyRegistry registry) {
        registry.add("ipdeon.images.directory", () -> directory.toString());
    }

    @Autowired MockMvc mvc;
    @MockitoSpyBean JdbcTemplate db;
    @Autowired PlatformTransactionManager transactions;
    @Autowired ImageOperations operations;
    @Autowired ImageUploadService uploads;
    @Autowired DailyQuota quota;
    @MockitoSpyBean ImageStorage storage;
    @MockitoSpyBean WithdrawalRepository members;
    long owner, other;

    private String key() { return UUID.randomUUID().toString().replace("-", "") + ".jpg"; }

    private long member() {
        String id = UUID.randomUUID().toString();
        db.update("INSERT INTO members(provider,provider_user_id,created_at,updated_at) VALUES('KAKAO',?,NOW(),NOW())", id);
        return db.queryForObject("SELECT id FROM members WHERE provider_user_id=?", Long.class, id);
    }

    @BeforeEach void setup() {
        owner = member();
        other = member();
    }

    @AfterEach void cleanup() throws IOException {
        reset(members, storage, db);
        for (long id : List.of(owner, other)) {
            db.update("DELETE FROM image_operations WHERE member_id=?", id);
            if (present(id)) new TransactionTemplate(transactions).executeWithoutResult(tx -> members.remove(id));
        }
        try (var files = Files.list(directory)) {
            for (Path file : files.toList()) Files.deleteIfExists(file);
        }
    }

    private int count(String sql, Object... args) {
        return db.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, args);
    }

    private boolean present(long id) { return count("members WHERE id=?", id) == 1; }

    private long clothes(long member, String key) {
        db.update("""
                INSERT INTO clothes(member_id,name,category,fit_status,image_key,created_at,updated_at)
                VALUES(?,'내 옷','TOP','UNRATED',?,NOW(),NOW())
                """, member, key);
        return db.queryForObject("SELECT MAX(id) FROM clothes WHERE member_id=?", Long.class, member);
    }

    private long product(String key) {
        db.update("""
                INSERT INTO saved_products(member_id,name,category,image_key,created_at,updated_at)
                VALUES(?,'바지','BOTTOM',?,NOW(),NOW())
                """, owner, key);
        return db.queryForObject("SELECT MAX(id) FROM saved_products WHERE member_id=?", Long.class, owner);
    }

    private long size(long product) {
        db.update("INSERT INTO product_sizes(saved_product_id,created_at,updated_at) VALUES(?,NOW(),NOW())", product);
        return db.queryForObject("SELECT MAX(id) FROM product_sizes WHERE saved_product_id=?", Long.class, product);
    }

    private void withdraw(int expected) throws Exception {
        var response = mvc.perform(delete(ME).with(oauth2Login().attributes(a -> a.put("memberId", owner)))
                .with(csrf().asHeader())).andExpect(status().is(expected));
        if (expected == 204) {
            response.andExpect(content().string("")).andExpect(header().string("Cache-Control", "no-store"));
            assertThat(present(owner)).isFalse();
        } else response.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertThat(present(other)).isTrue();
    }

    private void failAfterDeletes() {
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("rollback");
        }).when(members).remove(owner);
    }

    @Test void D01() throws Exception { withdraw(204); }

    @Test void D02() throws Exception {
        long a = clothes(owner, null), b = clothes(owner, null);
        db.update("UPDATE clothes SET deleted_at=NOW() WHERE id=?", b);
        for (long id : List.of(a, b)) db.update("""
                INSERT INTO clothing_measurements(clothing_id,part,method,value_cm) VALUES(?,'LENGTH','LENGTH',70)
                """, id);
        withdraw(204);
        assertThat(count("clothes WHERE member_id=?", owner)).isZero();
        assertThat(count("clothing_measurements WHERE clothing_id IN (?,?)", a, b)).isZero();
    }

    @Test void D03() throws Exception {
        long a = product(null), b = product(null);
        size(a);
        size(b);
        db.update("UPDATE saved_products SET deleted_at=NOW() WHERE id=?", b);
        withdraw(204);
        assertThat(count("saved_products WHERE member_id=?", owner)).isZero();
        assertThat(count("product_sizes WHERE saved_product_id IN (?,?)", a, b)).isZero();
    }

    @Test void D04() throws Exception {
        long id = size(product(null));
        db.update("""
                INSERT INTO product_size_measurements(product_size_id,part,method,value_cm,min_cm,max_cm)
                VALUES(?,'LENGTH','LENGTH',100,NULL,NULL),(?,'WAIST','WIDTH',NULL,32,45)
                """, id, id);
        withdraw(204);
        assertThat(count("product_size_measurements WHERE product_size_id=?", id)).isZero();
    }

    @Test void D05() throws Exception {
        var id = product(null);
        withdraw(204);
        assertThat(count("saved_products WHERE id=?", id)).isZero();
    }

    @Test void D06() throws Exception {
        long product = product(null);
        long size = size(product);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/clothes")
                .with(oauth2Login().attributes(a -> a.put("memberId", owner))).with(csrf().asHeader())
                .contentType("application/json").content("""
                        {"name":"바지","category":"BOTTOM","sizeLabel":null,"measurements":{},
                         "source":{"savedProductId":%d,"sizeId":%d}}
                        """.formatted(product, size))).andExpect(status().isCreated());
        withdraw(204);
        assertThat(count("clothes WHERE member_id=?", owner)).isZero();
        assertThat(count("saved_products WHERE member_id=?", owner)).isZero();
    }

    @Test void D07() throws Exception {
        for (int i = 0; i < 20; i++) {
            quota.reserve(owner);
            quota.reserve(other);
        }
        withdraw(204);
        quota.reserve(owner);
        assertThatThrownBy(() -> quota.reserve(other)).isInstanceOf(DailyQuota.Exceeded.class);
    }

    private String photo() throws IOException {
        String key = key();
        Files.writeString(directory.resolve(key), "image");
        return key;
    }

    @Test void P01() throws Exception {
        clothes(owner, photo());
        product(photo());
        clothes(owner, key());
        withdraw(204);
        assertThat(directory).isEmptyDirectory();
        assertThat(count("image_operations")).isZero();
    }

    @Test void P02() throws Exception {
        db.update("""
                INSERT INTO pending_image_deletions(member_id,image_key,next_attempt_at,created_at,updated_at)
                VALUES(?,?,NOW()+INTERVAL 1 DAY,NOW(),NOW())
                """, owner, photo());
        withdraw(204);
        assertThat(count("pending_image_deletions WHERE member_id=?", owner)).isZero();
        assertThat(directory).isEmptyDirectory();
    }

    @Test void P03() throws Exception {
        String a = photo(), b = photo();
        clothes(owner, a);
        product(b);
        doThrow(new IOException()).when(storage).quarantine(b);
        withdraw(500);
        assertThat(present(owner)).isTrue();
        verify(storage).quarantine(a);
        assertThat(directory.resolve(a)).hasContent("image");
        assertThat(directory.resolve(b)).hasContent("image");
    }

    @Test void P04() throws Exception {
        var key = photo();
        clothes(owner, key);
        failAfterDeletes();
        withdraw(500);
        assertThat(present(owner)).isTrue();
        assertThat(directory.resolve(key)).hasContent("image");
        assertThat(count("clothes WHERE member_id=?", owner)).isOne();
    }

    @Test void P05() throws Exception {
        var key = photo();
        clothes(owner, key);
        session();
        doThrow(new IOException()).doCallRealMethod().when(storage).purge(key);
        withdraw(500);
        assertThat(present(owner)).isFalse();
        assertThat(sessions()).isZero();
        assertThat(count("image_operations WHERE image_key=? AND action='PURGE' AND member_id IS NULL", key)).isOne();
        assertThat(directory.resolve(key + ".withdraw")).exists();
        operations.recoverAll();
        assertThat(directory).isEmptyDirectory();
        assertThat(count("image_operations WHERE image_key=?", key)).isZero();
    }

    @Test void P06() throws Exception {
        doAnswer(call -> {
            String key = call.getArgument(0);
            assertThat(count("image_operations WHERE member_id=? AND image_key=? AND action='UPLOAD'", owner, key)).isOne();
            return call.callRealMethod();
        }).when(storage).save(anyString(), any());
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            var key = uploads.save(owner, new Photo(new byte[]{1}, "image/jpeg"));
            clothes(owner, key);
        });
        assertThat(count("image_operations WHERE member_id=?", owner)).isZero();
        assertThat(count("clothes WHERE member_id=?", owner)).isOne();
    }

    @Test void P07() throws Exception {
        String orphan = photo(), unknown = photo();
        record(orphan, owner, "UPLOAD");
        withdraw(204);
        assertThat(directory.resolve(orphan)).doesNotExist();
        assertThat(directory.resolve(unknown)).exists();
    }

    private void record(String key, Long member, String action) {
        db.update("INSERT INTO image_operations(image_key,member_id,action) VALUES(?,?,?)", key, member, action);
    }

    @Test void P08() throws Exception {
        String restore = photo(), purge = photo();
        clothes(owner, restore);
        storage.quarantine(restore);
        storage.quarantine(purge);
        record(restore, owner, "RESTORE");
        record(purge, null, "PURGE");
        operations.recoverAll();
        assertThat(directory.resolve(restore)).hasContent("image");
        assertThat(directory.resolve(purge + ".withdraw")).doesNotExist();
        assertThat(count("image_operations WHERE image_key IN (?,?)", restore, purge)).isZero();
    }

    private void session() {
        db.update("""
                INSERT INTO SPRING_SESSION(PRIMARY_ID,SESSION_ID,CREATION_TIME,LAST_ACCESS_TIME,MAX_INACTIVE_INTERVAL,EXPIRY_TIME,PRINCIPAL_NAME)
                VALUES(UUID(),UUID(),1,1,3600,?,?)
                """, System.currentTimeMillis()+3600000, Long.toString(owner));
    }

    private int sessions() {
        return count("SPRING_SESSION WHERE PRINCIPAL_NAME=?", Long.toString(owner));
    }

    @Test void S05() throws Exception {
        session();
        failAfterDeletes();
        withdraw(500);
        assertThat(sessions()).isOne();
        assertThat(present(owner)).isTrue();
    }

    @Test void A01() throws Exception {
        mvc.perform(delete(ME)).andExpect(status().isUnauthorized());
        assertThat(present(owner)).isTrue();
    }

    @Test void A02() throws Exception {
        mvc.perform(delete(ME).with(oauth2Login().attributes(a -> a.put("memberId", owner))))
                .andExpect(status().isForbidden());
        assertThat(present(owner)).isTrue();
    }

    @Test void A03() throws Exception {
        mvc.perform(delete(ME).with(oauth2Login().attributes(a -> a.put("memberId", owner)))
                .with(csrf().useInvalidToken().asHeader())).andExpect(status().isForbidden());
        assertThat(present(owner)).isTrue();
    }

    @Test void A04() throws Exception {
        var key = photo();
        clothes(other, key);
        mvc.perform(delete(ME).param("memberId", Long.toString(other))
                .with(oauth2Login().attributes(a -> a.put("memberId", owner))).with(csrf().asHeader()))
                .andExpect(status().isNoContent());
        assertThat(present(owner)).isFalse();
        assertThat(count("clothes WHERE member_id=?", other)).isOne();
        assertThat(directory.resolve(key)).exists();
    }

    @Test void A05() throws Exception {
        var key = photo();
        clothes(other, key);
        product(key);
        withdraw(500);
        assertThat(present(owner)).isTrue();
        assertThat(directory.resolve(key)).exists();
    }

    @Test void C01() throws Exception {
        clothes(owner, null);
        long product = product(null);
        long size = size(product);
        db.update("UPDATE saved_products SET deleted_at=NOW() WHERE id=?", product);
        db.update("INSERT INTO product_size_measurements(product_size_id,part,method,value_cm) VALUES(?,'LENGTH','LENGTH',70)", size);
        doThrow(new IllegalStateException("DB failure")).when(db).update("DELETE FROM clothes WHERE member_id=?", owner);
        withdraw(500);
        verify(db).update("DELETE FROM saved_products WHERE member_id=?", owner);
        assertThat(count("saved_products WHERE id=? AND deleted_at IS NOT NULL", product)).isOne();
        assertThat(count("product_sizes WHERE id=?", size)).isOne();
        assertThat(count("product_size_measurements WHERE product_size_id=?", size)).isOne();
        assertThat(count("clothes WHERE member_id=?", owner)).isOne();
    }

    @Test void C05() throws Exception {
        var key = photo();
        clothes(owner, key);
        failAfterDeletes();
        doThrow(new IOException()).doCallRealMethod().when(storage).restore(key);
        withdraw(500);
        assertThat(count("image_operations WHERE image_key=? AND action='RESTORE'", key)).isOne();
        operations.recoverAll();
        assertThat(directory.resolve(key)).hasContent("image");
        assertThat(count("image_operations WHERE image_key=?", key)).isZero();
    }
}
