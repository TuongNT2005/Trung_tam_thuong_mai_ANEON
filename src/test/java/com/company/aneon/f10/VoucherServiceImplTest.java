package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử đơn vị VoucherServiceImpl về tạo kho voucher, chuẩn hóa mã code, phát hành giới hạn và quy trình đổi voucher
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.company.aneon.f10.constant.VoucherDiscountType;
import com.company.aneon.f10.constant.VoucherIssueStatus;
import com.company.aneon.f10.dto.PromotionDtos;
import com.company.aneon.f10.entity.PhieuUuDai;
import com.company.aneon.f10.entity.PhieuUuDaiKhachHang;
import com.company.aneon.f10.integration.CustomerLookupPort;
import com.company.aneon.f10.integration.F01LookupPort;
import com.company.aneon.f10.integration.InvoiceLookupPort;
import com.company.aneon.f10.integration.PersonLookupPort;
import com.company.aneon.f10.repository.PhieuUuDaiCuaHangRepository;
import com.company.aneon.f10.repository.PhieuUuDaiKhachHangRepository;
import com.company.aneon.f10.repository.PhieuUuDaiRepository;
import com.company.aneon.f10.service.VoucherServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;
import com.company.aneon.shared.security.AneonPrincipal;
import com.company.aneon.shared.security.LocalIdentityFilter;
import com.company.aneon.shared.security.RolePermissions;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho VoucherServiceImpl (UT_F10_34 .. UT_F10_42).
 */
@ExtendWith(MockitoExtension.class)
class VoucherServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-01T10:00:00Z");

    @Mock PhieuUuDaiRepository voucherRepo;
    @Mock PhieuUuDaiKhachHangRepository customerVoucherRepo;
    @Mock PhieuUuDaiCuaHangRepository voucherStoreRepo;
    @Mock CustomerLookupPort customerLookupPort;
    @Mock InvoiceLookupPort invoiceLookupPort;
    @Mock PersonLookupPort personLookupPort;
    @Mock F01LookupPort f01LookupPort;
    @Mock AccessScopePort accessScopePort;

    private VoucherServiceImpl service;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        service = new VoucherServiceImpl(
                voucherRepo, customerVoucherRepo, voucherStoreRepo,
                customerLookupPort, invoiceLookupPort, personLookupPort,
                f01LookupPort, accessScopePort, Clock.fixed(NOW, ZoneOffset.UTC));
        actorId = UUID.randomUUID();
        lenient().when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        lenient().when(accessScopePort.currentActorId()).thenReturn(Optional.of(actorId));
        Set<String> roles = Set.of("MANAGEMENT", "MARKETING", "OPERATIONS");
        SecurityContextHolder.getContext().setAuthentication(
                new LocalIdentityFilter.LocalAuthenticationToken(
                        new AneonPrincipal(actorId, "unit-voucher", roles),
                        RolePermissions.authoritiesForRoles(roles)));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_34 - Kiểm tra tạo kho voucher với cấu hình hạn mức hợp lệ thành công
     * Phiên bản: Version 1
     */
    @Test
    void taoVoucherKhoThanhCong() {
        when(voucherRepo.existsByCodeIgnoreCase("TET-2026")).thenReturn(false);
        when(voucherRepo.save(any(PhieuUuDai.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.CreateVoucherRequest request = voucherRequest("TET-2026", 100, 2);
        PromotionDtos.VoucherSummary summary = service.create(request);

        assertThat(summary.id()).isNotNull();
        assertThat(summary.code()).isEqualTo("TET-2026");
        assertThat(summary.issuedLimit()).isEqualTo(100);
        verify(voucherRepo).save(any(PhieuUuDai.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_35 - Kiểm tra chuẩn hóa mã voucher in hoa ở service và kiểm tra @Pattern trên DTO
     * Phiên bản: Version 1
     */
    @Test
    void voucherCodeTuDongChuyenHoa() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        PromotionDtos.CreateVoucherRequest lowercaseReq = voucherRequest("vip10", 50, 1);
        Set<ConstraintViolation<PromotionDtos.CreateVoucherRequest>> violations = validator.validate(lowercaseReq);
        assertThat(violations).anyMatch(v -> "code".equals(v.getPropertyPath().toString()));

        PromotionDtos.CreateVoucherRequest uppercaseReq = voucherRequest("VIP10", 50, 1);
        assertThat(validator.validate(uppercaseReq)).isEmpty();
        when(voucherRepo.existsByCodeIgnoreCase("VIP10")).thenReturn(false);
        when(voucherRepo.save(any(PhieuUuDai.class))).thenAnswer(inv -> inv.getArgument(0));
        PromotionDtos.VoucherSummary summary = service.create(uppercaseReq);
        assertThat(summary.code()).isEqualTo("VIP10");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_36 - Kiểm tra cấu hình issuedLimit=0 cho phép phát hành không giới hạn
     * Phiên bản: Version 1
     */
    @Test
    void issuedLimitBang0LaVoHan() {
        UUID voucherId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 0, 5);

        when(customerVoucherRepo.findByVoucherIdAndIssueReference(voucherId, "REF-UNLIM"))
                .thenReturn(Optional.empty());
        when(voucherRepo.findWithLockById(voucherId)).thenReturn(Optional.of(voucher));
        when(customerLookupPort.customerExists(customerId)).thenReturn(true);
        when(customerVoucherRepo.countByVoucherIdAndCustomerIdAndStatusNot(
                voucherId, customerId, VoucherIssueStatus.REVOKED)).thenReturn(0L);
        when(voucherRepo.incrementIssuedCount(voucherId)).thenReturn(1);
        when(customerVoucherRepo.save(any(PhieuUuDaiKhachHang.class))).thenAnswer(inv -> inv.getArgument(0));

        PromotionDtos.CustomerVoucherResponse response = service.issue(
                voucherId, new PromotionDtos.IssueVoucherRequest(customerId, "REF-UNLIM"));

        assertThat(response.status()).isEqualTo(VoucherIssueStatus.ISSUED);
        assertThat(response.duplicate()).isFalse();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_37 - Kiểm tra phát hành khi kho voucher đã hết (increment trả 0) sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void phatVoucherHetKhoNem409() {
        UUID voucherId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 10, 2);

        when(customerVoucherRepo.findByVoucherIdAndIssueReference(voucherId, "REF-EMPTY"))
                .thenReturn(Optional.empty());
        when(voucherRepo.findWithLockById(voucherId)).thenReturn(Optional.of(voucher));
        when(customerLookupPort.customerExists(customerId)).thenReturn(true);
        when(customerVoucherRepo.countByVoucherIdAndCustomerIdAndStatusNot(
                voucherId, customerId, VoucherIssueStatus.REVOKED)).thenReturn(0L);
        when(voucherRepo.incrementIssuedCount(voucherId)).thenReturn(0);

        assertThatThrownBy(() -> service.issue(
                voucherId, new PromotionDtos.IssueVoucherRequest(customerId, "REF-EMPTY")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_38 - Kiểm tra phát hành vượt quá perCustomerLimit cho một khách sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void phatVoucherVuotPerCustomerLimitNem409() {
        UUID voucherId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 50, 1);

        when(voucherRepo.findWithLockById(voucherId)).thenReturn(Optional.of(voucher));
        when(customerLookupPort.customerExists(customerId)).thenReturn(true);
        when(customerVoucherRepo.countByVoucherIdAndCustomerIdAndStatusNot(
                voucherId, customerId, VoucherIssueStatus.REVOKED)).thenReturn(1L);

        assertThatThrownBy(() -> service.issue(
                voucherId, new PromotionDtos.IssueVoucherRequest(customerId, "REF-LIMIT")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_39 - Kiểm tra phát hành lặp lại cùng issueReference trả về bản ghi cũ và không trừ kho
     * Phiên bản: Version 1
     */
    @Test
    void phatVoucherCungReferenceIdempotent() {
        UUID voucherId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID existingId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 20, 2);

        PhieuUuDaiKhachHang existing = new PhieuUuDaiKhachHang();
        existing.setId(existingId);
        existing.setVoucher(voucher);
        existing.setCustomerId(customerId);
        existing.setStatus(VoucherIssueStatus.ISSUED);
        existing.setIssuedAt(NOW.minusSeconds(60));
        existing.setIssueReference("ORDER-77");

        when(voucherRepo.findWithLockById(voucherId)).thenReturn(Optional.of(voucher));
        when(customerLookupPort.customerExists(customerId)).thenReturn(true);
        when(customerVoucherRepo.countByVoucherIdAndCustomerIdAndStatusNot(
                voucherId, customerId, VoucherIssueStatus.REVOKED)).thenReturn(0L);
        when(customerVoucherRepo.findByVoucherIdAndIssueReference(voucherId, "ORDER-77"))
                .thenReturn(Optional.of(existing));

        PromotionDtos.CustomerVoucherResponse response = service.issue(
                voucherId, new PromotionDtos.IssueVoucherRequest(customerId, "ORDER-77"));

        assertThat(response.id()).isEqualTo(existingId);
        assertThat(response.duplicate()).isTrue();
        verify(voucherRepo, never()).incrementIssuedCount(any());
        verify(customerVoucherRepo, never()).save(any());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_40 - Kiểm tra đổi voucher từ trạng thái ISSUED sang USED thành công
     * Phiên bản: Version 1
     */
    @Test
    void redeemVoucherIssuedSangUsedThanhCong() {
        UUID voucherId = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 20, 2);

        PhieuUuDaiKhachHang instance = new PhieuUuDaiKhachHang();
        instance.setId(instanceId);
        instance.setVoucher(voucher);
        instance.setCustomerId(customerId);
        instance.setStatus(VoucherIssueStatus.ISSUED);

        when(customerVoucherRepo.findWithLockById(instanceId)).thenReturn(Optional.of(instance));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, customerId, UUID.randomUUID(),
                        new BigDecimal("500000"), true)));
        when(voucherRepo.incrementUsedCount(voucherId)).thenReturn(1);

        PromotionDtos.RedeemResult result = service.redeem(
                instanceId, new PromotionDtos.RedeemVoucherRequest(invoiceId, "REDEEM-01"));

        assertThat(result.instanceId()).isEqualTo(instanceId);
        assertThat(result.status()).isEqualTo(VoucherIssueStatus.USED);
        assertThat(result.purchaseInvoiceId()).isEqualTo(invoiceId);
        assertThat(instance.getRedeemedAt()).isEqualTo(NOW);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_41 - Kiểm tra đổi lại voucher đã ở trạng thái USED sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void redeemVoucherDaUsedNem409() {
        UUID voucherId = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 20, 2);

        PhieuUuDaiKhachHang instance = new PhieuUuDaiKhachHang();
        instance.setId(instanceId);
        instance.setVoucher(voucher);
        instance.setCustomerId(customerId);
        instance.setStatus(VoucherIssueStatus.USED);

        when(customerVoucherRepo.findWithLockById(instanceId)).thenReturn(Optional.of(instance));

        assertThatThrownBy(() -> service.redeem(
                instanceId, new PromotionDtos.RedeemVoucherRequest(UUID.randomUUID(), "REDEEM-AGAIN")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_42 - Kiểm tra đổi voucher thuộc khách hàng khác ném 403 (người dùng khác) và hóa đơn khác khách ném 409
     * Phiên bản: Version 1
     */
    @Test
    void redeemVoucherCuaKhachKhacNem409() {
        UUID voucherId = UUID.randomUUID();
        UUID instanceId = UUID.randomUUID();
        UUID ownerCustomerId = UUID.randomUUID();
        UUID otherCustomerId = UUID.randomUUID();
        UUID invoiceId = UUID.randomUUID();
        PhieuUuDai voucher = activeVoucher(voucherId, 20, 2);

        PhieuUuDaiKhachHang instance = new PhieuUuDaiKhachHang();
        instance.setId(instanceId);
        instance.setVoucher(voucher);
        instance.setCustomerId(ownerCustomerId);
        instance.setStatus(VoucherIssueStatus.ISSUED);

        when(customerVoucherRepo.findWithLockById(instanceId)).thenReturn(Optional.of(instance));
        // Tai khoan khach hang khac chu so huu voucher tra ACCESS_DENIED (403)
        Set<String> customerRoles = Set.of("CUSTOMER");
        SecurityContextHolder.getContext().setAuthentication(
                new LocalIdentityFilter.LocalAuthenticationToken(
                        new AneonPrincipal(actorId, "other-customer", customerRoles),
                        RolePermissions.authoritiesForRoles(customerRoles)));
        when(personLookupPort.customerLinkOf(actorId)).thenReturn(Optional.of(otherCustomerId));
        assertThatThrownBy(() -> service.redeem(
                instanceId, new PromotionDtos.RedeemVoucherRequest(invoiceId, "REDEEM-STEAL")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        // Nhan vien thu ngan nhung hoa don thuoc khach khac tra BUSINESS_CONFLICT (409)
        Set<String> staffRoles = Set.of("MANAGEMENT", "MARKETING", "OPERATIONS");
        SecurityContextHolder.getContext().setAuthentication(
                new LocalIdentityFilter.LocalAuthenticationToken(
                        new AneonPrincipal(actorId, "unit-voucher", staffRoles),
                        RolePermissions.authoritiesForRoles(staffRoles)));
        when(invoiceLookupPort.findInvoice(invoiceId)).thenReturn(Optional.of(
                new InvoiceLookupPort.InvoiceRef(invoiceId, otherCustomerId, UUID.randomUUID(),
                        new BigDecimal("500000"), true)));
        assertThatThrownBy(() -> service.redeem(
                instanceId, new PromotionDtos.RedeemVoucherRequest(invoiceId, "REDEEM-WRONG-INV")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo DTO yêu cầu khởi tạo voucher mẫu dùng chung cho các test
     * Phiên bản: Version 1
     */
    private static PromotionDtos.CreateVoucherRequest voucherRequest(String code, int issuedLimit,
                                                                     int perCustomerLimit) {
        return new PromotionDtos.CreateVoucherRequest(
                code, "Voucher " + code, VoucherDiscountType.FIXED_AMOUNT,
                new BigDecimal("50000"), null, new BigDecimal("200000"),
                issuedLimit, perCustomerLimit,
                NOW.minusSeconds(3600), NOW.plusSeconds(86400), List.of());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể PhieuUuDai còn hiệu lực phục vụ kiểm thử phát hành và đổi voucher
     * Phiên bản: Version 1
     */
    private static PhieuUuDai activeVoucher(UUID id, int issuedLimit, int perCustomerLimit) {
        PhieuUuDai voucher = new PhieuUuDai();
        voucher.setId(id);
        voucher.setCode("VC-UNIT");
        voucher.setName("Voucher Unit");
        voucher.setDiscountType(VoucherDiscountType.FIXED_AMOUNT);
        voucher.setValue(new BigDecimal("50000"));
        voucher.setMinimumInvoiceAmount(new BigDecimal("200000"));
        voucher.setIssuedLimit(issuedLimit);
        voucher.setPerCustomerLimit(perCustomerLimit);
        voucher.setValidFrom(NOW.minusSeconds(3600));
        voucher.setExpiresAt(NOW.plusSeconds(86400));
        voucher.setActive(true);
        return voucher;
    }
}
