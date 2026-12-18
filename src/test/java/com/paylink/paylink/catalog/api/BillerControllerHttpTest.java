package com.paylink.paylink.catalog.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.paylink.catalog.entity.BillerCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Calls the controller through real HTTP requests (status codes and JSON), not as a Java object. */
class BillerControllerHttpTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new BillerController(new BillerCatalog())).build();
    }

    private static String json(String code, String min, String max, String requiredFields) {
        return "{\"code\":" + code + ",\"minAmount\":" + min + ",\"maxAmount\":" + max
                + ",\"requiredFields\":" + requiredFields + "}";
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/api/v1/billers").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions createValid(String code) throws Exception {
        return create(json("\"" + code + "\"", "10.00", "5000.00", "[\"meterNumber\"]"));
    }

    @Test
    void createReturns201AndTheBiller() throws Exception {
        createValid("ELECTRICITY")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("ELECTRICITY"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void listReturnsOnlyActiveBillers() throws Exception {
        createValid("ELECTRICITY");
        createValid("WATER");

        mvc.perform(post("/api/v1/billers/ELECTRICITY/disable")).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/billers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("WATER"));
    }

    @Test
    void creatingAnExistingCodeReturns409() throws Exception {
        createValid("ELECTRICITY");

        createValid("ELECTRICITY").andExpect(status().isConflict());
    }

    @Test
    void disablingAnUnknownCodeReturns404() throws Exception {
        mvc.perform(post("/api/v1/billers/GAS/disable")).andExpect(status().isNotFound());
    }

    @Test
    void aBodyWithoutACodeReturns400() throws Exception {
        create("{\"minAmount\":10.00,\"maxAmount\":5000.00}").andExpect(status().isBadRequest());
    }

    @Test
    void aBodyThatIsNotJsonReturns400() throws Exception {
        create("not json").andExpect(status().isBadRequest());
    }

    @Test
    void minAmountAboveMaxAmountReturns400() throws Exception {
        create(json("\"ELECTRICITY\"", "5000.00", "10.00", "[]")).andExpect(status().isBadRequest());
    }

    @Test
    void aNegativeMinAmountReturns400() throws Exception {
        create(json("\"ELECTRICITY\"", "-5.00", "100.00", "[]")).andExpect(status().isBadRequest());
    }

    @Test
    void aBlankRequiredFieldNameReturns400() throws Exception {
        create(json("\"ELECTRICITY\"", "10.00", "5000.00", "[\"meterNumber\",\" \"]"))
                .andExpect(status().isBadRequest());
    }
}
