package com.nicico.internal.sales.goods.repository;

import com.nicico.internal.sales.goods.enums.GoodsCategory;
import com.nicico.internal.sales.goods.model.GoodsModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GoodsRepository extends JpaRepository<GoodsModel, Long>, JpaSpecificationExecutor<GoodsModel> {
	Optional<GoodsModel> findByImeCommodityId(Long commodityId);

	Optional<GoodsModel> findByImeCommoditySymbol(String commoditySymbol);

	@Query("SELECT DISTINCT g.category FROM GoodsModel g WHERE g.isPricingIncluded = true AND g.category IS NOT NULL")
	List<GoodsCategory> findDistinctCategoriesWithPricingIncluded();
}
