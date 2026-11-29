package com.nicico.internal.sales.pms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.bank.model.IssuingBankModel;
import com.nicico.internal.sales.bank.repository.IssuingBankRepository;
import com.nicico.internal.sales.common.properties.PMSProperties;
import com.nicico.internal.sales.common.properties.RabbitConfigPMSProperties;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import com.nicico.internal.sales.export.service.ExportNotificationConfigService;
import com.nicico.internal.sales.extrabill.dto.ProformaBankBillDto;
import com.nicico.internal.sales.extrabill.dto.ProformaBankBillMapper;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.pms.dto.PMSLcDTO;
import com.nicico.internal.sales.pms.enums.PMSLcMarkEnum;
import com.nicico.internal.sales.pms.model.PMSCustomerModel;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class PMExtraBillServiceImpl implements PMExtraBillService {

	private static final int LC_TYPE_CODE = 523;
	private static final int LC_STATE_CODE = 281;

	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private static final String LC_NOT_FOUND_MESSAGE = "ال سی با شناسه یافت نشد ";
	private static final String LC_NOT_FOUND_BY_PMS_ID_MESSAGE = "ال سی با شناسه ال سی PMS یافت نشد ";
	private static final String LC_NOT_FOUND_IN_PMS_MESSAGE = "هیچ ال سی در PMS برای شناسه یافت نشد ";
	private static final String MASTER_NOT_FOUND_MESSAGE = "پروفرما با شناسه یافت نشد ";
	private static final String DETAIL_NOT_FOUND_MESSAGE = "جزئیات پروفرما برای شناسه یافت نشد: ";
	private static final String ISSUING_BANK_NOT_FOUND_MESSAGE = "شناسه بانک صادرکننده یافت نشد: بانک=";
	private static final String GOOD_ITEM_INVALID_MESSAGE = "کالای پروفرما نامعتبر است: ";
	private static final String CUSTOMER_NOT_FOUND_MESSAGE = "مشتری با شناسه ملی/اقتصادی یافت نشد: ";
	private static final String CUSTOMER_AMBIGUOUS_MESSAGE = "چند مشتری با این مشخصات در PMS یافت شد: ";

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
	private final ObjectMapper objectMapper;
	private final ExportNotificationConfigRepository exportNotificationConfigRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaBankBillMapper extraBillIssueMapper;
	private final ExportNotificationConfigService exportNotificationConfigService;


	@Override
	public String createPMSExtraBill(Long proformaMasterId, String username, boolean resend) {
		String result = null;
		for (ExtraBankBillModel lc : extraBillRepository.findByMasterId(proformaMasterId)) {
			try {
				String pmsId = sendOrUpdate(lc, username, resend);
				if (pmsId != null) {
					result = pmsId;
				}
			} catch (Exception e) {
				log.error("Error sending LC id {} (proforma master id {}) to PMS", lc.getId(), proformaMasterId, e);
			}
		}
		return result;
	}

	@Override
	public void createPMSExtraBill(Long lcId, boolean resend) {
		ExtraBankBillModel lc = extraBillRepository.findById(lcId)
				.orElseThrow(() -> invalid(LC_NOT_FOUND_MESSAGE + lcId));
		sendOrUpdate(lc, SecurityUtil.getUsername(), resend);
	}

	@Override
	public String sendExtraBankBillModelToPMS(ExtraBankBillModel lc, String username) {
		if (!isPmsSendEnabled()) {
			return null;
		}

		var request = new PMSLcDTO.RabbitListenerRequestDTO(
				pmsProperties.getLc().getUrl(),
				lc.getId(),
				buildCreateDto(lc, username),
				rabbitConfigPMSProperties.getQueues().getLc().getResponseRoutingKey());

		PMSLcDTO.Info info = callPms(rabbitConfigPMSProperties.getQueues().getLc().getRoutingKey(), request, lc.getId());
		if (info == null) {
			return null;
		}

		log.info("User {} sent lc id {} to pms, pms lc id {}", username, lc.getId(), info.getId());
		savePmsId(lc.getId(), info.getId());
		return info.getId();
	}

	@Override
	public void updatePmsExtraBill(String pmsId, String username) {
		ExtraBankBillModel lc = extraBillRepository.findFirstByPmsBillId(pmsId)
				.orElseThrow(() -> invalid(LC_NOT_FOUND_BY_PMS_ID_MESSAGE + pmsId));
		if (!pmsLcRepository.existsById(pmsId)) {
			throw invalid(LC_NOT_FOUND_IN_PMS_MESSAGE + pmsId);
		}

		var request = new PMSLcDTO.RabbitListenerRequestDTO(
				pmsProperties.getLc().getUrl(),
				lc.getId(),
				buildUpdateDto(lc, username),
				rabbitConfigPMSProperties.getQueues().getLc().getUpdateResponseRoutingKey());

		PMSLcDTO.Info info = callPms(rabbitConfigPMSProperties.getQueues().getLc().getUpdateRoutingKey(), request, lc.getId());
		if (info != null) {
			log.info("User {} updated lc id {} in pms, pms lc id {}", username, lc.getId(), info.getId());
		}
	}

	@Override
	public List<ProformaBankBillDto.Info> fixExtraBillWithoutPmsId() {
		var config = exportNotificationConfigService.getLetterOfCreditConfig();
		if (!Boolean.TRUE.equals(config.getSendPms())) {
			return List.of();
		}

		List<ExtraBankBillModel> missing = extraBillRepository.findAllWithNullPms();
		String username = SecurityUtil.getUsername();

		// one bulk send per proforma master, not one per LC
		missing.stream()
				.map(ExtraBankBillModel::getProformaMasterId)
				.filter(Objects::nonNull)
				.distinct()
				.forEach(masterId -> createPMSExtraBill(masterId, username, false));

		// reload so the DTOs show the PMS ids that were just saved
		List<Long> ids = missing.stream().map(ExtraBankBillModel::getId).toList();
		return extraBillRepository.findAllById(ids).stream()
				.map(extraBillIssueMapper::toDTO)
				.toList();
	}

	// ------------------------------------------------------------------
	// Send / update helpers
	// ------------------------------------------------------------------

	private String sendOrUpdate(ExtraBankBillModel lc, String username, boolean resend) {
		if (lc.getPmsBillId() == null) {
			return sendExtraBankBillModelToPMS(lc, username);
		}
		if (resend) {
			updatePmsExtraBill(lc.getPmsBillId(), username);
			return lc.getPmsBillId();
		}
		log.info("LC id {} already sent to PMS with pms lc id {}, skipping", lc.getId(), lc.getPmsBillId());
		return null;
	}

	private boolean isPmsSendEnabled() {
		return Boolean.TRUE.equals(exportNotificationConfigRepository.findByEntityType(EntityTypeEnum.LETTER_OF_CREDIT)
				.orElseThrow(() -> invalid(CONFIG_NOT_FOUND_MESSAGE))
				.getSendPms());
	}

	/**
	 * Sends the request to PMS and waits for the reply. Returns null if PMS did not answer with an id.
	 * The request is never logged: it carries the PMS credentials.
	 */
	private PMSLcDTO.Info callPms(String routingKey, PMSLcDTO.RabbitListenerRequestDTO request, Long lcId) {
		Object raw = rabbitTemplate.convertSendAndReceive(rabbitConfigPMSProperties.getExchange(), routingKey, request);
		if (raw == null) {
			log.error("PMS did not reply for lc id {}", lcId);
			return null;
		}
		PMSLcDTO.Info info = parseInfo(raw);
		if (info == null || info.getId() == null) {
			log.error("PMS reply for lc id {} had no pms id", lcId);
			return null;
		}
		return info;
	}

	private PMSLcDTO.Info parseInfo(Object raw) {
		try {
			JsonNode node = raw instanceof String s ? objectMapper.readTree(s) : objectMapper.valueToTree(raw);
			if (node.hasNonNull("response")) {
				return objectMapper.treeToValue(node.get("response"), PMSLcDTO.Info.class);
			}
			return objectMapper.treeToValue(node, PMSLcDTO.Info.class);
		} catch (JsonProcessingException e) {
			log.error("Could not parse PMS reply", e);
			return null;
		}
	}

	/**
	 * One atomic UPDATE instead of read-modify-write with an optimistic-lock retry loop.
	 */
	private void savePmsId(Long lcId, String pmsId) {
		if (extraBillRepository.updatePmsBillId(lcId, pmsId) == 0) {
			log.warn("PMS id {} not saved: LC id {} does not exist or already has a PMS id", pmsId, lcId);
		}
	}

	// ------------------------------------------------------------------
	// DTO building
	// ------------------------------------------------------------------

	private PMSLcDTO.Create buildCreateDto(ExtraBankBillModel lc, String username) {
		ProformaGoodItemModel item = getGoodItem(lc);
		return PMSLcDTO.Create
				.lBuilder()
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.username(resolveUsername(username))
				.customerId(findPmsCustomerId(getMaster(lc)))
				.bankLCId(findPmsBankId(getIssuerBank(lc)))
				.prefactorId(getDetail(lc).getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(item.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(lc.getIssueDate()))
				.expiryDate(DateUtility.getJalaliDate(lc.getDueDate()))
				.amount(getAmount(item))
				.price(getMaster(lc).getTotalFinalAmount())
				.lcNumber(lc.getSepamCode())
				.type(LC_TYPE_CODE)
				.state(LC_STATE_CODE)
				.mark(PMSLcMarkEnum.oragh)
				.bankLCMoamelehId(lc.getAgentBankName())
				.lBuild();
	}

	private PMSLcDTO.Update buildUpdateDto(ExtraBankBillModel lc, String username) {
		ProformaGoodItemModel item = getGoodItem(lc);
		return PMSLcDTO.Update
				.lBuilder()
				.id(lc.getPmsBillId())
				.user(pmsProperties.getPreFactor().getUser())
				.pass(pmsProperties.getPreFactor().getPass())
				.username(resolveUsername(username))
				.customerId(findPmsCustomerId(getMaster(lc)))
				.bankLCId(findPmsBankId(getIssuerBank(lc)))
				.prefactorId(getDetail(lc).getPmsId())
				.goodsId(goodsService.findPmsIdByGoodName(item.getGoodName()))
				.issueDate(DateUtility.getJalaliDate(lc.getIssueDate()))
				.expiryDate(DateUtility.getJalaliDate(lc.getDueDate()))
				.amount(getAmount(item))
				.price(getMaster(lc).getTotalFinalAmount())
				.lcNumber(lc.getSepamCode())
				.type(LC_TYPE_CODE)
				.state(LC_STATE_CODE)
				.mark(PMSLcMarkEnum.oragh)
				.bankLCMoamelehId(lc.getAgentBankName())
				.lBuild();
	}

	private String resolveUsername(String username) {
		return username == null ? pmsProperties.getLc().getDefaultPmsUser() : username;
	}

	private BigDecimal getAmount(ProformaGoodItemModel item) {
		if (isPositive(item.getNetQuantity())) {
			return item.getNetQuantity();
		}
		ProformaDetailModel detail = item.getProformaDetailModel();
		if (detail != null
				&& detail.getSettlementType() != null
				&& !detail.getSettlementType().equals(SettlementType.CASH.getValue())
				&& isPositive(item.getCreditQuantity())) {
			return item.getCreditQuantity();
		}
		if (item.getQuantity() == null) {
			throw invalid(GOOD_ITEM_INVALID_MESSAGE + item.getId());
		}
		return item.getQuantity();
	}

	private static boolean isPositive(BigDecimal value) {
		return value != null && value.signum() > 0;
	}

	// ------------------------------------------------------------------
	// PMS lookups
	// ------------------------------------------------------------------

	/**
	 * Exact match only (no LIKE); blank codes are ignored; more than one match is an error.
	 * NOTE: the national code is compared with PMS register number, as in the original code.
	 * Verify that this mapping is really intended.
	 */
	private String findPmsCustomerId(ProformaMasterModel master) {
		String economicCode = master.getEconomicCode();
		String nationalCode = master.getNationalCode();

		List<PMSCustomerModel> found = List.of();
		if (hasText(economicCode)) {
			found = pmsCustomerRepository.findByEconomicCode(economicCode.trim());
		}
		if (found.isEmpty() && hasText(nationalCode)) {
			found = pmsCustomerRepository.findByRegisterNumber(nationalCode.trim());
		}
		if (found.isEmpty()) {
			throw invalid(CUSTOMER_NOT_FOUND_MESSAGE + economicCode + " / " + nationalCode);
		}
		if (found.size() > 1) {
			throw invalid(CUSTOMER_AMBIGUOUS_MESSAGE + economicCode + " / " + nationalCode);
		}
		return found.get(0).getId();
	}

	private String findPmsBankId(IssuingBankModel bank) {
		String title = bank.getBaseBankModel().getBankTitle();
		return bankLcRepository.findFirstByBankAndFixedBranchCode(title, bank.getFixedBranchCode())
				.orElseThrow(() -> invalid(String.format("No issue Bank found in PMS for %s %s %s",
						bank.getId(), title, bank.getBranchCode())))
				.getId();
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private IssuingBankModel getIssuerBank(ExtraBankBillModel lc) {
		return issuingBankRepository.findById(lc.getIssuerBankId())
				.orElseThrow(() -> invalid(ISSUING_BANK_NOT_FOUND_MESSAGE + lc.getIssuerBankId()));
	}

	private ProformaDetailModel getDetail(ExtraBankBillModel lc) {
		return proformaDetailRepository.findById(lc.getProformaDetailId())
				.orElseThrow(() -> invalid(DETAIL_NOT_FOUND_MESSAGE + lc.getProformaDetailId()));
	}

	private ProformaMasterModel getMaster(ExtraBankBillModel lc) {
		return proformaMasterRepository.findById(lc.getProformaMasterId())
				.orElseThrow(() -> invalid(MASTER_NOT_FOUND_MESSAGE + lc.getProformaMasterId()));
	}

	private ProformaGoodItemModel getGoodItem(ExtraBankBillModel lc) {
		ProformaGoodItemModel item = proformaGoodItemRepository
				.findLatestActiveItemWithProformaMasterId(lc.getProformaMasterId());
		if (item == null) {
			throw invalid(GOOD_ITEM_INVALID_MESSAGE + lc.getProformaMasterId());
		}
		return item;
	}

	private static InternalSaleCustomException.ValidationException invalid(String message) {
		return new InternalSaleCustomException.ValidationException(message);
	}
}