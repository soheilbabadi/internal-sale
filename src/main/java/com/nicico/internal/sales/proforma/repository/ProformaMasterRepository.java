package com.nicico.internal.sales.proforma.repository;

import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import javax.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProformaMasterRepository extends JpaRepository<ProformaMasterModel, Long>, JpaSpecificationExecutor<ProformaMasterModel> {

	List<ProformaMasterModel> findAllByWorkflowApproveStatusIn(List<WorkflowApproveStatus> statuses);

	@Query("select p.id from ProformaMasterModel p where p.workflowApproveStatus in :statuses")
	List<Long> findIdsByWorkflowApproveStatusIn(@Param("statuses") List<WorkflowApproveStatus> statuses);

	List<ProformaMasterModel> findAllByNationalCodeInOrderByIdDesc(List<String> nationalCodes);

	Optional<ProformaMasterModel> findByProcessId(String processId);

	Optional<ProformaMasterModel> findByReversalProcessId(String processId);

	List<ProformaMasterModel> findAllByContractNoOrderByIdDesc(Long contractNo);

	Optional<ProformaMasterModel> findFirstByContractNoOrderByIdDesc(Long contractNo);

	Optional<ProformaMasterModel> findFirstByContractNoAndWorkflowApproveStatusInOrderByIdDesc(Long contractNo, List<WorkflowApproveStatus> statuses);

	boolean existsByContractNoAndWorkflowApproveStatusIn(Long contractNo, List<WorkflowApproveStatus> statuses);

	Optional<ProformaMasterModel> findFirstByPaymentCodeOrderByIdDesc(String paymentCode);

	@Query(value = "SELECT tipm.* FROM T_INS_PERFORMA_MASTER tipm " +
			"WHERE tipm.F_TRADE_ID IN ( " +
			"  SELECT tit.ID FROM TBL_IME_TRADE tit " +
			"  WHERE tit.CONTRACT_DATE > '1405/04/01' " +
			"    AND tit.CURRENCY_CODE = 1 " +
			"    AND (tit.PAYMENT_CODE, tit.CONTRACT_NO, tit.CONTRACT_DETAIL_NO) IN ( " +
			"      SELECT PAYMENT_CODE, CONTRACT_NO, CONTRACT_DETAIL_NO FROM TBL_IME_SETTLEMENT " +
			"    )) AND (tipm.C_WORKFLOW_APPROVE_STATUS NOT IN ('REVERSAL','CANCELED')) AND tipm.C_PROFORMA_ISSUE_TYPE ='LETTER_OF_CREDIT_OPENING'", nativeQuery = true)
	List<ProformaMasterModel> findCancellable();

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = "UPDATE T_INS_PERFORMA_MASTER m SET m.C_SETTLEMENT_TYPE = (SELECT CASE s.SETTLEMENT_TYPE WHEN 'نقدی' THEN 'CASH' WHEN 'اعتباری' THEN 'CREDIT'WHEN 'انفساخ' THEN 'EXHALATION' WHEN 'نامشخص' THEN 'UNKNOWN' ELSE 'UNKNOWN' END FROM TBL_IME_SETTLEMENT s WHERE s.PAYMENT_CODE = m.C_PAYMENT_CODE AND ROWNUM = 1) WHERE m.C_SETTLEMENT_TYPE = 'UNKNOWN' AND EXISTS (SELECT 1 FROM TBL_IME_SETTLEMENT s WHERE s.PAYMENT_CODE = m.C_PAYMENT_CODE)", nativeQuery = true)
	void syncSettlementTypeFromDetails();

	Optional<ProformaMasterModel> findByContractNoAndWorkflowApproveStatus(Long contractNo, WorkflowApproveStatus workflowApproveStatus);

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_PERFORMA_GOOD_ITEM item WHERE EXISTS (SELECT 1 FROM T_INS_PERFORMA_DETAIL detail INNER JOIN T_INS_PERFORMA_MASTER master ON master.ID = detail.F_PERFORMA_MASTER_ID WHERE detail.ID = item.F_PERFORMA_DETAIL_ID AND master.C_WORKFLOW_APPROVE_STATUS = 'CANCELED')
			""", nativeQuery = true)
	int deleteCanceledPerformaGoodItems();

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_PERFORMA_DETAIL detail WHERE EXISTS (SELECT 1 FROM T_INS_PERFORMA_MASTER master WHERE master.ID = detail.F_PERFORMA_MASTER_ID AND master.C_WORKFLOW_APPROVE_STATUS = 'CANCELED')
			""", nativeQuery = true)
	int deleteCanceledPerformaDetails();

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_PERFORMA_MASTER WHERE C_WORKFLOW_APPROVE_STATUS = 'CANCELED'
			""", nativeQuery = true)
	int deleteCanceledPerformaMasters();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from ProformaMasterModel p where p.id = :id")
	Optional<ProformaMasterModel> findByIdForUpdate(@Param("id") Long id);

	Optional<Object> findFirstByContractNoAndWorkflowApproveStatusOrderByIdDesc(Long contractNo, WorkflowApproveStatus workflowApproveStatus);

	// ==================== TRADE ID FIX ====================

	@Query(value = "SELECT DISTINCT tipm.F_TRADE_ID FROM T_INS_PERFORMA_MASTER tipm " +
			"WHERE tipm.N_CONTRACT_NO = :contractNo AND tipm.F_TRADE_ID IS NOT NULL",
			nativeQuery = true)
	List<Long> findTradeIdsByContractNo(@Param("contractNo") Long contractNo);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = "UPDATE T_INS_PERFORMA_MASTER m SET m.F_TRADE_ID = :newTradeId " +
			"WHERE m.F_TRADE_ID = :oldTradeId AND m.N_CONTRACT_NO = :contractNo",
			nativeQuery = true)
	int updateTradeId(@Param("contractNo") Long contractNo,
	                  @Param("oldTradeId") Long oldTradeId,
	                  @Param("newTradeId") Long newTradeId);


}
