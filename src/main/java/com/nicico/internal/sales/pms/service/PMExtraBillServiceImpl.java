package com.nicico.internal.sales.pms.service;

import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.bank.model.IssuingBankModel;
import com.nicico.internal.sales.bank.model.TradingBankModel;
import com.nicico.internal.sales.bank.repository.IssuingBankRepository;
import com.nicico.internal.sales.common.properties.PMSProperties;
import com.nicico.internal.sales.common.properties.RabbitConfigPMSProperties;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import com.nicico.internal.sales.extrabill.dto.ProformaBankBillDto;
import com.nicico.internal.sales.extrabill.dto.ProformaBankBillMapper;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.pms.dto.PMSLcDTO;
import com.nicico.internal.sales.pms.enums.PMSLcMarkEnum;
import com.nicico.internal.sales.pms.model.PMSBankLcModel;
import com.nicico.internal.sales.pms.repository.PMSBankLcRepository;
import com.nicico.internal.sales.pms.repository.PMSCustomerRepository;
import com.nicico.internal.sales.pms.repository.PmsLcRepository;
import com.nicico.internal.sales.proforma.enums.SettlementType;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@AllArgsConstructor
@Slf4j
public class PMExtraBillServiceImpl implements PMExtraBillService {
	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private static final String EXTRA_BILL_NOT_FOUND_BY_MASTER_ID_MESSAGE = "ال سی با شناسه پروفرما یافت نشد ";
	private static final String EXTRA_BILL_NOT_FOUND_BY_PMS_ID_MESSAGE = "ال سی با شناسه ال سی PMS یافت نشد ";
	private static final String CUSTOMER_NOT_FOUND_MESSAGE = "مشتری با شناسه ";
	private static final String CONTRACT_NOT_FOUND_MESSAGE = "شماره قرارداد وجود ندارد";
	private static final String INVALID_PROFORMA_GOOD_ITEM_MESSAGE = "کالای پروفرما نامعتبر است: ";
	private static final String INVALID_BANK_MODEL_MESSAGE = "مدل بانک نمی تواند null باشد";
	private static final String INVALID_TRADING_BANK_MESSAGE = "مدل بانک عامل نمی تواند null باشد";
	private static final String EXTRA_BILL_MODEL_NULL_MESSAGE = "مدل ال سی نمی تواند null باشد";
	private static final String EXTRA_BILL_ID_NULL_MESSAGE = "شناسه ال سی نمی تواند null باشد";
	private static final String EXTRA_BILL_NUMBER_EMPTY_MESSAGE = "شماره ال سی نمی تواند خالی باشد";
	private static final String PROFORMA_MASTER_ID_NULL_MESSAGE = "شناسه پروفرما نمی تواند null باشد";
	private static final String PROFORMA_DETAIL_ID_NULL_MESSAGE = "شناسه جزئیات پروفرما نمی تواند null باشد";
	private static final String PMS_ID_NULL_OR_EMPTY_MESSAGE = "شناسه PMS نمی تواند null یا خالی باشد";
	private static final String BASE_BANK_MODEL_NULL_MESSAGE = "مدل پایه بانک نمی تواند null باشد";
	private static final String BANK_TITLE_EMPTY_MESSAGE = "عنوان بانک نمی تواند خالی باشد";
	private static final String TRADING_BANK_BRANCH_CODE_EMPTY_MESSAGE = "کد شعبه ثابت بانک عامل نمی تواند خالی باشد";
	private static final String PROFORMA_DETAIL_NOT_FOUND_MESSAGE = "جزئیات پروفرما برای شناسه یافت نشد: ";
	private static final String NO_EXTRA_BILL_FOUND_IN_PMS_MESSAGE = "هیچ ال سی در PMS برای شناسه یافت نشد ";
	private static final String ISSUING_BANK_NOT_FOUND_MESSAGE = "شناسه بانک صادرکننده یافت نشد: بانک=";
	private static final String EXTRA_BILL_SEND_FAILURE_MESSAGE = "خطا در ارسال به PMS: ";
	private static final String JSON_PROCESSING_ERROR_MESSAGE = "خطا در پردازش JSON: ";
	private static final int EXTRA_BILL_TYPE_CODE = 523;
	private static final int EXTRA_BILL_STATE_CODE = 281;
	private static final BigDecimal ZERO = BigDecimal.ZERO;
	private static final String MSG_BANK_NOT_FOUND = "بانک یافت نشد";


	private static final int OPTIMISTIC_LOCK_RETRY_COUNT = 3;
	private final ExtraBillRepository extraBillRepository;

	private final GoodsService goodsService;
	private final PMSCustomerRepository pmsCustomerRepository;
	private final PMSBankLcRepository bankLcRepository;
	private final PmsLcRepository pmsLcRepository;
	private final IssuingBankRepository issuingBankRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final PMSProperties pmsProperties;
	private final RabbitTemplate rabbitTemplate;
	private final RabbitConfigPMSProperties rabbitConfigPMSProperties;
	private final ExportNotificationConfigRepository exportNotificationConfigRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaBankBillMapper extraBillIssueMapper;


	private static BigDecimal getAmount(ProformaGoodItemModel goodItem) {
		if (Objects.nonNull(goodItem.getNetQuantity()) && goodItem.getNetQuantity().longValue() > 0) {
			return goodItem.getNetQuantity();
		}
		if (goodItem.getProformaDetailModel().getSettlementType() != null && !goodItem.getProformaDetailModel().getSettlementType().equals(SettlementType.CASH.getValue()) &&
				Objects.nonNull(goodItem.getCreditQuantity()) && goodItem.getCreditQuantity().longValue() > 0) {
			return goodItem.getCreditQuantity();
		}
		return goodItem.getQuantity();
	}


	@Override
	public void createPMSExtraBill(Long proformaMasterId, String username, boolean resend) {


		List<ExtraBankBillModel> lcList = extraBillRepository.findByMasterId(proformaMasterId);
		if (lcList.isEmpty()) {
			return;
		}

		for (ExtraBankBillModel lc : lcList) {
			if (!resend && Objects.nonNull(lc.getPmsBillId())) {
				log.info("LC id {} already sent to PMS with pms lc id {}, skipping resend during bulk create for proforma master id {}",
						lc.getId(), lc.getPmsBillId(), proformaMasterId);
				continue;
			}
			try {
				sendExtraBankBillModelToPMS(lc, username);
			} catch (Exception e) {
				log.error("Error sending LC id {} to PMS: {}", lc.getId(), e.getMessage());

			}
		}
	}

	@Override
	public void createPMSExtraBill(Long lcID, boolean resend) {
		var ExtraBankBillModel = extraBillRepository.findById(lcID)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(CONFIG_NOT_FOUND_MESSAGE));
		if (!resend && Objects.nonNull(ExtraBankBillModel.getPmsBillId())) {
			return;
		}
		sendExtraBankBillModelToPMS(ExtraBankBillModel, SecurityUtil.getUsername());
	}


	@Override
	public void sendExtraBankBillModelToPMS(ExtraBankBillModel model, String username) {
		var exportConfig = exportNotificationConfigRepository.findByEntityType(EntityTypeEnum.LETTER_OF_CREDIT)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(CONFIG_NOT_FOUND_MESSAGE));
		log.info(exportConfig.toString());
		if (exportConfig.getSendPms() == false) return;


		PMSLcDTO.Create o = buildPmsExtraBillCreateDto(model, username);
		ProformaGoodItemModel proformaGoodItemModel = getPerformaGoodItemModel(model);
		log.info("User {} - {} asked for send lc to pms for lc id : {} and proforma good item id: {}",
				SecurityUtil.getUsername(),
				SecurityUtil.getFullName(),
				model.getId(),
				proformaGoodItemModel.getId()
		);
		rabbitTemplate.convertAndSend(rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getLc().getRoutingKey(),
				new PMSLcDTO.RabbitListenerRequestDTO(pmsProperties.getLc().getUrl(),
						model.getId(), o, rabbitConfigPMSProperties.getQueues().getLc().getResponseRoutingKey()
				)
		);
		log.info("User {} - {} sent lc to pms for lc id : {} and proforma good item id: {}",
				SecurityUtil.getUsername(),
				SecurityUtil.getFullName(),
				model.getId(),
				proformaGoodItemModel.getId()
		);
	}


	@Override
	public void updatePmsExtraBill(String pmsId, String username) {
		ExtraBankBillModel model = extraBillRepository.findFirstByPmsBillId(pmsId).orElseThrow(
				() -> new InternalSaleCustomException.ValidationException("LC of PMS LC ID not found " + pmsId)
		);
		var pmsExtraBankBillModel = pmsLcRepository.findById(model.getPmsBillId()).orElseThrow(() -> new InternalSaleCustomException.ValidationException(
				String.format("no lc found in pms for pmsId %s", model.getPmsBillId())
		));
		log.info("updatePmsLc pmslc before update was {}", pmsExtraBankBillModel);
		ProformaGoodItemModel proformaGoodItemModel = getPerformaGoodItemModel(model);

		PMSLcDTO.Update o = PMSLcDTO.Update
				.lBuilder()
				.id(model.getPmsBillId())
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.username(resolveUsername(username))
				.customerId(extractCustomerId(proformaGoodItemModel))
				.bankLCId(extractIssuingPMSBankLcId(this.getIssuerBank(model.getIssuerBankId())))
				.prefactorId(getProformaDetail(model.getProformaDetailId()).getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(proformaGoodItemModel.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(model.getIssueDate()))
				.expiryDate(DateUtility.getJalaliDate(model.getDueDate()))
				.amount(getAmount(proformaGoodItemModel))
				.price(getProformaMaster(model.getProformaMasterId()).getTotalFinalAmount())
				.lcNumber(model.getSepamCode())
				.type(523)
				.state(281)
				.mark(PMSLcMarkEnum.oragh)
				.bankLCMoamelehId(model.getAgentBankName())
				.lBuild();
		rabbitTemplate.convertAndSend(rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getLc().getUpdateRoutingKey(),
				new PMSLcDTO.RabbitListenerRequestDTO(pmsProperties.getLc().getUrl(),
						model.getId(), o, rabbitConfigPMSProperties.getQueues().getLc().getUpdateResponseRoutingKey()
				)
		);
		log.info("User {} - {} asked for update lc in pms for pms lc id: {} lc id: {}",
				SecurityUtil.getUsername(),
				SecurityUtil.getFullName(),
				model.getPmsBillId(),
				model.getId()
		);
	}


	@Override
	public void savePmsId(Long lcId, String pmsLcId) {
		for (int attempt = 1; ; attempt++) {
			try {
				Optional<ExtraBankBillModel> detail = extraBillRepository.findById(lcId);
				if (detail.isEmpty()) {
					log.error("Could not find LC detail for id {}", lcId);
					return;
				}
				ExtraBankBillModel lc = detail.get();
				if (Objects.equals(lc.getPmsBillId(), pmsLcId)) {
					log.info("PMS LC id {} already saved for LC id {}, skipping", pmsLcId, lcId);
					return;
				}
				lc.setPmsBillId(pmsLcId);
				extraBillRepository.saveAndFlush(lc);
				log.info("PMS LC id {} saved for LC id {}", pmsLcId, lcId);
				return;
			} catch (ObjectOptimisticLockingFailureException e) {
				if (attempt >= OPTIMISTIC_LOCK_RETRY_COUNT) {
					log.error("Failed to save PMS LC id {} for LC id {} after {} attempts due to concurrent modification", pmsLcId, lcId, attempt, e);
					throw e;
				}
				log.warn("Optimistic lock conflict while saving PMS LC id {} for LC id {}, retrying (attempt {}/{})", pmsLcId, lcId, attempt, OPTIMISTIC_LOCK_RETRY_COUNT, e);
			}
		}
	}


	@Override
	public List<ProformaBankBillDto.Info> findExtraBillWithoutPmsId() {
		List<ExtraBankBillModel> ExtraBankBillModels = extraBillRepository.findRemittanceLcWithoutPmsId();
		String username = SecurityUtil.getUsername();
		for (ExtraBankBillModel lc : ExtraBankBillModels) {
			Long proformaMasterId = lc.getProformaMasterId();
			createPMSExtraBill(proformaMasterId, username, false);
		}
		return ExtraBankBillModels.stream()
				.map(extraBillIssueMapper::toDTO)
				.toList();
	}

	private PMSLcDTO.Create buildPmsExtraBillCreateDto(ExtraBankBillModel model, String username) {
		ProformaGoodItemModel proformaGoodItemModel = getPerformaGoodItemModel(model);
		ProformaMasterModel masterModel = getProformaMaster(model.getProformaMasterId());
		return PMSLcDTO.Create
				.lBuilder()
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.customerId(extractCustomerId(proformaGoodItemModel))
				.bankLCId(extractIssuingPMSBankLcId(getIssuerBank(model.getIssuerBankId())))
				.username(resolveUsername(username))
				.prefactorId(proformaDetailRepository.findById(model.getProformaDetailId()).get().getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(proformaGoodItemModel.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(model.getIssueDate()))
				.expiryDate(DateUtility.getJalaliDate(model.getDueDate()))
				.amount(getAmount(proformaGoodItemModel))
				.price(masterModel.getTotalFinalAmount())
				.lcNumber(model.getSepamCode())
				.type(523)
				.state(281)
				.mark(PMSLcMarkEnum.oragh)
				.bankLCMoamelehId(model.getAgentBankName()).lBuild();
	}


	private String resolveUsername(String username) {
		return username == null ? pmsProperties.getLc().getDefaultPmsUser() : username;
	}

	private String extractCustomerId(ProformaGoodItemModel goodItem) {


		if (goodItem.getProformaDetailModel() != null && goodItem.getProformaDetailModel().getProformaMasterModel() != null) {
			String nationalCode = goodItem.getProformaDetailModel().getProformaMasterModel().getNationalCode();
			String economicCode = goodItem.getProformaDetailModel().getProformaMasterModel().getEconomicCode();
			return pmsCustomerRepository.findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(economicCode, nationalCode)
					.orElseThrow(() -> new InternalSaleCustomException.ValidationException("مشتری با شناسه " + goodItem.getProformaDetailModel()
							.getProformaMasterModel().getNationalCode() + " وجود ندارد")).getId();
		}
		throw new InternalSaleCustomException.ValidationException("شماره قرارداد وجود ندارد");
	}


	private String extractIssuingPMSBankLcId(IssuingBankModel issuingBankModel) {

		PMSBankLcModel lcBank = bankLcRepository
				.findFirstByBankAndFixedBranchCode(
						issuingBankModel.getBaseBankModel().getBankTitle(),
						issuingBankModel.getFixedBranchCode()).orElseThrow(() -> new InternalSaleCustomException.ValidationException
						(String.format("No issue Bank found in PMS for %s %s %s", issuingBankModel.getId(),
								issuingBankModel.getBaseBankModel().getBankTitle(),
								issuingBankModel.getBranchCode())));
		return lcBank.getId();
	}

	private String extractTradingPMSBankLcId(TradingBankModel tradingBankModel) {


		log.error(tradingBankModel.toString());

		String tradingBankTitle = Optional.ofNullable(tradingBankModel.getBankTitle())
				.orElse("")
				.toLowerCase();

		Optional<IssuingBankModel> issuingBankModel = issuingBankRepository.findAll()
				.stream()
				.filter(ib -> tradingBankModel.getFixedBranchCode().equals(ib.getFixedBranchCode()))
				.filter(ib -> {
					var bank = ib.getBaseBankModel();
					if (bank == null || bank.getBankTitle() == null) {
						return false;
					}

					String issuingBankTitle = bank.getBankTitle().toLowerCase();

					// LIKE behavior
					return issuingBankTitle.contains(tradingBankTitle)
							|| tradingBankTitle.contains(issuingBankTitle);
				})
				.findFirst();

		log.error(issuingBankModel.toString());

		IssuingBankModel bank = issuingBankModel.orElseThrow(() ->
				new InternalSaleCustomException.ValidationException(
						String.format(
								"Failed to find issuing bank. Bank='%s', Branch='%s'",
								tradingBankModel.getBankTitle(),
								tradingBankModel.getFixedBranchCode()
						)
				));

		return extractIssuingPMSBankLcId(bank);
	}


	private IssuingBankModel getIssuerBank(long issuerBankId) {
		return issuingBankRepository.findById(issuerBankId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_BANK_NOT_FOUND));
	}

	private ProformaDetailModel getProformaDetail(long id) {
		return proformaDetailRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_BANK_NOT_FOUND));
	}

	private ProformaMasterModel getProformaMaster(long id) {
		return proformaMasterRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_BANK_NOT_FOUND));
	}

	private ProformaGoodItemModel getPerformaGoodItemModel(ExtraBankBillModel model) {
		return proformaGoodItemRepository.findLatestActiveItemWithProformaMasterId(model.getProformaMasterId());
	}

}
