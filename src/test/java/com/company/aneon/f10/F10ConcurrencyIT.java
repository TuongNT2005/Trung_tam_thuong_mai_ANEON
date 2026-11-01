package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử tích hợp và tranh chấp đồng thời F10/F01 trên MySQL 8.0 thật (đề xuất/duyệt sự kiện, QR duy nhất, trùng mã mặt bằng, kho voucher và idempotency)
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.company.aneon.AbstractMySqlIntegrationTest;
import com.company.aneon.TestSeed;
import com.company.aneon.f01.entity.CuaHangSap;
import com.company.aneon.f01.entity.MatBang;
import com.company.aneon.f01.repository.CuaHangSapRepository;
import com.company.aneon.f01.repository.KhuVucRepository;
import com.company.aneon.f01.repository.MatBangRepository;
import com.company.aneon.f01.repository.TangRepository;
import com.company.aneon.f01.repository.ToaNhaRepository;
import com.company.aneon.f01.repository.ViTriRepository;
import com.company.aneon.f10.constant.PromotionStatus;
import com.company.aneon.f10.constant.PromotionType;
import com.company.aneon.f10.constant.VoucherDiscountType;
import com.company.aneon.f10.dto.PromotionDtos;
import com.company.aneon.f10.service.PromotionService;
import com.company.aneon.f10.service.VoucherService;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.security.AneonPrincipal;
import com.company.aneon.shared.security.LocalIdentityFilter;
import com.company.aneon.shared.security.RolePermissions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test va kiem thu tranh chap dong thoi F10 tren MySQL 8.0 that (IT_F10_01 .. IT_F10_07).
 */
@AutoConfigureMockMvc
class F10ConcurrencyIT extends AbstractMySqlIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ToaNhaRepository toaNhaRepository;
    @Autowired TangRepository tangRepository;
    @Autowired KhuVucRepository khuVucRepository;
    @Autowired ViTriRepository viTriRepository;
    @Autowired MatBangRepository matBangRepository;
    @Autowired CuaHangSapRepository cuaHangSapRepository;
    @Autowired VoucherService voucherService;
    @Autowired PromotionService promotionService;

    private TestSeed.SpaceChain chain;
    private UUID marketingActorId;
    private UUID managementActorId;
    private String prefix;

    @BeforeEach
    void setUp() {
        prefix = "IT10-" + UUID.randomUUID().toString().substring(0, 8);
        chain = TestSeed.space(toaNhaRepository, tangRepository, khuVucRepository, viTriRepository);
        TestSeed.floorMap(jdbc, chain.floorId());

        TestSeed.role(jdbc, "MARKETING");
        TestSeed.role(jdbc, "MANAGEMENT");
        marketingActorId = UUID.randomUUID();
        managementActorId = UUID.randomUUID();
        TestSeed.account(jdbc, marketingActorId, "MARKETING", null);
        TestSeed.account(jdbc, managementActorId, "MANAGEMENT", null);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_01 - Kiểm tra gửi đề xuất sự kiện hợp lệ qua API trả 201 với trạng thái PENDING_APPROVAL trên MySQL
     * Phiên bản: Version 1
     */
    @Test
    void taoDeXuatSuKienPENDING_APPROVAL() throws Exception {
        UUID eventId = createProposalViaApi(prefix + "-PROP");

        String persistedStatus = jdbc.queryForObject(
                "SELECT status FROM su_kien WHERE id = ?", String.class, eventId.toString());
        assertThat(persistedStatus).isEqualTo("PENDING_APPROVAL");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_02 - Kiểm tra phê duyệt sự kiện chuyển trạng thái sang APPROVED và cập nhật ngân sách duyệt trên MySQL
     * Phiên bản: Version 1
     */
    @Test
    void duyetSuKienAPPROVEDCapNhatNganSach() throws Exception {
        UUID eventId = createProposalViaApi(prefix + "-APPR");
        approveEventViaApi(eventId, new BigDecimal("55000000"), 0L);

        var row = jdbc.queryForMap(
                "SELECT status, approved_budget FROM su_kien WHERE id = ?", eventId.toString());
        assertThat(row.get("status")).isEqualTo("APPROVED");
        assertThat((BigDecimal) row.get("approved_budget")).isEqualByComparingTo("55000000.00");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_03 - Kiểm tra sinh mã QR liên tiếp chỉ giữ đúng một bản ghi active=true trong cơ sở dữ liệu
     * Phiên bản: Version 1
     */
    @Test
    void sinhMaQrDuyNhatActive() throws Exception {
        UUID eventId = createProposalViaApi(prefix + "-QR");
        approveEventViaApi(eventId, new BigDecimal("40000000"), 0L);

        UUID firstQrId = generateQrViaApi(eventId);
        UUID secondQrId = generateQrViaApi(eventId);

        assertThat(secondQrId).isNotEqualTo(firstQrId);
        Integer activeCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ma_qr_tham_gia WHERE event_id = ? AND active = TRUE",
                Integer.class, eventId.toString());
        Integer totalCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ma_qr_tham_gia WHERE event_id = ?",
                Integer.class, eventId.toString());
        Boolean firstActive = jdbc.queryForObject(
                "SELECT active FROM ma_qr_tham_gia WHERE id = ?", Boolean.class, firstQrId.toString());
        Boolean secondActive = jdbc.queryForObject(
                "SELECT active FROM ma_qr_tham_gia WHERE id = ?", Boolean.class, secondQrId.toString());

        assertThat(activeCount).isEqualTo(1);
        assertThat(totalCount).isEqualTo(2);
        assertThat(firstActive).isFalse();
        assertThat(secondActive).isTrue();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_04 - Kiểm tra hai giao dịch đồng thời tạo QR active cho cùng sự kiện chỉ một giao dịch thành công
     * Phiên bản: Version 1
     */
    @Test
    void haiGiaoDichDongThoiTaoTrungMaQrChiMotThanhCong() throws Exception {
        UUID eventId = createProposalViaApi(prefix + "-QR-RACE");
        approveEventViaApi(eventId, new BigDecimal("35000000"), 0L);

        TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
        requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        CyclicBarrier barrier = new CyclicBarrier(2);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Void>> tasks = List.of(
                    () -> insertActiveQrConcurrently(requiresNew, barrier, eventId, "hash-a-" + prefix,
                            successCount, conflictCount),
                    () -> insertActiveQrConcurrently(requiresNew, barrier, eventId, "hash-b-" + prefix,
                            successCount, conflictCount)
            );
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Integer activeCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ma_qr_tham_gia WHERE event_id = ? AND active = TRUE",
                Integer.class, eventId.toString());
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(1);
        assertThat(activeCount).isEqualTo(1);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_05 - Kiểm tra hai giao dịch đồng thời tạo trùng mã mặt bằng chỉ một thành công và một nhận 409
     * Phiên bản: Version 1
     */
    @Test
    void haiGiaoDichTaoTrungMaMatBangDongThoiChiMotThanhCong() throws Exception {
        String duplicateCode = prefix + "-MB-DUP";
        UUID secondLocationId = TestSeed.locationInZone(
                khuVucRepository, viTriRepository, chain.zoneId(), "Vi tri tranh chap 2");
        String bodyA = premiseCreateJson(duplicateCode, chain.locationId());
        String bodyB = premiseCreateJson(duplicateCode, secondLocationId);

        CyclicBarrier barrier = new CyclicBarrier(2);
        AtomicInteger created201 = new AtomicInteger();
        AtomicInteger conflict409 = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Void>> tasks = List.of(
                    () -> postPremiseConcurrently(barrier, bodyA, created201, conflict409),
                    () -> postPremiseConcurrently(barrier, bodyB, created201, conflict409)
            );
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Integer rowCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM mat_bang WHERE code = ?", Integer.class, duplicateCode);
        assertThat(created201.get()).isEqualTo(1);
        assertThat(conflict409.get()).isEqualTo(1);
        assertThat(rowCount).isEqualTo(1);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo chuỗi JSON yêu cầu thêm mới mặt bằng phục vụ kiểm thử tranh chấp đồng thời
     * Phiên bản: Version 1
     */
    private String premiseCreateJson(String code, UUID locationId) {
        return """
                {
                  "code": "%s",
                  "name": "Mat bang tranh chap",
                  "zoneId": "%s",
                  "totalArea": 110.0,
                  "type": "KIOSK",
                  "status": "VACANT",
                  "locationId": "%s",
                  "description": "Concurrency test"
                }
                """.formatted(code, chain.zoneId(), locationId);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_06 - Kiểm tra phát hành voucher đồng thời bởi nhiều luồng không bao giờ vượt quá kho issuedLimit
     * Phiên bản: Version 1
     */
    @Test
    void phatVoucherCanhTranhKhongVuotKho() throws Exception {
        setAuth(managementActorId, Set.of("MANAGEMENT", "MARKETING"));
        Instant now = Instant.now();
        PromotionDtos.VoucherSummary voucher = voucherService.create(new PromotionDtos.CreateVoucherRequest(
                (prefix + "-VC").toUpperCase(),
                "Voucher gioi han 2",
                VoucherDiscountType.FIXED_AMOUNT,
                new BigDecimal("50000"),
                null,
                new BigDecimal("100000"),
                2,
                1,
                now.minusSeconds(3600),
                now.plusSeconds(86400),
                List.of()));

        int workerCount = 5;
        List<UUID> customerIds = new ArrayList<>();
        for (int i = 0; i < workerCount; i++) {
            UUID custId = UUID.randomUUID();
            TestSeed.customer(jdbc, custId, "090" + prefix.hashCode() + i + UUID.randomUUID().toString().substring(0, 4));
            customerIds.add(custId);
        }

        CyclicBarrier barrier = new CyclicBarrier(workerCount);
        AtomicInteger issuedCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(workerCount);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < workerCount; i++) {
                final int idx = i;
                tasks.add(() -> {
                    setAuth(managementActorId, Set.of("MANAGEMENT", "MARKETING", "OPERATIONS"));
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                        voucherService.issue(voucher.id(),
                                new PromotionDtos.IssueVoucherRequest(customerIds.get(idx), prefix + "-REF-" + idx));
                        issuedCount.incrementAndGet();
                    } catch (ApiException ex) {
                        if (ex.errorCode().httpStatus().value() == 409) {
                            conflictCount.incrementAndGet();
                        } else {
                            throw ex;
                        }
                    } catch (DataIntegrityViolationException ex) {
                        conflictCount.incrementAndGet();
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Integer dbIssued = jdbc.queryForObject(
                "SELECT issued_count FROM phieu_uu_dai WHERE id = ?", Integer.class, voucher.id().toString());
        Integer customerRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM phieu_uu_dai_khach_hang WHERE voucher_id = ?",
                Integer.class, voucher.id().toString());

        assertThat(issuedCount.get()).isEqualTo(2);
        assertThat(conflictCount.get()).isEqualTo(3);
        assertThat(dbIssued).isEqualTo(2);
        assertThat(customerRows).isEqualTo(2);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: IT_F10_07 - Kiểm tra áp dụng khuyến mãi đồng thời với cùng idempotencyKey chỉ ghi nhận đúng một bản ghi trên MySQL
     * Phiên bản: Version 1
     */
    @Test
    void apDungKhuyenMaiIdempotencyDongThoiChiTaoMotLan() throws Exception {
        setAuth(managementActorId, Set.of("MANAGEMENT", "MARKETING"));
        MatBang premise = TestSeed.premise(matBangRepository, khuVucRepository, chain.zoneId(),
                prefix + "-MB-KM", new BigDecimal("100.00"));
        CuaHangSap store = TestSeed.store(cuaHangSapRepository, premise, prefix + "-CH", new BigDecimal("60.00"));
        UUID customerId = UUID.randomUUID();
        TestSeed.customer(jdbc, customerId, "098" + UUID.randomUUID().toString().substring(0, 7));
        UUID invoiceId = UUID.randomUUID();
        TestSeed.invoice(jdbc, invoiceId, customerId, store.getId(), new BigDecimal("500000"), true,
                prefix + "-HD");

        Instant now = Instant.now();
        PromotionDtos.PromotionSummary promo = promotionService.create(new PromotionDtos.CreatePromotionRequest(
                prefix + "-KM",
                "Khuyen mai idempotency",
                PromotionType.DISCOUNT,
                now.minusSeconds(3600),
                now.plusSeconds(86400),
                new BigDecimal("100000"),
                null,
                "Ap dung hoa don",
                true,
                List.of(),
                new PromotionDtos.DiscountSpec(new BigDecimal("10"), new BigDecimal("100000")),
                null,
                null));
        assertThat(promo.status()).isEqualTo(PromotionStatus.ACTIVE);

        String sharedKey = prefix + "-IDEM-KEY";
        int workers = 4;
        CyclicBarrier barrier = new CyclicBarrier(workers);
        AtomicInteger successOrIdempotentCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < workers; i++) {
                tasks.add(() -> {
                    setAuth(managementActorId, Set.of("MANAGEMENT", "MARKETING"));
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                        PromotionDtos.ApplyPromotionResult res = promotionService.apply(
                                promo.id(),
                                new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, null, sharedKey));
                        assertThat(res.discountAmount()).isEqualByComparingTo("50000");
                        successOrIdempotentCount.incrementAndGet();
                    } catch (ApiException ex) {
                        if (ex.errorCode().httpStatus().value() == 409) {
                            conflictCount.incrementAndGet();
                        } else {
                            throw ex;
                        }
                    } catch (DataIntegrityViolationException ex) {
                        conflictCount.incrementAndGet();
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Integer rowCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lan_ap_dung_khuyen_mai WHERE idempotency_key = ?",
                Integer.class, sharedKey);

        assertThat(successOrIdempotentCount.get() + conflictCount.get()).isEqualTo(workers);
        assertThat(successOrIdempotentCount.get()).isGreaterThanOrEqualTo(1);
        assertThat(rowCount).isEqualTo(1);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Gửi đề xuất sự kiện qua API MockMvc và trả về UUID sự kiện mới tạo
     * Phiên bản: Version 1
     */
    private UUID createProposalViaApi(String code) throws Exception {
        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(7200);
        String body = """
                {
                  "code": "%s",
                  "name": "Su kien %s",
                  "type": "SEASONAL",
                  "locationId": "%s",
                  "startAt": "%s",
                  "endAt": "%s",
                  "estimatedBudget": 30000000,
                  "targetAttendees": 200,
                  "publicVisible": true,
                  "participatingStoreIds": [],
                  "proposalFileKeys": []
                }
                """.formatted(code, code, chain.locationId(), start, end);

        MvcResult result = mockMvc.perform(post("/api/v1/f10/events/proposals")
                        .header("X-Actor-Id", marketingActorId.toString())
                        .header("X-Actor-Roles", "MARKETING")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(json.get("data").get("id").asText());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Phê duyệt sự kiện qua API MockMvc với quyền MANAGEMENT
     * Phiên bản: Version 1
     */
    private void approveEventViaApi(UUID eventId, BigDecimal approvedBudget, long version) throws Exception {
        String body = """
                {
                  "action": "APPROVE",
                  "approvedBudget": %s,
                  "note": "Dong y to chuc",
                  "version": %d
                }
                """.formatted(approvedBudget, version);

        mockMvc.perform(put("/api/v1/f10/events/{id}/approval", eventId)
                        .header("X-Actor-Id", managementActorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Sinh mã QR check-in sự kiện qua API MockMvc và trả về qrCodeId
     * Phiên bản: Version 1
     */
    private UUID generateQrViaApi(UUID eventId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/f10/events/{id}/qr-code", eventId)
                        .header("X-Actor-Id", marketingActorId.toString())
                        .header("X-Actor-Roles", "MARKETING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(json.get("data").get("qrCodeId").asText());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Thực thi chèn bản ghi QR active trong transaction REQUIRES_NEW để kiểm chứng ràng buộc duy nhất DB
     * Phiên bản: Version 1
     */
    private Void insertActiveQrConcurrently(TransactionTemplate requiresNew, CyclicBarrier barrier,
                                            UUID eventId, String tokenHash,
                                            AtomicInteger successCount, AtomicInteger conflictCount) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        try {
            requiresNew.executeWithoutResult(status -> jdbc.update(
                    "INSERT INTO ma_qr_tham_gia (id, event_id, token_hash, active) VALUES (?, ?, ?, TRUE)",
                    UUID.randomUUID().toString(), eventId.toString(), tokenHash));
            successCount.incrementAndGet();
        } catch (DataIntegrityViolationException ex) {
            conflictCount.incrementAndGet();
        }
        return null;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Gửi đồng thời yêu cầu POST tạo mặt bằng qua MockMvc để kiểm chứng độc nhất mã mặt bằng
     * Phiên bản: Version 1
     */
    private Void postPremiseConcurrently(CyclicBarrier barrier, String body,
                                         AtomicInteger created201, AtomicInteger conflict409) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        try {
            int code = mockMvc.perform(post("/api/v1/f01/premises")
                            .header("X-Actor-Id", managementActorId.toString())
                            .header("X-Actor-Roles", "MANAGEMENT")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            if (code == 201) {
                created201.incrementAndGet();
            } else if (code == 409) {
                conflict409.incrementAndGet();
            } else {
                throw new IllegalStateException("Unexpected HTTP status: " + code);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
        return null;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Nạp danh tính và quyền hạn vào SecurityContextHolder cho luồng kiểm thử service đồng thời
     * Phiên bản: Version 1
     */
    private static void setAuth(UUID actorId, Set<String> roles) {
        LocalIdentityFilter.LocalAuthenticationToken auth = new LocalIdentityFilter.LocalAuthenticationToken(
                new AneonPrincipal(actorId, "it-" + actorId, roles),
                RolePermissions.authoritiesForRoles(roles));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
