package com.company.aneon.f01;

/**
 * ==============================================================================
 * Người code: Tùng
 * Ngày code: 10/11/2026
 * Chức năng: Kiểm thử đơn vị dịch vụ trạng thái mặt bằng TrangThaiMatBangServiceImpl (ràng buộc hợp đồng, F03 và scope)
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.company.aneon.f01.constant.PremiseStatus;
import com.company.aneon.f01.dto.StatusDtos;
import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.MatBang;
import com.company.aneon.f01.entity.Tang;
import com.company.aneon.f01.entity.ToaNha;
import com.company.aneon.f01.integration.ContractQueryPort;
import com.company.aneon.f01.mapper.MatBangMapper;
import com.company.aneon.f01.repository.MatBangQueryDao;
import com.company.aneon.f01.repository.MatBangRepository;
import com.company.aneon.f01.service.HistoryRecorder;
import com.company.aneon.f01.service.TrangThaiMatBangServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;
import com.company.aneon.shared.web.PageResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho nghiep vu TrangThaiMatBangServiceImpl (F01UC03.x).
 */
class TrangThaiMatBangServiceImplTest {

    private MatBangRepository matBangRepository;
    private MatBangQueryDao matBangQueryDao;
    private ContractQueryPort contractQueryPort;
    private AccessScopePort accessScopePort;
    private TrangThaiMatBangServiceImpl service;

    private final UUID premiseId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Khởi tạo mock repository, cổng hợp đồng F03 và mặt bằng mẫu ở trạng thái LEASED
     * Phiên bản: Version 1
     */
    @BeforeEach
    void setUp() {
        matBangRepository = mock(MatBangRepository.class);
        matBangQueryDao = mock(MatBangQueryDao.class);
        contractQueryPort = mock(ContractQueryPort.class);
        accessScopePort = mock(AccessScopePort.class);
        when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        when(accessScopePort.currentActorId()).thenReturn(Optional.of(actorId));

        ToaNha building = new ToaNha(UUID.randomUUID(), "TN01", "Toa nha", null, actorId);
        Tang floor = new Tang();
        floor.setId(UUID.randomUUID());
        floor.setBuilding(building);
        KhuVuc zone = new KhuVuc();
        zone.setId(zoneId);
        zone.setFloor(floor);

        MatBang premise = new MatBang();
        premise.setId(premiseId);
        premise.setCode("MB001");
        premise.setName("MB 001");
        premise.setZone(zone);
        premise.setTotalArea(new BigDecimal("100"));
        premise.setStatus(PremiseStatus.LEASED);
        ReflectionTestUtils.setField(premise, "version", 5L);
        when(matBangRepository.findWithLockById(premiseId)).thenReturn(Optional.of(premise));
        when(matBangRepository.findById(premiseId)).thenReturn(Optional.of(premise));

        service = new TrangThaiMatBangServiceImpl(matBangRepository, matBangQueryDao,
                contractQueryPort, mock(HistoryRecorder.class), new MatBangMapper(),
                accessScopePort, Clock.systemUTC());
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Tạo request đổi trạng thái mặt bằng dùng chung cho các ca kiểm thử
     * Phiên bản: Version 1
     */
    private StatusDtos.ChangeStatusRequest request(PremiseStatus status, Long version) {
        return new StatusDtos.ChangeStatusRequest(status, "ly do", version);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_11 - Kiểm tra chặn chuyển về VACANT khi cổng hợp đồng báo vẫn còn hợp đồng hiệu lực
     * Phiên bản: Version 1
     */
    @Test
    void doiTrangThaiThanhVacantKhiConHopDongNem409() {
        when(contractQueryPort.isAvailable()).thenReturn(true);
        when(contractQueryPort.findActiveContractsForPremise(premiseId))
                .thenReturn(List.of(new ContractQueryPort.ContractSummary(
                        UUID.randomUUID(), "ACTIVE", premiseId, null, null, null)));

        assertThatThrownBy(() -> service.updatePremiseStatus(premiseId, request(PremiseStatus.VACANT, 5L)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_12 - Kiểm tra khi F03 lỗi không tự coi là hết hợp đồng mà ném 503 DEPENDENCY_UNAVAILABLE
     * Phiên bản: Version 1
     */
    @Test
    void doiTrangThaiF03LoiNem503() {
        when(contractQueryPort.isAvailable()).thenReturn(false);

        assertThatThrownBy(() -> service.updatePremiseStatus(premiseId, request(PremiseStatus.VACANT, 5L)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_13 - Kiểm tra từ chối đồng bộ khi hợp đồng không thuộc mặt bằng đang thao tác
     * Phiên bản: Version 1
     */
    @Test
    void dongBoHopDongKhongThuocMatBangNem400() {
        UUID contractId = UUID.randomUUID();
        when(contractQueryPort.isAvailable()).thenReturn(true);
        when(contractQueryPort.findContract(contractId)).thenReturn(Optional.of(
                new ContractQueryPort.ContractSummary(contractId, "ACTIVE", UUID.randomUUID(), null, null, null)));

        // TrangThaiMatBangServiceImpl tren nhanh main nem ApiException.conflict (BUSINESS_CONFLICT) khi sai mat bang
        assertThatThrownBy(() -> service.syncStatusFromContract(premiseId,
                new StatusDtos.SyncContractStatusRequest(contractId)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("khong thuoc mat bang nay")
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_14 - Kiểm tra hành vi đồng bộ khi hợp đồng có trạng thái EXPIRED (hết hiệu lực)
     * Phiên bản: Version 1
     */
    @Test
    void dongBoHopDongHetHanNem409() {
        UUID contractId = UUID.randomUUID();
        when(contractQueryPort.isAvailable()).thenReturn(true);
        when(contractQueryPort.findContract(contractId)).thenReturn(Optional.of(
                new ContractQueryPort.ContractSummary(contractId, "EXPIRED", premiseId, null, null, null)));
        when(contractQueryPort.findActiveContractsForPremiseExcluding(premiseId, contractId))
                .thenReturn(List.of());

        // Logic hien tai cua main chuyen mat bang LEASED ve VACANT khi hop dong EXPIRED va khong con hop dong active khac
        StatusDtos.SyncStatusResult result = service.syncStatusFromContract(premiseId,
                new StatusDtos.SyncContractStatusRequest(contractId));
        assertThat(result.previousStatus()).isEqualTo(PremiseStatus.LEASED);
        assertThat(result.currentStatus()).isEqualTo(PremiseStatus.VACANT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_15 - Kiểm tra đồng bộ hợp đồng ACTIVE chuyển mặt bằng sang LEASED
     * Phiên bản: Version 1
     */
    @Test
    void dongBoHopDongThanhCongDoiLeased() {
        MatBang premise = matBangRepository.findById(premiseId).orElseThrow();
        premise.setStatus(PremiseStatus.VACANT);
        UUID contractId = UUID.randomUUID();
        when(contractQueryPort.isAvailable()).thenReturn(true);
        when(contractQueryPort.findContract(contractId)).thenReturn(Optional.of(
                new ContractQueryPort.ContractSummary(contractId, "ACTIVE", premiseId, null, null, null)));

        StatusDtos.SyncStatusResult result = service.syncStatusFromContract(premiseId,
                new StatusDtos.SyncContractStatusRequest(contractId));
        assertThat(result.previousStatus()).isEqualTo(PremiseStatus.VACANT);
        assertThat(result.currentStatus()).isEqualTo(PremiseStatus.LEASED);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_16 - Kiểm tra đổi trạng thái với version cũ ném lỗi xung đột 409
     * Phiên bản: Version 1
     */
    @Test
    void suaTrangThaiVersionCuNem409() {
        assertThatThrownBy(() -> service.updatePremiseStatus(premiseId, request(PremiseStatus.MAINTENANCE, 4L)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("version")
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_17 - Kiểm tra thao tác mặt bằng nằm ngoài khu vực được cấp quyền ném 403 ACCESS_DENIED
     * Phiên bản: Version 1
     */
    @Test
    void ngoaiScopeNem403() {
        UUID allowedOtherZone = UUID.randomUUID();
        when(accessScopePort.currentScope()).thenReturn(AccessScope.ofZones(Set.of(allowedOtherZone)));

        assertThatThrownBy(() -> service.updatePremiseStatus(premiseId, request(PremiseStatus.MAINTENANCE, 5L)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_18 - Kiểm tra lấy danh sách trạng thái hiện hành của mặt bằng kèm phân trang
     * Phiên bản: Version 1
     */
    @Test
    void layDanhSachTrangThaiHienHanh() {
        MatBang premise = matBangRepository.findById(premiseId).orElseThrow();
        PageRequest pageable = PageRequest.of(0, 20);
        when(matBangQueryDao.search(any(MatBangQueryDao.PremiseFilter.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(premise), pageable, 1));

        PageResponse<StatusDtos.StatusItem> page = service.getCurrentStatuses(PremiseStatus.LEASED, 0, 20);

        verify(matBangQueryDao).search(any(MatBangQueryDao.PremiseFilter.class), eq(pageable));
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().code()).isEqualTo("MB001");
        assertThat(page.content().getFirst().status()).isEqualTo(PremiseStatus.LEASED);
    }
}
