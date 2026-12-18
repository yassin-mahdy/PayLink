package com.paylink.paylink.catalog.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.paylink.audit.api.AuditLogWriter;
import com.paylink.paylink.catalog.entity.BillerCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BillerControllerAdminTest {

    private MockMvc mvc;
    private List<String> auditActions;

    @BeforeEach
    void setUp() {
        auditActions = new ArrayList<>();
        AuditLogWriter audit = new AuditLogWriter() {
            @Override
            public Long record(Long paymentId, String actionType, String targetType,
                    String targetReference, String reason) {
                auditActions.add(actionType + ":" + targetType + ":" + targetReference);
                return (long) auditActions.size();
            }

            @Override
            public Optional<Long> findAuditId(String actionType, String targetReference) {
                return Optional.empty();
            }
        };
        mvc = MockMvcBuilders.standaloneSetup(new BillerController(new BillerCatalog(), audit)).build();
    }

    private ResultActions createValid(String code) throws Exception {
        return mvc.perform(post("/api/v1/billers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"minAmount\":10.00,\"maxAmount\":5000.00,\"requiredFields\":[\"meterNumber\"]}"));
    }

    @Test
    void getOneReturnsServiceDetailsAndLimits() throws Exception {
        createValid("ELECTRICITY").andExpect(status().isCreated());

        mvc.perform(get("/api/v1/billers/ELECTRICITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ELECTRICITY"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.minAmount").value(10.00))
                .andExpect(jsonPath("$.maxAmount").value(5000.00))
                .andExpect(jsonPath("$.requiredFields[0]").value("meterNumber"));
    }

    @Test
    void getUnknownBillerReturns404() throws Exception {
        mvc.perform(get("/api/v1/billers/GAS")).andExpect(status().isNotFound());
    }

    @Test
    void updateChangesLimitsAndRequiredFields() throws Exception {
        createValid("ELECTRICITY").andExpect(status().isCreated());

        mvc.perform(put("/api/v1/billers/ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"minAmount\":25.00,\"maxAmount\":8000.00,\"requiredFields\":[\"meterNumber\",\"region\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ELECTRICITY"))
                .andExpect(jsonPath("$.minAmount").value(25.00))
                .andExpect(jsonPath("$.maxAmount").value(8000.00))
                .andExpect(jsonPath("$.requiredFields.length()").value(2));
    }

    @Test
    void updateUnknownBillerReturns404() throws Exception {
        mvc.perform(put("/api/v1/billers/GAS")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"minAmount\":10.00,\"maxAmount\":500.00,\"requiredFields\":[]}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateWithInvalidLimitsReturns400() throws Exception {
        createValid("ELECTRICITY").andExpect(status().isCreated());

        mvc.perform(put("/api/v1/billers/ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"minAmount\":500.00,\"maxAmount\":10.00,\"requiredFields\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminActionsAreWrittenToAuditLog() throws Exception {
        createValid("ELECTRICITY").andExpect(status().isCreated());
        mvc.perform(put("/api/v1/billers/ELECTRICITY")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"minAmount\":20.00,\"maxAmount\":6000.00,\"requiredFields\":[\"meterNumber\"]}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/billers/ELECTRICITY/disable")).andExpect(status().isNoContent());

        assertEquals(List.of(
                "BILLER_CREATED:BILLER:ELECTRICITY",
                "BILLER_UPDATED:BILLER:ELECTRICITY",
                "BILLER_DISABLED:BILLER:ELECTRICITY"), auditActions);
    }
}
