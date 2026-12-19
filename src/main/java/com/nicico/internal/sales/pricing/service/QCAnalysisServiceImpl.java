package com.nicico.internal.sales.pricing.service;

import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.repository.GoodsRepository;
import com.nicico.internal.sales.pricing.dto.*;
import com.nicico.internal.sales.pricing.enums.QCAnalysisStage;
import com.nicico.internal.sales.pricing.enums.QCAnalysisStatus;
import com.nicico.internal.sales.pricing.model.PricingCurrencyModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisItemModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import com.nicico.internal.sales.pricing.repository.PricingCurrencyRepository;
import com.nicico.internal.sales.pricing.repository.QCAnalysisItemRepository;
import com.nicico.internal.sales.pricing.repository.QCAnalysisMasterRepository;
import com.nicico.internal.sales.pricing.service.validation.CommodityValidationStrategy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class QCAnalysisServiceImpl implements QCAnalysisService {

	private static final BigDecimal TWO = BigDecimal.valueOf(2);
	private static final String MSG_ANALYSIS_NOT_FOUND = "نامه آنالیز مورد نظر یافت نشد";
	private static final String MSG_EDIT_NOT_ALLOWED = "ویرایش نامه";
	private static final String ERR_ALREADY_REFERENCED_EDIT = "این نامه در مراحل بعدی ارجاع داده شده و قابل ویرایش نیست";
	private static final String MSG_ANALYSIS_NOT_FOUND_SHORT = "نامه آنالیز یافت نشد";
	private static final String MSG_DELETE_NOT_ALLOWED = "حذف آنالیز";
	private static final String ERR_ALREADY_USED_DELETE = "این نامه در مراحل بعدی استفاده شده و امکان حذف آن وجود ندارد. ابتدا رکوردهای وابسته را حذف کنید.";
	private static final String MSG_ITEM_NOT_FOUND = "آیتم آنالیز یافت نشد";
	private static final String MSG_GOOD_VALIDATION = "اعتبارسنجی کالا";
	private static final String ERR_GOODS_ID_REQUIRED = "ارسال شناسه کالای تجاری (goodsId) الزامی است";
	private static final String MSG_INDICATOR_VALIDATION = "اعتبارسنجی اندیکاتور";
	private static final String ERR_INDICATOR_DUPLICATE = "این شماره اندیکاتور قبلاً برای این کالا ثبت شده است";
	private static final String MSG_PARENT_LETTER_VALIDATION = "اعتبارسنجی نامه مرجع";
	private static final String ERR_PARENT_LETTER_REQUIRED = "انتخاب نامه مرجع برای آنالیز بعد عرضه یا اصلاحی الزامی است";

	private final QCAnalysisMasterRepository masterRepository;
	private final QCAnalysisItemRepository itemRepository;
	private final QCAnalysisMapper mapper;
	private final PricingCommodityService pricingCommodityService;
	private final PricingCurrencyRepository pricingCurrencyRepository;
	private final PricingCurrencyMapper pricingCurrencyMapper;
	private final PricingFormulaService pricingFormulaService;
	private final SpelPricingEngine spelPricingEngine;
	private final List<CommodityValidationStrategy> validationStrategies;
	private final GoodsRepository goodsRepository;

	@Override
	@Transactional
	public QCAnalysisMasterDto.Info createMaster(QCAnalysisMasterDto.SaveRequest request) {
		request.setId(null);
		validateRequest(request);
		QCAnalysisMasterModel masterModel = mapper.toModel(request);
		populateCommodityInfo(request, masterModel);
		if (request.getParentAnalysisId() != null) {
			QCAnalysisMasterModel parent = masterRepository.findById(request.getParentAnalysisId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه والد یافت نشد"));
			masterModel.setRefIndicatorNo(parent.getQcIndicatorNo());
			if (request.getAnalysisStage() == QCAnalysisStage.CORRECTION) {
				parent.setStatus(QCAnalysisStatus.SUPERSEDED);
				masterRepository.save(parent);
			}
		}
		QCAnalysisMasterModel saved = masterRepository.save(masterModel);
		return mapper.toDto(saved);
	}

	@Override
	@Transactional
	public QCAnalysisMasterDto.Info updateMaster(Long id, QCAnalysisMasterDto.SaveRequest request) {
		request.setId(id);
		validateRequest(request);
		QCAnalysisMasterModel masterModel = masterRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ANALYSIS_NOT_FOUND));

		if (masterRepository.existsByParentAnalysisId(id)) {
			throw new InternalSaleCustomException.ValidationException(MSG_EDIT_NOT_ALLOWED,
					Collections.singletonList(ERR_ALREADY_REFERENCED_EDIT));
		}

		if (request.getAnalysisStage() != null) masterModel.setAnalysisStage(request.getAnalysisStage());
		populateCommodityInfo(request, masterModel);
		if (request.getQcIndicatorNo() != null) masterModel.setQcIndicatorNo(request.getQcIndicatorNo());
		if (request.getRegisterDate() != null) masterModel.setRegisterDate(request.getRegisterDate());
		if (request.getPersianRegisterDate() != null)
			masterModel.setPersianRegisterDate(request.getPersianRegisterDate());
		if (request.getOfferDate() != null) masterModel.setOfferDate(request.getOfferDate());
		if (request.getPersianOfferDate() != null) masterModel.setPersianOfferDate(request.getPersianOfferDate());
		if (request.getLoadingPlaceId() != null) masterModel.setLoadingPlaceId(request.getLoadingPlaceId());
		if (request.getLoadingPlace() != null) masterModel.setLoadingPlace(request.getLoadingPlace());
		if (request.getStatus() != null) masterModel.setStatus(request.getStatus());
		if (request.getImeOfferCode() != null) masterModel.setImeOfferCode(request.getImeOfferCode());
		if (request.getDescription() != null) masterModel.setDescription(request.getDescription());

		if (request.getParentAnalysisId() != null) {
			QCAnalysisMasterModel parent = masterRepository.findById(request.getParentAnalysisId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه والد یافت نشد"));
			masterModel.setParentAnalysisId(parent.getId());
			masterModel.setRefIndicatorNo(parent.getQcIndicatorNo());
		}

		QCAnalysisMasterModel updated = masterRepository.save(masterModel);
		return mapper.toDto(updated);
	}

	@Override
	@Transactional
	public QCAnalysisMasterDto.Info save(QCAnalysisMasterDto.SaveRequest request) {
		validateRequest(request);

		QCAnalysisMasterModel masterModel;
		if (request.getId() != null) {
			masterModel = masterRepository.findById(request.getId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ANALYSIS_NOT_FOUND));

			if (masterRepository.existsByParentAnalysisId(request.getId())) {
				throw new InternalSaleCustomException.ValidationException(MSG_EDIT_NOT_ALLOWED,
						Collections.singletonList(ERR_ALREADY_REFERENCED_EDIT));
			}

			mapper.updateModelFromRequest(request, masterModel);
		} else {
			masterModel = mapper.toModel(request);
		}
		populateCommodityInfo(request, masterModel);

		// Handle parent reference logic & auto compute averages
		if (request.getParentAnalysisId() != null) {
			QCAnalysisMasterModel parent = masterRepository.findById(request.getParentAnalysisId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه والد یافت نشد"));

			masterModel.setRefIndicatorNo(parent.getQcIndicatorNo());

			// If Correction stage, supersede the previous post-offer record
			if (request.getAnalysisStage() == QCAnalysisStage.CORRECTION) {
				parent.setStatus(QCAnalysisStatus.SUPERSEDED);
				masterRepository.save(parent);
			}

			// Auto compute element averages based on parent items
			if (request.getItems() != null && !request.getItems().isEmpty()) {
				computeAverages(request, parent);
			}
		}

		QCAnalysisMasterModel savedMaster = masterRepository.save(masterModel);

		// Synchronize detail items (if provided)
		if (request.getItems() != null && !request.getItems().isEmpty()) {
			List<QCAnalysisItemModel> itemModels = new ArrayList<>();
			int rowIndex = 1;
			for (QCAnalysisItemDto itemDto : request.getItems()) {
				QCAnalysisItemModel itemModel = mapper.toItemModel(itemDto);
				itemModel.setAnalysisMasterId(savedMaster.getId());
				itemModel.setRowNo(rowIndex++);

				// Calculate barrel count and display text if barrels are defined
				if (itemModel.getFromBarrelNo() != null && itemModel.getToBarrelNo() != null) {
					long count = itemModel.getToBarrelNo() - itemModel.getFromBarrelNo() + 1;
					itemModel.setTotalBarrelsCount((int) count);
				} else if (itemModel.getFromBarrelNo() != null) {
					itemModel.setTotalBarrelsCount(1);
				}

				itemModels.add(itemModel);
			}

			itemRepository.deleteByAnalysisMasterId(savedMaster.getId());
			List<QCAnalysisItemModel> savedItems = itemRepository.saveAll(itemModels);
			if (savedMaster.getItems() == null) {
				savedMaster.setItems(new ArrayList<>());
			} else {
				savedMaster.getItems().clear();
			}
			savedMaster.getItems().addAll(savedItems);
		} else if (request.getId() != null && request.getItems() != null) {
			itemRepository.deleteByAnalysisMasterId(savedMaster.getId());
			if (savedMaster.getItems() != null) {
				savedMaster.getItems().clear();
			}
		}

		return mapper.toDto(savedMaster);
	}

	@Override
	@Transactional(readOnly = true)
	public SearchDTO.SearchRs<QCAnalysisMasterDto.Info> search(SearchDTO.SearchRq request) {
		SearchDTO.SearchRs<QCAnalysisMasterDto.Info> rs = SearchUtil.search(masterRepository, request, mapper::toDto);
		if (rs != null && rs.getList() != null) {
			for (QCAnalysisMasterDto.Info info : rs.getList()) {
				if (info != null && info.getId() != null) {
					masterRepository.findById(info.getId()).ifPresent(m -> enrichWithRates(info, m));
				}
			}
		}
		return rs;
	}

	@Override
	@Transactional(readOnly = true)
	public QCAnalysisMasterDto.Info findById(Long id) {
		QCAnalysisMasterModel master = masterRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ANALYSIS_NOT_FOUND_SHORT));
		QCAnalysisMasterDto.Info dto = mapper.toDto(master);
		enrichWithRates(dto, master);
		return dto;
	}

	@Override
	@Transactional(readOnly = true)
	public QCAnalysisMasterDto.Info findByIndicatorNo(String indicatorNo) {
		QCAnalysisMasterModel master = masterRepository.findByQcIndicatorNo(indicatorNo)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه‌ای با این شماره اندیکاتور یافت نشد"));
		QCAnalysisMasterDto.Info dto = mapper.toDto(master);
		enrichWithRates(dto, master);
		return dto;
	}

	private void enrichWithRates(QCAnalysisMasterDto.Info dto, QCAnalysisMasterModel master) {
		if (dto == null || master == null) {
			return;
		}
		String persianDate = master.getPersianOfferDate() != null ? master.getPersianOfferDate() : master.getPersianRegisterDate();
		Date date = master.getOfferDate() != null ? master.getOfferDate() : master.getRegisterDate();

		// 1. واکشی اطلاعات نرخ ارز روز بر اساس تاریخ عرضه
		try {
			PricingCurrencyModel currency = null;
			if (persianDate != null) {
				currency = pricingCurrencyRepository.findByPersianShortDate(persianDate).orElse(null);
			}
			if (currency == null && date != null) {
				currency = pricingCurrencyRepository.findByShortDate(date).orElse(null);
			}
			if (currency == null) {
				currency = pricingCurrencyRepository.findTopByOrderByShortDateDesc().orElse(null);
			}
			if (currency != null && pricingCurrencyMapper != null) {
				dto.setCurrencyRates(pricingCurrencyMapper.toDTO(currency));
			}
		} catch (Exception e) {
			log.warn("امکان بارگذاری نرخ ارز برای مستر {} وجود نداشت: {}", master.getId(), e.getMessage());
		}

		// 2. واکشی اطلاعات قیمت روز فلزات گرانبها بر اساس تاریخ عرضه
		try {
			PricingCommodityDto.Info commodity = null;
			if (persianDate != null) {
				commodity = pricingCommodityService.findByPersianShortDate(persianDate);
			}
			if (commodity == null) {
				commodity = pricingCommodityService.findLatest();
			}
			dto.setCommodityRates(commodity);
		} catch (Exception e) {
			log.warn("امکان بارگذاری قیمت فلزات برای مستر {} وجود نداشت: {}", master.getId(), e.getMessage());
		}
	}

	@Override
	@Transactional(readOnly = true)
	public SearchDTO.SearchRs<QCAnalysisItemDto> searchItems(SearchDTO.SearchRq request) {
		return SearchUtil.search(itemRepository, request, mapper::toItemDto);
	}

	@Override
	@Transactional
	public void delete(Long id) {
		QCAnalysisMasterModel master = masterRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ANALYSIS_NOT_FOUND_SHORT));

		if (masterRepository.existsByParentAnalysisId(id)) {
			throw new InternalSaleCustomException.ValidationException(MSG_DELETE_NOT_ALLOWED,
					Collections.singletonList(ERR_ALREADY_USED_DELETE));
		}

		itemRepository.deleteByAnalysisMasterId(id);
		masterRepository.deleteById(id);
	}

	@Override
	@Transactional(readOnly = true)
	public QCAnalysisItemDto findItemById(Long itemId) {
		QCAnalysisItemModel item = itemRepository.findById(itemId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ITEM_NOT_FOUND));
		return mapper.toItemDto(item);
	}


	@Override
	@Transactional
	public QCAnalysisItemDto calculateAndSaveItem(Long masterId, QCAnalysisItemDto itemDto) {
		QCAnalysisMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه مستر آنالیز یافت نشد"));

		// 1. دریافت نرخ روز ارز بر اساس تاریخ عرضه نامه (یا تاریخ ثبت)
		String persianDate = master.getPersianOfferDate() != null ? master.getPersianOfferDate() : master.getPersianRegisterDate();
		PricingCurrencyModel currency = pricingCurrencyRepository.findByPersianShortDate(persianDate)
				.filter(c -> c.getUsdIrrSell() != null || c.getUsdIrrBuy() != null)
				.orElseGet(() -> pricingCurrencyRepository.findAll().stream()
						.filter(c -> c.getUsdIrrSell() != null || c.getUsdIrrBuy() != null)
						.max(Comparator.comparing(PricingCurrencyModel::getShortDate, Comparator.nullsLast(Comparator.naturalOrder())))
						.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("اطلاعات نرخ ارز معتبر یافت نشد")));

		BigDecimal usdToIrr = currency.getUsdIrrSell() != null ? currency.getUsdIrrSell() : currency.getUsdIrrBuy();
		if (usdToIrr == null) {
			usdToIrr = new BigDecimal("600000");
		}

		// 2. دریافت شاخص‌های قیمت کالا از سرویس کالایی
		PricingCommodityDto.Info commodityPrice = null;
		try {
			commodityPrice = pricingCommodityService.findByPersianShortDate(persianDate);
		} catch (Exception e) {
			commodityPrice = pricingCommodityService.findLatest();
		}

		if (commodityPrice == null) {
			commodityPrice = pricingCommodityService.findLatest();
		}

		// 3. ساخت کانتکست محاسباتی قیمت
		PricingContext pricingContext = new PricingContext();
		pricingContext.setUsdToIrr(usdToIrr);
		pricingContext.setPoundToKg(new BigDecimal("2.20462262"));
		pricingContext.setTroyOunceToGram(new BigDecimal("31.1034768"));

		if (commodityPrice != null) {
			pricingContext.setLmeCopperPrice(commodityPrice.getUsdPerMtCu());
			pricingContext.setMolybdenumPrice(commodityPrice.getMolybdenumLow() != null ? commodityPrice.getMolybdenumLow() : (commodityPrice.getMolybdenumAm() != null ? commodityPrice.getMolybdenumAm() : new BigDecimal("22.50")));
			pricingContext.setGoldPrice(commodityPrice.getUsdPerOunceGold());
			pricingContext.setSilverPrice(commodityPrice.getUsdPerOunceSilver());
			pricingContext.setSeleniumPrice(commodityPrice.getSeleniumBid() != null ? commodityPrice.getSeleniumBid() : commodityPrice.getSeleniumAsk());
			pricingContext.setPlatinumPrice(commodityPrice.getPlatinumAm());
			pricingContext.setPalladiumPrice(commodityPrice.getPalladiumAm());
		} else {
			pricingContext.setMolybdenumPrice(new BigDecimal("22.50"));
			pricingContext.setLmeCopperPrice(new BigDecimal("9500.00"));
		}

		// عیارهای آیتم
		if (itemDto.getMoPct() != null) pricingContext.setMoDecimal(itemDto.getMoPct());
		if (itemDto.getAuPct() != null) pricingContext.setAuDecimal(itemDto.getAuPct());
		if (itemDto.getAgPct() != null) pricingContext.setAgDecimal(itemDto.getAgPct());
		if (itemDto.getSePct() != null) pricingContext.setSeDecimal(itemDto.getSePct());
		if (itemDto.getMoisturePct() != null) pricingContext.setH2oPercent(itemDto.getMoisturePct());
		if (itemDto.getOilPct() != null) pricingContext.setOilPercent(itemDto.getOilPct());

		// افزودن تمام متغیرهای آیتم در itemData کانتکست
		Map<String, Object> itemMap = new HashMap<>();
		itemMap.put("grossWetWeight", itemDto.getGrossWetWeight() != null ? itemDto.getGrossWetWeight() : BigDecimal.ZERO);
		itemMap.put("barrelWeight", itemDto.getBarrelWeight() != null ? itemDto.getBarrelWeight() : BigDecimal.ZERO);
		itemMap.put("netDryWeight", itemDto.getNetDryWeight() != null ? itemDto.getNetDryWeight() : BigDecimal.ZERO);
		itemMap.put("offerLotWeightMt", itemDto.getOfferLotWeightMt() != null ? itemDto.getOfferLotWeightMt() : BigDecimal.ZERO);
		itemMap.put("cuPct", itemDto.getCuPct() != null ? itemDto.getCuPct() : BigDecimal.ZERO);
		itemMap.put("moPct", itemDto.getMoPct() != null ? itemDto.getMoPct() : BigDecimal.ZERO);
		itemMap.put("moPercent", itemDto.getMoPct() != null ? itemDto.getMoPct() : BigDecimal.ZERO);
		itemMap.put("moisturePct", itemDto.getMoisturePct() != null ? itemDto.getMoisturePct() : BigDecimal.ZERO);
		itemMap.put("h2oPercent", itemDto.getMoisturePct() != null ? itemDto.getMoisturePct() : BigDecimal.ZERO);
		itemMap.put("oilPct", itemDto.getOilPct() != null ? itemDto.getOilPct() : BigDecimal.ZERO);
		itemMap.put("oilPercent", itemDto.getOilPct() != null ? itemDto.getOilPct() : BigDecimal.ZERO);
		itemMap.put("auPct", itemDto.getAuPct() != null ? itemDto.getAuPct() : BigDecimal.ZERO);
		itemMap.put("agPct", itemDto.getAgPct() != null ? itemDto.getAgPct() : BigDecimal.ZERO);
		itemMap.put("sePct", itemDto.getSePct() != null ? itemDto.getSePct() : BigDecimal.ZERO);
		itemMap.put("fractionDeduction", itemDto.getFractionDeduction() != null ? itemDto.getFractionDeduction() : BigDecimal.ZERO);
		GoodsModel goodsForContext = master.getGoods();
		if (goodsForContext == null && master.getGoodsId() != null && goodsRepository != null) {
			goodsForContext = goodsRepository.findById(master.getGoodsId()).orElse(null);
		}
		if (goodsForContext != null && goodsForContext.getCategory() != null) {
			itemMap.put("goodsCategory", goodsForContext.getCategory().name());
		}
		pricingContext.setItemData(itemMap);

		// 4. اجرای محاسبه فرمول‌های فیلدهای انتیتی QC_ANALYSIS_ITEM بر اساس تاریخ مرجع نامه
		java.util.Date checkDate = master.getOfferDate() != null ? master.getOfferDate() : master.getRegisterDate();
		Map<String, String> fieldToFormulaMap = new HashMap<>();

		try {
			List<PricingFormulaDto> allFormulas = pricingFormulaService.findAll();
			for (PricingFormulaDto f : allFormulas) {
				if (Boolean.TRUE.equals(f.getActive()) && f.getCode() != null && f.getSpelExpression() != null) {
					spelPricingEngine.registerCustomFormula(f.getCode(), f.getSpelExpression());
				}
			}
		} catch (Exception e) {
			log.warn("عدم امکان پیش‌بارگذاری فرمول‌ها در SpEL Engine: {}", e.getMessage());
		}

		try {
			List<PricingFormulaDto> activeItemFormulas = pricingFormulaService.findActiveFormulas("QC_ANALYSIS_ITEM", null, checkDate);
			for (PricingFormulaDto f : activeItemFormulas) {
				if (f.getTargetField() != null && f.getSpelExpression() != null) {
					fieldToFormulaMap.put(f.getTargetField(), f.getSpelExpression());
				}
			}
		} catch (Exception e) {
			log.warn("امکان واکشی فرمول‌های انتیتی QC_ANALYSIS_ITEM برای تاریخ {} وجود نداشت: {}", checkDate, e.getMessage());
		}

		if (!fieldToFormulaMap.isEmpty()) {
			spelPricingEngine.evaluateAndApplyFormulas(itemDto, fieldToFormulaMap, pricingContext);
			log.info("فیلدهای محاسباتی آیتم مستر {} بر اساس تارگت‌های دیتابیس اعمال گردید: {}", masterId, fieldToFormulaMap.keySet());
		}

		// 6. ذخیره ردیف محاسبه شده در پایگاه داده
		return saveItem(masterId, itemDto);
	}

	@Override
	@Transactional
	public QCAnalysisItemDto saveItem(Long masterId, QCAnalysisItemDto itemDto) {
		QCAnalysisMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("نامه مستر یافت نشد"));

		QCAnalysisItemModel itemModel = mapper.toItemModel(itemDto);
		itemModel.setAnalysisMasterId(master.getId());

		if (itemModel.getRowNo() == null) {
			List<QCAnalysisItemModel> existingItems = itemRepository.findByAnalysisMasterIdOrderByRowNoAsc(masterId);
			itemModel.setRowNo(existingItems.size() + 1);
		}

		if (itemModel.getFromBarrelNo() != null && itemModel.getToBarrelNo() != null) {
			long count = itemModel.getToBarrelNo() - itemModel.getFromBarrelNo() + 1;
			itemModel.setTotalBarrelsCount((int) count);
		} else if (itemModel.getFromBarrelNo() != null) {
			itemModel.setToBarrelNo(itemModel.getFromBarrelNo());
			itemModel.setTotalBarrelsCount(1);
		}

		QCAnalysisItemModel saved = itemRepository.save(itemModel);
		return mapper.toItemDto(saved);
	}

	@Override
	@Transactional
	public QCAnalysisItemDto updateItem(Long itemId, QCAnalysisItemDto itemDto) {
		QCAnalysisItemModel itemModel = itemRepository.findById(itemId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ITEM_NOT_FOUND));

		if (itemDto.getRowNo() != null) {
			itemModel.setRowNo(itemDto.getRowNo());
		}

		mapper.updateItemModelFromDto(itemDto, itemModel);
		if (itemModel.getFromBarrelNo() != null && itemModel.getToBarrelNo() == null) {
			itemModel.setToBarrelNo(itemModel.getFromBarrelNo());
		}

		if (itemModel.getFromBarrelNo() != null && itemModel.getToBarrelNo() != null) {
			long count = itemModel.getToBarrelNo() - itemModel.getFromBarrelNo() + 1;
			itemModel.setTotalBarrelsCount((int) count);
		} else if (itemModel.getFromBarrelNo() != null) {
			itemModel.setToBarrelNo(itemModel.getFromBarrelNo());
			itemModel.setTotalBarrelsCount(1);
		}

		QCAnalysisItemModel updated = itemRepository.save(itemModel);
		return mapper.toItemDto(updated);
	}

	@Override
	@Transactional
	public void deleteItem(Long itemId) {
		if (!itemRepository.existsById(itemId)) {
			throw new InternalSaleCustomException.ResourceNotFoundException(MSG_ITEM_NOT_FOUND);
		}
		itemRepository.deleteById(itemId);
	}

	private void populateCommodityInfo(QCAnalysisMasterDto.SaveRequest request, QCAnalysisMasterModel masterModel) {
		if (request.getGoodsId() != null) {
			masterModel.setGoodsId(request.getGoodsId());
			if (goodsRepository != null) {
				GoodsModel goods = goodsRepository.findById(request.getGoodsId()).orElse(null);
				if (goods != null) {
					masterModel.setGoods(goods);
				}
			}
		}
	}

	private void validateRequest(QCAnalysisMasterDto.SaveRequest request) {
		if (request.getGoodsId() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_GOOD_VALIDATION,
					Collections.singletonList(ERR_GOODS_ID_REQUIRED));
		}

		if (request.getId() == null) {
			if (masterRepository.existsByGoodsIdAndQcIndicatorNo(request.getGoodsId(), request.getQcIndicatorNo())) {
				throw new InternalSaleCustomException.ValidationException(MSG_INDICATOR_VALIDATION,
						Collections.singletonList(ERR_INDICATOR_DUPLICATE));
			}
		} else {
			if (masterRepository.existsByGoodsIdAndQcIndicatorNoAndIdNot(request.getGoodsId(), request.getQcIndicatorNo(), request.getId())) {
				throw new InternalSaleCustomException.ValidationException(MSG_INDICATOR_VALIDATION,
						Collections.singletonList(ERR_INDICATOR_DUPLICATE));
			}
		}

		if (request.getAnalysisStage() != QCAnalysisStage.PRE_OFFER && request.getParentAnalysisId() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_PARENT_LETTER_VALIDATION,
					Collections.singletonList(ERR_PARENT_LETTER_REQUIRED));
		}

		if (request.getItems() != null && !request.getItems().isEmpty()) {
			QCAnalysisMasterModel tempMaster = mapper.toModel(request);
			if (validationStrategies != null) {
				for (CommodityValidationStrategy strategy : validationStrategies) {
					if (strategy.supports(tempMaster)) {
						strategy.validate(tempMaster, request.getItems());
					}
				}
			}
		}
	}

	private void computeAverages(QCAnalysisMasterDto.SaveRequest request, QCAnalysisMasterModel parent) {
		List<QCAnalysisItemModel> parentItems = itemRepository.findByAnalysisMasterIdOrderByRowNoAsc(parent.getId());
		Map<String, QCAnalysisItemModel> parentMapByBarrel = parentItems.stream()
				.filter(p -> p.getFromBarrelNo() != null)
				.collect(Collectors.toMap(p -> p.getFromBarrelNo() + "-" + p.getToBarrelNo(), p -> p, (a, b) -> a));

		for (QCAnalysisItemDto item : request.getItems()) {
			String key = item.getFromBarrelNo() + "-" + item.getToBarrelNo();
			QCAnalysisItemModel p = parentMapByBarrel.get(key);
			if (p == null && item.getRowNo() != null && item.getRowNo() <= parentItems.size()) {
				p = parentItems.get(item.getRowNo() - 1);
			}

			if (p != null) {
				item.setAvgMoisturePct(avg(p.getMoisturePct(), item.getMoisturePct()));
				item.setAvgAgPct(avg(p.getAgPct(), item.getAgPct()));
				item.setAvgAgKg(avg(p.getAgKg(), item.getAgKg()));
				item.setAvgAgPpm(avg(p.getAgPpm(), item.getAgPpm()));
				item.setAvgAuPct(avg(p.getAuPct(), item.getAuPct()));
				item.setAvgAuKg(avg(p.getAuKg(), item.getAuKg()));
				item.setAvgAuPpm(avg(p.getAuPpm(), item.getAuPpm()));
				item.setAvgSePct(avg(p.getSePct(), item.getSePct()));
				item.setAvgSeKg(avg(p.getSeKg(), item.getSeKg()));
				item.setAvgCuPct(avg(p.getCuPct(), item.getCuPct()));
				item.setAvgCuKg(avg(p.getCuKg(), item.getCuKg()));
				item.setAvgPtPpm(avg(p.getPtPpm(), item.getPtPpm()));
				item.setAvgPdPpm(avg(p.getPdPpm(), item.getPdPpm()));
				item.setAvgMoPct(avg(p.getMoPct(), item.getMoPct()));
				item.setAvgFePct(avg(p.getFePct(), item.getFePct()));
				item.setAvgSPct(avg(p.getSPct(), item.getSPct()));
				item.setAvgPbPct(avg(p.getPbPct(), item.getPbPct()));
				item.setAvgOilPct(avg(p.getOilPct(), item.getOilPct()));
				item.setAvgCuCalcPct(avg(p.getCuCalcPct(), item.getCuCalcPct()));
				item.setAvgAuCalcPpm(avg(p.getAuCalcPpm(), item.getAuCalcPpm()));
				item.setAvgAgCalcPpm(avg(p.getAgCalcPpm(), item.getAgCalcPpm()));
				item.setAvgTePct(avg(p.getTePct(), item.getTePct()));
			}
		}
	}

	private BigDecimal avg(BigDecimal a, BigDecimal b) {
		if (a == null && b == null) return null;
		if (a == null) return b;
		if (b == null) return a;
		return a.add(b).divide(TWO, 4, RoundingMode.HALF_UP);
	}
}
