package com.paylink.paylink.wallet;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletHoldRepository extends JpaRepository<WalletHold, Long> {

    Optional<WalletHold> findByPaymentId(Long paymentId);
}
