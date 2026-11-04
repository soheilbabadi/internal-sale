package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;

import java.util.List;

public interface CommodityValidationStrategy {

	boolean supports(QCAnalysisMasterModel master);

	void validate(QCAnalysisMasterModel master, List<QCAnalysisItemDto> items);
}
