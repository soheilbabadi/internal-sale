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
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

	private static final String MSG_MASTER_ID_REQUIRED = "شناسه پیش فاکتور الزامی است";
	private static final String MSG_PROFORMA_NOT_REVERSAL = "پیش فاکتور قرارداد {0} در وضعیت ابطال نیست؛ صدور مجدد تنها برای پیش فاکتور ابطال شده امکان پذیر است";
	private static final String MSG_PROFORMA_DETAIL_NOT_FOUND = "پیش فاکتور قرارداد {0} دارای ردیف نیست";
	private static final String MSG_PROFORMA_NOT_CANCELED = "پیش فاکتور قرارداد {0} ابطال نشده است؛ صدور مجدد تنها برای پیش فاکتور ابطال شده امکان پذیر است";
	private static final String MSG_NET_WEIGHT_NOT_ALLOWED = "وزن خالص تنها برای کالای فلزات گرانبها مجاز است";
	private static final String MSG_ISSUE_TYPE_REQUIRED = "نوع پیش فاکتور صادره مشخص نشده است";
	private static final String MSG_GOOD_ID_MISSING = "شناسه کالای پیش فاکتور قرارداد {0} مشخص نشده است";
	private static final String MSG_CUSTOMER_NOT_FOUND = "مشتری پیش فاکتور قرارداد {0} یافت نشد";
	private static final String MSG_TRADE_ID_MISSING = "شناسه آگهی عرضه پیش فاکتور قرارداد {0} مشخص نشده است؛ صدور مجدد امکان پذیر نیست";
	private static final String MSG_ISSUE_TYPE_MISMATCH = "نوع پیش فاکتور درخواست با نوع پیش فاکتور قرارداد {0} یکسان نیست";
	private static final String MSG_EXIT_PROFORMA_NOT_FOUND = "شماره پیش فاکتور {0} در ردیف های پیش فاکتور قرارداد {1} یافت نشد";
	private static final String MSG_TOTAL_WEIGHT_REQUIRED = "در صورت ارسال بخش ها، وزن کل الزامی است";
	private static final String MSG_PART_INVALID = "وزن بخش نامعتبر است";
	private static final String MSG_PARTS_SUM_MISMATCH = "جمع وزن بخش ها با وزن کل برابر نیست";
	private static final String MSG_PRECIOUS_METAL_MULTI_PART = "برای فلزات گرانبها ارسال بیش از یک بخش مجاز نیست";
	private static final String MSG_PRECIOUS_METAL_SINGLE_DETAIL = "برای فلزات گرانبها باید دقیقاً یک ردیف تولید شود";
	private static final String MSG_NO_DETAIL_GENERATED = "هیچ ردیفی تولید نشد";
	private static final String MSG_PART_DETAIL_COUNT = "برای هر بخش باید دقیقاً یک ردیف تولید شود";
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
		List<ProformaDetailModel> restoredDetails =
				validateAndResolveExitsProformaNos(requestDto, reversalContext.getProformaMaster());
		List<ProformaDetailModel> newDetails = generateDetailsForReissuance(requestDto);

		return reissueProforma(requestDto, reversalContext, restoredDetails, newDetails);
	}

	/**
	 * آماده سازی صدور مجدد: بازیابی مستر قرارداد با شناسه مستر، بررسی اهلیت ابطال
	 * و یکسان سازی شماره قرارداد و شناسه آگهی عرضه از مستر، تشخیص فلزات گرانبها و
	 * یکسان سازی پرچم درخواست با طبقه بندی مستر.
	 */
	private ReversalContext prepareReissue(ProformaReversalCreateRequest requestDto) {
		ProformaMasterModel masterModel = validateMasterEligibility(requestDto.getMasterId());
		if (masterModel.getGoodId() == null) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_GOOD_ID_MISSING, masterModel.getContractNo()));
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
	 * اعتبارسنجی اهلیت صدور مجدد بر اساس شناسه مستر:
	 * مستر باید وجود داشته باشد، وضعیت گردش کار آن REVERSAL باشد، حداقل یک ردیف
	 * داشته باشد و وضعیت ابطال تک‌تک ردیف های آن CANCELED باشد.
	 */
	private ProformaMasterModel validateMasterEligibility(Long masterId) {
		if (masterId == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_MASTER_ID_REQUIRED);
		}

		ProformaMasterModel masterModel = proformaMasterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_FOUND));

		if (masterModel.getWorkflowApproveStatus() != WorkflowApproveStatus.REVERSAL) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_NOT_REVERSAL, masterModel.getContractNo()));
		}

		List<ProformaDetailModel> detailModels = proformaDetailRepository.findAllByProformaMasterId(masterModel.getId());
		if (detailModels.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_DETAIL_NOT_FOUND, masterModel.getContractNo()));
		}

		boolean allDetailsCanceled = detailModels.stream()
				.allMatch(detailModel -> detailModel.getProformaReversalStatus() == ProformaReversalStatus.CANCELED);
		if (!allDetailsCanceled) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_PROFORMA_NOT_CANCELED, masterModel.getContractNo()));
		}

		return masterModel;
	}

	/**
	 * اعتبارسنجی شماره های معرفی شده در exitsProformaNo و یافتن ردیف های متناظر آن ها
	 * در همان مستر؛ در این مرحله هیچ تغییری در وضعیت یا ذخیره ردیف ها انجام نمی شود و
	 * بازگردانی وضعیت آن ها پس از موفقیت تمام اعتبارسنجی ها و تولید ردیف های جدید اجرا می شود.
	 * جستجوی شماره پیش فاکتور تنها در ردیف های همان مستر انجام می شود و
	 * نوع پیش فاکتور درخواست باید با نوع مستر یکسان باشد.
	 */
	private List<ProformaDetailModel> validateAndResolveExitsProformaNos(ProformaReversalCreateRequest requestDto,
	                                                                    ProformaMasterModel masterModel) {
		List<String> exitProformaNos = requestDto.getExitsProformaNo();
		if (exitProformaNos == null || exitProformaNos.isEmpty()) {
			return new ArrayList<>();
		}

		if (masterModel.getProformaIssueType() != requestDto.getProformaIssueType()) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(MSG_ISSUE_TYPE_MISMATCH, masterModel.getContractNo()));
		}

		List<ProformaDetailModel> masterDetails =
				proformaDetailRepository.findAllByProformaMasterId(masterModel.getId());
		List<ProformaDetailModel> matchedDetails = new ArrayList<>();
		Set<Long> matchedIds = new HashSet<>();

		for (String proformaNo : exitProformaNos) {
			List<ProformaDetailModel> matches = new ArrayList<>();
			if (proformaNo != null) {
				for (ProformaDetailModel detail : masterDetails) {
					if (proformaNo.equals(detail.getPerformaNo())) {
						matches.add(detail);
					}
				}
			}
			if (matches.isEmpty()) {
				throw new InternalSaleCustomException.ValidationException(
						MessageFormat.format(MSG_EXIT_PROFORMA_NOT_FOUND, proformaNo, masterModel.getContractNo()));
			}
			for (ProformaDetailModel match : matches) {
				if (matchedIds.add(match.getId())) {
					matchedDetails.add(match);
				}
			}
		}

		return matchedDetails;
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
	private String reissueProforma(ProformaReversalCreateRequest requestDto,
	                               ReversalContext reversalContext,
	                               List<ProformaDetailModel> restoredDetails,
	                               List<ProformaDetailModel> newDetails) {
		updateExistingProformaMaster(
				reversalContext.getProformaMaster(), newDetails, requestDto, restoredDetails);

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

		List<BigDecimal> parts = requestDto.getParts();
		if (parts == null || parts.isEmpty()) {
			List<ProformaDetailModel> details = generator.apply(requestDto);
			validateGeneratedDetails(details, usePreciousMetal);
			return details;
		}

		validateParts(requestDto, usePreciousMetal);

		List<ProformaDetailModel> allDetails = new ArrayList<>();
		for (BigDecimal part : parts) {
			ProformaReversalCreateRequest partRequest = buildPartRequest(requestDto, part, usePreciousMetal);
			List<ProformaDetailModel> generatedDetails = generator.apply(partRequest);
			validateGeneratedDetails(generatedDetails, usePreciousMetal);
			if (generatedDetails.size() != 1) {
				throw new InternalSaleCustomException.ValidationException(MSG_PART_DETAIL_COUNT);
			}
			allDetails.addAll(generatedDetails);
		}
		return allDetails;
	}

	/**
	 * اعتبارسنجی بخش ها: در صورت ارسال parts، وزن کل الزامی است، هر بخش معتبر و
	 * مثبت بوده و جمع دقیق بخش ها برابر وزن کل است. برای فلزات گرانبها بیش از
	 * یک بخش مجاز نیست.
	 */
	private void validateParts(ProformaReversalCreateRequest requestDto, boolean usePreciousMetal) {
		List<BigDecimal> parts = requestDto.getParts();
		if (requestDto.getTotalWeight() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_TOTAL_WEIGHT_REQUIRED);
		}

		BigDecimal sum = BigDecimal.ZERO;
		for (BigDecimal part : parts) {
			if (part == null || part.compareTo(BigDecimal.ZERO) <= 0) {
				throw new InternalSaleCustomException.ValidationException(MSG_PART_INVALID);
			}
			sum = sum.add(part);
		}

		if (sum.compareTo(requestDto.getTotalWeight()) != 0) {
			throw new InternalSaleCustomException.ValidationException(MSG_PARTS_SUM_MISMATCH);
		}

		if (usePreciousMetal && parts.size() > 1) {
			throw new InternalSaleCustomException.ValidationException(MSG_PRECIOUS_METAL_MULTI_PART);
		}
	}

	/**
	 * ساخت نسخه مستقل درخواست برای یک بخش. مسیر محاسبه از درخواست اصلی به ارث می رسد
	 * و وزن های ارسالی به Generator برابر وزن همان بخش تنظیم می شوند.
	 */
	private ProformaReversalCreateRequest buildPartRequest(ProformaReversalCreateRequest source,
	                                                       BigDecimal part,
	                                                       boolean usePreciousMetal) {
		ProformaReversalCreateRequest copy = new ProformaReversalCreateRequest();
		BeanUtils.copyProperties(source, copy);
		copy.setParts(List.of(part));
		copy.setTotalWeight(part);
		if (usePreciousMetal) {
			copy.setNetWeight(part);
		} else {
			copy.setNetWeight(null);
		}
		return copy;
	}

	/**
	 * برای هر اجرای Generator فلزات گرانبها باید دقیقاً یک ردیف تولید شود.
	 */
	private void validateGeneratedDetails(List<ProformaDetailModel> details, boolean usePreciousMetal) {
		if (details == null || details.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_NO_DETAIL_GENERATED);
		}
		if (usePreciousMetal && details.size() != 1) {
			throw new InternalSaleCustomException.ValidationException(MSG_PRECIOUS_METAL_SINGLE_DETAIL);
		}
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
	 * روی همان مستر؛ مستر جدیدی ساخته نمی شود. بازگردانی وضعیت ردیف های معرفی شده در
	 * exitsProformaNo و ثبت ردیف های جدید تنها پس از موفقیت کامل اعتبارسنجی ها و تولید
	 * ردیف ها انجام می شود.
	 * مجموع های مستر از همه ردیف های واجد شرایط همان مستر با وضعیت NORMAL یا EDITED
	 * (اعم از ردیف های جدید، بازگردانی شده و سایر ردیف های واجد شرایط) محاسبه می شوند.
	 * پس از ثبت ردیف ها و به روزرسانی مستر، فرایند کاری پیش فاکتور جدید روی همان مستر آغاز می شود.
	 */
	private void updateExistingProformaMaster(ProformaMasterModel existingProformaMaster,
	                                          List<ProformaDetailModel> newDetails,
	                                          ProformaReversalCreateRequest requestDto,
	                                          List<ProformaDetailModel> restoredDetails) {
		log.debug("Updating existing proforma master {} with {} new details and {} restored details",
				existingProformaMaster.getId(), newDetails == null ? 0 : newDetails.size(),
				restoredDetails == null ? 0 : restoredDetails.size());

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

		// بازگردانی وضعیت ردیف های معرفی شده در exitsProformaNo فقط پس از موفقیت کامل
		// اعتبارسنجی ها و تولید ردیف های جدید انجام و ذخیره می شود
		restoreExitsProformaNoDetails(restoredDetails);

		// ثبت ردیف های جدید و آیتم های کالایی آن ها
		saveNewDetails(newDetails);

		// مجموع های مستر از همه ردیف های واجد شرایط نهایی همان مستر محاسبه می شود
		Totals totals = calculateEligibleTotals(existingProformaMaster.getId());

		updateMasterFields(existingProformaMaster, requestDto, goodsBucketModel, customerModel, totals);

		// بازنشانی شناسه فرایند پیش از آغاز فرایند جدید تا شناسه فرایند قبلی روی مستر نماند
		existingProformaMaster.setProcessId(DEFAULT_PLACEHOLDER);

		// ذخیره مستر پیش از آغاز فرایند کاری تا اطلاعات به روز مستر در دسترس باشد
		proformaMasterRepository.saveAndFlush(existingProformaMaster);

		// آغاز فرایند کاری پیش فاکتور جدید روی همان مستر؛
		// در صورت شکست، مستر با شناسه جای گذار باقی می ماند و فرایند قبلی حفظ نمی شود
		startWorkflowProcess(existingProformaMaster);

		// ذخیره نهایی مستر شامل شناسه واقعی فرایند BPMS و وضعیت تأیید فرایند کاری
		proformaMasterRepository.saveAndFlush(existingProformaMaster);

		log.info("Existing proforma master {} updated with {} new details, {} restored details and process {}",
				existingProformaMaster.getId(), newDetails.size(),
				restoredDetails == null ? 0 : restoredDetails.size(),
				existingProformaMaster.getProcessId());
	}

	/**
	 * بازگردانی وضعیت ردیف های متناظر با exitsProformaNo به NORMAL و ذخیره آن ها.
	 * این متد تنها پس از موفقیت تمام اعتبارسنجی ها و تولید ردیف های جدید فراخوانی می شود.
	 */
	private void restoreExitsProformaNoDetails(List<ProformaDetailModel> restoredDetails) {
		if (restoredDetails == null || restoredDetails.isEmpty()) {
			return;
		}
		restoredDetails.forEach(detail ->
				detail.setProformaReversalStatus(ProformaReversalStatus.NORMAL));
		proformaDetailRepository.saveAll(restoredDetails);
	}

	/**
	 * محاسبه مجموع های مستر از همه ردیف های همان مستر که وضعیت نهایی آن ها NORMAL یا EDITED است.
	 * ردیف های جدید و ردیف های بازگردانی شده نیز پس از ذخیره در این مجموعه لحاظ می شوند و
	 * هر ردیف تنها یک بار محاسبه می شود.
	 */
	private Totals calculateEligibleTotals(Long masterId) {
		List<ProformaDetailModel> masterDetails =
				proformaDetailRepository.findAllByProformaMasterId(masterId);
		return ProformaModelHelper.calculateTotals(selectEligibleDetails(masterDetails));
	}

	private List<ProformaDetailModel> selectEligibleDetails(List<ProformaDetailModel> masterDetails) {
		List<ProformaDetailModel> eligibleDetails = new ArrayList<>();
		Set<Long> eligibleDetailIds = new HashSet<>();
		if (masterDetails == null) {
			return eligibleDetails;
		}
		for (ProformaDetailModel detail : masterDetails) {
			if (!isEligibleForMasterTotals(detail.getProformaReversalStatus())) {
				continue;
			}
			if (detail.getId() > 0 && !eligibleDetailIds.add(detail.getId())) {
				continue;
			}
			eligibleDetails.add(detail);
		}
		return eligibleDetails;
	}

	private boolean isEligibleForMasterTotals(ProformaReversalStatus status) {
		return status == ProformaReversalStatus.NORMAL || status == ProformaReversalStatus.EDITED;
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
		// وضعیت C_WORKFLOW_APPROVE_STATUS در صدور مجدد تغییر نمی کند و REVERSAL باقی می ماند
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
	}

}