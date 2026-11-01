package com.company.aneon;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Lớp tiện ích khởi tạo dữ liệu mẫu trên MySQL phục vụ các bài kiểm thử tích hợp F01 và F10
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.math.BigDecimal;
import java.util.UUID;

import com.company.aneon.f01.constant.PremiseStatus;
import com.company.aneon.f01.constant.StoreStatus;
import com.company.aneon.f01.entity.CuaHangSap;
import com.company.aneon.f01.entity.KhuVuc;
import com.company.aneon.f01.entity.MatBang;
import com.company.aneon.f01.entity.Tang;
import com.company.aneon.f01.entity.ToaNha;
import com.company.aneon.f01.entity.ViTri;
import com.company.aneon.f01.repository.CuaHangSapRepository;
import com.company.aneon.f01.repository.KhuVucRepository;
import com.company.aneon.f01.repository.MatBangRepository;
import com.company.aneon.f01.repository.TangRepository;
import com.company.aneon.f01.repository.ToaNhaRepository;
import com.company.aneon.f01.repository.ViTriRepository;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Du lieu goc cho IT: tao chuoi toa nha -> tang -> khu vuc -> vi tri ->
 * mat bang -> cua hang, tai khoan F16, khach mua sam va hoa don mau.
 */
public final class TestSeed {

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Khởi tạo đối tượng TestSeed với constructor riêng để tránh tạo thực thể lớp tiện ích
     * Phiên bản: Version 1
     */
    private TestSeed() {
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Record lưu giữ bộ định danh chuỗi không gian tòa nhà, tầng, khu vực và vị trí kiểm thử
     * Phiên bản: Version 1
     */
    public record SpaceChain(UUID buildingId, UUID floorId, UUID zoneId, UUID locationId) {
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Khởi tạo và lưu chuỗi không gian tòa nhà, tầng, khu vực và vị trí phục vụ kiểm thử tích hợp
     * Phiên bản: Version 1
     */
    public static SpaceChain space(ToaNhaRepository toaNhaRepository, TangRepository tangRepository,
                                   KhuVucRepository khuVucRepository, ViTriRepository viTriRepository) {
        UUID buildingId = UUID.randomUUID();
        ToaNha building = new ToaNha(buildingId, "TN-" + buildingId.toString().substring(0, 8),
                "Toa nha IT", null, null);
        toaNhaRepository.save(building);

        UUID floorId = UUID.randomUUID();
        Tang floor = new Tang();
        floor.setId(floorId);
        floor.setCode("T-" + floorId.toString().substring(0, 8));
        floor.setName("Tang 1 IT");
        floor.setLevel(1);
        floor.setBuilding(building);
        tangRepository.save(floor);

        UUID zoneId = UUID.randomUUID();
        KhuVuc zone = new KhuVuc();
        zone.setId(zoneId);
        zone.setCode("KV-" + zoneId.toString().substring(0, 8));
        zone.setName("Khu vuc IT");
        zone.setFloor(floor);
        khuVucRepository.save(zone);

        UUID locationId = UUID.randomUUID();
        ViTri location = new ViTri();
        location.setId(locationId);
        location.setZone(zone);
        location.setX(new BigDecimal("10.0000"));
        location.setY(new BigDecimal("20.0000"));
        location.setTextDescription("Sanh chinh IT");
        viTriRepository.save(location);
        return new SpaceChain(buildingId, floorId, zoneId, locationId);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo bản ghi sơ đồ tầng đã xuất bản trong bảng so_do_tang để vị trí hợp lệ trên bản đồ số F18
     * Phiên bản: Version 1
     */
    public static void floorMap(JdbcTemplate jdbc, UUID floorId) {
        jdbc.update("""
                INSERT INTO so_do_tang (id, floor_id, name, bounds_min_x, bounds_min_y, bounds_max_x, bounds_max_y, published, version)
                VALUES (?, ?, 'So do tang IT', 0, 0, 100, 100, TRUE, 0)
                """, UUID.randomUUID().toString(), floorId.toString());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo bản ghi vị trí mới trực thuộc một khu vực đã có sẵn để kiểm thử di dời mặt bằng
     * Phiên bản: Version 1
     */
    public static UUID locationInZone(KhuVucRepository khuVucRepository, ViTriRepository viTriRepository,
                                      UUID zoneId, String description) {
        UUID locationId = UUID.randomUUID();
        ViTri location = new ViTri();
        location.setId(locationId);
        location.setZone(khuVucRepository.findById(zoneId).orElseThrow());
        location.setX(new BigDecimal("25.0000"));
        location.setY(new BigDecimal("35.0000"));
        location.setTextDescription(description);
        viTriRepository.save(location);
        return locationId;
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Khởi tạo và lưu bản ghi mặt bằng ở trạng thái trống VACANT dùng chung cho kiểm thử
     * Phiên bản: Version 1
     */
    public static MatBang premise(MatBangRepository repository, KhuVucRepository khuVucRepository,
                                  UUID zoneId, String code, BigDecimal totalArea) {
        MatBang premise = new MatBang();
        premise.setId(UUID.randomUUID());
        premise.setCode(code);
        premise.setName("Mat bang " + code);
        premise.setZone(khuVucRepository.findById(zoneId).orElseThrow());
        premise.setTotalArea(totalArea);
        premise.setStatus(PremiseStatus.VACANT);
        return repository.save(premise);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Khởi tạo và lưu bản ghi cửa hàng sạp thuộc mặt bằng phục vụ kiểm thử diện tích và khuyến mãi
     * Phiên bản: Version 1
     */
    public static CuaHangSap store(CuaHangSapRepository repository, MatBang premise,
                                   String code, BigDecimal area) {
        CuaHangSap store = new CuaHangSap();
        store.setId(UUID.randomUUID());
        store.setCode(code);
        store.setName("Cua hang " + code);
        store.setPremise(premise);
        store.setArea(area);
        store.setStatus(StoreStatus.LEASED);
        store.setPublicVisible(true);
        return repository.save(store);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Nạp bản ghi vai trò vào bảng vai_tro nếu chưa tồn tại để phục vụ kiểm thử phân quyền
     * Phiên bản: Version 1
     */
    public static void role(JdbcTemplate jdbc, String code) {
        jdbc.update("""
                INSERT INTO vai_tro (id, code, name, version)
                VALUES (?, ?, ?, 0)
                ON DUPLICATE KEY UPDATE name = VALUES(name)
                """, UUID.randomUUID().toString(), code, "Vai tro " + code);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Truy vấn khóa chính của vai trò theo mã code trong cơ sở dữ liệu
     * Phiên bản: Version 1
     */
    public static String roleId(JdbcTemplate jdbc, String code) {
        return jdbc.queryForObject("SELECT id FROM vai_tro WHERE code = ?", String.class, code);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo tài khoản người dùng F16 hợp lệ phục vụ ràng buộc khóa ngoại changed_by và proposed_by
     * Phiên bản: Version 1
     */
    public static void account(JdbcTemplate jdbc, UUID accountId, String roleCode, UUID customerId) {
        String resolvedRoleId = roleId(jdbc, roleCode);
        jdbc.update("""
                INSERT INTO tai_khoan_nguoi_dung
                  (id, username, full_name, role_id, status, auth_version, customer_id, version)
                VALUES (?, ?, ?, ?, 'ACTIVE', 0, ?, 0)
                ON DUPLICATE KEY UPDATE username = VALUES(username)
                """, accountId.toString(), "tk-" + accountId.toString().substring(0, 8),
                "Nguoi test " + resolvedRoleId, resolvedRoleId,
                customerId == null ? null : customerId.toString());
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo bản ghi khách mua sắm mẫu với số điện thoại duy nhất trong bảng khach_mua_sam
     * Phiên bản: Version 1
     */
    public static void customer(JdbcTemplate jdbc, UUID customerId, String phone) {
        jdbc.update("""
                INSERT INTO khach_mua_sam (id, full_name, phone, version)
                VALUES (?, ?, ?, 0)
                ON DUPLICATE KEY UPDATE full_name = VALUES(full_name)
                """, customerId.toString(), "Khach IT " + phone, phone);
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Tạo bản ghi hóa đơn mua hàng mẫu phục vụ kiểm thử áp dụng khuyến mãi và đổi voucher
     * Phiên bản: Version 1
     */
    public static void invoice(JdbcTemplate jdbc, UUID invoiceId, UUID customerId, UUID storeId,
                               BigDecimal total, boolean verified, String number) {
        jdbc.update("""
                INSERT INTO hoa_don_mua_hang
                  (id, number, customer_id, store_id, total_amount, verified, version)
                VALUES (?, ?, ?, ?, ?, ?, 0)
                ON DUPLICATE KEY UPDATE number = VALUES(number)
                """, invoiceId.toString(), number, customerId.toString(), storeId.toString(),
                total, verified);
    }
}
