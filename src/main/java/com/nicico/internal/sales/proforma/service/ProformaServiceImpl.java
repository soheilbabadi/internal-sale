package com.nicico.internal.sales.proforma.service;

import com.nicico.bpmsclient.service.BpmsClientService;
import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.proforma.dto.*;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.trade.repository.TradeExtractStartProformaRepository;
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import com.nicico.internal.sales.wf.service.ProformaProcessService;
import com.nicico.internal.sales.wf.service.WorkflowTaskActionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

import static com.nicico.internal.sales.proforma.service.ProformaModelHelper.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProformaServiceImpl implements ProformaService {

	// ==================== CONSTANTS ====================
	private static final String ERR_PROFORMA_ACCESS_DENIED = "شما دسترسی به این پیش فاکتور ندارید";
	private static final String ERR_PROFORMA_NOT_FOUND = "پیش فاکتور پیدا نشد";
	private static final String ERR_PROFORMA_NOT_FOUND_BY_NO = "پیش فاکتور با شماره %s یافت نشد";

	// ==================== DEPENDENCIES ====================
	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaMasterMapper proformaMasterMapper;
	private final ProformaDetailMapper proformaDetailMapper;
	private final ProformaContractService proformaContractService;
	private final PreciousMetalRepository preciousMetalRepository;
	private final ProformaProcessService proformaProcessService;
	private final TradeExtractStartProformaRepository tradeExtractStartProformaRepository;
	private final ProformaValidationService proformaValidationService;
	private final OfferTextProcess offerTextProcess;
	private final ExtraBillProformaIssueService extraBillProformaIssueService;
	private final GaamBoundProformaIssueService gaamBoundProformaIssueService;
	private final LetterOfCreditProformaIssueService letterOfCreditProformaIssueService;
	private final BpmsClientService bpmsClientService;
	private final ProcessVariableProvider processVariableProvider;
	private final WorkflowTaskActionService workflowTaskActionService;

	// ==================== CREATE ====================

	@Override
	@Transactional
	public String create(PerfomaCreateRequest requestDto) {
		log.debug("Creating proforma for tradeId: {}", requestDto.getTradeId());

		// اعتبارسنجی دسترسی
		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(ERR_PROFORMA_ACCESS_DENIED);
		}

		// اعتبارسنجی داده ها

		proformaValidationService.validateProformaData(requestDto);
		proformaValidationService.validateDate(requestDto);

		// پردازش نوع خاص
		if (requestDto.getProformaIssueType() == ProformaIssueType.EXTRA_BILL_OF_EXCHANGE) {
			return extraBillProformaIssueService.create(requestDto);
		}

		if (requestDto.getProformaIssueType() == ProformaIssueType.GAM_BONDS) {
			return gaamBoundProformaIssueService.create(requestDto);
		}

		if (requestDto.getProformaIssueType() == ProformaIssueType.LETTER_OF_CREDIT_OPENING) {
			return letterOfCreditProformaIssueService.create(requestDto);
		}
		// ایجاد پیش فاکتور
		ProformaMasterModel model = createProformaMaster(requestDto);

		// شروع فرآیند
		startWorkflowProcess(model);

		// ذخیره نهایی
		proformaMasterRepository.saveAndFlush(model);

		log.info("Proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	@Override
	@Transactional
	public ProformaMasterModel createProformaMaster(PerfomaCreateRequest requestDto) {
		log.debug("Creating proforma master for tradeId: {}", requestDto.getTradeId());

		requestDto.setProformaIssueType(requestDto.getProformaIssueType());

		// دریافت جزئیات قرارداد
		ProformaModelResponse contractDetail = proformaContractService.getContractDetail(requestDto);
		ProformaMasterModel ProformaMasterModel = contractDetail.getMasterModel();

		// تنظیم روابط با Helper
		setupFullRelationships(ProformaMasterModel, contractDetail.getDetailModels());

		List<ProformaDetailModel> detailModels = distinctDetails(contractDetail.getDetailModels());
		syncMasterGoodNameFromDetails(ProformaMasterModel, detailModels);

		// ذخیره Master
		proformaMasterRepository.saveAndFlush(ProformaMasterModel);

		Long masterId = ProformaMasterModel.getId();

		// ذخیره Detail و GoodItem ها
		saveDetailAndGoodItems(detailModels, masterId);

		ProformaMasterModel.setProformaDetailModelLists(detailModels);
		return ProformaMasterModel;
	}

	// ==================== SEARCH ====================

	@Override
	public SearchDTO.SearchRs<ProformaMasterDTO.Info> search(SearchDTO.SearchRq request) {
		proformaMasterRepository.deleteCanceledPerformaGoodItems();
		proformaMasterRepository.deleteCanceledPerformaDetails();
		proformaMasterRepository.deleteCanceledPerformaMasters();
		return SearchUtil.search(proformaMasterRepository, request, proformaMasterMapper::toDTO);
	}

	@Override
	public SearchDTO.SearchRs<ProformaMasterDTO.Info> getByNationalCode(List<String> nationalCodes) {
		List<String> filteredNationalCodes = filterNationalCodes(nationalCodes);
		if (filteredNationalCodes.isEmpty()) {
			return createEmptySearchResponse();
		}
		List<ProformaMasterModel> proformas = proformaMasterRepository
				.findAllByNationalCodeInOrderByIdDesc(filteredNationalCodes);
		List<ProformaMasterDTO.Info> dtoList = proformas.stream()
				.map(proformaMasterMapper::toDTO)
				.toList();
		return createSearchResponse(dtoList);
	}

	@Transactional
	@Override
	public void clearAllProformaFileIds(String proformaNo) {
		List<ProformaDetailModel> details = proformaDetailRepository.findAllByPerformaNo(proformaNo);
		if (details.isEmpty()) {
			throw new InternalSaleCustomException.ResourceNotFoundException(String.format(ERR_PROFORMA_NOT_FOUND_BY_NO, proformaNo));
		}

		details.forEach(detail -> detail.setProformaFileId(null));
		proformaDetailRepository.saveAll(details);
	}

	@Transactional
	@Override
	public void clearProformaFileId(String proformaNo) {
		ProformaDetailModel detailModel = proformaDetailRepository.findByPerformaNo(proformaNo)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("پیش فاکتور با شماره " + proformaNo + " یافت نشد"));

		detailModel.setProformaFileId(null);
		proformaDetailRepository.save(detailModel);

		log.info("Proforma file ID reset to null for proformaNo: {}", proformaNo);
	}

	@Override
	public List<ProformaMasterDTO.Info> getFailedProforma(Pageable pageable, Sort sort) {
		List<WorkflowApproveStatus> filter = List.of(
				WorkflowApproveStatus.EXCEPTION,
				WorkflowApproveStatus.DRAFT
		);

		return proformaMasterRepository.findAllByWorkflowApproveStatusIn(filter).stream()
				.map(proformaMasterMapper::toDTO)
				.collect(Collectors.toList());
	}

	@Override
	public List<ProformaMasterDTO.Info> getCancelable() {
		return proformaMasterRepository.findCancellable().stream()
				.map(proformaMasterMapper::toDTO)
				.collect(Collectors.toList());
	}

	// ==================== UTILITY ====================

	@Override
	public String getLotNumberByTradeId(Long tradeId) {

		var trade = tradeExtractStartProformaRepository.findById(tradeId).get();
		return offerTextProcess.extractLotNumber(trade.getOfferDescription());


	}

	@Override
	@Transactional
	public void delete(long performaId) {
		ProformaMasterModel masterModel = findProformaMaster(performaId);
		List<ProformaDetailModel> detailList = masterModel.getProformaDetailModelLists();

		List<ProformaGoodItemModel> goodItemList = detailList.stream()
				.flatMap(detail -> proformaGoodItemRepository.findAllByProformaDetailModel(detail).stream())
				.toList();

		if (!goodItemList.isEmpty()) {
			proformaGoodItemRepository.deleteAll(goodItemList);
		}
		if (!detailList.isEmpty()) {
			proformaDetailRepository.deleteAll(detailList);
		}
		try {
			bpmsClientService.cancelProcessInstance(masterModel.getProcessId());
			bpmsClientService.cancelProcessInstance(masterModel.getReversalProcessId());
		} catch (Exception e) {
			log.error(e.getMessage());
		}
		proformaMasterRepository.delete(masterModel);

		log.info("Proforma with id {} deleted successfully", performaId);
	}

	@Override
	public boolean isPreciousMetal(String paymentCode) {
		try {
			GoodsModel good = proformaContractService.getGoodsModel(paymentCode);
			return preciousMetalRepository.existsById(good.getId());
		} catch (Exception e) {
			log.warn("Error checking precious metal for paymentCode: {}", paymentCode, e);
			return false;
		}
	}

	// ==================== GET DETAILS ====================

	@Override
	public ProformaResponseDto getDetailById(long id) {
		return proformaContractService.getDetailById(id);
	}

	@Override
	public ProformaResponseDto getActiveProformaById(long id) {
		ProformaResponseDto response = getDetailById(id);
		response.setDetailDtoList(getActiveDetailDTOs(response.getDetailDtoList()));
		return response;
	}

	@Override
	public ProformaResponseDto getDetailByInstanceId(String instanceId) {
		log.debug("Getting proforma detail by instanceId: {}", instanceId);

		ProformaMasterModel masterModel = proformaMasterRepository
				.findByProcessId(instanceId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(ERR_PROFORMA_NOT_FOUND));

		return buildProformaResponseFromMaster(masterModel, proformaMasterMapper);
	}

	// ==================== REVERSAL ====================

	@Override
	@Transactional
	public String createReversal(PerformerCreateRevealRequest requestDto) {
		log.debug("Creating reversal for masterId: {}", requestDto.getMasterId());

		proformaProcessService.refreshStatus();

		// اعتبارسنجی شروع برگشت
		proformaValidationService.canStartReversal(requestDto.getMasterId());

		// دریافت جزئیات برگشت
		ProformaModelResponse responseModel = proformaContractService.getContractDetailReversal(requestDto);
		syncMasterGoodNameFromDetails(responseModel.getMasterModel(), responseModel.getDetailModels());
		ProformaMasterModel model = proformaMasterRepository.saveAndFlush(responseModel.getMasterModel());

		Long id = model.getId();

		// ذخیره جزئیات برگشت
		saveReversalDetails(responseModel, id);

		// شروع فرآیند برگشت
		startReversalWorkflow(model);

		proformaMasterRepository.saveAndFlush(model);

		log.info("Reversal created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	@Override
	public List<String> getCanceledProformaNo(Long masterId) {
		ProformaMasterModel masterModel = findProformaMaster(masterId);

		return extractProformaNumbersByStatus(
				masterModel.getProformaDetailModelLists(),
				ProformaReversalStatus.CANCELED
		);
	}

	@Override
	public List<ProformaDetailDto.Info> getCanceledByContractNo(Long contractNo) {
		return proformaMasterRepository.findAllByContractNoOrderByIdDesc(contractNo).stream()
				.filter(ProformaMasterModel::getIsReversalProcessFinal)
				.flatMap(proforma -> proforma.getProformaDetailModelLists().stream())
				.map(proformaDetailMapper::toDTO)
				.toList();
	}

	@Override
	public List<String> getEditedProformaNo(Long masterId) {
		ProformaMasterModel masterModel = findProformaMaster(masterId);

		return extractProformaNumbersByStatus(
				masterModel.getProformaDetailModelLists(),
				ProformaReversalStatus.EDITED
		);
	}

	@Override
	public boolean canStartReversal(Long masterId) {
		return proformaValidationService.canStartReversal(masterId);
	}

	@Override
	@Transactional
	public void resetReversalByContractNo(Long contractNo) {
		ProformaMasterModel masterModel = proformaMasterRepository
				.findByContractNoAndWorkflowApproveStatus(contractNo, WorkflowApproveStatus.REVERSAL)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(
						"پیش فاکتور در وضعیت ابطال برای شماره قرارداد " + contractNo + " یافت نشد"
				));

		String instanceId = masterModel.getReversalProcessId();

		masterModel.setReversalProcessId("-");
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.ACCEPTED);
		masterModel.setIsReversalProcessFinal(false);
		proformaMasterRepository.save(masterModel);
		List<ProformaDetailModel> details = proformaDetailRepository.findAllByProformaMasterId(masterModel.getId());
		for (ProformaDetailModel detail : details) {
			detail.setProformaReversalStatus(ProformaReversalStatus.NORMAL);
		}
		proformaDetailRepository.saveAll(details);

		workflowTaskActionService.rejectAllTasksByInstanceId(instanceId);

		log.info("Reset reversal status to ACCEPTED/NORMAL for masterId: {}, contractNo: {}", masterModel.getId(), contractNo);
	}

	// ==================== PRIVATE HELPER METHODS ====================

	/**
	 * شروع فرآیند کاری برای پیش فاکتور
	 */
	private void startWorkflowProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);
		var process = proformaProcessService.startProformaProcess(input);

		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	/**
	 * شروع فرآیند کاری برای برگشت
	 */
	private void startReversalWorkflow(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);

		var process = proformaProcessService.startProformaProcess(input);
		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	private void saveDetailAndGoodItems(List<ProformaDetailModel> detailModels, Long masterId) {
		detailModels.forEach(detailModel -> {
			detailModel.setProformaMasterId(masterId);
			proformaDetailRepository.saveAndFlush(detailModel);

			detailModel.getProformaGoodItemModels().stream()
					.distinct()
					.forEach(goodItem -> {
						goodItem.setProformaDetailId(detailModel.getId());
						proformaGoodItemRepository.saveAndFlush(goodItem);
					});
		});
	}

	/**
	 * ذخیره جزئیات برگشت
	 */
	private void saveReversalDetails(ProformaModelResponse responseModel, Long masterId) {
		responseModel.getDetailModels().forEach(item -> {
			item.setProformaMasterId(masterId);
			proformaDetailRepository.saveAndFlush(item);

			item.getProformaGoodItemModels().forEach(goodItem -> {
				goodItem.setProformaDetailId(item.getId());
				proformaGoodItemRepository.saveAndFlush(goodItem);
			});
		});
	}

	/**
	 * یافتن پیش فاکتور
	 */
	private ProformaMasterModel findProformaMaster(Long id) {
		return proformaMasterRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(ERR_PROFORMA_NOT_FOUND));
	}

	/**
	 * فیلتر کردن کدهای ملی
	 */
	private List<String> filterNationalCodes(List<String> nationalCodes) {
		if (nationalCodes == null) {
			return List.of();
		}
		return nationalCodes.stream()
				.filter(code -> code != null && !code.isBlank())
				.distinct()
				.toList();
	}

	/**
	 * ایجاد پاسخ جستجوی خالی
	 */
	private SearchDTO.SearchRs<ProformaMasterDTO.Info> createEmptySearchResponse() {
		SearchDTO.SearchRs<ProformaMasterDTO.Info> response = new SearchDTO.SearchRs<>();
		response.setList(List.of());
		response.setTotalCount(0L);
		return response;
	}

	/**
	 * ایجاد پاسخ جستجو
	 */
	private SearchDTO.SearchRs<ProformaMasterDTO.Info> createSearchResponse(
			List<ProformaMasterDTO.Info> dtoList) {

		SearchDTO.SearchRs<ProformaMasterDTO.Info> response = new SearchDTO.SearchRs<>();
		response.setList(dtoList);
		response.setTotalCount((long) dtoList.size());
		return response;
	}

	// ==================== TRADE ID FIX ====================

	/**
	 * اصلاح شناسه معامله پیش فاکتورها بر اساس شماره قرارداد
	 * result1: شناسه معامله فعلی از T_INS_PERFORMA_MASTER
	 * result2: شناسه معامله صحیح از TBL_IME_TRADE (بر اساس قرارداد اصلی و جزئیات)
	 */

}