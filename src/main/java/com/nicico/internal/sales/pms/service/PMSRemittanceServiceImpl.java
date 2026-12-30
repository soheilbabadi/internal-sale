package com.nicico.internal.sales.pms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.common.properties.PMSProperties;
import com.nicico.internal.sales.common.properties.RabbitConfigPMSProperties;
import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.dto.ExportNotificationConfigDto;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import com.nicico.internal.sales.export.service.ExportNotificationConfigService;
import com.nicico.internal.sales.goods.model.PmsMappingModel;
import com.nicico.internal.sales.goods.repository.PmsMappingRepository;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.ime.broker.model.IMEBrokerModel;
import com.nicico.internal.sales.ime.broker.repository.IMEBrokerRepository;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.ime.trade.IMETradeRepository;
import com.nicico.internal.sales.lc.model.LcModel;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.loading.model.LoadingPlaceModel;
import com.nicico.internal.sales.loading.repository.LoadingPlaceRepository;
import com.nicico.internal.sales.pms.dto.PMSRemittanceDTO;
import com.nicico.internal.sales.pms.dto.PMSRemittanceMapper;
import com.nicico.internal.sales.pms.enums.InsPmsImeMappingTypeEnum;
import com.nicico.internal.sales.pms.model.InsPmsImeMappingModel;
import com.nicico.internal.sales.pms.model.PMSCustomerModel;
import com.nicico.internal.sales.pms.model.PmsLcModel;
import com.nicico.internal.sales.pms.repository.InsPmsImeMappingRepository;
import com.nicico.internal.sales.pms.repository.PMSCustomerRepository;
import com.nicico.internal.sales.pms.repository.PmsLcRepository;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.remittance.dto.RemittanceMasterDto;
import com.nicico.internal.sales.remittance.mapper.RemittanceMasterMapper;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import com.nicico.internal.sales.remittance.repository.RemittanceMasterRepository;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class PMSRemittanceServiceImpl implements PMSRemittanceService {
	private static final String MSG_CUSTOMER_NOT_FOUND = "اطلاعات مشتری پیدا نشد";
	private static final String MSG_EMAIL_REMITTANCE_SUBJECT = "حواله قرارداد شماره ";
	private static final String MSG_EMAIL_REMITTANCE_CONTENT = "با سلام حواله شرکت {0} شماره قرارداد {1} مورخ {2} به پیوست ارسال میگردد.با تشکر";
	private static final String MSG_SEND_PMS_REPEAT_ERROR = "این حواله قبلا به لجستیک ارسال شده است. لطفا با مدیر سیستم تماس بگیرید";


	private static final String MSG_LOGISTICS_REGISTRATION_FAILED = "امکان ثبت در سیستم لجستیک وجود ندارد";
	private static final String ERR_PMS_GROUP_CODE_NOT_FOUND = "کد گروه حواله PMS یافت نشد برای: ";
	private static final String ERR_GOODS_NAME_NULL = "نام کالا (goodsName) نمی‌تواند خالی باشد";
	private static final String ERR_ISSUE_DATE_NULL = "تاریخ صدور (issueDate) PMS نمی‌تواند خالی باشد";
	private static final String ERR_AMOUNT_NULL = "مبلغ (amount) PMS نمی‌تواند خالی باشد";
	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private static final String TRADE_NOT_FOUND_MESSAGE = "آگهی عرضه وجود ندارد";
	private static final String ERR_PMS_LOAD_ID_NOT_MAPPED = "محل بارگیری با شناسه {0} معادل محل بارگیری در پی‌ام‌اس ندارد";
	private static final String ERR_REMITTANCE_NOT_FOUND = "No Remittance found for remittanceId: %s";
	private static final String ERR_PMS_LOADING_PLACE_NOT_FOUND = "PMS loading place not found for loading port id ";
	private static final String ERR_PMS_BROKER_NOT_FOUND = "No broker found in InsPmsImeMappingModel table for broker national code ";
	private static final String ERR_CUSTOMER_NOT_FOUND_BY_NATIONAL_CODE = "customer not found for national code {0}";
	private static final String ERR_PMS_CUSTOMER_NOT_FOUND = "no customer found in pms for customerEconomicCode {0}  customerNationalCode {1}";
	private static final String ERR_PMS_GOODS_MAPPING_MISSING = "please add pms goods unit id in T_INS_PMS_IME_MAPPING for goods {0} with goods id {1}";
	private static final String MSG_SEND_PMS_PROCESS_INCOMPLETE_ERROR = "تا پایان فرایند امکان ارسال به لجستیک وجود ندارد";
	private static final int PMS_LAST_LOADING_DATE_OFFSET_DAYS = 30;
	private static final Map<Long, Long> PMS_LOAD_ID_BY_LOADING_PLACE = Map.of(
			21L, 1000L,   // مجتمع مس سرچشمه
			22L, 1021L,   // مجتمع مس شهربابک - خاتون آباد
			23L, 1541L,   // مجتمع مس سونگون
			24L, 1540L    // مجتمع مس شهربابک - میدوک
	);


	private final RemittanceMasterRepository remittanceMasterRepository;
	private final PMSCustomerRepository pmsCustomerRepository;
	private final GoodsService goodsService;
	private final PMSProperties pmsProperties;
	private final PMSRemittanceMapper pmsRemittanceMapper;
	private final PmsMappingRepository pmsMappingRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final IMETradeRepository imeTradeRepository;
	private final IMEBrokerRepository imeBrokerRepository;
	private final LcRepository lcRepository;
	private final PmsLcRepository pmsLcRepository;
	private final LoadingPlaceRepository loadingPlaceRepository;
	private final InsPmsImeMappingRepository insPmsImeMappingRepository;
	private final CustomerRepository customerRepository;
	private final RabbitTemplate rabbitTemplate;
	private final RabbitConfigPMSProperties rabbitConfigPMSProperties;
	private final ObjectMapper objectMapper;
	private final ExportNotificationConfigRepository exportNotificationConfigRepository;
	private final RemittanceMasterMapper remittanceMasterMapper;
	private final ExportNotificationConfigService exportNotificationConfigService;

	@Value("${nicico.bcc-address}")
	private String bccAddress;

	@Override
	public void create(Long remittanceId, String username) {
		boolean resend = false;
		var exportConfig = exportNotificationConfigRepository.findByEntityType(EntityTypeEnum.SALES_SLIP)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(CONFIG_NOT_FOUND_MESSAGE));
		if (exportConfig.getSendPms() == false) return;

		if (Objects.isNull(username)) {
			username = pmsProperties.getPreFactor().getDefaultPmsUser();
		}
		RemittanceMasterModel remittance = remittanceMasterRepository.findById(remittanceId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(String.format(ERR_REMITTANCE_NOT_FOUND, remittanceId)));



		if (!resend && Objects.nonNull(remittance.getPmsId())) {
			log.info("Remittance id {} already sent to PMS with pms id {}, skipping resend",
					remittanceId, remittance.getPmsId());
			return;
		}

		validateLastSendToPms(remittance);
		remittance.setLastSendToPms(new Date());
		remittanceMasterRepository.saveAndFlush(remittance);

		LoadingPlaceModel loadingPlaceModel = loadingPlaceRepository.findById(remittance.getLoadingPortId()).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PMS_LOADING_PLACE_NOT_FOUND + remittance.getLoadingPortId()));
		InsPmsImeMappingModel pmsCustomerBroker = null;
		IMETradeModel imeTradeModel = imeTradeRepository.findFirstByIdOrderByContractDateDesc(remittance.getTradeId()).orElse(null);
		if (Objects.nonNull(imeTradeModel)) {
			IMEBrokerModel imeBrokerModel = imeBrokerRepository.findFirstByBrokerId(imeTradeModel.getBuyerBrokerCode()).orElse(null);
			if (Objects.nonNull(imeBrokerModel) && Objects.nonNull(imeBrokerModel.getNationalId())) {
				pmsCustomerBroker = insPmsImeMappingRepository.findFirstByImeIdAndMappingFor(Long.valueOf(imeTradeModel.getBuyerBrokerCode()), InsPmsImeMappingTypeEnum.BROKER).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PMS_BROKER_NOT_FOUND + imeBrokerModel.getNationalId()));
			}
		}
		CustomerModel customerModel = customerRepository.findByNationalCode(remittance.getNationalCode()).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MessageFormat.format(ERR_CUSTOMER_NOT_FOUND_BY_NATIONAL_CODE, remittance.getNationalCode())));
		Long pmsGoodsId = goodsService.findPmsIdByGoodName(remittance.getGoodName());
		PmsMappingModel pmsGoodUnit = pmsMappingRepository.findById(pmsGoodsId).orElse(null);
		String nationalCode = customerModel.getNationalCode();
		PMSCustomerModel pmsCustomerModel = pmsCustomerRepository.findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(customerModel.getEconomicCode(), nationalCode).orElse(null);

		PMSRemittanceDTO request = PMSRemittanceDTO.builderr().name(extractRemittanceName(remittance, imeTradeModel)).issueDate(DateUtility.getJalaliDate(remittance.getRemittanceDate())).pmsBuyerId(Objects.nonNull(pmsCustomerModel) ? pmsCustomerModel.getId() : null).pmsGoodId(pmsGoodsId).pmsGoodUnit(Objects.nonNull(pmsGoodUnit) ? pmsGoodUnit.getPmsPackingCode() : null).amount(remittance.getRemittanceQuantity()).buildd();
		PMSRemittanceDTO.Nullables pmsRemittanceDTO = pmsRemittanceMapper.toNullablesDTO(request);
		PMSRemittanceDTO.Create create = pmsRemittanceMapper.toCreateDTO(pmsRemittanceDTO, pmsProperties.getPreFactor().getUser(), pmsProperties.getPreFactor().getPass(), username);
		create.setFinalDate(DateUtility.getJalaliDate(remittance.getValidityDate()));
		if (Objects.nonNull(remittance.getValidityDate()))
//			create.setValidUntil(DateUtility.getJalaliDate(remittance.getValidityDate()));
			create.setValidUntil(null);
		if (Objects.nonNull(remittance.getLotNumber()) && !remittance.getLotNumber().isEmpty()) {
			create.setLotNumber(remittance.getLotNumber());
		}
		if (Objects.nonNull(remittance.getCashPercentage()) && remittance.getCashPercentage().compareTo(BigDecimal.ZERO) > 0) {
			create.setCashPercent(remittance.getCashPercentage().intValue());
		}
		if (Objects.nonNull(remittance.getCreditPercentage()) && remittance.getCreditPercentage().compareTo(BigDecimal.ZERO) > 0) {
			create.setCreditPercent(remittance.getCreditPercentage().intValue());
		}
		if (Objects.nonNull(remittance.getRemittanceUnitPriceCash()) && remittance.getRemittanceUnitPriceCash().compareTo(BigDecimal.ZERO) > 0) {
			create.setCashUnitPrice(remittance.getRemittanceUnitPriceCash());
		}
		if (Objects.nonNull(remittance.getRemittanceUnitPriceCredit()) &&
				(Objects.nonNull(remittance.getCreditPercentage()) &&
						remittance.getCreditPercentage().compareTo(BigDecimal.ZERO) > 0)
				&& remittance.getRemittanceUnitPriceCredit().compareTo(BigDecimal.ZERO) > 0) {
			create.setCreditUnitPrice(remittance.getRemittanceUnitPriceCredit());
		}
		create.setPrefactorId(resolvePrefactorId(remittance));

		if (Objects.nonNull(pmsCustomerBroker)) {
			create.setBrokerId(pmsCustomerBroker.getPmsCode());
		}
		if (Objects.nonNull(remittance.getLcId()) && remittance.getId() > 0) {
			LcModel lcModel = lcRepository.findById(remittance.getLcId()).orElse(null);
			if (Objects.nonNull(lcModel) && Objects.nonNull(lcModel.getPmsLcId())) {
				PmsLcModel pmsLcModel = pmsLcRepository.findById(lcModel.getPmsLcId()).orElse(null);
				if (Objects.nonNull(pmsLcModel) && Objects.nonNull(pmsLcModel.getLcId())) {
					create.setLcId(pmsLcModel.getLcId());
				}
			}
		}

		create.setContractDate(DateUtility.getJalaliDate(remittance.getContractDate()));
		Calendar calendar = Calendar.getInstance();
		calendar.setTime(remittance.getContractDate());
		calendar.add(Calendar.MONTH, 3);
		create.setContractValidDate(DateUtility.getJalaliDate(calendar.getTime()));
		create.setLoadId(resolvePmsLoadId(remittance, loadingPlaceModel));
		create.setContractCode(remittance.getContractNo());
		if (Objects.nonNull(remittance.getContractDate()))
			create.setBuyDate(DateUtility.getJalaliDate(remittance.getContractDate()));
		create.setLastPayDate(DateUtility.getJalaliDate(remittance.getDeliveryDeadline()));
		if (Objects.nonNull(remittance.getDescription()) && !remittance.getDescription().isBlank())
			create.setDescription(remittance.getDescription());
		if (Objects.nonNull(remittance.getProformaIssueType()))
			create.setStcProcess(mapProformaIssueTypeToPmsRemittanceGroupCode(remittance.getProformaIssueType()));

		rabbitTemplate.convertAndSend(rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getHavaleh().getRoutingKey(),
				new PMSRemittanceDTO.RabbitListenerRequestDTO(
						pmsProperties.getRemittance().getUrl(),
						remittanceId, create, rabbitConfigPMSProperties.getQueues().getHavaleh().getResponseRoutingKey()
				));

		log.info("PMS remittance create request published for remittance id {} to exchange {} with Response Routing Key {}",
				remittance.getId(),
				rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getHavaleh().getResponseRoutingKey());



	}


	@Override
	public void create(RemittanceMasterModel remittance) {


	}


	@Override
	public void update(Long remittanceId, String username) throws IOException {

		if (Objects.isNull(username)) {
			username = pmsProperties.getPreFactor().getDefaultPmsUser();
		}
		RemittanceMasterModel remittance = remittanceMasterRepository.findById(remittanceId).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(String.format(ERR_REMITTANCE_NOT_FOUND, remittanceId)));

		validateLastSendToPms(remittance);
		remittance.setLastSendToPms(new Date());
		remittanceMasterRepository.saveAndFlush(remittance);

		LoadingPlaceModel loadingPlaceModel = loadingPlaceRepository.findById(remittance.getLoadingPortId()).orElseThrow(
				() -> new InternalSaleCustomException.ResourceNotFoundException(
						ERR_PMS_LOADING_PLACE_NOT_FOUND + remittance.getLoadingPortId()));
		InsPmsImeMappingModel pmsCustomerBroker = null;

		IMETradeModel imeTradeModel = imeTradeRepository.findFirstByIdOrderByContractDateDesc(remittance.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(TRADE_NOT_FOUND_MESSAGE));


		IMEBrokerModel imeBrokerModel = imeBrokerRepository.findFirstByBrokerId(imeTradeModel.getBuyerBrokerCode()).orElse(null);
		if (Objects.nonNull(imeBrokerModel) && Objects.nonNull(imeBrokerModel.getNationalId())) {
			pmsCustomerBroker = insPmsImeMappingRepository.findFirstByImeIdAndMappingFor(Long.valueOf(imeTradeModel.getBuyerBrokerCode()), InsPmsImeMappingTypeEnum.BROKER).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PMS_BROKER_NOT_FOUND + imeBrokerModel.getNationalId()));
		}


		CustomerModel customerModel = customerRepository.findByNationalCode(remittance.getNationalCode()).orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MessageFormat.format(ERR_CUSTOMER_NOT_FOUND_BY_NATIONAL_CODE, remittance.getNationalCode())));
		Long pmsGoodsId = goodsService.findPmsIdByGoodName(remittance.getGoodName());
		PmsMappingModel pmsGoodUnit = pmsMappingRepository.findById(pmsGoodsId).orElse(null);
		String nationalCode = customerModel.getNationalCode();
		PMSCustomerModel pmsCustomerModel = pmsCustomerRepository.findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(customerModel.getEconomicCode(), nationalCode).orElse(null);

		PMSRemittanceDTO request = PMSRemittanceDTO.builderr().name(extractRemittanceName(remittance, imeTradeModel))
				.issueDate(DateUtility.getJalaliDate(remittance.getRemittanceDate()))
				.pmsBuyerId(Objects.nonNull(pmsCustomerModel) ? pmsCustomerModel.getId() : null)
				.pmsGoodId(pmsGoodsId)
				.pmsGoodUnit(Objects.nonNull(pmsGoodUnit) ? pmsGoodUnit.getPmsPackingCode() : null)
				.amount(remittance.getRemittanceQuantity()).buildd();
		PMSRemittanceDTO.Nullables pmsRemittanceDTO = pmsRemittanceMapper.toNullablesDTO(request);
		PMSRemittanceDTO.Update create = pmsRemittanceMapper.toUpdateDTO(pmsRemittanceDTO,
				pmsProperties.getPreFactor().getUser(), pmsProperties.getPreFactor().getPass(), username);
		create.setId(remittance.getPmsId());
		create.setFinalDate(DateUtility.getJalaliDate(remittance.getValidityDate()));
		if (Objects.nonNull(remittance.getValidityDate()))
//			create.setValidUntil(DateUtility.getJalaliDate(remittance.getValidityDate()));
			create.setValidUntil(null);

		if (Objects.nonNull(remittance.getLotNumber()) && !remittance.getLotNumber().isEmpty()) {
			create.setLotNumber(remittance.getLotNumber());
		}
		if (Objects.nonNull(remittance.getCashPercentage()) && remittance.getCashPercentage().compareTo(BigDecimal.ZERO) > 0) {
			create.setCashPercent(remittance.getCashPercentage().intValue());
		}
		if (Objects.nonNull(remittance.getCreditPercentage()) && remittance.getCreditPercentage().compareTo(BigDecimal.ZERO) > 0) {
			create.setCreditPercent(remittance.getCreditPercentage().intValue());
		}
		if (Objects.nonNull(remittance.getRemittanceUnitPriceCash()) && remittance.getRemittanceUnitPriceCash().compareTo(BigDecimal.ZERO) > 0) {
			create.setCashUnitPrice(remittance.getRemittanceUnitPriceCash());
		}
		if (Objects.nonNull(remittance.getRemittanceUnitPriceCredit()) &&
				(Objects.nonNull(remittance.getCreditPercentage()) &&
						remittance.getCreditPercentage().compareTo(BigDecimal.ZERO) > 0)
				&& remittance.getRemittanceUnitPriceCredit().compareTo(BigDecimal.ZERO) > 0) {
			create.setCreditUnitPrice(remittance.getRemittanceUnitPriceCredit());
		}

		create.setPrefactorId(resolvePrefactorId(remittance));
		if (Objects.nonNull(pmsCustomerBroker)) {
			create.setBrokerId(pmsCustomerBroker.getPmsCode());
		}
		if (Objects.nonNull(remittance.getLcId()) && remittance.getId() > 0) {
			LcModel lcModel = lcRepository.findById(remittance.getLcId()).orElse(null);
			if (Objects.nonNull(lcModel) && Objects.nonNull(lcModel.getPmsLcId())) {
				PmsLcModel pmsLcModel = pmsLcRepository.findById(lcModel.getPmsLcId()).orElse(null);
				if (Objects.nonNull(pmsLcModel) && Objects.nonNull(pmsLcModel.getLcId())) {
					create.setLcId(pmsLcModel.getLcId());
				}
			}
		}

		create.setContractDate(DateUtility.getJalaliDate(remittance.getContractDate()));
		Calendar calendar = Calendar.getInstance();
		calendar.setTime(remittance.getContractDate());
		calendar.add(Calendar.MONTH, 3);
		create.setContractValidDate(DateUtility.getJalaliDate(calendar.getTime()));
		create.setLoadId(resolvePmsLoadId(remittance, loadingPlaceModel));
		create.setContractCode(remittance.getContractNo());
		if (Objects.nonNull(remittance.getContractDate()))
			create.setBuyDate(DateUtility.getJalaliDate(remittance.getContractDate()));
		create.setLastPayDate(DateUtility.getJalaliDate(remittance.getDeliveryDeadline()));
		if (Objects.nonNull(remittance.getDescription()) && !remittance.getDescription().isBlank())
			create.setDescription(remittance.getDescription());
		if (Objects.nonNull(remittance.getProformaIssueType()))
			create.setStcProcess(mapProformaIssueTypeToPmsRemittanceGroupCode(remittance.getProformaIssueType()));

		log.info("Sending PMS remittance update request to PMS system - RemittanceId: {}, PmsId: {}, URL: {}",
				remittanceId, remittance.getPmsId(), pmsProperties.getRemittance().getUrl());
		rabbitTemplate.convertAndSend(rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getHavaleh().getUpdateRoutingKey(),
				new PMSRemittanceDTO.RabbitListenerRequestDTO(
						pmsProperties.getRemittance().getUrl(),
						remittanceId, create,
						rabbitConfigPMSProperties.getQueues().getHavaleh().getUpdateResponseRoutingKey()
				));

		log.info("PMS remittance create request published for remittance id {} to exchange {} with Response Routing Key {}",
				remittance.getId(),
				rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getHavaleh().getResponseRoutingKey());



	}

	@Override
	public void pmsRemittanceValidationErrorList(List<String> errors, String customerEconomicCode, String customerNationalCode, String goodsName, String issueDate, BigDecimal amount) {
		try {
			Optional<PMSCustomerModel> pmsCustomerModel = pmsCustomerRepository.findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(customerEconomicCode, customerNationalCode);
			if (pmsCustomerModel.isEmpty()) {
				errors.add(MessageFormat.format(ERR_PMS_CUSTOMER_NOT_FOUND, customerEconomicCode, customerNationalCode));
			}
		} catch (Exception exception) {
			throw new InternalSaleCustomException.ValidationException(MSG_LOGISTICS_REGISTRATION_FAILED, List.of(exception.getMessage()));
		}
		if (goodsName == null) {
			errors.add(ERR_GOODS_NAME_NULL);
		}
		Long pmsGoodsId = goodsService.findPmsIdByGoodName(goodsName);
		if (pmsMappingRepository.findById(pmsGoodsId).isEmpty()) {
			errors.add(MessageFormat.format(ERR_PMS_GOODS_MAPPING_MISSING, goodsName, pmsGoodsId));
		}
		if (issueDate == null) {
			errors.add(ERR_ISSUE_DATE_NULL);
		}
		if (amount == null) {
			errors.add(ERR_AMOUNT_NULL);
		}
		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_LOGISTICS_REGISTRATION_FAILED, errors);
		}

	}

	private Integer mapProformaIssueTypeToPmsRemittanceGroupCode(ProformaIssueType proformaIssueType) {
		switch (proformaIssueType) {
			case CASH -> {
				return 1;
			}
			case FROM_CREDIT_FACILITIES -> {
				return 529;
			}
			case LETTER_OF_CREDIT_OPENING -> {
				return 481;
			}
			case GAM_BONDS -> {
				return 542;
			}
			case CASH_DEPOSIT_RECEIPT -> {
				return 1;
			}
			case EXTRA_BILL_OF_EXCHANGE -> {
				return 561;
			}
			default ->
					throw new InternalSaleCustomException.ResourceNotFoundException(ERR_PMS_GROUP_CODE_NOT_FOUND + proformaIssueType.getValue());

		}
	}

	private Long resolvePmsLoadId(RemittanceMasterModel remittanceMasterModel, LoadingPlaceModel loadingPlaceModel) {
		if (Objects.nonNull(loadingPlaceModel.getPmsLoadingId())) {
			return loadingPlaceModel.getPmsLoadingId();
		}
		Long pmsLoadId = PMS_LOAD_ID_BY_LOADING_PLACE.get(remittanceMasterModel.getLoadingPortId());
		if (Objects.isNull(pmsLoadId)) {
			throw new InternalSaleCustomException.ValidationException(
					MessageFormat.format(ERR_PMS_LOAD_ID_NOT_MAPPED, remittanceMasterModel.getLoadingPortId()));
		}
		return pmsLoadId;
	}

	private String resolvePrefactorId(RemittanceMasterModel remittance) {
		if (Objects.nonNull(remittance.getProformaDetailId())) {
			String pmsId = proformaDetailRepository.findById(remittance.getProformaDetailId())
					.map(ProformaDetailModel::getPmsId)
					.filter(id -> !id.isBlank())
					.orElse(null);
			if (Objects.nonNull(pmsId)) {
				return pmsId;
			}
		}
		return remittance.getProformaNo();
	}

	private String resolveLastLoadingDate() {
		return DateUtility.getJalaliDate(DateUtility.toLocalDate(new Date()).plusDays(PMS_LAST_LOADING_DATE_OFFSET_DAYS));
	}

	private String extractRemittanceName(RemittanceMasterModel remittanceMasterModel, IMETradeModel tradeModel) {
		String name = pmsProperties.getRemittance().getTitleBase();
		String weightInTon = String.valueOf(tradeModel.getUnitCount()).concat(" تن ");
		return name.concat(weightInTon).concat(remittanceMasterModel.getGoodName());
	}

	@RabbitListener(queues = "${rabbitmq.config.pms.queues.havaleh.response-queue}")
	void savePmsRemittanceRabbitListener(String message) throws IOException {

		log.info("Received PMS remittance create response from queue: {}", message);
		PMSRemittanceDTO.RabbitListenerResponseDTO req = objectMapper.readValue(message,
				PMSRemittanceDTO.RabbitListenerResponseDTO.class);
		log.info("Parsed PMS remittance create response - RemittanceId: {}, ResponseCode: {}, ResponseStatus: {}",
				req.getRequest() != null ? req.getRequest().getId() : null,
				req.getResponse() != null ? req.getResponse().getCode() : null,
				req.getResponse() != null ? req.getResponse().getStatus() : null);
		Optional<RemittanceMasterModel> remittance = remittanceMasterRepository.findById(req.getRequest().getId());
		if (remittance.isPresent()) {
			RemittanceMasterModel remittanceMasterModel = remittance.get();
			remittanceMasterModel.setPmsId(req.getResponse().getCode());
			remittanceMasterModel.setWorkflowApproveStatus(WorkflowApproveStatus.ACCEPTED);
			remittanceMasterModel.setProcessFinal(true);
			remittanceMasterModel.setRemittanceDate(new Date());
			remittanceMasterRepository.save(remittanceMasterModel);
			log.info("Remittance registered in PMS - RemittanceId: {}, PmsId: {}", remittanceMasterModel.getId(), remittanceMasterModel.getPmsId());

			CustomerModel customer = customerRepository.findById(remittanceMasterModel.getCustomerId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(
							MSG_CUSTOMER_NOT_FOUND));
//			byte[] pdfContent = fmsDocumentService.getOrCreateRemittancePdf(remittanceMasterModel.getId()).getContent();
//			byte[] pdfContent = exportDocService.exportRemittancePdf(remittanceMasterModel.getId());
//			Path filePath = notificationService.createTempFile(FILE_NAME_PREFIX_REMITTANCE, String.valueOf(remittanceMasterModel.getContractNo()), pdfContent);
//			EmailRequest emailRequest = prepareRemittanceEmailRequest(remittanceMasterModel, customer);
//			mailService.sendMail(emailRequest, filePath.toString());
		} else {
			log.error("Could not find remittance for PMS remittance ID: {}", message);
		}
	}

	@RabbitListener(queues = "${rabbitmq.config.pms.queues.havaleh.update-response-queue}")
	void updatePmsRemittanceRabbitListener(String message) throws IOException {

		log.info("Received PMS remittance update response from queue: {}", message);
		PMSRemittanceDTO.RabbitListenerResponseDTO req = objectMapper.readValue(message,
				PMSRemittanceDTO.RabbitListenerResponseDTO.class);
		log.info("Parsed PMS remittance update response - RemittanceId: {}, ResponseCode: {}, ResponseStatus: {}",
				req.getRequest() != null ? req.getRequest().getId() : null,
				req.getResponse() != null ? req.getResponse().getCode() : null,
				req.getResponse() != null ? req.getResponse().getStatus() : null);
		if (req.getRequest() == null || req.getRequest().getId() == null) {
			log.warn("Ignoring malformed PMS remittance update response without request id: {}", message);
			return;
		}
		Optional<RemittanceMasterModel> remittance = remittanceMasterRepository.findById(req.getRequest().getId());
		if (remittance.isPresent()) {
			RemittanceMasterModel remittanceMasterModel = remittance.get();
			if (req.getResponse() == null || req.getResponse().getCode() == null) {
				log.warn("PMS remittance update response had empty code for remittance id {}", req.getRequest().getId());
				return;
			}
			remittanceMasterModel.setPmsId(req.getResponse().getCode());
			remittanceMasterRepository.save(remittanceMasterModel);
			log.info("PMS remittance id updated from response for remittance id {}", remittanceMasterModel.getId());
		} else {
			log.error("Could not find remittance for update response PMS remittance id: {}", message);
		}
	}

//
//	private EmailRequest prepareRemittanceEmailRequest(RemittanceMasterModel masterModel, CustomerModel customer) {
//		EmailRequest emailRequest = new EmailRequest();
//		emailRequest.setSubject(MSG_EMAIL_REMITTANCE_SUBJECT + " : " + masterModel.getContractNo());
//		emailRequest.setBccRecipients(bccAddress);
//		emailRequest.setToRecipients(customer.getEmail());
//		emailRequest.setContent(generateRemittanceEmailContent(masterModel));
//		return emailRequest;
//	}

//	private String generateRemittanceEmailContent(RemittanceMasterModel masterModel) {
//		return MessageFormat.format(MSG_EMAIL_REMITTANCE_CONTENT,
//				masterModel.getCustomerName(),
//				masterModel.getContractNo(),
//				masterModel.getContractDate());
//	}

	private void validateLastSendToPms(RemittanceMasterModel remittance) {

		if (remittance.getWorkflowApproveStatus() != WorkflowApproveStatus.ACCEPTED ){
			throw new InternalSaleCustomException.ValidationException(MSG_SEND_PMS_PROCESS_INCOMPLETE_ERROR);
		}
		Date lastSendToPms = remittance.getLastSendToPms();
		if (Objects.nonNull(lastSendToPms)
				&& lastSendToPms.toInstant().isAfter(Instant.now().minus(Duration.ofHours(4)))) {
			throw new InternalSaleCustomException.ValidationException(MSG_SEND_PMS_REPEAT_ERROR);
		}
	}

	@Override
	public List<RemittanceMasterDto.Info> fixRemittanceWithoutPmsId() {
		ExportNotificationConfigDto.Info info = exportNotificationConfigService.getSalesSlipConfig();
		if (!info.getSendPms()) return null;
		List<RemittanceMasterModel> all = remittanceMasterRepository.findAllWithNullPms();
		String username = SecurityUtil.getUsername();
		for (RemittanceMasterModel model : all) {
			create(model);
		}
		return all.stream()
				.map(remittanceMasterMapper::toDTO)
				.toList();
	}


}
