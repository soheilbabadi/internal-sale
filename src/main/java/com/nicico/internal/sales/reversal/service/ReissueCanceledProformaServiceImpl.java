package com.nicico.internal.sales.reversal.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.enums.SettlementType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.proforma.service.ExtraBillProformaIssueService;
import com.nicico.internal.sales.proforma.service.GaamBoundProformaIssueService;
import com.nicico.internal.sales.proforma.service.LetterOfCreditProformaIssueService;
import com.nicico.internal.sales.proforma.service.PreciousMetalExtraBillService;
import com.nicico.internal.sales.proforma.service.PreciousMetalGaamBoundService;
import com.nicico.internal.sales.proforma.service.PreciousMetalService;
import com.nicico.internal.sales.proforma.service.ProformaContractService;
import com.nicico.internal.sales.proforma.service.ProformaModelHelper;
import com.nicico.internal.sales.proforma.service.ProformaModelHelper.Totals;
import com.nicico.internal.sales.proforma.service.ProformaValidationService;
import com.nicico.internal.sales.proforma.service.cash.CashSaleService;
import com.nicico.internal.sales.reversal.dto.ReversalContext;
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import com.nicico.internal.sales.wf.service.ProformaProcessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * صدور مجدد پیش فاکتور ابطال شده روی مستر موجود قرارداد:
 * ردیف های جدید بر اساس نوع پیش فاکتور تولید، مستر موجود به جای خود به روزرسانی
 * و ردیف های جدید همراه با آیتم های کالایی ثبت می شوند. ردیف های ابطال شده قبلی
 * دست نخورده باقی می مانند و مستر جدیدی ساخته نمی شود.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReissueCanceledProformaServiceImpl implements ReissueCanceledProformaService {

	private static final String MSG_CONTRACT_NO_REQUIRED = "شماره قرارداد الزامی است";
	private static final String MSG_PROFORMA_NOT_FOUND = "پیش فاکتوری برای شماره قرارداد {0} یافت نشد";
	private static final String MSG_MULTIPLE_PROFORMA_FOUND = "برای شماره قرارداد {0} بیش از یک پیش فاکتور وجود دارد";
	private static final String MSG_PROFORMA_DETAIL_NOT_FOUND = "پیش فاکتور قرارداد {0} دارای ردیف نیست";
	private static final String MSG_PROFORMA_NOT_CANCELED = "پیش فاکتور قرارداد {0} ابطال نشده است؛ صدور مجدد تنها برای پیش فاکتور ابطال شده امکان پذیر است";
	private static final String MSG_NET_WEIGHT_NOT_ALLOWED = "وزن خالص تنها برای کالای فلزات گرانبها مجاز است";
	private static final String MSG_ISSUE_TYPE_REQUIRED = "نوع پیش فاکتور صادره مشخص نشده است";
	private static final String MSG_GOOD_ID_MISSING = "شناسه کالای پیش فاکتور قرارداد {0} مشخص نشده است";
	private static final String MSG_CUSTOMER_NOT_FOUND = "مشتری پیش فاکتور قرارداد {0} یافت نشد";
	private static final String MSG_TRADE_ID_MISSING = "شناسه آگهی عرضه پیش فاکتور قرارداد {0} مشخص نشده است؛ صدور مجدد امکان پذیر نیست";
	private static final String ERR_PROFORMA_NOT_FOUND = "پیش فاکتور پیدا نشد";

	private static final String DEFAULT_PLACEHOLDER = "-";
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final PreciousMetalRepository preciousMetalRepository;
	private final ProformaContractService proformaContractService;
	private final ProformaValidationService proformaValidationService;
	private final CustomerRepository customerRepository;
	private final CashSaleService cashSaleService;
	private final LetterOfCreditProformaIssueService letterOfCreditProformaIssueService;
	private final ExtraBillProformaIssueService extraBillProformaIssueService;
	private final GaamBoundProformaIssueService gaamBoundProformaIssueService;
	private final PreciousMetalService preciousMetalService;
	private final PreciousMetalExtraBillService preciousMetalExtraBillService;
	private final PreciousMetalGaamBoundService preciousMetalGaamBoundService;
	private final ProformaProcessService proformaProcessService;
	private final ProcessVariableProvider processVariableProvider;

	@Override
	public String reissueCanceledProforma(ProformaReversalCreateRequest requestDto) {
		ReversalContext reversalContext = prepareReissue(requestDto);
		proformaValidationService.validateProformaData(requestDto);

		return reissueProforma(requestDto, reversalContext);
	}

	/**
	 * آماده سازی صدور مجدد: بازیابی مستر یکتای قرارداد، یکسان سازی شماره قرارداد
	 * و شناسه آگهی عرضه از مستر، تشخیص فلزات گرانبها و یکسان سازی پرچم درخواست
	 * با طبقه بندی مستر. طبقه بندی تنها یک بار از شناسه کالای مستر انجام می شود.
	 */
	private ReversalContext prepareReissue(ProformaReversalCreateRequest requestDto) {
		ProformaMasterModel masterModel = validateMasterEligibility(requestDto.getContractNo());
		if (masterModel.getGoodId() == null) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_GOOD_ID_MISSING, requestDto.getContractNo()));
		}

		// شماره قرارداد و شناسه آگهی عرضه همیشه از مستر موجود یکسان سازی می شوند
		requestDto.setContractNo(masterModel.getContractNo());
		if (masterModel.getTradeId() == null) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_TRADE_ID_MISSING, masterModel.getContractNo()));
		}
		requestDto.setTradeId(masterModel.getTradeId());

		boolean isPreciousMetal = preciousMetalRepository.existsById(masterModel.getGoodId());
		validateNetWeightEligibility(isPreciousMetal, requestDto);
		requestDto.setPreciousMetal(isPreciousMetal);

		return ReversalContext.builder()
				.proformaMaster(masterModel)
				.isPreciousMetal(isPreciousMetal)
				.build();
	}

	/**
	 * اعتبارسنجی اهلیت صدور مجدد پیش از تولید ردیف ها:
	 * دقیقاً یک رکورد مستر برای شماره قرارداد وجود داشته، حداقل یک ردیف داشته
	 * و وضعیت ابطال تک‌تک ردیف های آن CANCELED باشد.
	 * وضعیت فرایند مستر در اهلیت صدور مجدد اثری ندارد.
	 */
	private ProformaMasterModel validateMasterEligibility(Long contractNo) {
		if (contractNo == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_CONTRACT_NO_REQUIRED);
		}

		List<ProformaMasterModel> masterModels = proformaMasterRepository.findAllByContractNoOrderByIdDesc(contractNo);
		if (masterModels.isEmpty()) {
			throw new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_FOUND);
		}
		if (masterModels.size() > 1) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_MULTIPLE_PROFORMA_FOUND, contractNo));
		}
		ProformaMasterModel masterModel = masterModels.get(0);

		List<ProformaDetailModel> detailModels = proformaDetailRepository.findAllByProformaMasterId(masterModel.getId());
		if (detailModels.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_DETAIL_NOT_FOUND, contractNo));
		}

		boolean allDetailsCanceled = detailModels.stream()
				.allMatch(detailModel -> detailModel.getProformaReversalStatus() == ProformaReversalStatus.CANCELED);
		if (!allDetailsCanceled) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_NOT_CANCELED, contractNo));
		}

		return masterModel;
	}

	/**
	 * وزن خالص تنها برای کالای فلزات گرانبها مجاز است.
	 */
	private void validateNetWeightEligibility(boolean isPreciousMetal, ProformaReversalCreateRequest requestDto) {
		if (!isPreciousMetal && requestDto.getNetWeight() != null) {
			throw new InternalSaleCustomException.ValidationException(MSG_NET_WEIGHT_NOT_ALLOWED);
		}
	}

	// ==================== DETAIL GENERATION DISPATCH ====================

	/**
	 * صدور مجدد پیش فاکتور روی مستر موجود قرارداد: تولید ردیف های جدید بر اساس نوع پیش فاکتور
	 * با استفاده از محاسبات موجود هر سرویس صدور، سپس به روزرسانی همان مستر و ثبت ردیف های جدید.
	 * مسیر محاسبه فلزات گرانبها صرفاً بر اساس مثبت بودن وزن خالص انتخاب می شود،
	 * نه بر اساس پرچم درخواست.
	 */
	private String reissueProforma(ProformaReversalCreateRequest requestDto, ReversalContext reversalContext) {
		List<ProformaDetailModel> newDetails = generateDetailsForReissuance(requestDto);

		updateExistingProformaMaster(
				reversalContext.getProformaMaster(), newDetails, requestDto);

		log.info("Proforma reissued on existing master {} for contractNo {}",
				reversalContext.getProformaMaster().getId(), requestDto.getContractNo());
		return reversalContext.getProformaMaster().getContractNo().toString();
	}

	/**
	 * تولید ردیف های پیش فاکتور جدید بر اساس نوع پیش فاکتور درخواست.
	 * هر نوع به سرویس صدور متناظر خود ارجاع داده می شود تا محاسبات موجود بدون تکرار استفاده شود؛
	 * مسیر فلزات گرانبها بر اساس مثبت بودن وزن خالص انتخاب می شود و در غیر این صورت
	 * مسیر عادی همان نوع اجرا می شود.
	 */
	private List<ProformaDetailModel> generateDetailsForReissuance(ProformaReversalCreateRequest requestDto) {
		boolean usePreciousMetal = ProformaModelHelper.usePreciousMetalCalculation(requestDto.getNetWeight());

		Function<ProformaReversalCreateRequest, List<ProformaDetailModel>> generator =
				resolveDetailGenerator(requestDto.getProformaIssueType(), usePreciousMetal);

		return generator.apply(requestDto);
	}

	/**
	 * نگاشت نوع پیش فاکتور به سرویس تولید ردیف متناظر.
	 * مسیر فلزات گرانبها تنها برای نوع های دارای سرویس اختصاصی فلزات گرانبها وجود دارد؛
	 * برای سایر انواع، سرویس عادی همان نوع بر اساس مثبت بودن وزن خالص مسیر مناسب را انتخاب می کند.
	 */
	private Function<ProformaReversalCreateRequest, List<ProformaDetailModel>> resolveDetailGenerator(
			ProformaIssueType issueType, boolean usePreciousMetal) {
		if (issueType == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_ISSUE_TYPE_REQUIRED);
		}
		return switch (issueType) {
			case CASH_DEPOSIT_RECEIPT, FROM_CREDIT_FACILITIES ->
					cashSaleService::generatePureDetail;
			case LETTER_OF_CREDIT_OPENING ->
					letterOfCreditProformaIssueService::generatePureDetail;
			case EXTRA_BILL_OF_EXCHANGE ->
					usePreciousMetal ? preciousMetalExtraBillService::generatePureDetail
							: extraBillProformaIssueService::generatePureDetail;
			case GAM_BONDS ->
					usePreciousMetal ? preciousMetalGaamBoundService::generatePureDetail
							: gaamBoundProformaIssueService::generatePureDetail;
			case CASH ->
					usePreciousMetal ? preciousMetalService::generatePureDetail
							: cashSaleService::generatePureDetail;
		};
	}

	// ==================== MASTER UPDATE AND DETAIL REGISTRATION ====================

	/**
	 * به روزرسانی مستر موجود قرارداد با اطلاعات پیش فاکتور جدید و ثبت ردیف های تولید شده
	 * روی همان مستر؛ مستر جدیدی ساخته نمی شود و ردیف های ابطال شده قبلی دست نخورده باقی می مانند.
	 * مجموع های پیش فاکتور جدید تنها از ردیف های جدید تولید شده محاسبه می شوند.
	 * مستر پس از دریافت شناسه ذخیره می شود، ردیف های جدید ثبت و سپس فرایند کاری
	 * پیش فاکتور جدید روی همان مستر آغاز می شود.
	 */
	private void updateExistingProformaMaster(ProformaMasterModel existingProformaMaster,
	                                          List<ProformaDetailModel> newDetails,
	                                          ProformaReversalCreateRequest requestDto) {
		log.debug("Updating existing proforma master {} with {} new details",
				existingProformaMaster.getId(), newDetails == null ? 0 : newDetails.size());

		if (newDetails == null || newDetails.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_DETAIL_NOT_FOUND, existingProformaMaster.getContractNo()));
		}

		GoodsBucketModel goodsBucketModel = proformaContractService.getGoodBucketModel(
				existingProformaMaster.getPaymentCode());
		CustomerModel customerModel = findCustomerModel(existingProformaMaster.getCustomerId());

		// ردیف های جدید به مجموعه ردیف های مستر افزوده می شوند تا متغیرهای فرایند از ردیف های
		// صادر شده جدید ساخته شود؛ نمونه مجموعه موجود حفظ می شود و ردیف های ابطال شده قبلی
		// بدون هیچ تغییری در آن باقی می مانند. نگاشت ها بدون cascade و orphanRemoval هستند،
		// بنابراین افزودن ردیف جدید هیچ ردیف یا آیتم کالایی موجودی را تغییر یا حذف نمی دهد
		ProformaModelHelper.setupFullRelationships(existingProformaMaster, newDetails);
		List<ProformaDetailModel> existingDetails = existingProformaMaster.getProformaDetailModelLists();
		if (existingDetails == null) {
			existingProformaMaster.setProformaDetailModelLists(new ArrayList<>(newDetails));
		} else {
			existingDetails.addAll(newDetails);
		}

		// مجموع پیش فاکتور جدید تنها از ردیف های جدید تولید شده محاسبه می شود
		Totals totals = ProformaModelHelper.calculateTotals(newDetails);

		updateMasterFields(existingProformaMaster, requestDto, goodsBucketModel, customerModel, totals);

		// بازنشانی شناسه فرایند پیش از آغاز فرایند جدید تا شناسه فرایند قبلی روی مستر نماند
		existingProformaMaster.setProcessId(DEFAULT_PLACEHOLDER);

		// ذخیره مستر پیش از آغاز فرایند کاری تا شناسه و ردیف های متصل در دسترس باشند
		proformaMasterRepository.saveAndFlush(existingProformaMaster);
		saveNewDetails(newDetails);

		// آغاز فرایند کاری پیش فاکتور جدید روی همان مستر؛
		// در صورت شکست، مستر با شناسه جای گذار باقی می ماند و فرایند قبلی حفظ نمی شود
		startWorkflowProcess(existingProformaMaster);

		// ذخیره نهایی مستر شامل شناسه واقعی فرایند BPMS و وضعیت تأیید فرایند کاری
		proformaMasterRepository.saveAndFlush(existingProformaMaster);

		log.info("Existing proforma master {} updated with {} new details and process {}",
				existingProformaMaster.getId(), newDetails.size(), existingProformaMaster.getProcessId());
	}

	private CustomerModel findCustomerModel(Long customerId) {
		return customerRepository.findById(customerId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(
						MessageFormat.format(MSG_CUSTOMER_NOT_FOUND, customerId)));
	}

	/**
	 * ثبت ردیف های جدید روی مستر موجود. روابط ردیف با مستر و آیتم های کالایی با ردیف
	 * پیش از ذخیره توسط setupFullRelationships برقرار شده اند. روابط بدون cascade هستند،
	 * بنابراین ذخیره ردیف آیتم های کالایی را به صورت خودکار ذخیره نمی کند و هر آیتم
	 * دقیقاً یک بار از طریق repository خود ذخیره می شود.
	 */
	private void saveNewDetails(List<ProformaDetailModel> newDetails) {
		for (ProformaDetailModel detail : newDetails) {

			ProformaDetailModel savedDetail =
					proformaDetailRepository.saveAndFlush(detail);

			List<ProformaGoodItemModel> goodItems =
					savedDetail.getProformaGoodItemModels();

			if (goodItems == null || goodItems.isEmpty()) {
				continue;
			}

			for (ProformaGoodItemModel item : goodItems) {
				item.setProformaDetailId(savedDetail.getId());
				item.setProformaDetailModel(savedDetail);
			}
			proformaGoodItemRepository.saveAll(goodItems);
		}
	}

	/**
	 * اعمال مقادیر پیش فاکتور جدید روی مستر موجود.
	 * شماره قرارداد، کد پرداخت، شناسه تجارت، کارگزار، نماد کالای IME، تاریخ قرارداد
	 * و شناسه/نام کالا و شرح پیشنهاد از مقدار موجود مستر حفظ می شوند.
	 */
	private void updateMasterFields(ProformaMasterModel master,
	                                ProformaReversalCreateRequest requestDto,
	                                GoodsBucketModel goodsBucketModel,
	                                CustomerModel customerModel,
	                                Totals totals) {
		// شماره قرارداد، کد پرداخت، شناسه تجارت، کارگزار، نماد IME و تاریخ قرارداد از مستر موجود حفظ می شوند
		master.setDeadlineDays(requestDto.getDeadlineDays());

		// شناسه فرایند و فرایند ابطال پیش از آغاز فرایند جدید به مقدار جای گذار بازنشانی
		// می شوند تا شناسه فرایند قبلی روی مستر نماند؛ شناسه واقعی فرایند جدید پس از
		// موفقیت آمیز بودن آغاز فرایند توسط startWorkflowProcess جایگزین می شود
		master.setProcessId(DEFAULT_PLACEHOLDER);
		master.setReversalProcessId(DEFAULT_PLACEHOLDER);
		master.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
		master.setIsProcessFinal(false);
		master.setIsReversalProcessFinal(false);

		master.setCashPercentage(goodsBucketModel.getCashPercentage());
		master.setCommissionPercentage(goodsBucketModel.getCommission());
		master.setCreditPercentage(HUNDRED.subtract(goodsBucketModel.getCashPercentage()));

		master.setCustomerId(customerModel.getId());
		master.setCustomerName(customerModel.getName());
		master.setNationalCode(customerModel.getNationalCode());
		master.setPhone(customerModel.getPhone());
		master.setEconomicCode(customerModel.getEconomicCode());
		master.setRegisterNumber(customerModel.getRegisterNumber());
		master.setPostCode(customerModel.getPostCode());
		master.setAddress(customerModel.getAddress());

		master.setTotalCashAmount(totals.totalCashAmount());
		master.setTotalQuantity(totals.totalQuantity());
		master.setTotalCreditAmount(totals.totalCreditAmount());
		master.setCreditPart(totals.totalCreditPart());
		master.setTotalVatAmount(totals.totalVatAmount());
		master.setTotalFinalAmount(totals.totalFinalAmount());

		master.setProformaIssueType(requestDto.getProformaIssueType());
		master.setSettlementType(SettlementType.UNKNOWN.name());

		// brokerNationalCode و اطلاعات فیش واریز از مستر موجود حفظ می شوند و در صدور مجدد بازنویسی نمی شوند
	}

	/**
	 * آغاز فرایند کاری پیش فاکتور جدید با همان مکانیزم صدور اولیه؛
	 * شناسه واقعی فرایند BPMS روی مستر ثبت و وضعیت تأیید فرایند کاری
	 * در حال اجرا می شود. فرایند ابطال قبلی دست نخورده باقی می ماند.
	 */
	private void startWorkflowProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);
		var process = proformaProcessService.startProformaProcess(input);

		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

}