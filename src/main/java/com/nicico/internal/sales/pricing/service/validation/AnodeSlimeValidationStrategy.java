package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class AnodeSlimeValidationStrategy implements CommodityValidationStrategy {

	@Override
	public boolean supports(QCAnalysisMasterModel master) {
		if (master == null) return false;
		String code = master.getCommodityCode() != null ? master.getCommodityCode().toUpperCase() : "";
		String name = master.getCommodityName() != null ? master.getCommodityName() : "";
		return code.contains("SLIME") || code.contains("PRECIOUS") || name.contains("لجن") || name.contains("گرانبها");
	}

	@Override
	public void validate(QCAnalysisMasterModel master, List<QCAnalysisItemDto> items) {
		if (items == null || items.isEmpty()) return;

		List<String> errors = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			QCAnalysisItemDto item = items.get(i);
			int rowNum = item.getRowNo() != null ? item.getRowNo() : (i + 1);

			if (item.getAgPct() == null && item.getAgPpm() == null && item.getAgKg() == null) {
				errors.add("ردیف " + rowNum + ": ورود عیار یا وزن نقره (Ag) برای کنسانتره فلزات گرانبها الزامی است");
			}
			if (item.getAuPct() == null && item.getAuPpm() == null && item.getAuKg() == null) {
				errors.add("ردیف " + rowNum + ": ورود عیار یا وزن طلا (Au) برای کنسانتره فلزات گرانبها الزامی است");
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException("اعتبارسنجی اقلام کنسانتره فلزات گرانبها", errors);
		}
	}
}
