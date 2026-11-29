package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class AnodeSlimeValidationStrategy implements CommodityValidationStrategy {
	private static final String MSG_VALIDATION_FAILED = "اعتبارسنجی اقلام کنسانتره فلزات گرانبها";
	private static final String ERR_AG_REQUIRED = "ردیف %s: ورود عیار یا وزن نقره (Ag) برای کنسانتره فلزات گرانبها الزامی است";
	private static final String ERR_AU_REQUIRED = "ردیف %s: ورود عیار یا وزن طلا (Au) برای کنسانتره فلزات گرانبها الزامی است";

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

			boolean withSelenium = Boolean.TRUE.equals(item.getWithSelenium())
					|| (master.getAnodeSlimeType() != null && master.getAnodeSlimeType().contains("با سلنیوم"));

			if (item.getAgPct() == null && item.getAgPpm() == null && item.getAgKg() == null) {
				errors.add(String.format(ERR_AG_REQUIRED, rowNum));
			}
			if (item.getAuPct() == null && item.getAuPpm() == null && item.getAuKg() == null) {
				errors.add(String.format(ERR_AU_REQUIRED, rowNum));
			}

			if (withSelenium) {
				if (item.getSePct() == null && item.getSeKg() == null) {
					errors.add(String.format("ردیف %s: ورود عیار یا وزن سلنیوم (Se) برای لجن آندی با سلنیوم الزامی است", rowNum));
				}
			} else {
				if (item.getCuPct() == null && item.getCuKg() == null) {
					errors.add(String.format("ردیف %s: ورود عیار یا وزن مس (Cu) برای لجن آندی بدون سلنیوم الزامی است", rowNum));
				}
				if (item.getPtPpm() == null) {
					errors.add(String.format("ردیف %s: ورود عیار پلاتین (Pt) برای لجن آندی بدون سلنیوم الزامی است", rowNum));
				}
				if (item.getPdPpm() == null) {
					errors.add(String.format("ردیف %s: ورود عیار پالادیوم (Pd) برای لجن آندی بدون سلنیوم الزامی است", rowNum));
				}
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_VALIDATION_FAILED, errors);
		}
	}
}
