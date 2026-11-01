package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử đơn vị EventServiceImpl cho quy trình đề xuất, tệp đính kèm, phê duyệt, xếp lịch, chi phí và phân quyền vùng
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

import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.ViTri;
import com.company.aneon.f10.constant.EventStatus;
import com.company.aneon.f10.dto.EventDtos;
import com.company.aneon.f10.entity.ChiPhiThucTe;
import com.company.aneon.f10.entity.HoatDongSuKien;
import com.company.aneon.f10.entity.SuKien;
import com.company.aneon.f10.integration.F01LookupPort;
import com.company.aneon.f10.integration.FileAttachmentAdapter;
import com.company.aneon.f10.integration.FileAttachmentPort;
import com.company.aneon.f10.integration.PersonLookupPort;
import com.company.aneon.f10.repository.ChiPhiThucTeRepository;
import com.company.aneon.f10.repository.HoatDongSuKienRepository;
import com.company.aneon.f10.repository.SuKienCuaHangRepository;
import com.company.aneon.f10.repository.SuKienRepository;
import com.company.aneon.f10.service.EventServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.reference.TepDinhKemLookupRepository;
import com.company.aneon.shared.reference.TepDinhKemRef;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;

import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho EventServiceImpl (UT_F10_04 .. UT_F10_14).
 */
@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-01T08:00:00Z");
    private static final long MAX_FILE_BYTES = 25L * 1024 * 1024;
    private static final int MAX_FILES = 10;
    private static final List<String> ALLOWED_EXTENSIONS = List.of("pdf", "docx", "png", "jpg");

    @Mock SuKienRepository suKienRepository;
    @Mock HoatDongSuKienRepository hoatDongSuKienRepository;
    @Mock ChiPhiThucTeRepository chiPhiThucTeRepository;
    @Mock SuKienCuaHangRepository suKienCuaHangRepository;
    @Mock F01LookupPort f01LookupPort;
    @Mock PersonLookupPort personLookupPort;
    @Mock FileAttachmentPort fileAttachmentPort;
    @Mock TepDinhKemLookupRepository tepDinhKemLookupRepository;
    @Mock AccessScopePort accessScopePort;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock EntityManager entityManager;

    private EventServiceImpl service;
    private UUID actorId;
    private UUID zoneId;
    private UUID locationId;

    @BeforeEach
    void setUp() {
        service = new EventServiceImpl(
                suKienRepository,
                hoatDongSuKienRepository,
                chiPhiThucTeRepository,
                suKienCuaHangRepository,
                f01LookupPort,
                personLookupPort,
                fileAttachmentPort,
                tepDinhKemLookupRepository,
                accessScopePort,
                eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC),
                MAX_FILE_BYTES,
                MAX_FILES,
                ALLOWED_EXTENSIONS,
                entityManager);

        actorId = UUID.randomUUID();
        zoneId = UUID.randomUUID();
        locationId = UUID.randomUUID();

        lenient().when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        lenient().when(accessScopePort.currentActorId()).thenReturn(Optional.of(actorId));
        lenient().when(personLookupPort.accountExists(actorId)).thenReturn(true);
        lenient().when(f01LookupPort.findLocation(locationId))
                .thenReturn(Optional.of(new F01LookupPort.LocationRef(locationId, zoneId, "Sanh trung tam", false)));
        lenient().when(entityManager.getReference(ViTri.class, locationId)).thenReturn(locationRef(locationId, zoneId));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_04 - Kiểm tra tạo đề xuất sự kiện hợp lệ chuyển sang trạng thái PENDING_APPROVAL
     * Phiên bản: Version 1
     */
    @Test
    void taoDeXuatHopLeTra201PendingApproval() {
        when(suKienRepository.existsByCodeIgnoreCase("EV-2026-01")).thenReturn(false);
        when(suKienRepository.save(any(SuKien.class))).thenAnswer(inv -> inv.getArgument(0));

        EventDtos.CreateEventProposalRequest request = proposalRequest(
                "EV-2026-01", NOW.plusSeconds(3600), NOW.plusSeconds(7200),
                new BigDecimal("20000000"), List.of());

        EventDtos.EventSummary summary = service.createProposal(request);

        assertThat(summary.code()).isEqualTo("EV-2026-01");
        assertThat(summary.status()).isEqualTo(EventStatus.PENDING_APPROVAL);
        verify(suKienRepository).save(any(SuKien.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_05 - Kiểm tra ngày kết thúc trước ngày bắt đầu khi đề xuất sự kiện sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void ngayKetThucTruocNgayBatDauNem400() {
        EventDtos.CreateEventProposalRequest request = proposalRequest(
                "EV-BAD-TIME", NOW.plusSeconds(7200), NOW.plusSeconds(3600),
                new BigDecimal("10000000"), List.of());

        assertThatThrownBy(() -> service.createProposal(request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_06 - Kiểm tra ngân sách dự kiến âm bị chặn bằng validation DTO (400)
     * Phiên bản: Version 1
     */
    @Test
    void nganSachDuKienAmNem400() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        EventDtos.CreateEventProposalRequest request = proposalRequest(
                "EV-NEG-BUDGET", NOW.plusSeconds(3600), NOW.plusSeconds(7200),
                new BigDecimal("-1000"), List.of());

        Set<ConstraintViolation<EventDtos.CreateEventProposalRequest>> violations = validator.validate(request);

        assertThat(violations)
                .anyMatch(v -> "estimatedBudget".equals(v.getPropertyPath().toString()));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_07 - Kiểm tra tệp đính kèm vượt quá 25MB bị FileAttachmentPort từ chối và ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void tepDinhKemQua25MBNem400() {
        TepDinhKemLookupRepository realCheckRepo = mock(TepDinhKemLookupRepository.class);
        TepDinhKemRef oversized = new TepDinhKemRef();
        oversized.setId(UUID.randomUUID());
        oversized.setStorageKey("proposal/big-file.pdf");
        oversized.setOriginalName("big-file.pdf");
        oversized.setSizeBytes(MAX_FILE_BYTES + 1);
        oversized.setUploadedBy(actorId);
        when(realCheckRepo.findByStorageKey("proposal/big-file.pdf")).thenReturn(Optional.of(oversized));

        FileAttachmentAdapter adapter = new FileAttachmentAdapter(realCheckRepo);
        assertThat(adapter.validateKeys(List.of("proposal/big-file.pdf"), actorId,
                MAX_FILE_BYTES, ALLOWED_EXTENSIONS, MAX_FILES)).isEmpty();

        when(suKienRepository.existsByCodeIgnoreCase("EV-BIG-FILE")).thenReturn(false);
        when(fileAttachmentPort.validateKeys(List.of("proposal/big-file.pdf"), actorId,
                MAX_FILE_BYTES, ALLOWED_EXTENSIONS, MAX_FILES)).thenReturn(List.of());

        EventDtos.CreateEventProposalRequest request = proposalRequest(
                "EV-BIG-FILE", NOW.plusSeconds(3600), NOW.plusSeconds(7200),
                new BigDecimal("15000000"), List.of("proposal/big-file.pdf"));

        assertThatThrownBy(() -> service.createProposal(request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_08 - Kiểm tra duyệt sự kiện với hành động APPROVE nhưng thiếu ngân sách duyệt sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void duyetApproveThieuNganSachNem400() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 0L);
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));

        EventDtos.ApproveEventRequest request = new EventDtos.ApproveEventRequest(
                "APPROVE", null, null, "Duyet", 0L);

        assertThatThrownBy(() -> service.approve(eventId, request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_09 - Kiểm tra từ chối sự kiện với hành động REJECT nhưng thiếu lý do sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void tuChoiRejectThieuLyDoNem400() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 0L);
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));

        EventDtos.ApproveEventRequest request = new EventDtos.ApproveEventRequest(
                "REJECT", null, "   ", "Tu choi", 0L);

        assertThatThrownBy(() -> service.approve(eventId, request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_10 - Kiểm tra xếp lịch hoạt động ngoài khung giờ sự kiện sẽ ném lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void xepLichHoatDongNgoaiKhungGioEventNem400() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 0L);
        event.setStatus(EventStatus.APPROVED);
        event.setStartAt(NOW.plusSeconds(3600));
        event.setEndAt(NOW.plusSeconds(7200));
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));

        EventDtos.CreateActivityRequest outsideActivity = new EventDtos.CreateActivityRequest(
                "Khai mac", NOW.plusSeconds(3600), NOW.plusSeconds(10800),
                locationId, actorId, "Vuot thoi gian");

        assertThatThrownBy(() -> service.addActivities(
                eventId, new EventDtos.CreateActivitiesRequest(List.of(outsideActivity))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_11 - Kiểm tra xếp lịch trùng vị trí và khung giờ nửa mở với sự kiện khác sẽ ném lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void xepLichTrungViTriKhungGioNem409() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 0L);
        event.setStatus(EventStatus.APPROVED);
        event.setStartAt(NOW.plusSeconds(3600));
        event.setEndAt(NOW.plusSeconds(7200));
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));
        when(f01LookupPort.lockLocation(locationId)).thenReturn(true);

        HoatDongSuKien existing = new HoatDongSuKien();
        existing.setId(UUID.randomUUID());
        existing.setName("Chuong trinh khac");
        when(hoatDongSuKienRepository.findConflicts(any(), any(), any(), any())).thenReturn(List.of(existing));

        EventDtos.CreateActivityRequest overlapping = new EventDtos.CreateActivityRequest(
                "Ca nhac", NOW.plusSeconds(4000), NOW.plusSeconds(6000),
                locationId, actorId, "Trung sanh");

        assertThatThrownBy(() -> service.addActivities(
                eventId, new EventDtos.CreateActivitiesRequest(List.of(overlapping))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_12 - Kiểm tra ghi nhận chi phí thực tế hợp lệ cho sự kiện đã duyệt
     * Phiên bản: Version 1
     */
    @Test
    void ghiChiPhiThucTeThanhCong() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 1L);
        event.setStatus(EventStatus.APPROVED);
        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(chiPhiThucTeRepository.save(any(ChiPhiThucTe.class))).thenAnswer(inv -> inv.getArgument(0));

        EventDtos.CreateExpenseRequest request = new EventDtos.CreateExpenseRequest(
                "Nha cung cap am thanh", "HD-001", new BigDecimal("5500000"),
                NOW, null, "Thue loa dai");

        EventDtos.ExpenseCreatedResult result = service.recordExpense(eventId, request);

        assertThat(result.id()).isNotNull();
        assertThat(result.amount()).isEqualByComparingTo("5500000");
        verify(chiPhiThucTeRepository).save(any(ChiPhiThucTe.class));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_13 - Kiểm tra dùng version cũ khi phê duyệt sự kiện sẽ ném lỗi 409 conflict
     * Phiên bản: Version 1
     */
    @Test
    void versionCuKhiDuyetNem409() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 2L);
        when(suKienRepository.findWithLockById(eventId)).thenReturn(Optional.of(event));

        EventDtos.ApproveEventRequest request = new EventDtos.ApproveEventRequest(
                "APPROVE", new BigDecimal("30000000"), null, "Duyet", 1L);

        assertThatThrownBy(() -> service.approve(eventId, request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.BUSINESS_CONFLICT));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_14 - Kiểm tra actor thuộc vùng khác không có quyền truy cập sự kiện sẽ ném lỗi 403
     * Phiên bản: Version 1
     */
    @Test
    void actorNgoaiScopeNem403() {
        UUID eventId = UUID.randomUUID();
        SuKien event = pendingEvent(eventId, 0L);
        when(suKienRepository.findWithLocationById(eventId)).thenReturn(Optional.of(event));
        when(accessScopePort.currentScope()).thenReturn(AccessScope.ofZones(Set.of(UUID.randomUUID())));

        assertThatThrownBy(() -> service.detail(eventId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo dữ liệu đề xuất sự kiện mẫu dùng chung trong EventServiceImplTest
     * Phiên bản: Version 1
     */
    private EventDtos.CreateEventProposalRequest proposalRequest(String code, Instant startAt, Instant endAt,
                                                                 BigDecimal estimatedBudget, List<String> fileKeys) {
        return new EventDtos.CreateEventProposalRequest(
                code, "Su kien " + code, "SEASONAL", locationId, startAt, endAt,
                estimatedBudget, 150, true, List.of(), fileKeys);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể SuKien đang chờ duyệt gắn vị trí và version mẫu
     * Phiên bản: Version 1
     */
    private SuKien pendingEvent(UUID eventId, long version) {
        SuKien event = new SuKien();
        event.setId(eventId);
        event.setCode("EV-UNIT");
        event.setName("Su kien Unit");
        event.setStatus(EventStatus.PENDING_APPROVAL);
        event.setLocation(locationRef(locationId, zoneId));
        event.setStartAt(NOW.plusSeconds(3600));
        event.setEndAt(NOW.plusSeconds(7200));
        event.setEstimatedBudget(new BigDecimal("25000000"));
        event.setTargetAttendees(100);
        ReflectionTestUtils.setField(event, "version", version);
        return event;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể ViTri và KhuVuc giả lập phục vụ kiểm thử scope sự kiện
     * Phiên bản: Version 1
     */
    private static ViTri locationRef(UUID locationId, UUID zoneId) {
        KhuVuc zone = new KhuVuc();
        zone.setId(zoneId);
        ViTri location = new ViTri();
        location.setId(locationId);
        location.setZone(zone);
        return location;
    }
}
