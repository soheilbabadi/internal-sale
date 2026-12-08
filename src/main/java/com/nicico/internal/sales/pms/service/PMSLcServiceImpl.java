package com.nicico.internal.sales.pms.service;

import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.bank.model.IssuingBankModel;
import com.nicico.internal.sales.bank.model.TradingBankModel;
import com.nicico.internal.sales.bank.repository.IssuingBankRepository;
import com.nicico.internal.sales.common.properties.PMSProperties;
import com.nicico.internal.sales.common.properties.RabbitConfigPMSProperties;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.dto.ExportNotificationConfigDto;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import com.nicico.internal.sales.export.service.ExportNotificationConfigService;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.lc.dto.LcDto;
import com.nicico.internal.sales.lc.dto.LcMapper;
import com.nicico.internal.sales.lc.model.LcModel;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.pms.dto.PMSLcDTO;
import com.nicico.internal.sales.pms.enums.PMSLcMarkEnum;
import com.nicico.internal.sales.pms.model.PMSBankLcModel;
import com.nicico.internal.sales.pms.model.PmsLcModel;
import com.nicico.internal.sales.pms.repository.PMSBankLcRepository;
import com.nicico.internal.sales.pms.repository.PMSCustomerRepository;
import com.nicico.internal.sales.pms.repository.PmsLcRepository;
import com.nicico.internal.sales.proforma.enums.SettlementType;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@AllArgsConstructor
@Slf4j
public class PMSLcServiceImpl implements PMSLcService {
	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private static final String MSG_CONTRACT_NO_MISSING = "شماره قرارداد وجود ندارد";
	private static final String MSG_CUSTOMER_NOT_FOUND_BY_ID = "مشتری با شناسه %s وجود ندارد";
	private static final int OPTIMISTIC_LOCK_RETRY_COUNT = 3;
	private final LcRepository lcRepository;
	private final LcMapper lcMapper;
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
	private final ExportNotificationConfigService exportNotificationConfigService;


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
	public void createPMSLc(Long proformaMasterId, String username, boolean resend) {


		List<LcModel> lcList = lcRepository.findByMasterId(proformaMasterId);
		if (lcList.isEmpty()) {
			return;
		}

		for (LcModel lc : lcList) {
			if (!resend && Objects.nonNull(lc.getPmsLcId())) {
				log.info("LC id {} already sent to PMS with pms lc id {}, skipping resend during bulk create for proforma master id {}",
						lc.getId(), lc.getPmsLcId(), proformaMasterId);
				continue;
			}
			try {
				sendLcModelToPMS(lc, username);
			} catch (Exception e) {
				log.error("Error sending LC id {} to PMS: {}", lc.getId(), e.getMessage());

			}
		}
	}

	@Override
	public void createPMSLc(Long lcID, boolean resend) throws IOException {
		var lcModel = lcRepository.findById(lcID)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(CONFIG_NOT_FOUND_MESSAGE));
		if (!resend && Objects.nonNull(lcModel.getPmsLcId())) {
			log.info("LC id {} already sent to PMS with pms lc id {}, skipping resend during single LC send for lc id {}", lcModel.getId(), lcModel.getPmsLcId(), lcID);
			return;
		}
		sendLcModelToPMS(lcModel, SecurityUtil.getUsername());

	}

	@Override
	public void sendLcModelToPMS(LcModel model, String username) {
		var exportConfig = exportNotificationConfigRepository.findByEntityType(EntityTypeEnum.LETTER_OF_CREDIT)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(CONFIG_NOT_FOUND_MESSAGE));
		if (exportConfig.getSendPms() == false) return;


		PMSLcDTO.Create o = buildPmsLcCreateDto(model, username);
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
//        PMSLcDTO.Info info = httpClient.post(pmsProperties.getLc().getUrl(), o, PMSLcDTO.Info.class);
//        model.setPmsLcId(info.getId());
//        repository.save(model);
		log.info("User {} - {} sent lc to pms for lc id : {} and proforma good item id: {}",
				SecurityUtil.getUsername(),
				SecurityUtil.getFullName(),
				model.getId(),
				proformaGoodItemModel.getId()
		);


	}

	@Override
	public void updatePmsLc(String pmsId, String username) {
		LcModel model = lcRepository.findFirstByPmsLcId(pmsId).orElseThrow(
				() -> new InternalSaleCustomException.ValidationException("LC of PMS LC ID not found " + pmsId)
		);
		PmsLcModel pmsLcModel = pmsLcRepository.findById(model.getPmsLcId()).orElseThrow(() -> new InternalSaleCustomException.ValidationException(
				String.format("no lc found in pms for pmsId %s", model.getPmsLcId())
		));
		log.info("updatePmsLc pmslc before update was {}", pmsLcModel);
		ProformaGoodItemModel proformaGoodItemModel = getPerformaGoodItemModel(model);

		PMSLcDTO.Update o = PMSLcDTO.Update
				.lBuilder()
				.id(model.getPmsLcId())
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.username(resolveUsername(username))
				.customerId(extractCustomerId(proformaGoodItemModel))
				.bankLCId(extractIssuingPMSBankLcId(model.getIssuingBankModel()))
				.prefactorId(proformaDetailRepository.findById(model.getProformaDetailId()).get().getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(proformaGoodItemModel.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(model.getLcDate()))
				.expiryDate(DateUtility.getJalaliDate(model.getLcExpiryDate()))
				.amount(getAmount(proformaGoodItemModel))
				.price(model.getTotalFinalAmount())
				.lcNumber(model.getLcNo())
				.type(523)
				.state(281)
				.mark(PMSLcMarkEnum.LC)
				.bankLCMoamelehId(extractTradingPMSBankLcId(model.getTradingBankModel()))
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
				model.getPmsLcId(),
				model.getId()
		);
	}

	@Override
	public void savePmsId(Long lcId, String pmsLcId) {
		for (int attempt = 1; ; attempt++) {
			try {
				Optional<LcModel> detail = lcRepository.findById(lcId);
				if (detail.isEmpty()) {
					log.error("Could not find LC detail for id {}", lcId);
					return;
				}
				LcModel lc = detail.get();
				if (Objects.equals(lc.getPmsLcId(), pmsLcId)) {
					log.info("PMS LC id {} already saved for LC id {}, skipping", pmsLcId, lcId);
					return;
				}
				lc.setPmsLcId(pmsLcId);
				lcRepository.saveAndFlush(lc);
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
	public List<LcDto.Info> fixLcWithoutPmsId() {

		ExportNotificationConfigDto.Info info = exportNotificationConfigService.getLetterOfCreditConfig();
		if (!info.getSendPms()) return null;

		List<LcModel> lcModels = lcRepository.findAllWithNullPms();
		String username = SecurityUtil.getUsername();
		for (LcModel lc : lcModels) {
			Long proformaMasterId = lc.getProformaMasterId();
			createPMSLc(proformaMasterId, username, false);
		}
		return lcModels.stream()
				.map(lcMapper::toDTO)
				.toList();
	}

	private PMSLcDTO.Create buildPmsLcCreateDto(LcModel model, String username) {
		ProformaGoodItemModel proformaGoodItemModel = getPerformaGoodItemModel(model);
		return PMSLcDTO.Create
				.lBuilder()
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.customerId(extractCustomerId(proformaGoodItemModel))
				.bankLCId(extractIssuingPMSBankLcId(model.getIssuingBankModel()))
				.username(resolveUsername(username))
				.prefactorId(proformaDetailRepository.findById(model.getProformaDetailId()).get().getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(proformaGoodItemModel.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(model.getLcDate()))
				.expiryDate(DateUtility.getJalaliDate(model.getLcExpiryDate()))
				.amount(getAmount(proformaGoodItemModel))
				.price(model.getTotalFinalAmount())
				.lcNumber(model.getLcNo())
				.type(523)
				.state(281)
				.mark(PMSLcMarkEnum.LC)
				.bankLCMoamelehId(extractTradingPMSBankLcId(model.getTradingBankModel())).lBuild();
	}

	private ProformaGoodItemModel getPerformaGoodItemModel(LcModel model) {
		return proformaGoodItemRepository.findLatestActiveItemWithProformaMasterId(model.getProformaMasterId());
	}

	private String resolveUsername(String username) {
		return username == null ? pmsProperties.getLc().getDefaultPmsUser() : username;
	}

	private String extractCustomerId(ProformaGoodItemModel goodItem) {


		if (goodItem.getProformaDetailModel() != null && goodItem.getProformaDetailModel().getProformaMasterModel() != null) {
			String nationalCode = goodItem.getProformaDetailModel().getProformaMasterModel().getNationalCode();
			String economicCode = goodItem.getProformaDetailModel().getProformaMasterModel().getEconomicCode();
			return pmsCustomerRepository.findFirstByEconomicCodeContainingOrRegisterNumberContainingOrderByIdDesc(economicCode, nationalCode)
					.orElseThrow(() -> new InternalSaleCustomException.ValidationException(String.format(MSG_CUSTOMER_NOT_FOUND_BY_ID,
							goodItem.getProformaDetailModel().getProformaMasterModel().getNationalCode()))).getId();
		}
		throw new InternalSaleCustomException.ValidationException(MSG_CONTRACT_NO_MISSING);
	}

//	private static String normalizePersian(String text) {
//		return text == null ? null
//				: text.replace('ي', 'ی')
//				.replace('ك', 'ک')
//				.trim();
//	}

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
}
