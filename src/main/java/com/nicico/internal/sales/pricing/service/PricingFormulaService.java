package com.nicico.internal.sales.pricing.service;

import com.nicico.internal.sales.pricing.dto.FormulaVariableMetadataDto;
import com.nicico.internal.sales.pricing.dto.PricingFormulaDto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface PricingFormulaService {

	PricingFormulaDto save(PricingFormulaDto dto);

	PricingFormulaDto update(Long id, PricingFormulaDto dto);

	PricingFormulaDto findById(Long id);

	PricingFormulaDto findByCode(String code);

	List<PricingFormulaDto> findAll();

	List<PricingFormulaDto> findActiveFormulas(String targetEntity, String targetField, java.util.Date targetDate);

	List<PricingFormulaDto> findReadyFormulas(java.util.Date targetDate);

	Map<String, String> resolveFieldFormulas(List<PricingFormulaDto> formulas, PricingContext context);

	void delete(Long id);

	BigDecimal evaluateFormula(String formulaCode, PricingContext context);

	BigDecimal evaluateFormula(String formulaCode, PricingContext context, java.util.Date targetDate);

	BigDecimal evaluateCustomExpression(String spelExpression, Map<String, Object> parameters);

	List<FormulaVariableMetadataDto> getFormulaVariablesMetadata();
}
