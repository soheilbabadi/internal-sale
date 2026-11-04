package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class CopperCathodeValidationStrategy implements CommodityValidationStrategy {

	@Override
	public boolean supports(QCAnalysisMasterModel master) {
		if (master == null) return false;
		String code = master.getCommodityCode() != null ? master.getCommodityCode().toUpperCase() : "";
		String name = master.getCommodityName() != null ? master.getCommodityName() : "";
		return code.contains("CATHODE") || code.contains("CU-CATH") || name.contains("کاتد") || name.contains("مفتول");
	}

	@Override
	public void validate(QCAnalysisMasterModel master, List<QCAnalysisItemDto> items) {
		if (items == null || items.isEmpty()) return;

		List<String> errors = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			QCAnalysisItemDto item = items.get(i);
			int rowNum = item.getRowNo() != null ? item.getRowNo() : (i + 1);

			if (item.getCuPct() == null && item.getCuCalcPct() == null) {
				errors.add("ردیف " + rowNum + ": درصد عیار مس (Cu %) برای مس کاتد الزامی است");
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException("اعتبارسنجی اقلام مس کاتد", errors);
		}
	}
}
