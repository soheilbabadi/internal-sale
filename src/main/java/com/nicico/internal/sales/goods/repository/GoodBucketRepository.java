package com.nicico.internal.sales.goods.repository;

import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;

@Repository
public interface GoodBucketRepository extends JpaRepository<GoodsBucketModel, Long>, JpaSpecificationExecutor<GoodsBucketModel> {
	List<GoodsBucketModel> findAllByGoodId(Long goodId);

	List<GoodsBucketModel> findAllByGoodIdOrderByIdDesc(Long goodId);

	@Query(value = """
			SELECT g.*
			         FROM T_INS_GOODS_BUCKET g
			         WHERE g.N_GOOD_ID = :goodId
			         AND TRUNC(g.D_START_DATE) <= TRUNC(:date)
			         AND (g.D_EXPIRE_DATE IS NULL OR TRUNC(g.D_EXPIRE_DATE) >= TRUNC(:date))
			         ORDER BY g.ID DESC
			""", nativeQuery = true)
	List<GoodsBucketModel> findActiveByGoodIdAndDate(@Param("goodId") Long goodId, @Param("date") Date date);
}
