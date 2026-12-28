package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.proforma.dto.PreciousMetalDetailGenerator;
import com.nicico.internal.sales.proforma.dto.PreciousMetalProfomaCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Shared precious-metal-domain operations used by the precious-metal proforma issuance services
 * ({@link PreciousMetalServiceImp}, {@link PreciousMetalExtraBillServiceImp},
 * {@link PreciousMetalGaamBoundServiceImp}).
 *
 * <p>Only operations that are identical across every precious-metal issuance workflow belong here:
 * building the precious-metal detail generator parameters and producing the precious-metal good item
 * via the existing calculation helpers. Issuance-specific rules (extra percent calculation, detail
 * assembly, persistence, workflow start) stay in the corresponding issuance service.</p>
 */
@Component
@RequiredArgsConstructor
public class PreciousMetalProformaSupport {

	private final ProformaContractService proformaContractService;
	private final OfferTextProcess offerTextProcess;

	public PreciousMetalDetailGenerator createDetailGenerator(
			PreciousMetalProfomaCreateRequest requestDto,
			IMETradeModel tradeModel,
			GoodsModel goodsModel,
			int jalaliYear,
			GoodsBucketModel goodsBucketModel,
			SaleConditionModel saleConditionModel) {

		return new PreciousMetalDetailGenerator(
				requestDto,
				tradeModel,
				proformaContractService.getVat(jalaliYear),
				goodsModel,
				jalaliYear,
				proformaContractService.getCustomerModel(tradeModel.getBuyerNationalCode()),
				goodsBucketModel,
				saleConditionModel
		);
	}

	public List<ProformaGoodItemModel> generateProformaGoodItemList(PreciousMetalDetailGenerator params) {
		return List.of(generateProformaGoodItem(params));
	}

	public ProformaGoodItemModel generateProformaGoodItem(PreciousMetalDetailGenerator params) {
		IMETradeModel tradeModel = proformaContractService.getTradeModel(params.requestDto().getTradeId());

		String rawDescription = offerTextProcess.findDescriptionByPaymentCode(tradeModel.getPaymentCode());
		String selenium = ProformaModelHelper.extractSelenium(rawDescription, offerTextProcess);
		String lot = ProformaModelHelper.extractLotNumber(rawDescription, offerTextProcess);
		String cleanName = ProformaModelHelper.getCleanName(params.good());
		String finalGoodName = cleanName + " " + selenium;

		ProformaModelHelper.PreciousMetalLCCalculation calc = ProformaModelHelper.calculatePreciousMetalLCGoodItem(
				params.tradeModel(),
				params.goodsBucketModel(),
				params.vat(),
				params.requestDto().getTotalWeight().doubleValue(),
				params.requestDto().getNetWeight().doubleValue(),
				params.good().getId(),
				finalGoodName,
				lot
		);

		return ProformaModelHelper.buildPreciousMetalGoodItem(calc);
	}
}
