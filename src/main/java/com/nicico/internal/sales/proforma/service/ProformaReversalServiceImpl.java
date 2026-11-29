package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.proforma.dto.ProformaReversalData;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.proforma.service.ProformaModelHelper.DetailTotals;
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import com.nicico.internal.sales.salecondition.service.SaleConditionService;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProformaReversalServiceImpl implements ProformaReversalService {

	private static final String ERR_CONTRACT_NO_REQUIRED = "شماره قرارداد الزامی است";
	private static final String ERR_PROFORMA_NOT_IN_VALID_STATUS = "پیش فاکتور با وضعیت تایید ACCEPTED یا IN_PROGRESS یافت نشد";
	private static final String ERR_EXTRA_PERCENT_NOT_DEFINED = "درصد اضافه در شرایط فروش تعریف نشده است";

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final BigDecimal GAM_CERTIFICATE_UNIT_AMOUNT = BigDecimal.valueOf(1_000_000);
	private static final int PERCENT_SCALE = 10;
	private static final int MONEY_SCALE = 2;
	private static final int MAX_IN_CLAUSE_SIZE = 1000; // Oracle limit (ORA-01795)
	private static final List<WorkflowApproveStatus> VALID_WORKFLOW_STATUSES = List.of(WorkflowApproveStatus.ACCEPTED, WorkflowApproveStatus.IN_PROGRESS);
	private static final Consumer<ProformaDetailModel> NO_POST_PROCESSING = detail -> {
	};

	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final SaleConditionService saleConditionService;

	@Override
	@Transactional
	public ProformaReversalData updateExtraBillProformaPercent(Long contractNo) {
		return recalculate(contractNo, SaleConditionModel::getExtraBillOfExchangePercent, NO_POST_PROCESSING);
	}

	@Override
	@Transactional
	public ProformaReversalData updateProformaGaamPercent(Long contractNo) {
		return recalculate(contractNo, SaleConditionModel::getExtraGamCertificatePercent, this::updateGamCertificateCount);
	}


	private ProformaReversalData recalculate(Long contractNo,
	                                         Function<SaleConditionModel, BigDecimal> percentExtractor,
	                                         Consumer<ProformaDetailModel> detailPostProcessor) {
		log.debug("Recalculating proforma extra percent for contractNo: {}", contractNo);

		ProformaMasterModel masterModel = getMasterByContractNo(contractNo);
		SaleConditionModel saleConditionModel = readSaleConditionOnContractDate(masterModel);
		BigDecimal extraPercent = requirePercent(percentExtractor.apply(saleConditionModel));
		BigDecimal factor = BigDecimal.ONE.add(extraPercent.divide(HUNDRED, PERCENT_SCALE, RoundingMode.HALF_UP));

		List<ProformaDetailModel> detailModels = getReversalDetailsByMasterId(masterModel.getId());
		List<ProformaGoodItemModel> goodItemModels = getGoodItemsOfDetails(detailModels);
		goodItemModels.forEach(item -> item.setFinalAmount(applyFactor(zeroIfNull(item.getTotalAmount()), factor)));

		Map<Long, List<ProformaGoodItemModel>> goodItemsByDetailId = goodItemModels.stream()
				.filter(item -> item.getProformaDetailId() != null)
				.collect(Collectors.groupingBy(ProformaGoodItemModel::getProformaDetailId));

		List<DetailTotals> allTotals = new ArrayList<>(detailModels.size());
		for (ProformaDetailModel detailModel : detailModels) {
			List<ProformaGoodItemModel> items = goodItemsByDetailId.getOrDefault(detailModel.getId(), List.of());
			DetailTotals detailTotals = ProformaModelHelper.calculateDetailTotals(items);
			allTotals.add(detailTotals);

			applyDetailTotals(detailModel, detailTotals, extraPercent, factor, saleConditionModel);
			detailPostProcessor.accept(detailModel);
		}

		masterModel.setTotalFinalAmount(sum(detailModels, ProformaDetailModel::getFinalPrice));
		masterModel.setTotalCashAmount(sum(allTotals, DetailTotals::cashAmount));
		masterModel.setTotalCreditAmount(sum(allTotals, DetailTotals::creditAmount));
		masterModel.setCreditPart(sum(allTotals, DetailTotals::creditPart));
		masterModel.setTotalVatAmount(sum(allTotals, DetailTotals::vatAmount));
		masterModel.setTotalQuantity(sum(allTotals, DetailTotals::quantity));

		proformaGoodItemRepository.saveAll(goodItemModels);
		proformaDetailRepository.saveAll(detailModels);
		proformaMasterRepository.save(masterModel);

		return new ProformaReversalData(masterModel, detailModels, goodItemModels, extraPercent);
	}

	private void applyDetailTotals(ProformaDetailModel detailModel,
	                               DetailTotals detailTotals,
	                               BigDecimal extraPercent,
	                               BigDecimal factor,
	                               SaleConditionModel saleConditionModel) {
		BigDecimal totalAmount = detailTotals.totalAmount();
		BigDecimal finalPrice = applyFactor(totalAmount, factor);

		detailModel.setTotalAmount(totalAmount);
		detailModel.setVatAmount(detailTotals.vatAmount());
		detailModel.setCreditPart(detailTotals.creditPart());
		detailModel.setFinalPrice(finalPrice);
		detailModel.setExtraBillOfPercent(extraPercent);
		detailModel.setExtraBillOfExchangeAmount(finalPrice.subtract(totalAmount).setScale(MONEY_SCALE, RoundingMode.HALF_UP));
		detailModel.setSaleConditionId(saleConditionModel.getId());
		detailModel.setDisputedDaysFee(saleConditionModel.getDisputedDaysFee());
		detailModel.setProformaFileId(null);
	}

	private void updateGamCertificateCount(ProformaDetailModel detailModel) {
		long gamCount = detailModel.getFinalPrice()
				.divide(GAM_CERTIFICATE_UNIT_AMOUNT, 0, RoundingMode.UP)
				.longValue();
		detailModel.setGamCertificateCount(gamCount);
	}

	private List<ProformaGoodItemModel> getGoodItemsOfDetails(List<ProformaDetailModel> detailModels) {
		List<Long> detailIds = detailModels.stream().map(ProformaDetailModel::getId).toList();
		List<ProformaGoodItemModel> goodItems = new ArrayList<>();
		for (int from = 0; from < detailIds.size(); from += MAX_IN_CLAUSE_SIZE) {
			List<Long> chunk = detailIds.subList(from, Math.min(from + MAX_IN_CLAUSE_SIZE, detailIds.size()));
			goodItems.addAll(proformaGoodItemRepository.findAllByProformaDetailIdIn(chunk));
		}
		return goodItems;
	}

	private List<ProformaDetailModel> getReversalDetailsByMasterId(Long masterId) {
		return proformaDetailRepository.findAllByProformaMasterIdAndProformaIssueTypeAndProformaReversalStatus(
				masterId, ProformaIssueType.EXTRA_BILL_OF_EXCHANGE, ProformaReversalStatus.EDITED);
	}

	private SaleConditionModel readSaleConditionOnContractDate(ProformaMasterModel masterModel) {
		Date contractDate = DateUtility.truncateToMidnight(DateUtility.toGregorianDate(masterModel.getContractDate()));
		return saleConditionService.getOnSpecificDateModel(masterModel.getGoodId(), contractDate);
	}

	private ProformaMasterModel getMasterByContractNo(Long contractNo) {
		if (contractNo == null) {
			throw new InternalSaleCustomException.ValidationException(ERR_CONTRACT_NO_REQUIRED);
		}
		return proformaMasterRepository.findFirstByContractNoAndWorkflowApproveStatusInOrderByIdDesc(contractNo, VALID_WORKFLOW_STATUSES)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_IN_VALID_STATUS));
	}

	private  BigDecimal requirePercent(BigDecimal percent) {
		if (percent == null) {
			throw new InternalSaleCustomException.ValidationException(ERR_EXTRA_PERCENT_NOT_DEFINED);
		}
		return percent;
	}

	private  BigDecimal applyFactor(BigDecimal amount, BigDecimal factor) {
		return amount.multiply(factor).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
	}

	private  BigDecimal zeroIfNull(BigDecimal value) {
		return value != null ? value : BigDecimal.ZERO;
	}

	private  <T> BigDecimal sum(Collection<T> items, Function<T, BigDecimal> extractor) {
		return items.stream().map(extractor).reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}