package com.company.aneon.f01;

/**
 * ==============================================================================
 * Người code: Tùng
 * Ngày code: 10/11/2026
 * Chức năng: Kiểm thử đơn vị dịch vụ quản lý mặt bằng MatBangServiceImpl (CRUD, diện tích, vị trí và scope)
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.company.aneon.f01.constant.HistoryAction;
import com.company.aneon.f01.constant.HistoryTargetType;
import com.company.aneon.f01.constant.PremiseStatus;
import com.company.aneon.f01.constant.PremiseType;
import com.company.aneon.f01.dto.PremiseDtos;
import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.MatBang;
import com.company.aneon.f01.entity.Tang;
import com.company.aneon.f01.entity.ToaNha;
import com.company.aneon.f01.entity.ViTri;
import com.company.aneon.f01.integration.DigitalMapPort;
import com.company.aneon.f01.mapper.MatBangMapper;
import com.company.aneon.f01.repository.CuaHangSapRepository;
import com.company.aneon.f01.repository.KhuVucRepository;
import com.company.aneon.f01.repository.MatBangQueryDao;
import com.company.aneon.f01.repository.MatBangRepository;
import com.company.aneon.f01.repository.ViTriRepository;
import com.company.aneon.f01.service.HistoryRecorder;
import com.company.aneon.f01.service.MatBangServiceImpl;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;
import com.company.aneon.shared.security.AccessScope;
import com.company.aneon.shared.security.AccessScopePort;
import com.company.aneon.shared.web.PageResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho nghiep vu MatBangServiceImpl (F01UC01.x).
 */
class MatBangServiceImplTest {

    private MatBangRepository matBangRepository;
    private MatBangQueryDao matBangQueryDao;
    private KhuVucRepository khuVucRepository;
    private ViTriRepository viTriRepository;
    private CuaHangSapRepository cuaHangSapRepository;
    private HistoryRecorder historyRecorder;
    private DigitalMapPort digitalMapPort;
    private AccessScopePort accessScopePort;
    private MatBangServiceImpl service;

    private final UUID zoneId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private KhuVuc defaultZone;

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Khởi tạo mock các dependency và dữ liệu khu vực mặc định trước mỗi ca test
     * Phiên bản: Version 1
     */
    @BeforeEach
    void setUp() {
        matBangRepository = mock(MatBangRepository.class);
        matBangQueryDao = mock(MatBangQueryDao.class);
        khuVucRepository = mock(KhuVucRepository.class);
        viTriRepository = mock(ViTriRepository.class);
        cuaHangSapRepository = mock(CuaHangSapRepository.class);
        historyRecorder = mock(HistoryRecorder.class);
        digitalMapPort = mock(DigitalMapPort.class);
        accessScopePort = mock(AccessScopePort.class);
        when(accessScopePort.currentScope()).thenReturn(AccessScope.ALL);
        when(accessScopePort.currentActorId()).thenReturn(Optional.of(actorId));

        ToaNha building = new ToaNha(UUID.randomUUID(), "TN01", "Toa nha 1", null, actorId);
        Tang floor = new Tang();
        floor.setId(UUID.randomUUID());
        floor.setName("Tang 1");
        floor.setBuilding(building);
        floor.setActive(true);
        defaultZone = new KhuVuc();
        defaultZone.setId(zoneId);
        defaultZone.setName("Khu A");
        defaultZone.setFloor(floor);
        defaultZone.setActive(true);
        when(khuVucRepository.findByIdAndActiveTrue(zoneId)).thenReturn(Optional.of(defaultZone));

        service = new MatBangServiceImpl(matBangRepository, matBangQueryDao,
                khuVucRepository, viTriRepository, cuaHangSapRepository,
                historyRecorder, new MatBangMapper(), digitalMapPort,
                accessScopePort, Clock.systemUTC());
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Tạo thực thể MatBang mẫu với diện tích và phiên bản lạc quan chỉ định
     * Phiên bản: Version 1
     */
    private MatBang premise(String code, BigDecimal totalArea, long version) {
        MatBang premise = new MatBang();
        premise.setId(UUID.randomUUID());
        premise.setCode(code);
        premise.setName("MB " + code);
        premise.setZone(defaultZone);
        premise.setTotalArea(totalArea);
        premise.setType(PremiseType.STORE);
        premise.setStatus(PremiseStatus.VACANT);
        ReflectionTestUtils.setField(premise, "version", version);
        return premise;
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_01 - Kiểm tra tạo mặt bằng với mã đã tồn tại ném lỗi xung đột 409
     * Phiên bản: Version 1
     */
    @Test
    void taoMatBangMaTrungNem409() {
        when(matBangRepository.existsByCodeIgnoreCase("MB001")).thenReturn(true);
        PremiseDtos.CreatePremiseRequest request = new PremiseDtos.CreatePremiseRequest(
                "MB001", "Mat bang 1", zoneId, new BigDecimal("100"), null, PremiseStatus.VACANT,
                null, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_02 - Kiểm tra sửa mặt bằng với version cũ kích hoạt xung đột khóa lạc quan 409
     * Phiên bản: Version 1
     */
    @Test
    void suaMatBangVersionCuNem409() {
        MatBang existing = premise("MB001", new BigDecimal("100"), 3);
        when(matBangRepository.findWithLockById(existing.getId())).thenReturn(Optional.of(existing));
        when(cuaHangSapRepository.sumAllocatedAreaForUpdate(existing.getId().toString())).thenReturn(BigDecimal.ZERO);
        PremiseDtos.UpdatePremiseRequest request = new PremiseDtos.UpdatePremiseRequest(
                "Ten moi", zoneId, new BigDecimal("120"), null, null, 2L);

        assertThatThrownBy(() -> service.update(existing.getId(), request))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_03 - Kiểm tra hạ tổng diện tích nhỏ hơn diện tích đã phân bổ cho cửa hàng ném 409
     * Phiên bản: Version 1
     */
    @Test
    void suaMatBangGiamDienTichNhoHonDaPhanBoNem409() {
        MatBang existing = premise("MB001", new BigDecimal("100"), 1);
        when(matBangRepository.findWithLockById(existing.getId())).thenReturn(Optional.of(existing));
        when(cuaHangSapRepository.sumAllocatedAreaForUpdate(existing.getId().toString()))
                .thenReturn(new BigDecimal("80"));
        PremiseDtos.UpdatePremiseRequest request = new PremiseDtos.UpdatePremiseRequest(
                "Mat bang thu hep", zoneId, new BigDecimal("60"), PremiseType.STORE, null, 1L);

        assertThatThrownBy(() -> service.update(existing.getId(), request))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_04 - Kiểm tra gắn vị trí mới thuộc khu vực khác bị từ chối với lỗi 400
     * Phiên bản: Version 1
     */
    @Test
    void capNhatViTriKhacKhuVucNem400() {
        MatBang existing = premise("MB001", new BigDecimal("100"), 1);
        when(matBangRepository.findWithLockById(existing.getId())).thenReturn(Optional.of(existing));

        UUID otherZoneId = UUID.randomUUID();
        KhuVuc otherZone = new KhuVuc();
        otherZone.setId(otherZoneId);
        UUID locationId = UUID.randomUUID();
        ViTri otherLocation = new ViTri();
        otherLocation.setId(locationId);
        otherLocation.setZone(otherZone);
        when(viTriRepository.findByIdAndArchivedAtIsNull(locationId)).thenReturn(Optional.of(otherLocation));

        PremiseDtos.UpdatePremiseLocationRequest request =
                new PremiseDtos.UpdatePremiseLocationRequest(locationId, "Di doi");

        assertThatThrownBy(() -> service.relocate(existing.getId(), request))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_05 - Kiểm tra di dời vị trí mặt bằng thành công và ghi lịch sử UPDATE_LOCATION
     * Phiên bản: Version 1
     */
    @Test
    void relocateCapNhatThanhCongGhiLichSu() {
        MatBang existing = premise("MB001", new BigDecimal("100"), 1);
        when(matBangRepository.findWithLockById(existing.getId())).thenReturn(Optional.of(existing));

        UUID newLocationId = UUID.randomUUID();
        ViTri newLocation = new ViTri();
        newLocation.setId(newLocationId);
        newLocation.setZone(defaultZone);
        when(viTriRepository.findByIdAndArchivedAtIsNull(newLocationId)).thenReturn(Optional.of(newLocation));
        when(digitalMapPort.isAvailable()).thenReturn(true);
        when(digitalMapPort.isLocationMappable(newLocationId)).thenReturn(true);

        PremiseDtos.LocationUpdateResult result = service.relocate(existing.getId(),
                new PremiseDtos.UpdatePremiseLocationRequest(newLocationId, "Dieu chinh so do"));

        assertThat(result.premiseId()).isEqualTo(existing.getId());
        assertThat(result.locationId()).isEqualTo(newLocationId);
        assertThat(existing.getLocation()).isEqualTo(newLocation);
        verify(matBangRepository).save(existing);
        verify(historyRecorder).record(
                eq(HistoryTargetType.MAT_BANG),
                eq(existing.getId()),
                eq(HistoryAction.UPDATE_LOCATION),
                any(),
                any(),
                eq(actorId),
                eq("Dieu chinh so do"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_06 - Kiểm tra tra cứu danh sách mặt bằng truyền đúng phạm vi khu vực AccessScope
     * Phiên bản: Version 1
     */
    @Test
    void listMatBangLocTheoScope() {
        AccessScope limitedScope = AccessScope.ofZones(Set.of(zoneId));
        when(accessScopePort.currentScope()).thenReturn(limitedScope);

        MatBang item = premise("MB-SCOPE", new BigDecimal("95"), 0);
        PageRequest pageable = PageRequest.of(0, 10);
        when(matBangQueryDao.search(any(MatBangQueryDao.PremiseFilter.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(item), pageable, 1));

        PageResponse<PremiseDtos.PremiseListItem> response =
                service.list("MB", zoneId, PremiseStatus.VACANT, 0, 10);

        ArgumentCaptor<MatBangQueryDao.PremiseFilter> filterCaptor =
                ArgumentCaptor.forClass(MatBangQueryDao.PremiseFilter.class);
        verify(matBangQueryDao).search(filterCaptor.capture(), eq(pageable));
        MatBangQueryDao.PremiseFilter captured = filterCaptor.getValue();
        assertThat(captured.scope()).isEqualTo(limitedScope);
        assertThat(captured.q()).isEqualTo("MB");
        assertThat(captured.zoneId()).isEqualTo(zoneId);
        assertThat(captured.status()).isEqualTo(PremiseStatus.VACANT);
        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().getFirst().code()).isEqualTo("MB-SCOPE");
    }
}
