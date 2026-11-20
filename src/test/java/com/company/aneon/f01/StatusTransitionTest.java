package com.company.aneon.f01;

/**
 * ==============================================================================
 * Người code: Tùng
 * Ngày code: 10/11/2026
 * Chức năng: Kiểm thử đơn vị ma trận chuyển đổi trạng thái hợp lệ cho Mặt bằng và Cửa hàng sạp (F01)
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.util.Set;

import com.company.aneon.f01.constant.PremiseStatus;
import com.company.aneon.f01.constant.StatusTransition;
import com.company.aneon.f01.constant.StoreStatus;
import com.company.aneon.shared.error.ApiException;
import com.company.aneon.shared.error.ErrorCode;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ma tran chuyen trang thai D0005 cho PremiseStatus va StoreStatus.
 */
class StatusTransitionTest {

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_07 - Kiểm tra chuyển trạng thái hợp lệ từ VACANT sang LEASED
     * Phiên bản: Version 1
     */
    @Test
    void chuyenHopLeVacantSangLeased() {
        assertThat(StatusTransition.canTransition(PremiseStatus.VACANT, PremiseStatus.LEASED)).isTrue();
        assertThat(StatusTransition.allowedTargets(PremiseStatus.VACANT)).contains("LEASED");
        StatusTransition.assertCanTransition(PremiseStatus.VACANT, PremiseStatus.LEASED, "mat bang");
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_08 - Kiểm tra chuyển trạng thái từ RETIRED sang VACANT bị từ chối với lỗi 409
     * Phiên bản: Version 1
     */
    @Test
    void chuyenKhongHopLeRetiredSangVacant() {
        for (PremiseStatus target : PremiseStatus.values()) {
            assertThat(StatusTransition.canTransition(PremiseStatus.RETIRED, target))
                    .as("RETIRED -> " + target)
                    .isFalse();
        }
        assertThatThrownBy(() -> StatusTransition.assertCanTransition(
                PremiseStatus.RETIRED, PremiseStatus.VACANT, "mat bang"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_CONFLICT);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_09 - Kiểm tra chuyển LEASED sang VACANT hợp lệ trên ma trận và giữ điều kiện không lặp chính nó
     * Phiên bản: Version 1
     */
    @Test
    void leasedSangVacantCanKiemTraHopDong() {
        assertThat(StatusTransition.canTransition(PremiseStatus.LEASED, PremiseStatus.VACANT)).isTrue();
        assertThat(StatusTransition.canTransition(PremiseStatus.VACANT, PremiseStatus.VACANT)).isFalse();
        assertThat(StatusTransition.allowedTargets(PremiseStatus.LEASED)).contains("VACANT");
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: UT_F01_10 - Kiểm tra tập StoreStatus tuân thủ đồng nhất hoàn toàn với ma trận PremiseStatus
     * Phiên bản: Version 1
     */
    @Test
    void storeStatusTuanThuMaTran() {
        Set<StoreStatus> fromVacantExpected = Set.of(
                StoreStatus.RESERVED, StoreStatus.LEASED, StoreStatus.MAINTENANCE,
                StoreStatus.SUSPENDED, StoreStatus.RETIRED);
        fromVacantExpected.forEach(target ->
                assertThat(StatusTransition.canTransition(StoreStatus.VACANT, target)).isTrue());

        for (StoreStatus from : StoreStatus.values()) {
            PremiseStatus premiseFrom = PremiseStatus.valueOf(from.name());
            for (StoreStatus to : StoreStatus.values()) {
                PremiseStatus premiseTo = PremiseStatus.valueOf(to.name());
                assertThat(StatusTransition.canTransition(from, to))
                        .as(from + " -> " + to)
                        .isEqualTo(StatusTransition.canTransition(premiseFrom, premiseTo));
            }
        }
    }
}
