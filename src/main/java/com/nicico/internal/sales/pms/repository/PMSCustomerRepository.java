package com.nicico.internal.sales.pms.repository;

import com.nicico.internal.sales.pms.model.PMSCustomerModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import javax.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public interface PMSCustomerRepository extends JpaRepository<PMSCustomerModel, Long>, JpaSpecificationExecutor<PMSCustomerModel> {


	// NEW: exact-match lookups used by PMExtraBillServiceImpl
	List<PMSCustomerModel> findByEconomicCode(String economicCode);

	List<PMSCustomerModel> findByRegisterNumber(String registerNumber);

	// OLD: no longer used by PMExtraBillServiceImpl
	Optional<PMSCustomerModel> findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(String economicCode, String registerNumber);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = "BEGIN dbms_mview.refresh('MVW_DBLINK_CUSTOMER1TBL','C'); END;", nativeQuery = true)
	void updatePmsCustomerMaterializedView();

	boolean existsByEconomicCode(String economicCode);

	boolean existsByRegisterNumber(String registerNumber);
}