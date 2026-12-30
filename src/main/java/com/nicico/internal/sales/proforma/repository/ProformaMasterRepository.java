package com.nicico.internal.sales.proforma.repository;

import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.transaction.Transactional;
import java.math.BigDecimal;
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



	@Query(value = "SELECT * from T_INS_PERFORMA_MASTER tipm WHERE N_CONTRACT_NO =:P_CONTRACT_NO AND C_WORKFLOW_APPROVE_STATUS ='REVERSAL' ORDER BY ID DESC FETCH FIRST 1 ROW ONLY",nativeQuery = true)
	Optional<ProformaMasterModel> findAllReversalByContractNoOrderByIdDesc(@Param("P_CONTRACT_NO")Long contractNo);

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


	// ==================== EXTRA BILL PERCENT FIX ====================

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = """
			UPDATE T_INS_PERFORMA_GOOD_ITEM
			SET N_FINAL_AMOUNT =
			        N_TOTAL_AMOUNT + ROUND(N_TOTAL_AMOUNT * 5 / 100, 2)
			WHERE ID = :P_GOOD_ITEM_ID
			  AND N_TOTAL_AMOUNT = :P_TOTAL_AMOUNT
			""", nativeQuery = true)
	int fixExtraBillGoodItemFinalAmount(@Param("P_GOOD_ITEM_ID") Long goodItemId,
	                                    @Param("P_TOTAL_AMOUNT") BigDecimal totalAmount);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = """
			UPDATE T_INS_PERFORMA_DETAIL
			SET N_EXTRA_BILL_OF_PERCENT = 5,
			    N_EXTRA_BILL_OF_AMOUNT  = ROUND(N_TOTAL_AMOUNT * 5 / 100, 2),
			    N_FINAL_PRICE           = N_TOTAL_AMOUNT
			        + ROUND(N_TOTAL_AMOUNT * 5 / 100, 2),
			    C_PROFORMA_FILE_ID      = NULL
			WHERE ID = :P_DETAIL_ID
			""", nativeQuery = true)
	int fixExtraBillDetail(@Param("P_DETAIL_ID") Long detailId);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Transactional
	@Query(value = """
			UPDATE T_INS_PERFORMA_MASTER M
			SET N_TOTAL_FINAL_AMOUNT = (
			    SELECT NVL(SUM(D.N_FINAL_PRICE), 0)
			    FROM T_INS_PERFORMA_DETAIL D
			    WHERE D.F_PERFORMA_MASTER_ID = M.ID
			      AND NVL(D.C_PROFORMA_REVERSAL_STATUS, 'UNKNOWN') <> 'CANCELED'
			)
			WHERE M.ID = :P_MASTER_ID
			""", nativeQuery = true)
	int recalculateMasterTotalFinalAmount(@Param("P_MASTER_ID") Long masterId);

}
