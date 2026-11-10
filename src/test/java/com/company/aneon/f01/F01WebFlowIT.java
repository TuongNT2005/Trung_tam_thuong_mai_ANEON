package com.company.aneon.f01;

/**
 * ==============================================================================
 * Người code: Tùng
 * Ngày code: 10/11/2026
 * Chức năng: Kiểm thử tích hợp luồng API Web F01 (xác thực, CRUD mặt bằng, di dời, chuyển trạng thái và khai thác) trên MySQL thật
 * Phiên bản: Version 1
 * ==============================================================================
 */
import java.util.UUID;

import com.company.aneon.AbstractMySqlIntegrationTest;
import com.company.aneon.TestSeed;
import com.company.aneon.f01.repository.KhuVucRepository;
import com.company.aneon.f01.repository.LichSuMatBangVaCuaHangRepository;
import com.company.aneon.f01.repository.TangRepository;
import com.company.aneon.f01.repository.ToaNhaRepository;
import com.company.aneon.f01.repository.ViTriRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Luong web F01 + hop dong loi/envelope tren MySQL that (MockMvc).
 */
@AutoConfigureMockMvc
class F01WebFlowIT extends AbstractMySqlIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ToaNhaRepository toaNhaRepository;
    @Autowired TangRepository tangRepository;
    @Autowired KhuVucRepository khuVucRepository;
    @Autowired ViTriRepository viTriRepository;
    @Autowired LichSuMatBangVaCuaHangRepository historyRepository;
    @Autowired JdbcTemplate jdbc;

    private TestSeed.SpaceChain chain;
    private final UUID actorId = UUID.randomUUID();
    private String prefix;

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Khởi tạo chuỗi không gian mẫu, vai trò và tài khoản quản lý trước mỗi kịch bản IT
     * Phiên bản: Version 1
     */
    @BeforeEach
    void seed() {
        TestSeed.role(jdbc, "MANAGEMENT");
        TestSeed.role(jdbc, "OPERATIONS");
        TestSeed.role(jdbc, "CUSTOMER");
        TestSeed.account(jdbc, actorId, "MANAGEMENT", null);
        chain = TestSeed.space(toaNhaRepository, tangRepository, khuVucRepository, viTriRepository);
        TestSeed.floorMap(jdbc, chain.floorId());
        prefix = "MBIT" + (System.nanoTime() % 100000000L);
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Xóa SecurityContext sau mỗi ca kiểm thử tích hợp để tránh rò rỉ ngữ cảnh xác thực
     * Phiên bản: Version 1
     */
    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: Tạo mặt bằng mới qua API POST /api/v1/f01/premises và trả về UUID bản ghi vừa tạo
     * Phiên bản: Version 1
     */
    private UUID createPremiseViaApi(String code) throws Exception {
        String body = """
                {
                  "code": "%s",
                  "name": "Mat bang %s",
                  "zoneId": "%s",
                  "totalArea": 120.5,
                  "type": "STORE",
                  "status": "VACANT",
                  "locationId": "%s"
                }
                """.formatted(code, code, chain.zoneId(), chain.locationId());

        MvcResult result = mockMvc.perform(post("/api/v1/f01/premises")
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.status").value("VACANT"))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(root.path("data").path("id").asText());
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_01 - Kiểm tra truy cập endpoint F01 không có header xác thực trả về 401 UNAUTHENTICATED chuẩn envelope
     * Phiên bản: Version 1
     */
    @Test
    void khongXacThucTra401VoiEnvelopeChuan() throws Exception {
        mockMvc.perform(get("/api/v1/f01/premises"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_02 - Kiểm tra tạo mặt bằng trên MySQL thật trả về HTTP 201 với version=0 và status=VACANT
     * Phiên bản: Version 1
     */
    @Test
    void taoMatBang201VaEnvelopeChuan() throws Exception {
        String code = prefix + "C201";
        UUID premiseId = createPremiseViaApi(code);

        mockMvc.perform(get("/api/v1/f01/premises/{id}", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(premiseId.toString()))
                .andExpect(jsonPath("$.data.status").value("VACANT"))
                .andExpect(jsonPath("$.data.version").value(0));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_03 - Kiểm tra tạo mặt bằng trùng mã bị chặn với HTTP 409 BUSINESS_CONFLICT
     * Phiên bản: Version 1
     */
    @Test
    void taoMatBangTrungMaTra409() throws Exception {
        String code = prefix + "DUP";
        createPremiseViaApi(code);

        String duplicateBody = """
                {
                  "code": "%s",
                  "name": "Mat bang trung ma",
                  "zoneId": "%s",
                  "totalArea": 80,
                  "type": "STORE",
                  "status": "VACANT"
                }
                """.formatted(code, chain.zoneId());

        mockMvc.perform(post("/api/v1/f01/premises")
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_04 - Kiểm tra sửa thông tin mặt bằng thành công và version tự động tăng lên 1
     * Phiên bản: Version 1
     */
    @Test
    void suaMatBangCapNhatThanhCongVaVersionTang() throws Exception {
        UUID premiseId = createPremiseViaApi(prefix + "UPD");

        String updateBody = """
                {
                  "name": "Mat bang da cap nhat",
                  "zoneId": "%s",
                  "totalArea": 150.0,
                  "type": "KIOSK",
                  "description": "Mo rong dien tich",
                  "version": 0
                }
                """.formatted(chain.zoneId());

        mockMvc.perform(put("/api/v1/f01/premises/{id}", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(premiseId.toString()));

        mockMvc.perform(get("/api/v1/f01/premises/{id}", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Mat bang da cap nhat"))
                .andExpect(jsonPath("$.data.version").value(1));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_05 - Kiểm tra gửi PUT cập nhật mặt bằng với version cũ nhận 409 CONFLICT
     * Phiên bản: Version 1
     */
    @Test
    void suaMatBangSaiVersionTra409() throws Exception {
        UUID premiseId = createPremiseViaApi(prefix + "VER");

        String firstUpdate = """
                {
                  "name": "Cap nhat lan 1",
                  "zoneId": "%s",
                  "totalArea": 130.0,
                  "type": "STORE",
                  "version": 0
                }
                """.formatted(chain.zoneId());
        mockMvc.perform(put("/api/v1/f01/premises/{id}", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstUpdate))
                .andExpect(status().isOk());

        String staleUpdate = """
                {
                  "name": "Cap nhat version cu",
                  "zoneId": "%s",
                  "totalArea": 140.0,
                  "type": "STORE",
                  "version": 0
                }
                """.formatted(chain.zoneId());
        mockMvc.perform(put("/api/v1/f01/premises/{id}", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(staleUpdate))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_06 - Kiểm tra di dời vị trí mặt bằng thành công và tự động sinh bản ghi lịch sử UPDATE_LOCATION
     * Phiên bản: Version 1
     */
    @Test
    void relocateViTriMoiGhiLichSu() throws Exception {
        UUID premiseId = createPremiseViaApi(prefix + "LOC");
        UUID newLocationId = TestSeed.locationInZone(khuVucRepository, viTriRepository, chain.zoneId(), "Vi tri moi IT");

        String relocateBody = """
                {
                  "locationId": "%s",
                  "reason": "Di doi theo quy hoach moi"
                }
                """.formatted(newLocationId);

        mockMvc.perform(put("/api/v1/f01/premises/{id}/location", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(relocateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.locationId").value(newLocationId.toString()));

        var histories = historyRepository.findTargetHistory("MAT_BANG", premiseId, PageRequest.of(0, 10));
        assertThat(histories.getContent()).anyMatch(h -> "UPDATE_LOCATION".equals(h.getAction()));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_07 - Kiểm tra đổi trạng thái mặt bằng từ VACANT sang RESERVED qua PATCH thành công
     * Phiên bản: Version 1
     */
    @Test
    void doiTrangThaiMatBangTuVacantSangReserved() throws Exception {
        UUID premiseId = createPremiseViaApi(prefix + "RES");

        String statusBody = """
                {
                  "status": "RESERVED",
                  "reason": "Giu cho khach thue IT",
                  "version": 0
                }
                """;

        mockMvc.perform(patch("/api/v1/f01/premises/{id}/status", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(statusBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.previousStatus").value("VACANT"))
                .andExpect(jsonPath("$.data.currentStatus").value("RESERVED"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_08 - Kiểm tra chuyển trạng thái từ RETIRED sang VACANT bị từ chối với HTTP 409
     * Phiên bản: Version 1
     */
    @Test
    void doiTrangThaiSaiMaTranTra409() throws Exception {
        UUID premiseId = createPremiseViaApi(prefix + "RET");

        String retireBody = """
                {
                  "status": "RETIRED",
                  "reason": "Ngung khai thac",
                  "version": 0
                }
                """;
        mockMvc.perform(patch("/api/v1/f01/premises/{id}/status", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(retireBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentStatus").value("RETIRED"));

        String reopenBody = """
                {
                  "status": "VACANT",
                  "reason": "Thu mo lai",
                  "version": 1
                }
                """;
        mockMvc.perform(patch("/api/v1/f01/premises/{id}/status", premiseId)
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reopenBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));
    }

    /**
     * Người code: Tùng
     * Ngày code: 10/11/2026
     * Chức năng: IT_F01_09 - Kiểm tra API thống kê khai thác mặt bằng trả về tổng hợp và danh sách phân trang
     * Phiên bản: Version 1
     */
    @Test
    void xemKhaiThacMatBangTraTongQuanVaDanhSach() throws Exception {
        createPremiseViaApi(prefix + "UTL");

        mockMvc.perform(get("/api/v1/f01/utilization")
                        .param("zoneId", chain.zoneId().toString())
                        .header("X-Actor-Id", actorId.toString())
                        .header("X-Actor-Roles", "MANAGEMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.total").value(1))
                .andExpect(jsonPath("$.data.summary.vacant").value(1))
                .andExpect(jsonPath("$.data.content[0].zoneName").value("Khu vuc IT"));
    }
}
