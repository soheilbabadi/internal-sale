package com.nicico.internal.sales.ime.offering.service;

import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.ime.offering.dto.ImeOfferingLetterDto;
import com.nicico.internal.sales.ime.offering.dto.ImeOfferingLetterMapper;
import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterItemModel;
import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterMasterModel;
import com.nicico.internal.sales.ime.offering.repository.ImeOfferingLetterItemRepository;
import com.nicico.internal.sales.ime.offering.repository.ImeOfferingLetterMasterRepository;
import com.nicico.internal.sales.pricing.dto.PricingCommodityDto;
import com.nicico.internal.sales.pricing.dto.PricingFormulaDto;
import com.nicico.internal.sales.pricing.model.PricingCurrencyModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisItemModel;
import com.nicico.internal.sales.pricing.repository.PricingCurrencyRepository;
import com.nicico.internal.sales.pricing.repository.QCAnalysisItemRepository;
import com.nicico.internal.sales.pricing.service.PricingCommodityService;
import com.nicico.internal.sales.pricing.service.PricingContext;
import com.nicico.internal.sales.pricing.service.PricingFormulaService;
import com.nicico.internal.sales.pricing.service.SpelPricingEngine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImeOfferingLetterService {

	private static final String MSG_MASTER_NOT_FOUND = "مستر نامه عرضه یافت نشد";
	private static final String MSG_EDIT_NOT_ALLOWED = "ویرایش غیرمجاز";
	private static final String ERR_OFFERING_FINALIZED = "نامه عرضه ثبت نهایی شده و امکان افزودن یا ویرایش ردیف ندارد";
	private static final String MSG_FINALIZE_ERROR = "خطای ثبت نهایی";
	private static final String ERR_OFFERING_NO_ITEMS = "نامه عرضه فاقد هرگونه ردیف جهت ثبت نهایی است";

	private final ImeOfferingLetterMasterRepository masterRepository;
	private final ImeOfferingLetterItemRepository itemRepository;
	private final QCAnalysisItemRepository qcAnalysisItemRepository;
	private final ImeOfferingLetterMapper mapper;
	private final PricingFormulaService pricingFormulaService;
	private final SpelPricingEngine spelPricingEngine;
	private final PricingCurrencyRepository pricingCurrencyRepository;
	private final PricingCommodityService pricingCommodityService;

	@Transactional
	public ImeOfferingLetterDto.MasterInfo createMaster(ImeOfferingLetterDto.MasterSaveRequest request) {
		ImeOfferingLetterMasterModel model = mapper.toMasterModel(request);
		model.setStatus("DRAFT");
		model = masterRepository.save(model);
		return mapper.toMasterInfo(model);
	}

	@Transactional(readOnly = true)
	public SearchDTO.SearchRs<ImeOfferingLetterDto.MasterInfo> searchMasters(SearchDTO.SearchRq request) {
		return SearchUtil.search(masterRepository, request, mapper::toMasterInfo);
	}

	@Transactional(readOnly = true)
	public ImeOfferingLetterDto.MasterInfo getMaster(Long masterId) {
		ImeOfferingLetterMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_MASTER_NOT_FOUND));
		return mapper.toMasterInfo(master);
	}

	@Transactional
	public ImeOfferingLetterDto.ItemInfo addItem(Long masterId, ImeOfferingLetterDto.ItemSaveRequest request) {
		ImeOfferingLetterMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_MASTER_NOT_FOUND));

		if (master.isFinalized()) {
			throw new InternalSaleCustomException.ValidationException(MSG_EDIT_NOT_ALLOWED,
					Collections.singletonList(ERR_OFFERING_FINALIZED));
		}

		ImeOfferingLetterItemModel item = mapper.toItemModel(request);
		item.setOfferingMasterId(masterId);

		QCAnalysisItemModel qcItem = null;
		if (request.getQcAnalysisItemId() != null) {
			qcItem = qcAnalysisItemRepository.findById(request.getQcAnalysisItemId()).orElse(null);
			if (qcItem != null) {
				item.setQcAnalysisItemId(qcItem.getId());
				// کپی مقادیر پایه از ردیف آنالیز آزمایشگاه در صورت خالی بودن ورودی
				if (item.getBarrelRange() == null) {
					if (qcItem.getFromBarrelNo() != null) {
						item.setBarrelRange(qcItem.getToBarrelNo() != null ? qcItem.getFromBarrelNo() + "-" + qcItem.getToBarrelNo() : String.valueOf(qcItem.getFromBarrelNo()));
					}
				}
				if (item.getBarrelCount() == null) item.setBarrelCount(qcItem.getTotalBarrelsCount());
				if (item.getGrossWetWeight() == null) item.setGrossWetWeight(qcItem.getGrossWetWeight());
				if (item.getBarrelWeight() == null) item.setBarrelWeight(qcItem.getBarrelWeight());
				if (item.getNetDryWeight() == null) item.setNetDryWeight(qcItem.getNetDryWeight());
				if (item.getMoisturePct() == null) item.setMoisturePct(qcItem.getMoisturePct());
				if (item.getAuPct() == null) item.setAuPct(qcItem.getAuPct());
				if (item.getAuKg() == null) item.setAuKg(qcItem.getAuKg());
				if (item.getAgPct() == null) item.setAgPct(qcItem.getAgPct());
				if (item.getAgKg() == null) item.setAgKg(qcItem.getAgKg());
				if (item.getSePct() == null) item.setSePct(qcItem.getSePct());
				if (item.getSeKg() == null) item.setSeKg(qcItem.getSeKg());
				if (item.getCuPct() == null) item.setCuPct(qcItem.getCuPct());
				if (item.getMoPct() == null) item.setMoPct(qcItem.getMoPct());
				if (item.getLoadingPlaceId() == null) item.setLoadingPlaceId(qcItem.getLoadingPlaceId());
			}
		}

		if (item.getRowNo() == null) {
			List<ImeOfferingLetterItemModel> existing = itemRepository.findByOfferingMasterIdOrderByRowNoAsc(masterId);
			item.setRowNo(existing.size() + 1);
		}

		item = itemRepository.save(item);
		return mapper.toItemInfo(item);
	}

	@Transactional(readOnly = true)
	public SearchDTO.SearchRs<ImeOfferingLetterDto.ItemInfo> searchItems(SearchDTO.SearchRq request) {
		return SearchUtil.search(itemRepository, request, mapper::toItemInfo);
	}

	@Transactional
	public ImeOfferingLetterDto.MasterInfo finalizeOfferingLetter(Long masterId) {
		ImeOfferingLetterMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_MASTER_NOT_FOUND));

		if (master.isFinalized()) {
			return mapper.toMasterInfo(master);
		}

		List<ImeOfferingLetterItemModel> items = itemRepository.findByOfferingMasterIdOrderByRowNoAsc(masterId);
		if (items.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_FINALIZE_ERROR,
					Collections.singletonList(ERR_OFFERING_NO_ITEMS));
		}

		PricingContext pricingContext = buildPricingContext(master);

		// واکشی فرمول‌های فعال مربوط به ردیف عرضه بورس کالا و ردیف آنالیز
		Map<String, String> fieldFormulas = new HashMap<>();
		List<PricingFormulaDto> activeFormulas = new ArrayList<>();
		activeFormulas.addAll(pricingFormulaService.findActiveFormulas("IME_OFFERING_ITEM", null, master.getOfferDate()));
		activeFormulas.addAll(pricingFormulaService.findActiveFormulas("QC_ANALYSIS_ITEM", null, master.getOfferDate()));
		for (PricingFormulaDto f : activeFormulas) {
			if (f.getTargetField() != null && f.getSpelExpression() != null) {
				fieldFormulas.putIfAbsent(f.getTargetField(), f.getSpelExpression());
			}
		}

		for (ImeOfferingLetterItemModel item : items) {
			QCAnalysisItemModel qcItem = item.getQcAnalysisItem();
			if (qcItem == null && item.getQcAnalysisItemId() != null) {
				qcItem = qcAnalysisItemRepository.findById(item.getQcAnalysisItemId()).orElse(null);
			}

			// ساخت context با اولویت مقادیر ردیف عرضه و سپس ردیف آنالیز آزمایشگاه (Fallback)
			Map<String, Object> itemAssays = new HashMap<>();
			itemAssays.put("grossWetWeight", item.getGrossWetWeight() != null ? item.getGrossWetWeight() : (qcItem != null ? qcItem.getGrossWetWeight() : BigDecimal.ZERO));
			itemAssays.put("barrelWeight", item.getBarrelWeight() != null ? item.getBarrelWeight() : (qcItem != null ? qcItem.getBarrelWeight() : BigDecimal.ZERO));
			itemAssays.put("netDryWeight", item.getNetDryWeight() != null ? item.getNetDryWeight() : (qcItem != null ? qcItem.getNetDryWeight() : BigDecimal.ZERO));
			itemAssays.put("moisturePct", item.getMoisturePct() != null ? item.getMoisturePct() : (qcItem != null ? qcItem.getMoisturePct() : BigDecimal.ZERO));
			itemAssays.put("auPct", item.getAuPct() != null ? item.getAuPct() : (qcItem != null ? qcItem.getAuPct() : BigDecimal.ZERO));
			itemAssays.put("agPct", item.getAgPct() != null ? item.getAgPct() : (qcItem != null ? qcItem.getAgPct() : BigDecimal.ZERO));
			itemAssays.put("sePct", item.getSePct() != null ? item.getSePct() : (qcItem != null ? qcItem.getSePct() : BigDecimal.ZERO));
			itemAssays.put("cuPct", item.getCuPct() != null ? item.getCuPct() : (qcItem != null ? qcItem.getCuPct() : BigDecimal.ZERO));
			itemAssays.put("moPct", item.getMoPct() != null ? item.getMoPct() : (qcItem != null ? qcItem.getMoPct() : BigDecimal.ZERO));
			itemAssays.put("barrelPricePerKg", item.getBarrelPricePerKg() != null ? item.getBarrelPricePerKg() : BigDecimal.ZERO);
			pricingContext.setItemData(itemAssays);

			// ارزیابی فرمول‌های قیمت روی آیتم عرضه
			spelPricingEngine.evaluateAndApplyFormulas(item, fieldFormulas, pricingContext);

			// محاسبه رند شده وزن عرضه بر اساس تن از روی وزن خشک آزمایشگاه
			if (item.getOfferingTonnageMt() == null && qcItem != null && qcItem.getNetDryWeight() != null) {
				BigDecimal tons = qcItem.getNetDryWeight().divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP);
				item.setOfferingTonnageMt(tons);
			}

			// در صورتی که قیمت واحد محاسبه شد، همگام‌سازی finalPricePerKg
			if (item.getUnitPriceRial() != null && item.getFinalPricePerKg() == null) {
				BigDecimal barrelSurcharge = item.getBarrelPricePerKg() != null ? item.getBarrelPricePerKg() : BigDecimal.ZERO;
				item.setFinalPricePerKg(item.getUnitPriceRial().add(barrelSurcharge));
			}

			itemRepository.save(item);
		}

		master.setStatus("FINALIZED");
		master = masterRepository.save(master);
		log.info("نامه عرضه بورس کالا با شناسه {} و شماره اندیکاتور {} ثبت نهایی شد و مقادیر قفل گردیدند", masterId, master.getIndicatorNo());

		return mapper.toMasterInfo(master);
	}

	private PricingContext buildPricingContext(ImeOfferingLetterMasterModel master) {
		String persianDate = master.getPersianOfferDate();
		PricingCurrencyModel currency = pricingCurrencyRepository.findByPersianShortDate(persianDate)
				.filter(c -> c.getUsdIrrSell() != null || c.getUsdIrrBuy() != null)
				.orElseGet(() -> pricingCurrencyRepository.findAll().stream()
						.filter(c -> c.getUsdIrrSell() != null || c.getUsdIrrBuy() != null)
						.max(Comparator.comparing(PricingCurrencyModel::getShortDate, Comparator.nullsLast(Comparator.naturalOrder())))
						.orElse(null));

		BigDecimal usdToIrr = currency != null && currency.getUsdIrrSell() != null ? currency.getUsdIrrSell() : new BigDecimal("600000");

		PricingCommodityDto.Info commodityPrice = null;
		try {
			commodityPrice = pricingCommodityService.findByPersianShortDate(persianDate);
		} catch (Exception ignored) {
			commodityPrice = pricingCommodityService.findLatest();
		}

		PricingContext context = new PricingContext();
		context.setUsdToIrr(usdToIrr);
		context.setPoundToKg(new BigDecimal("2.20462262"));
		context.setTroyOunceToGram(new BigDecimal("31.1034768"));

		if (commodityPrice != null) {
			context.setLmeCopperPrice(commodityPrice.getUsdPerMtCu());
			context.setMolybdenumPrice(commodityPrice.getMolybdenumLow() != null ? commodityPrice.getMolybdenumLow() : new BigDecimal("22.50"));
			context.setGoldPrice(commodityPrice.getUsdPerOunceGold());
			context.setSilverPrice(commodityPrice.getUsdPerOunceSilver());
			context.setSeleniumPrice(commodityPrice.getSeleniumBid() != null ? commodityPrice.getSeleniumBid() : new BigDecimal("15.00"));
			context.setPlatinumPrice(commodityPrice.getPlatinumAm());
			context.setPalladiumPrice(commodityPrice.getPalladiumAm());
		}

		return context;
	}
}
