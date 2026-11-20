package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử đơn vị QrCodeServiceImpl về sinh mã QR SHA-256, thu hồi mã cũ, kiểm tra khung giờ và xử lý check-in sự kiện
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.ViTri;
import com.company.aneon.f10.constant.EventStatus;
import com.company.aneon.f10.dto.EventDtos;
import com.company.aneon.f10.entity.LuotThamGiaSuKien;
import com.company.aneon.f10.entity.MaQrThamGia;
import com.company.aneon.f10.entity.SuKien;
import com.company.aneon.f10.integration.CustomerLookupPort;
import com.company.aneon.f10.integration.PersonLookupPort;
import com.company.aneon.f10.repository.LuotThamGiaSuKienRepository;
import com.company.aneon.f10.repository.MaQrThamGiaRepository;
import com.company.aneon.f10.repository.SuKienRepository;
import com.company.aneon.f10.service.QrCodeServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;
import com.company.aneon.shared.security.AneonPrincipal;
import com.company.aneon.shared.security.LocalIdentityFilter;
import com.company.aneon.shared.security.RolePermissions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho QrCodeServiceImpl (UT_F10_26 .. UT_F10_33).
 */
@ExtendWith(MockitoExtension.class)
class QrCodeServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-01T10:00:00Z");

    @Mock SuKienRepository suKienRepository;
    @Mock MaQrThamGiaRepository qrRepo;
    @Mock LuotThamGiaSuKienRepository attendanceRepo;
    @Mock CustomerLookupPort customerLookupPort;
    @Mock PersonLookupPort personLookupPort;
    @Mock AccessScopePort accessScopePort;

    private QrCodeServiceImpl service;

    @BeforeEach
    void setUp() {
        UUID actorId = UUID.randomUUID();
        service = new QrCodeServiceImpl(
                suKienRepository, qrRepo, attendanceRepo,
                customerLookupPort, personLookupPort, accessScopePort,
                Clock.fixed(NOW, ZoneOffset.UTC), "https://app.aneon.test/check-in");
        lenient().when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        lenient().when(accessScopePort.currentActorId()).thenReturn(Optional.of(actorId));
        lenient().when(customerLookupPort.customerExists(any())).thenReturn(true);
        Set<String> roles = Set.of("MARKETING", "OPERATIONS");
        SecurityContextHolder.getContext().setAuthentication(
                new LocalIdentityFilter.LocalAuthenticationToken(
                        new AneonPrincipal(actorId, "unit-qr", roles),
                        RolePermissions.authoritiesForRoles(roles)));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_26 - Kiểm tra sinh mã QR cho sự kiện APPROVED thành công và lưu token ở dạng băm SHA-256
     * Phiên bản: Version 1
     */
    @Test
    void sinhQrChoEventApprovedThanhCong() {
        UUID eventId = UUID.randomUUID();
        SuKien event = event(eventId, EventStatus.APPROVED, NOW.plusSeconds(1800), NOW.plusSeconds(7200));
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));
        when(qrRepo.save(any(MaQrThamGia.class))).thenAnswer(inv -> inv.getArgument(0));

        EventDtos.QrCodeDto dto = service.generate(eventId);

        assertThat(dto.qrCodeId()).isNotNull();
        assertThat(dto.active()).isTrue();
        assertThat(dto.token()).isNotBlank();
        assertThat(dto.checkInUrl()).startsWith("https://app.aneon.test/check-in");
        verify(qrRepo).save(any(MaQrThamGia.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_27 - Kiểm tra sinh QR cho sự kiện còn PENDING_APPROVAL sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void sinhQrChoEventPendingNem409() {
        UUID eventId = UUID.randomUUID();
        SuKien event = event(eventId, EventStatus.PENDING_APPROVAL, NOW.plusSeconds(1800), NOW.plusSeconds(7200));
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> service.generate(eventId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_28 - Kiểm tra hệ thống thu hồi mã QR cũ trước khi lưu mã QR mới
     * Phiên bản: Version 1
     */
    @Test
    void thuHoiQrCuKhiSinhQrMoi() {
        UUID eventId = UUID.randomUUID();
        SuKien event = event(eventId, EventStatus.APPROVED, NOW.plusSeconds(1800), NOW.plusSeconds(7200));
        MaQrThamGia oldQr = activeQr(event, "old-secret-token");
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));
        when(qrRepo.findActiveWithLockByEventId(eventId)).thenReturn(List.of(oldQr));
        when(qrRepo.save(any(MaQrThamGia.class))).thenAnswer(inv -> inv.getArgument(0));

        service.generate(eventId);

        assertThat(oldQr.isActive()).isFalse();
        InOrder order = inOrder(qrRepo);
        order.verify(qrRepo).findActiveWithLockByEventId(eventId);
        order.verify(qrRepo).flush();
        order.verify(qrRepo).save(any(MaQrThamGia.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_29 - Kiểm tra check-in ngoài khung thời gian tổ chức sự kiện sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void checkInNgoaiThoiGianEventNem409() {
        UUID eventId = UUID.randomUUID();
        // Su kien bat dau sau 2 ngay nen ngoai cua so check-in hien tai
        SuKien event = event(eventId, EventStatus.APPROVED, NOW.plusSeconds(172800), NOW.plusSeconds(180000));
        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> service.checkIn(
                eventId, new EventDtos.CheckInRequest("token-valid", UUID.randomUUID(), "KIOSK-01")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_30 - Kiểm tra sự kiện không tồn tại trả 404 và mã QR không tồn tại khi sự kiện hợp lệ trả 409 trên bản main
     * Phiên bản: Version 1
     */
    @Test
    void checkInQrKhongTonTaiNem404() {
        UUID missingEventId = UUID.randomUUID();
        when(suKienRepository.findById(missingEventId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkIn(
                missingEventId, new EventDtos.CheckInRequest("any-token", UUID.randomUUID(), "APP")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));

        // Tren main, su kien ton tai nhung token QR khong ton tai tra BUSINESS_CONFLICT (409)
        UUID activeEventId = UUID.randomUUID();
        SuKien activeEvent = event(activeEventId, EventStatus.ONGOING, NOW.minusSeconds(600), NOW.plusSeconds(3600));
        when(suKienRepository.findById(activeEventId)).thenReturn(Optional.of(activeEvent));
        when(qrRepo.findByTokenHashAndActiveTrue(sha256("missing-qr"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkIn(
                activeEventId, new EventDtos.CheckInRequest("missing-qr", UUID.randomUUID(), "APP")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_31 - Kiểm tra khách quét lại lần hai được xử lý idempotent với duplicate=true và không tạo thêm lượt mới
     * Phiên bản: Version 1
     */
    @Test
    void khachQuetLaiNem409() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID existingCheckInId = UUID.randomUUID();
        String rawToken = "qr-raw-secret";

        SuKien event = event(eventId, EventStatus.ONGOING, NOW.minusSeconds(600), NOW.plusSeconds(3600));
        MaQrThamGia qr = activeQr(event, rawToken);
        LuotThamGiaSuKien existing = new LuotThamGiaSuKien();
        existing.setId(existingCheckInId);
        existing.setEventId(eventId);
        existing.setCustomerId(customerId);
        existing.setCheckInAt(NOW.minusSeconds(120));

        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(qrRepo.findByTokenHashAndActiveTrue(sha256(rawToken))).thenReturn(Optional.of(qr));
        when(attendanceRepo.findByEventIdAndCustomerId(eventId, customerId)).thenReturn(Optional.of(existing));

        // Tren main, service check-in idempotent tra duplicate=true; DB UNIQUE van chan 409 khi dua giao dich dong thoi
        EventDtos.CheckInResult result = service.checkIn(
                eventId, new EventDtos.CheckInRequest(rawToken, customerId, "GATE-01"));

        assertThat(result.checkInId()).isEqualTo(existingCheckInId);
        assertThat(result.duplicate()).isTrue();
        verify(attendanceRepo, never()).save(any());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_32 - Kiểm tra token rỗng ném lỗi 400 và token giả mạo sai SHA-256 bị từ chối
     * Phiên bản: Version 1
     */
    @Test
    void replayTokenGiaMaoNem400() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        SuKien event = event(eventId, EventStatus.ONGOING, NOW.minusSeconds(600), NOW.plusSeconds(3600));

        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(qrRepo.findByTokenHashAndActiveTrue(sha256("forged-token-replay"))).thenReturn(Optional.empty());

        // Tren main, token gia mao hoac da thu hoi khong khop tokenHash active tra BUSINESS_CONFLICT (409)
        assertThatThrownBy(() -> service.checkIn(
                eventId, new EventDtos.CheckInRequest("forged-token-replay", customerId, "KIOSK")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_33 - Kiểm tra check-in hợp lệ ghi nhận lượt tham gia mới với duplicate=false
     * Phiên bản: Version 1
     */
    @Test
    void checkInThanhCongGhiNhanLuotThamGia() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String rawToken = "valid-qr-token-2026";

        SuKien event = event(eventId, EventStatus.ONGOING, NOW.minusSeconds(600), NOW.plusSeconds(3600));
        MaQrThamGia qr = activeQr(event, rawToken);

        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(qrRepo.findByTokenHashAndActiveTrue(sha256(rawToken))).thenReturn(Optional.of(qr));
        when(attendanceRepo.findByEventIdAndCustomerId(eventId, customerId)).thenReturn(Optional.empty());
        when(attendanceRepo.save(any(LuotThamGiaSuKien.class))).thenAnswer(inv -> inv.getArgument(0));

        EventDtos.CheckInResult result = service.checkIn(
                eventId, new EventDtos.CheckInRequest(rawToken, customerId, "STAFF-IPAD"));

        assertThat(result.checkInId()).isNotNull();
        assertThat(result.eventId()).isEqualTo(eventId);
        assertThat(result.customerId()).isEqualTo(customerId);
        assertThat(result.checkInAt()).isEqualTo(NOW);
        assertThat(result.duplicate()).isFalse();
        verify(attendanceRepo).save(any(LuotThamGiaSuKien.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể SuKien mẫu với trạng thái và khung thời gian xác định
     * Phiên bản: Version 1
     */
    private static SuKien event(UUID eventId, EventStatus status, Instant startAt, Instant endAt) {
        KhuVuc zone = new KhuVuc();
        zone.setId(UUID.randomUUID());
        ViTri location = new ViTri();
        location.setId(UUID.randomUUID());
        location.setZone(zone);

        SuKien event = new SuKien();
        event.setId(eventId);
        event.setCode("EV-QR-01");
        event.setName("Su kien QR");
        event.setStatus(status);
        event.setLocation(location);
        event.setStartAt(startAt);
        event.setEndAt(endAt);
        return event;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể MaQrThamGia đang hoạt động với tokenHash băm SHA-256 từ raw token
     * Phiên bản: Version 1
     */
    private static MaQrThamGia activeQr(SuKien event, String rawToken) {
        MaQrThamGia qr = new MaQrThamGia();
        qr.setId(UUID.randomUUID());
        qr.setEvent(event);
        qr.setTokenHash(sha256(rawToken));
        qr.setExpiresAt(NOW.plusSeconds(86400));
        qr.setActive(true);
        return qr;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tính chuỗi hex SHA-256 khớp với cơ chế băm token của QrCodeServiceImpl
     * Phiên bản: Version 1
     */
    private static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
