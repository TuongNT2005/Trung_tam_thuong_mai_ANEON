package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử đơn vị PromotionServiceImpl về tạo khuyến mãi đa loại, kiểm tra hóa đơn, làm tròn HALF_UP, idempotency và realtime DB
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.company.aneon.f10.constant.PromotionStatus;
import com.company.aneon.f10.constant.PromotionType;
import com.company.aneon.f10.constant.VoucherDiscountType;
import com.company.aneon.f10.constant.VoucherIssueStatus;
import com.company.aneon.f10.dto.PromotionDtos;
import com.company.aneon.f10.entity.ChuongTrinhGiamGia;
import com.company.aneon.f10.entity.ChuongTrinhKhuyenMai;
import com.company.aneon.f10.entity.ChuongTrinhTangPhieuUuDai;
import com.company.aneon.f10.entity.ChuongTrinhTichDiem;
import com.company.aneon.f10.entity.LanApDungKhuyenMai;
import com.company.aneon.f10.entity.PhieuUuDai;
import com.company.aneon.f10.entity.PhieuUuDaiKhachHang;
import com.company.aneon.f10.integration.CustomerLookupPort;
import com.company.aneon.f10.integration.F01LookupPort;
import com.company.aneon.f10.integration.InvoiceLookupPort;
import com.company.aneon.f10.repository.ChuongTrinhKhuyenMaiRepository;
import com.company.aneon.f10.repository.KhuyenMaiCuaHangRepository;
import com.company.aneon.f10.repository.LanApDungKhuyenMaiRepository;
import com.company.aneon.f10.repository.PhieuUuDaiKhachHangRepository;
import com.company.aneon.f10.repository.PhieuUuDaiRepository;
import com.company.aneon.f10.service.PromotionServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.error.GlobalExceptionHandler;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho PromotionServiceImpl (UT_F10_15 .. UT_F10_25).
 */
@ExtendWith(MockitoExtension.class)
class PromotionServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-01T08:00:00Z");

    @Mock ChuongTrinhKhuyenMaiRepository promoRepo;
    @Mock PhieuUuDaiRepository voucherRepo;
    @Mock PhieuUuDaiKhachHangRepository customerVoucherRepo;
    @Mock LanApDungKhuyenMaiRepository applyRepo;
    @Mock KhuyenMaiCuaHangRepository promoStoreRepo;
    @Mock F01LookupPort f01LookupPort;
    @Mock CustomerLookupPort customerLookupPort;
    @Mock InvoiceLookupPort invoiceLookupPort;
    @Mock AccessScopePort accessScopePort;

    private PromotionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PromotionServiceImpl(
                promoRepo, voucherRepo, customerVoucherRepo, applyRepo, promoStoreRepo,
                f01LookupPort, customerLookupPort, invoiceLookupPort, accessScopePort,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        lenient().when(accessScopePort.currentActorId()).thenReturn(Optional.of(UUID.randomUUID()));
        lenient().when(customerLookupPort.customerExists(any())).thenReturn(true);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_15 - Kiểm tra tạo chương trình khuyến mãi giảm giá DISCOUNT hợp lệ
     * Phiên bản: Version 1
     */
    @Test
    void taoKhuyenMaiDiscountHopLe() {
        when(promoRepo.existsByCodeIgnoreCase("KM-DISC-01")).thenReturn(false);
        when(promoRepo.save(any(ChuongTrinhKhuyenMai.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.CreatePromotionRequest request = new PromotionDtos.CreatePromotionRequest(
                "KM-DISC-01", "Giam gia cuoi nam", PromotionType.DISCOUNT,
                NOW.minusSeconds(3600), NOW.plusSeconds(86400), new BigDecimal("200000"),
                List.of("GOLD"), "Dieu kien chung", true, List.of(),
                new PromotionDtos.DiscountSpec(new BigDecimal("15"), new BigDecimal("200000")),
                null, null);

        PromotionDtos.PromotionSummary summary = service.create(request);

        assertThat(summary.code()).isEqualTo("KM-DISC-01");
        assertThat(summary.type()).isEqualTo(PromotionType.DISCOUNT);
        verify(promoRepo).save(any(ChuongTrinhGiamGia.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_16 - Kiểm tra khuyến mãi truyền đồng thời hai subtype sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void taoKhuyenMaiCoCaHaiSubtypeNem400() {
        PromotionDtos.CreatePromotionRequest request = new PromotionDtos.CreatePromotionRequest(
                "KM-BOTH-01", "Khuyen mai sai subtype", PromotionType.DISCOUNT,
                NOW, NOW.plusSeconds(3600), BigDecimal.ZERO,
                null, null, true, List.of(),
                new PromotionDtos.DiscountSpec(new BigDecimal("10"), new BigDecimal("50000")),
                new PromotionDtos.GiveawaySpec(UUID.randomUUID(), 100),
                null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_17 - Kiểm tra hóa đơn chưa xác thực khi áp dụng khuyến mãi sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void hoaDonChuaXacThucNem400() {
        UUID promoId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "10", "50000", "100000");

        when(applyRepo.findByIdempotencyKey("IDEM-UNVERIFIED")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("300000"), false)));

        assertThatThrownBy(() -> service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, null, "IDEM-UNVERIFIED")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_18 - Kiểm tra hóa đơn thuộc khách hàng khác sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void hoaDonKhongDungCustomerNem409() {
        UUID promoId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID ownerCustomerId = UUID.randomUUID();
        UUID callerCustomerId = UUID.randomUUID();
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "10", "50000", "100000");

        when(applyRepo.findByIdempotencyKey("IDEM-OWNER")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, ownerCustomerId, UUID.randomUUID(),
                        new BigDecimal("300000"), true)));

        assertThatThrownBy(() -> service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, callerCustomerId, null, "IDEM-OWNER")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_19 - Kiểm tra hóa đơn không đủ giá trị tối thiểu sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void hoaDonKhongDuGiaTriToiThieuNem409() {
        UUID promoId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "10", "100000", "500000");

        when(applyRepo.findByIdempotencyKey("IDEM-MIN")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("450000"), true)));

        assertThatThrownBy(() -> service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, null, "IDEM-MIN")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_20 - Kiểm tra tính tiền giảm giá theo phần trăm làm tròn HALF_UP chính xác
     * Phiên bản: Version 1
     */
    @Test
    void apDungDiscountTinhGiamChinhXacHalfUp() {
        UUID promoId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        // 1005.00 * 12.55 / 100 = 126.1275 -> HALF_UP 2 chu so = 126.13
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "12.55", "50000", "100");

        when(applyRepo.findByIdempotencyKey("IDEM-HALF-UP")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("1005.00"), true)));
        when(applyRepo.save(any(LanApDungKhuyenMai.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.ApplyPromotionResult result = service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, null, "IDEM-HALF-UP"));

        assertThat(result.discountAmount()).isEqualByComparingTo("126.13");
        assertThat(result.duplicate()).isFalse();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_21 - Kiểm tra áp dụng khuyến mãi tặng voucher chuyển trạng thái voucher khách sang USED
     * Phiên bản: Version 1
     */
    @Test
    void apDungVoucherGiveawayDoiTrangThaiUsed() {
        UUID promoId = UUID.randomUUID();
        UUID voucherId = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        PhieuUuDai voucher = new PhieuUuDai();
        voucher.setId(voucherId);
        voucher.setCode("VC-GIFT");
        voucher.setDiscountType(VoucherDiscountType.FIXED_AMOUNT);
        voucher.setValue(new BigDecimal("50000"));
        voucher.setIssuedCount(1);
        voucher.setUsedCount(0);
        voucher.setActive(true);

        ChuongTrinhTangPhieuUuDai promo = new ChuongTrinhTangPhieuUuDai();
        promo.setId(promoId);
        promo.setCode("KM-GIFT");
        promo.setName("Tang voucher");
        promo.setType(PromotionType.VOUCHER_GIVEAWAY);
        promo.setStatus(PromotionStatus.ACTIVE);
        promo.setStartAt(NOW.minusSeconds(3600));
        promo.setEndAt(NOW.plusSeconds(3600));
        promo.setMinimumInvoiceAmount(new BigDecimal("100000"));
        promo.setVoucher(voucher);
        promo.setTotalToIssue(10);

        PhieuUuDaiKhachHang customerVoucher = new PhieuUuDaiKhachHang();
        customerVoucher.setId(instanceId);
        customerVoucher.setVoucher(voucher);
        customerVoucher.setCustomerId(customerId);
        customerVoucher.setStatus(VoucherIssueStatus.ISSUED);

        when(applyRepo.findByIdempotencyKey("IDEM-GIVE")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("250000"), true)));
        when(customerVoucherRepo.findWithLockById(instanceId)).thenReturn(Optional.of(customerVoucher));
        when(voucherRepo.incrementUsedCount(voucherId)).thenReturn(1);
        when(applyRepo.save(any(LanApDungKhuyenMai.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.ApplyPromotionResult result = service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, instanceId, "IDEM-GIVE"));

        assertThat(customerVoucher.getStatus()).isEqualTo(VoucherIssueStatus.USED);
        assertThat(customerVoucher.getPurchaseInvoiceId()).isEqualTo(invoiceId);
        assertThat(customerVoucher.getRedeemedAt()).isEqualTo(NOW);
        assertThat(result.discountAmount()).isEqualByComparingTo("50000");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_22 - Kiểm tra lặp lại cùng idempotencyKey trả về kết quả cũ và không ghi thêm bản ghi
     * Phiên bản: Version 1
     */
    @Test
    void idempotencyLapLaiTraKetQuaCu() {
        UUID promoId = UUID.randomUUID();
        UUID existingAppId = UUID.randomUUID();
        ChuongTrinhKhuyenMai promo = activeDiscountPromo(promoId, "10", "50000", "0");

        LanApDungKhuyenMai existing = new LanApDungKhuyenMai();
        existing.setId(existingAppId);
        existing.setPromotionId(promoId);
        existing.setDiscountAmount(new BigDecimal("35000"));
        existing.setPointsGranted(0L);

        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(applyRepo.findByIdempotencyKey("IDEM-DUP")).thenReturn(Optional.of(existing));

        PromotionDtos.ApplyPromotionResult result = service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(
                        UUID.randomUUID(), UUID.randomUUID(), null, "IDEM-DUP"));

        assertThat(result.applicationId()).isEqualTo(existingAppId);
        assertThat(result.discountAmount()).isEqualByComparingTo("35000");
        assertThat(result.duplicate()).isTrue();
        verify(applyRepo, never()).save(any());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_23 - Kiểm tra xung đột unique constraint idempotencyKey khi chạy đồng thời được GlobalExceptionHandler chuyển thành 409
     * Phiên bản: Version 1
     */
    @Test
    void concurrencyApplyNem409KhiTrungKey() {
        UUID promoId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "10", "50000", "100000");

        when(applyRepo.findByIdempotencyKey("IDEM-RACE")).thenReturn(Optional.empty());
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("300000"), true)));
        when(applyRepo.save(any(LanApDungKhuyenMai.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate idempotency_key"));

        assertThatThrownBy(() -> service.apply(
                promoId, new PromotionDtos.ApplyPromotionRequest(invoiceId, customerId, null, "IDEM-RACE")))
                .isInstanceOf(DataIntegrityViolationException.class);

        ResponseEntity<GlobalExceptionHandler.ApiErrorBody> handled = new GlobalExceptionHandler()
                .handleIntegrity(new DataIntegrityViolationException("Duplicate idempotency_key"));
        assertThat(handled.getStatusCode().value()).isEqualTo(409);
        assertThat(handled.getBody()).isNotNull();
        assertThat(handled.getBody().errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT.name());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_24 - Kiểm tra realtime khuyến mãi trả đúng số liệu tổng hợp từ cơ sở dữ liệu
     * Phiên bản: Version 1
     */
    @Test
    void realtimeTraDungSoLieuTuDB() {
        UUID promoId = UUID.randomUUID();
        ChuongTrinhGiamGia promo = activeDiscountPromo(promoId, "10", "50000", "100000");
        when(promoRepo.findAnyById(promoId)).thenReturn(Optional.of(promo));
        when(applyRepo.aggregateByPromotion(promoId)).thenReturn(new LanApDungKhuyenMaiRepository.PromotionAggregate() {
            @Override
            public long getApplyCount() {
                return 7L;
            }

            @Override
            public BigDecimal getTotalDiscount() {
                return new BigDecimal("350000");
            }

            @Override
            public long getTotalPoints() {
                return 0L;
            }
        });

        PromotionDtos.PromotionRealtimeResponse response = service.realtime(promoId);

        assertThat(response.promotionId()).isEqualTo(promoId);
        assertThat(response.usedCount()).isEqualTo(7L);
        assertThat(response.totalDiscountGranted()).isEqualByComparingTo("350000");
        assertThat(response.totalPointsGranted()).isZero();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_25 - Kiểm tra tạo chương trình khuyến mãi tích điểm POINT_ACCUMULATION hợp lệ
     * Phiên bản: Version 1
     */
    @Test
    void taoPointAccumulationHopLe() {
        when(promoRepo.existsByCodeIgnoreCase("KM-POINT-01")).thenReturn(false);
        when(promoRepo.save(any(ChuongTrinhKhuyenMai.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.CreatePromotionRequest request = new PromotionDtos.CreatePromotionRequest(
                "KM-POINT-01", "Tich diem thanh vien", PromotionType.POINT_ACCUMULATION,
                NOW, NOW.plusSeconds(86400), new BigDecimal("100000"),
                List.of("SILVER"), "Tich diem theo hoa don", true, List.of(),
                null, null,
                new PromotionDtos.PointsSpec(50L, new BigDecimal("100000"), 10));

        PromotionDtos.PromotionSummary summary = service.create(request);

        assertThat(summary.code()).isEqualTo("KM-POINT-01");
        assertThat(summary.type()).isEqualTo(PromotionType.POINT_ACCUMULATION);
        verify(promoRepo).save(any(ChuongTrinhTichDiem.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Khởi tạo thực thể ChuongTrinhGiamGia đang hoạt động phục vụ kiểm thử khuyến mãi
     * Phiên bản: Version 1
     */
    private static ChuongTrinhGiamGia activeDiscountPromo(UUID promoId, String rate, String maxDiscount,
                                                            String minInvoice) {
        ChuongTrinhGiamGia promo = new ChuongTrinhGiamGia();
        promo.setId(promoId);
        promo.setCode("KM-UNIT");
        promo.setName("Giam gia Unit");
        promo.setType(PromotionType.DISCOUNT);
        promo.setStatus(PromotionStatus.ACTIVE);
        promo.setStartAt(NOW.minusSeconds(3600));
        promo.setEndAt(NOW.plusSeconds(3600));
        promo.setMinimumInvoiceAmount(new BigDecimal(minInvoice));
        promo.setDiscountRate(new BigDecimal(rate));
        promo.setMaximumDiscount(new BigDecimal(maxDiscount));
        return promo;
    }
}
