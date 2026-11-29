package com.nicico.internal.sales.proforma.dto;

import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;

import java.math.BigDecimal;
import java.util.List;

public record ProformaReversalData(
		ProformaMasterModel masterModel,
		List<ProformaDetailModel> detailModels,
		List<ProformaGoodItemModel> goodItemModels,
		BigDecimal extraBillOfExchangePercent
) {
}
