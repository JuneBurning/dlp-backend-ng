package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DLP 通道/文件审计测试：六通道 + 文件时间线。数据源 = EventSearchStore（ES，种子由 DlpEventDataSeeder 注入）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ChannelAuditFlowTest {

    @Autowired
    private MockMvc mvc;

    private static org.springframework.http.HttpHeaders headers() {
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, "t-default");
        return h;
    }

    private static final org.springframework.http.HttpHeaders H = headers();

    @Test
    void fileTimeline_returnsItems() throws Exception {
        mvc.perform(get("/api/dlp/audit/file").headers(H))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.data.items[0].fileName").exists());
    }

    @Test
    void channel_device_returnsItems() throws Exception {
        mvc.perform(get("/api/dlp/audit/device").headers(H))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(2)));
    }

    @Test
    void channel_email_im_network_screen_allReturnItems() throws Exception {
        for (String t : new String[]{"email", "im", "network", "screen"}) {
            mvc.perform(get("/api/dlp/audit/" + t).headers(H))
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));
        }
    }
}
