package com.paylink.paylink.catalog.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.paylink.catalog.api.BillerController.BillerResponse;
import com.paylink.paylink.catalog.api.BillerController.CreateBillerRequest;
import com.paylink.paylink.catalog.entity.BillerCatalog;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class BillerControllerTest {

    private final BillerController controller = new BillerController(new BillerCatalog());

    private CreateBillerRequest request(String code) {
        return new CreateBillerRequest(
                code, new BigDecimal("10.00"), new BigDecimal("5000.00"), List.of("meterNumber"));
    }

    @Test
    void createdBillerAppearsInTheList() {
        BillerResponse created = controller.create(request("ELECTRICITY"));

        assertEquals(new BillerResponse("ELECTRICITY", true), created);
        assertEquals(List.of(created), controller.listActive());
    }

    @Test
    void creatingAnExistingCodeGivesConflict() {
        controller.create(request("ELECTRICITY"));

        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> controller.create(request("ELECTRICITY")));

        assertEquals(409, error.getStatusCode().value());
    }

    @Test
    void creatingWithoutACodeGivesBadRequest() {
        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> controller.create(request(" ")));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void disabledBillerLeavesTheList() {
        controller.create(request("ELECTRICITY"));
        controller.create(request("WATER"));

        controller.disable("ELECTRICITY");

        assertEquals(List.of(new BillerResponse("WATER", true)), controller.listActive());
    }

    @Test
    void disablingAnUnknownCodeGivesNotFound() {
        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> controller.disable("GAS"));

        assertEquals(404, error.getStatusCode().value());
    }
}
