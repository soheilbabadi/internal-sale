package com.nicico.internal.sales.pricing.repository;

import com.nicico.internal.sales.pricing.model.PricingFormulaModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Repository
public interface PricingFormulaRepository extends JpaRepository<PricingFormulaModel, Long> {

	Optional<PricingFormulaModel> findByCodeAndActiveTrue(String code);

	Optional<PricingFormulaModel> findByCode(String code);


	@Query("SELECT f FROM PricingFormulaModel f " +
			"WHERE f.active = true " +
			"AND (:targetEntity IS NULL OR LOWER(f.targetEntity) = LOWER(:targetEntity)) " +
			"AND (:targetField IS NULL OR LOWER(f.targetField) = LOWER(:targetField)) " +
			"AND (f.startDate IS NULL OR f.startDate <= :targetDate) " +
			"AND (f.endDate IS NULL OR f.endDate >= :targetDate)")
	List<PricingFormulaModel> findActiveFormulasByEntityFieldAndDate(
			@Param("targetEntity") String targetEntity,
			@Param("targetField") String targetField,
			@Param("targetDate") Date targetDate);

	@Query("SELECT f FROM PricingFormulaModel f " +
			"WHERE f.active = true " +
			"AND (f.targetEntity IS NULL OR TRIM(f.targetEntity) = '') " +
			"AND (f.targetField IS NULL OR TRIM(f.targetField) = '') " +
			"AND (f.startDate IS NULL OR f.startDate <= :targetDate) " +
			"AND (f.endDate IS NULL OR f.endDate >= :targetDate)")
	List<PricingFormulaModel> findActiveReadyFormulas(@Param("targetDate") Date targetDate);
}
