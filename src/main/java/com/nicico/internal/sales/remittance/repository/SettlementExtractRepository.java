package com.nicico.internal.sales.remittance.repository;

import com.nicico.internal.sales.remittance.model.SettlementExtractModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SettlementExtractRepository
		extends JpaRepository<SettlementExtractModel, Long>, JpaSpecificationExecutor<SettlementExtractModel> {
	
	Optional<SettlementExtractModel> findByContractNoAndContractDetailNo(Long contractNo, Long contractDetailNo);
	
}
