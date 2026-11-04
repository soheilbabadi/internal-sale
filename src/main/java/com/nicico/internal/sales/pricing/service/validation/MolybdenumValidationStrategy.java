package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MolybdenumValidationStrategy implements CommodityValidationStrategy {

	@Override
	public boolean supports(QCAnalysisMasterModel master) {
		if (master == null) return false;
		String code = master.getCommodityCode() != null ? master.getCommodityCode().toUpperCase() : "";
		String name = master.getCommodityName() != null ? master.getCommodityName() : "";
		return code.contains("MO") || code.contains("MOLYBDENUM") || name.contains("مولیبدن");
	}

	@Override
	public void validate(QCAnalysisMasterModel master, List<QCAnalysisItemDto> items) {
		if (items == null || items.isEmpty()) return;

		List<String> errors = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			QCAnalysisItemDto item = items.get(i);
			int rowNum = item.getRowNo() != null ? item.getRowNo() : (i + 1);

			if (item.getMoPct() == null) {
				errors.add("ردیف " + rowNum + ": درصد عیار مولیبدن (Mo %) الزامی است");
			}
			if (item.getMoisturePct() == null) {
				errors.add("ردیف " + rowNum + ": درصد رطوبت (H2O %) برای محصولات مولیبدن الزامی است");
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException("اعتبارسنجی اقلام مولیبدن", errors);
		}
	}
}
