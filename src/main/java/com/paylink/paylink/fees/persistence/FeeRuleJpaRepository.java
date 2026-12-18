package com.paylink.paylink.fees.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeeRuleJpaRepository extends JpaRepository<FeeRule, Long> {

    List<FeeRule> findByRuleScopeAndServiceIdInAndEnabledTrue(String ruleScope, List<Long> serviceIds);

    List<FeeRule> findByRuleScopeAndBillerIdAndEnabledTrue(String ruleScope, Long billerId);
}
