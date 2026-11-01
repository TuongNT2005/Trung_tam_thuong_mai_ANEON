package com.company.aneon.f10;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Kiểm thử đơn vị EventReportServiceImpl về tổng hợp chi phí, chênh lệch ngân sách, tỷ lệ tham gia và trạng thái ROI
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.ViTri;
import com.company.aneon.f10.constant.EventStatus;
import com.company.aneon.f10.dto.EventDtos;
import com.company.aneon.f10.entity.SuKien;
import com.company.aneon.f10.repository.ChiPhiThucTeRepository;
import com.company.aneon.f10.repository.LuotThamGiaSuKienRepository;
import com.company.aneon.f10.repository.SuKienRepository;
import com.company.aneon.f10.service.EventReportServiceImpl;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Unit test cho EventReportServiceImpl (UT_F10_01 .. UT_F10_03).
 */
@ExtendWith(MockitoExtension.class)
class EventReportServiceImplTest {

    @Mock SuKienRepository suKienRepository;
    @Mock ChiPhiThucTeRepository chiPhiThucTeRepository;
    @Mock LuotThamGiaSuKienRepository luotThamGiaSuKienRepository;
    @Mock AccessScopePort accessScopePort;

    private EventReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EventReportServiceImpl(
                suKienRepository, chiPhiThucTeRepository, luotThamGiaSuKienRepository, accessScopePort);
        when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_01 - Kiểm tra báo cáo tổng hợp chi phí thực tế và tỷ lệ tham gia sự kiện
     * Phiên bản: Version 1
     */
    @Test
    void baoCaoTongHopChiPhiVaTyLeThamGia() {
        UUID eventId = UUID.randomUUID();
        SuKien event = event(eventId, new BigDecimal("100000000"), new BigDecimal("80000000"), 200);
        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(chiPhiThucTeRepository.sumActualExpense(eventId)).thenReturn(new BigDecimal("40000000"));
        when(luotThamGiaSuKienRepository.countByEventId(eventId)).thenReturn(150L);

        EventDtos.EventReportResponse report = service.report(eventId);

        assertThat(report.totalActualExpense()).isEqualByComparingTo("40000000");
        assertThat(report.actualAttendees()).isEqualTo(150L);
        assertThat(report.attendanceRate()).isEqualByComparingTo("75.00");
        assertThat(report.budgetVariance()).isEqualByComparingTo("60000000");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_02 - Kiểm tra roiPercentage là null khi chưa có doanh thu quy thuộc
     * Phiên bản: Version 1
     */
    @Test
    void roiNullKhiChuaCoDoanhThuQuyThuoc() {
        UUID eventId = UUID.randomUUID();
        SuKien eventWithExpense = event(eventId, new BigDecimal("50000000"), new BigDecimal("45000000"), 100);
        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(eventWithExpense));
        when(chiPhiThucTeRepository.sumActualExpense(eventId)).thenReturn(new BigDecimal("12000000"));
        when(luotThamGiaSuKienRepository.countByEventId(eventId)).thenReturn(20L);

        EventDtos.EventReportResponse pendingReport = service.report(eventId);
        assertThat(pendingReport.roiPercentage()).isNull();
        assertThat(pendingReport.roiStatus()).isEqualTo("PENDING_REVENUE");

        when(chiPhiThucTeRepository.sumActualExpense(eventId)).thenReturn(BigDecimal.ZERO);
        EventDtos.EventReportResponse emptyReport = service.report(eventId);
        assertThat(emptyReport.roiPercentage()).isNull();
        assertThat(emptyReport.roiStatus()).isEqualTo("NOT_AVAILABLE");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: UT_F10_03 - Kiểm tra tính toán chênh lệch ngân sách chính xác khi vượt mức duyệt
     * Phiên bản: Version 1
     */
    @Test
    void chenhLechNganSachChinhXac() {
        UUID eventId = UUID.randomUUID();
        SuKien event = event(eventId, new BigDecimal("50000000"), new BigDecimal("40000000"), 100);
        when(suKienRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(chiPhiThucTeRepository.sumActualExpense(eventId)).thenReturn(new BigDecimal("62500000"));
        when(luotThamGiaSuKienRepository.countByEventId(eventId)).thenReturn(80L);

        EventDtos.EventReportResponse report = service.report(eventId);

        assertThat(report.budgetVariance()).isEqualByComparingTo("-12500000");
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo thực thể SuKien mẫu phục vụ kiểm thử đơn vị báo cáo sự kiện
     * Phiên bản: Version 1
     */
    private static SuKien event(UUID eventId, BigDecimal approvedBudget, BigDecimal estimatedBudget,
                                int targetAttendees) {
        KhuVuc zone = new KhuVuc();
        zone.setId(UUID.randomUUID());

        ViTri location = new ViTri();
        location.setId(UUID.randomUUID());
        location.setZone(zone);

        SuKien event = new SuKien();
        event.setId(eventId);
        event.setCode("EV-RPT-01");
        event.setName("Su kien mua he");
        event.setStatus(EventStatus.FINISHED);
        event.setLocation(location);
        event.setApprovedBudget(approvedBudget);
        event.setEstimatedBudget(estimatedBudget);
        event.setTargetAttendees(targetAttendees);
        return event;
    }
}
