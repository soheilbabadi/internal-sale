package com.nicico.internal.sales.pricing.service.validation;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MolybdenumValidationStrategy implements CommodityValidationStrategy {
	private static final String MSG_VALIDATION_FAILED = "اعتبارسنجی اقلام مولیبدن";
	private static final String ERR_MO_PCT_REQUIRED = "ردیف %s: درصد عیار مولیبدن (Mo %) الزامی است";
	private static final String ERR_MOISTURE_PCT_REQUIRED = "ردیف %s: درصد رطوبت (H2O %) برای محصولات مولیبدن الزامی است";

	@Override
	public boolean supports(QCAnalysisMasterModel master) {
		if (master == null) return false;
		String code = master.getCommodityCode() != null ? master.getCommodityCode().toUpperCase() : "";
		String name = master.getCommodityName() != null ? master.getCommodityName() : "";
		String category = master.getGoods() != null && master.getGoods().getCategory() != null ? master.getGoods().getCategory().name() : "";
		return code.contains("MO") || code.contains("MOLYBDENUM") || name.contains("مولیبدن")
				|| category.equals("SULFUR_MOLYBDENUM") || category.equals("MOLYBDENUM_OXIDE");
	}

	@Override
	public void validate(QCAnalysisMasterModel master, List<QCAnalysisItemDto> items) {
		if (items == null || items.isEmpty()) return;

		String category = master.getGoods() != null && master.getGoods().getCategory() != null ? master.getGoods().getCategory().name() : "";
		boolean isSulfide = category.equals("SULFUR_MOLYBDENUM") || (master.getCommodityName() != null && master.getCommodityName().contains("سولفور"));
		boolean isOxide = category.equals("MOLYBDENUM_OXIDE") || (master.getCommodityName() != null && master.getCommodityName().contains("اکسید"));

		List<String> errors = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			QCAnalysisItemDto item = items.get(i);
			int rowNum = item.getRowNo() != null ? item.getRowNo() : (i + 1);

			// شماره لات برای محصولات مولیبدن الزامی است و بازه بشکه نباید استفاده شود
			if (item.getLotNo() == null || item.getLotNo().isBlank()) {
				errors.add(String.format("ردیف %s: شماره لات برای محصول مولیبدن الزامی است", rowNum));
			}

			if (item.getMoPct() == null) {
				errors.add(String.format(ERR_MO_PCT_REQUIRED, rowNum));
			}

			if (isSulfide) {
				// سولفور مولیبدن: تعداد بشکه در لات الزامی (پیش‌فرض ۳۰)
				if (item.getTotalBarrelsCount() == null) {
					item.setTotalBarrelsCount(30);
				}
				if (item.getMoisturePct() == null) {
					errors.add(String.format(ERR_MOISTURE_PCT_REQUIRED, rowNum));
				}
			} else if (isOxide) {
				// اکسید مولیبدن: ۵۰ بشکه در لات، عیارهای مس، گوگرد، سرب و وزن بشکه
				if (item.getTotalBarrelsCount() == null) {
					item.setTotalBarrelsCount(50);
				}
				if (item.getCuPct() == null) {
					errors.add(String.format("ردیف %s: درصد مس (Cu %%) برای اکسید مولیبدن الزامی است", rowNum));
				}
				if (item.getSPct() == null) {
					errors.add(String.format("ردیف %s: درصد گوگرد (S %%) برای اکسید مولیبدن الزامی است", rowNum));
				}
				if (item.getPbPct() == null) {
					errors.add(String.format("ردیف %s: درصد سرب (Pb %%) برای اکسید مولیبدن الزامی است", rowNum));
				}
				if (item.getBarrelWeight() == null) {
					errors.add(String.format("ردیف %s: وزن بشکه برای اکسید مولیبدن الزامی است", rowNum));
				}
			} else {
				if (item.getMoisturePct() == null) {
					errors.add(String.format(ERR_MOISTURE_PCT_REQUIRED, rowNum));
				}
			}
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_VALIDATION_FAILED, errors);
		}
	}
}
