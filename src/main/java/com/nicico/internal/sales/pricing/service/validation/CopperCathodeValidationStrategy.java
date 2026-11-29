package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class CopperCathodeValidationStrategy implements CommodityValidationStrategy {
	private static final String MSG_VALIDATION_FAILED = "اعتبارسنجی اقلام مس کاتد";
	private static final String ERR_CU_PCT_REQUIRED = "ردیف %s: درصد عیار مس (Cu %) برای مس کاتد الزامی است";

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
				errors.add(String.format(ERR_CU_PCT_REQUIRED, rowNum));
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_VALIDATION_FAILED, errors);
		}
	}
}
