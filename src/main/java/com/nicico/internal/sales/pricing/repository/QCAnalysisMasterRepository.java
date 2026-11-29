package com.nicico.internal.sales.pricing.repository;

import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QCAnalysisMasterRepository extends JpaRepository<QCAnalysisMasterModel, Long>, JpaSpecificationExecutor<QCAnalysisMasterModel> {

	boolean existsByGoodsIdAndQcIndicatorNo(Long goodsId, String qcIndicatorNo);

	boolean existsByGoodsIdAndQcIndicatorNoAndIdNot(Long goodsId, String qcIndicatorNo, Long id);

	boolean existsByParentAnalysisId(Long parentAnalysisId);

	Optional<QCAnalysisMasterModel> findByQcIndicatorNo(String qcIndicatorNo);

	List<QCAnalysisMasterModel> findByPersianOfferDateOrderByRegisterDateAsc(String persianOfferDate);
}
