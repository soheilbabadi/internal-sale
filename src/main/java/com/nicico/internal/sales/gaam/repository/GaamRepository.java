package com.nicico.internal.sales.gaam.repository;

import com.nicico.internal.sales.gaam.model.GaamModel;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import org.springframework.data.domain.Pageable;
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
public interface GaamRepository extends JpaRepository<GaamModel, Long>, JpaSpecificationExecutor<GaamModel> {
	List<GaamModel> findAllByProformaMasterId(Long masterId);

	@Query(value = "SELECT * FROM T_INS_GAAM WHERE C_WORKFLOW_APPROVE_STATUS='ACCEPTED' AND C_PMS_BILL_ID IS NULL", nativeQuery = true)
	List<GaamModel> findAllWithNullPms();


	List<GaamModel> findAllByWorkflowApproveStatusIn(List<WorkflowApproveStatus> statuses);

	GaamModel findByProcessId(String processId);

	@Query(value = "SELECT * FROM T_INS_PERFORMA_DETAIL WHERE F_PERFORMA_MASTER_ID IN (SELECT F_PERFORMA_MASTER_ID FROM T_INS_GAAM WHERE id = :billId)", nativeQuery = true)
	Optional<ProformaDetailModel> getDetailByBillId(@Param("billId") Long billId);


	@Query(value = "SELECT C_NOSA_CODE FROM T_INS_GAAM WHERE N_ISSUER_BANK_ID = :bankId AND C_NOSA_CODE LIKE :prefix% ORDER BY C_NOSA_CODE DESC FETCH FIRST 1 ROWS ONLY", nativeQuery = true)
	String findLastNosaCodeByBankIdAndPrefix(Long bankId, String prefix);

	@Query(value = """
			SELECT *
			FROM T_INS_GAAM
			WHERE F_PROFORMA_DETAIL_ID = :detailId
			  AND C_WORKFLOW_APPROVE_STATUS = 'IN_PROGRESS'
			ORDER BY ID DESC
			FETCH FIRST 1 ROW ONLY
			""", nativeQuery = true)
	Optional<GaamModel> findLastInProgressByProformaDetailId(
			@Param("detailId") Long detailId
	);

	List<GaamModel> findAllByProcessId(String processInstanceId);

	Optional<GaamModel> findFirstByPmsBillId(String pmsBillId);

	@Query(value = "SELECT g.* FROM T_INS_GAAM g " +
			"INNER JOIN T_INS_PERFORMA_DETAIL pd ON g.F_PROFORMA_DETAIL_ID = pd.ID " +
			"WHERE pd.C_PROFORMA_REVERSAL_STATUS != 'CANCELED' and g.C_ACKNOWLEDGMENT != 'CANCELED' " +
			"AND g.F_PERFORMA_MASTER_ID = :proformaMasterId",
			nativeQuery = true)
	List<GaamModel> findByMasterId(@Param("proformaMasterId") Long proformaMasterId);

	@Query("""
			SELECT g FROM GaamModel g WHERE g.nosaCode IS NULL 
			AND g.workflowApproveStatus in ( com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus.ACCEPTED) 
			AND (g.sepamCode IS NOT NULL OR g.treasuryId IS NOT NULL)
			ORDER BY g.id ASC
			""")
	List<GaamModel> findGaamsReadyForNosaAssignment(Pageable pageable);

	@Query("""
			SELECT count(g) FROM GaamModel g WHERE g.nosaCode IS NULL 
			AND g.workflowApproveStatus in ( com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus.ACCEPTED) 
			AND (g.sepamCode IS NOT NULL OR g.treasuryId IS NOT NULL)
			""")
	long countGaamsReadyForNosaAssignment();

	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query(value = """
			DELETE FROM T_INS_GAAM WHERE C_WORKFLOW_APPROVE_STATUS = 'CANCELED'
			""", nativeQuery = true)
	int deleteCanceled();
}
