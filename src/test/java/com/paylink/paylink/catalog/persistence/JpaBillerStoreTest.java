package com.paylink.paylink.catalog.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.paylink.catalog.entity.BillerService;
import com.paylink.paylink.catalog.entity.BillerStore;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaBillerStoreTest {

    @Autowired
    private BillerStore store;

    @Autowired
    private EntityManager entityManager;

    private static BillerService biller(String code, String... fields) {
        BillerService biller = new BillerService(code, new BigDecimal("10.00"), new BigDecimal("5000.00"));
        for (String field : fields) {
            biller.requireField(field);
        }
        return biller;
    }

    private void reloadFromDatabase() {
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void anAddedBillerIsReadBackWithItsLimitsAndRequiredFields() {
        store.add(biller("ELECTRICITY", "meterNumber", "region"));
        reloadFromDatabase();

        BillerService found = store.find("ELECTRICITY").orElseThrow();

        assertThat(found.getCode()).isEqualTo("ELECTRICITY");
        assertThat(found.isActive()).isTrue();
        assertThat(found.accepts(new BigDecimal("10.00"))).isTrue();
        assertThat(found.accepts(new BigDecimal("5000.00"))).isTrue();
        assertThat(found.accepts(new BigDecimal("9.99"))).isFalse();
        assertThat(found.accepts(new BigDecimal("5000.01"))).isFalse();
        assertThat(found.missingFields(Map.of())).containsExactly("meterNumber", "region");
    }

    @Test
    void anUnknownCodeIsNotFound() {
        assertThat(store.find("NOPE")).isEmpty();
    }

    @Test
    void theSameCodeCannotBeAddedTwice() {
        store.add(biller("WATER"));

        assertThatThrownBy(() -> store.add(biller("WATER")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("WATER");
    }

    @Test
    void aDisabledBillerIsLeftOutOfTheActiveList() {
        store.add(biller("ELECTRICITY"));
        store.add(biller("WATER"));

        store.disable("ELECTRICITY");
        reloadFromDatabase();

        assertThat(store.activeBillers()).extracting(BillerService::getCode).containsExactly("WATER");
        assertThat(store.find("ELECTRICITY").orElseThrow().isActive()).isFalse();
        assertThat(store.find("ELECTRICITY").orElseThrow().accepts(new BigDecimal("100.00"))).isFalse();
    }

    @Test
    void disablingAnUnknownCodeFails() {
        assertThatThrownBy(() -> store.disable("NOPE")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRepeatedRequiredFieldIsStoredOnce() {
        store.add(biller("GAS", "meterNumber", "meterNumber"));
        reloadFromDatabase();

        assertThat(store.find("GAS").orElseThrow().missingFields(Map.of())).containsExactly("meterNumber");
    }

    @Test
    void activeBillersKeepTheOrderTheyWereAddedIn() {
        store.add(biller("B-FIRST"));
        store.add(biller("A-SECOND"));
        reloadFromDatabase();

        assertThat(store.activeBillers()).extracting(BillerService::getCode)
                .containsExactly("B-FIRST", "A-SECOND");
    }
}