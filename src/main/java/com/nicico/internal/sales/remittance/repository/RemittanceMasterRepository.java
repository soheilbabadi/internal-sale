package com.nicico.internal.sales.remittance.repository;

import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface RemittanceMasterRepository
		extends JpaRepository<RemittanceMasterModel, Long>, JpaSpecificationExecutor<RemittanceMasterModel> {
	Optional<RemittanceMasterModel> findFirstByPaymentCodeOrderByIdDesc(String paymentCode);

	Optional<RemittanceMasterModel> findByProcessId(String processInstanceId);

	@Query("SELECT r FROM RemittanceMasterModel r WHERE r.nationalCode IN :nationalCodes")
	List<RemittanceMasterModel> findAllByNationalCodeIn(@Param("nationalCodes") List<String> nationalCodes);

	List<RemittanceMasterModel> findAllByWorkflowApproveStatusIn(List<WorkflowApproveStatus> statuses);

	List<RemittanceMasterModel> findAllByContractNoAndPaymentCodeAndCustomerId(String contractNo, String paymentCode,
	                                                                           Long customerId);

	List<RemittanceMasterModel> findAllByProformaMasterId(Long proformaMasterId);

	@Query(value = "SELECT * FROM t_ins_remittance_master WHERE C_WORKFLOW_APPROVE_STATUS='ACCEPTED' AND C_PMS_ID IS NULL", nativeQuery = true)
	List<RemittanceMasterModel> findAllWithNullPms();

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_REMITTANCE_GOOD_ITEM item WHERE EXISTS (SELECT 1 FROM T_INS_REMITTANCE_MASTER master WHERE master.ID = item.F_REMITTANCE_ID AND master.C_WORKFLOW_APPROVE_STATUS = 'CANCELED')
			""", nativeQuery = true)
	void deleteCanceledRemittanceGoodItems();

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_REMITTANCE_MASTER WHERE C_WORKFLOW_APPROVE_STATUS = 'CANCELED'
			""", nativeQuery = true)
	void deleteCanceledRemittances();
}
