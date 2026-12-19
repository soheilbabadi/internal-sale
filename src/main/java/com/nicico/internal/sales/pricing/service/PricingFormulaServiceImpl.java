package com.nicico.internal.sales.pricing.service;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.dto.FormulaVariableMetadataDto;
import com.nicico.internal.sales.pricing.dto.PricingFormulaDto;
import com.nicico.internal.sales.pricing.model.PricingFormulaModel;
import com.nicico.internal.sales.pricing.repository.PricingFormulaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PricingFormulaServiceImpl implements PricingFormulaService {

	private static final String MSG_FORMULA_NOT_FOUND = "فرمول پیدا نشد";

	private final PricingFormulaRepository repository;
	private final SpelPricingEngine spelPricingEngine;

	@Transactional
	@Override
	public PricingFormulaDto save(PricingFormulaDto dto) {
		if (dto.getId() == null && repository.findByCode(dto.getCode()).isPresent()) {
			throw new InternalSaleCustomException.ValidationException(
					"کد فرمول تکراری است",
					Collections.singletonList("فرمول با کد " + dto.getCode() + " قبلاً ثبت شده است")
			);
		}
		validateDateConflicts(dto);
		PricingFormulaModel model = new PricingFormulaModel();
		mapDtoToModel(dto, model);
		PricingFormulaModel saved = repository.save(model);
		spelPricingEngine.registerCustomFormula(saved.getCode(), saved.getSpelExpression());
		return mapModelToDto(saved);
	}

	@Transactional
	@Override
	public PricingFormulaDto update(Long id, PricingFormulaDto dto) {
		PricingFormulaModel model = repository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرمول پیدا نشد"));
		dto.setId(id);
		validateDateConflicts(dto);
		mapDtoToModel(dto, model);
		PricingFormulaModel saved = repository.save(model);
		spelPricingEngine.registerCustomFormula(saved.getCode(), saved.getSpelExpression());
		return mapModelToDto(saved);
	}

	private void validateDateConflicts(PricingFormulaDto dto) {
		if (isBlank(dto.getTargetEntity()) || isBlank(dto.getTargetField())) {
			return;
		}
		// فرمول‌های شرطی می‌توانند در یک بازه تاریخی هم‌زمان برای یک فیلد تعریف شوند؛
		// یکتایی تطبیق شرط در زمان اجرا بررسی می‌شود.
		if (!isBlank(dto.getConditionExpression())) {
			return;
		}
		List<PricingFormulaModel> candidates = repository.findAll().stream()
				.filter(f -> Boolean.TRUE.equals(f.getActive()))
				.filter(f -> isBlank(f.getConditionExpression()))
				.filter(f -> dto.getTargetEntity().trim().equalsIgnoreCase(f.getTargetEntity()))
				.filter(f -> dto.getTargetField().trim().equalsIgnoreCase(f.getTargetField()))
				.filter(f -> dto.getId() == null || !dto.getId().equals(f.getId()))
				.collect(Collectors.toList());

		for (PricingFormulaModel existing : candidates) {
			// چک همپوشانی بازه‌های تاریخی (با در نظر گرفتن اینکه endDate می‌تواند null باشد)
			boolean overlap = doesDateRangeOverlap(dto.getStartDate(), dto.getEndDate(), existing.getStartDate(), existing.getEndDate());
			if (overlap) {
				throw new InternalSaleCustomException.ValidationException(
						"تداخل تاریخی در فرمول‌ها",
						Collections.singletonList("برای موجودیت [" + dto.getTargetEntity() + "] و فیلد [" + dto.getTargetField() +
								"] در این بازه تاریخی فرمول فعال دیگری (" + existing.getCode() + ") وجود دارد. وجود بیش از یک فرمول مجاز نیست.")
				);
			}
		}
	}

	private boolean doesDateRangeOverlap(java.util.Date start1, java.util.Date end1, java.util.Date start2, java.util.Date end2) {
		long s1 = start1 != null ? start1.getTime() : Long.MIN_VALUE;
		long e1 = end1 != null ? end1.getTime() : Long.MAX_VALUE;
		long s2 = start2 != null ? start2.getTime() : Long.MIN_VALUE;
		long e2 = end2 != null ? end2.getTime() : Long.MAX_VALUE;

		return s1 <= e2 && s2 <= e1;
	}

	@Transactional(readOnly = true)
	@Override
	public List<PricingFormulaDto> findActiveFormulas(String targetEntity, String targetField, java.util.Date targetDate) {
		java.util.Date checkDate = truncateToDay(targetDate != null ? targetDate : new java.util.Date());
		List<PricingFormulaModel> formulas = repository.findActiveFormulasByEntityFieldAndDate(targetEntity, targetField, checkDate);
		return formulas.stream().map(this::mapModelToDto).collect(Collectors.toList());
	}

	@Transactional(readOnly = true)
	@Override
	public List<PricingFormulaDto> findReadyFormulas(java.util.Date targetDate) {
		java.util.Date checkDate = truncateToDay(targetDate != null ? targetDate : new java.util.Date());
		List<PricingFormulaModel> formulas = repository.findActiveReadyFormulas(checkDate);
		return formulas.stream().map(this::mapModelToDto).collect(Collectors.toList());
	}

	private java.util.Date truncateToDay(java.util.Date date) {
		java.util.Calendar cal = java.util.Calendar.getInstance();
		cal.setTime(date);
		cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
		cal.set(java.util.Calendar.MINUTE, 0);
		cal.set(java.util.Calendar.SECOND, 0);
		cal.set(java.util.Calendar.MILLISECOND, 0);
		return cal.getTime();
	}

	@Override
	public Map<String, String> resolveFieldFormulas(List<PricingFormulaDto> formulas, PricingContext context) {
		Map<String, String> resolved = new LinkedHashMap<>();
		if (formulas == null || formulas.isEmpty()) {
			return resolved;
		}
		Map<String, List<PricingFormulaDto>> byField = formulas.stream()
				.filter(f -> !isBlank(f.getTargetField()) && !isBlank(f.getSpelExpression()))
				.collect(Collectors.groupingBy(PricingFormulaDto::getTargetField, LinkedHashMap::new, Collectors.toList()));

		for (Map.Entry<String, List<PricingFormulaDto>> entry : byField.entrySet()) {
			String field = entry.getKey();
			List<PricingFormulaDto> matched = new ArrayList<>();
			for (PricingFormulaDto candidate : entry.getValue()) {
				if (spelPricingEngine.evaluateCondition(candidate.getConditionExpression(), context)) {
					matched.add(candidate);
				}
			}
			if (matched.size() > 1) {
				String codes = matched.stream().map(PricingFormulaDto::getCode).collect(Collectors.joining(", "));
				throw new InternalSaleCustomException.ValidationException(
						"تداخل شرط در فرمول‌ها",
						Collections.singletonList("برای فیلد [" + field + "] بیش از یک فرمول با شرایط فعلی تطبیق پیدا کرد: " + codes)
				);
			}
			if (matched.size() == 1) {
				resolved.put(field, matched.get(0).getSpelExpression());
			}
		}
		return resolved;
	}

	private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private String normalizeBlankToNull(String value) {
		return isBlank(value) ? null : value.trim();
	}

	@Transactional(readOnly = true)
	@Override
	public PricingFormulaDto findById(Long id) {
		return repository.findById(id)
				.map(this::mapModelToDto)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرمول پیدا نشد"));
	}

	@Transactional(readOnly = true)
	@Override
	public PricingFormulaDto findByCode(String code) {
		return repository.findByCode(code)
				.map(this::mapModelToDto)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرمول پیدا نشد"));
	}

	@Transactional(readOnly = true)
	@Override
	public List<PricingFormulaDto> findAll() {
		return repository.findAll().stream()
				.map(this::mapModelToDto)
				.collect(Collectors.toList());
	}

	@Transactional
	@Override
	public void delete(Long id) {
		if (!repository.existsById(id)) {
			throw new InternalSaleCustomException.ResourceNotFoundException(MSG_FORMULA_NOT_FOUND);
		}
		repository.deleteById(id);
	}

	@Override
	public BigDecimal evaluateFormula(String formulaCode, PricingContext context) {
		return evaluateFormula(formulaCode, context, null);
	}

	@Override
	public BigDecimal evaluateFormula(String formulaCode, PricingContext context, java.util.Date targetDate) {
		// ثبت تمام فرمول‌های معتبر دیتابیس در موتور SpEL
		repository.findAll().forEach(f -> {
			if (Boolean.TRUE.equals(f.getActive())) {
				if (targetDate == null || isDateValid(f, targetDate)) {
					spelPricingEngine.registerCustomFormula(f.getCode(), f.getSpelExpression());
				}
			}
		});

		PricingFormulaModel formula = repository.findByCodeAndActiveTrue(formulaCode)
				.orElse(null);
		if (formula != null) {
			if (targetDate != null && !isDateValid(formula, targetDate)) {
				throw new InternalSaleCustomException.ValidationException(
						"عدم اعتبار تاریخ فرمول",
						Collections.singletonList("فرمول با کد " + formulaCode + " در تاریخ مشخص شده معتبر نیست")
				);
			}
			return spelPricingEngine.calculate(formula.getSpelExpression(), context, true);
		}
		return spelPricingEngine.calculate(formulaCode, context);
	}

	private boolean isDateValid(PricingFormulaModel formula, java.util.Date checkDate) {
		if (formula.getStartDate() != null && formula.getStartDate().after(checkDate)) {
			return false;
		}
		return formula.getEndDate() == null || !formula.getEndDate().before(checkDate);
	}

	@Override
	public BigDecimal evaluateCustomExpression(String spelExpression, Map<String, Object> parameters) {
		PricingContext context = new PricingContext();
		if (parameters != null) {
			parameters.forEach((key, val) -> {
				if (val instanceof Number) {
					BigDecimal bd = new BigDecimal(val.toString());
					switch (key) {
						case "usdToIrr" -> context.setUsdToIrr(bd);
						case "lmeCopperPrice" -> context.setLmeCopperPrice(bd);
						case "goldPrice" -> context.setGoldPrice(bd);
						case "silverPrice" -> context.setSilverPrice(bd);
						case "seleniumPrice" -> context.setSeleniumPrice(bd);
						case "molybdenumPrice" -> context.setMolybdenumPrice(bd);
						case "poundToKg" -> context.setPoundToKg(bd);
						case "troyOunceToGram" -> context.setTroyOunceToGram(bd);
						case "platinumPrice" -> context.setPlatinumPrice(bd);
						case "palladiumPrice" -> context.setPalladiumPrice(bd);
						case "moDecimal", "moPercent" -> context.setMoDecimal(bd);
						case "auDecimal", "auPercent" -> context.setAuDecimal(bd);
						case "agDecimal", "agPercent" -> context.setAgDecimal(bd);
						case "seDecimal", "sePercent" -> context.setSeDecimal(bd);
						case "ptDecimal", "ptPercent" -> context.setPtDecimal(bd);
						case "pdDecimal", "pdPercent" -> context.setPdDecimal(bd);
						case "h2oPercent" -> context.setH2oPercent(bd);
						case "oilPercent" -> context.setOilPercent(bd);
						case "discount" -> context.setDiscount(bd);
						case "smeltingCost" -> context.setSmeltingCost(bd);
						case "refiningCost" -> context.setRefiningCost(bd);
						default -> context.getItemData().put(key, bd);
					}
				} else if (val != null) {
					context.getItemData().put(key, val);
				}
			});
		}
		return spelPricingEngine.calculate(spelExpression, context, false);
	}

	@Override
	public List<FormulaVariableMetadataDto> getFormulaVariablesMetadata() {
		List<FormulaVariableMetadataDto> list = new ArrayList<>();

		// ۱. اقلام ردیف آنالیز
		List<FormulaVariableMetadataDto.FieldInfo> qcItemFields = Arrays.asList(
				FormulaVariableMetadataDto.FieldInfo.builder().name("cuPct").title("عیار مس (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("moPct").title("عیار مولیبدن (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("moisturePct").title("درصد رطوبت (H2O %)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("oilPct").title("درصد روغن (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("auPct").title("عیار طلا (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("agPct").title("عیار نقره (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("sePct").title("عیار سلنیوم (%)").type("BigDecimal").unit("%").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("ptPpm").title("عیار پلاتین (PPM)").type("BigDecimal").unit("ppm").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("pdPpm").title("عیار پالادیوم (PPM)").type("BigDecimal").unit("ppm").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("grossWetWeight").title("وزن ناخالص مرطوب").type("BigDecimal").unit("kg").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("netDryWeight").title("وزن خالص خشک").type("BigDecimal").unit("kg").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("fractionDeduction").title("کسورات و جریمه پلکانی مس").type("BigDecimal").unit("%").targetCalculated(true).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("pricePerKgBarrel").title("قیمت هر کیلوگرم بشکه").type("BigDecimal").unit("ریال").targetCalculated(true).build()
		);
		list.add(FormulaVariableMetadataDto.builder()
				.category("QC_ANALYSIS_ITEM")
				.categoryTitle("اقلام و عیارهای ردیف آنالیز آزمایشگاه")
				.fields(qcItemFields)
				.build());

		// ۲. اطلاعات مستر نامه آنالیز
		List<FormulaVariableMetadataDto.FieldInfo> qcMasterFields = Arrays.asList(
				FormulaVariableMetadataDto.FieldInfo.builder().name("commodityCode").title("کد کالا / نماد بورسی").type("String").unit(null).targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("commodityName").title("نام فارسی کالا").type("String").unit(null).targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("qcIndicatorNo").title("شماره اندیکاتور نامه").type("String").unit(null).targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("persianOfferDate").title("تاریخ عرضه در بورس (شمسی)").type("String").unit(null).targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("loadingPlace").title("محل بارگیری").type("String").unit(null).targetCalculated(false).build()
		);
		list.add(FormulaVariableMetadataDto.builder()
				.category("QC_ANALYSIS_MASTER")
				.categoryTitle("اطلاعات مستر نامه آزمایشگاه")
				.fields(qcMasterFields)
				.build());

		// ۳. نرخ‌های تسعیر و ارز روز
		List<FormulaVariableMetadataDto.FieldInfo> currencyFields = Arrays.asList(
				FormulaVariableMetadataDto.FieldInfo.builder().name("usdToIrr").title("نرخ تسعیر دلار به ریال (فروش نیما/سنا)").type("BigDecimal").unit("ریال").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("eurToIrr").title("نرخ تسعیر یورو به ریال").type("BigDecimal").unit("ریال").targetCalculated(false).build()
		);
		list.add(FormulaVariableMetadataDto.builder()
				.category("PRICING_CURRENCY")
				.categoryTitle("نرخ‌های روزانه ارز و تسعیر")
				.fields(currencyFields)
				.build());

		// ۴. شاخص‌های جهانی کالاها و فلزات
		List<FormulaVariableMetadataDto.FieldInfo> commodityFields = Arrays.asList(
				FormulaVariableMetadataDto.FieldInfo.builder().name("lmeCopperPrice").title("قیمت مس بورس فلزات لندن LME").type("BigDecimal").unit("USD/MT").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("molybdenumPrice").title("قیمت جهانی مولیبدن").type("BigDecimal").unit("USD/lb").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("goldPrice").title("قیمت جهانی طلا").type("BigDecimal").unit("USD/oz").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("silverPrice").title("قیمت جهانی نقره").type("BigDecimal").unit("USD/oz").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("seleniumPrice").title("قیمت جهانی سلنیوم").type("BigDecimal").unit("USD/lb").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("platinumPrice").title("قیمت جهانی پلاتین").type("BigDecimal").unit("USD/oz").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("palladiumPrice").title("قیمت جهانی پالادیوم").type("BigDecimal").unit("USD/oz").targetCalculated(false).build()
		);
		list.add(FormulaVariableMetadataDto.builder()
				.category("PRICING_COMMODITY")
				.categoryTitle("شاخص‌های جهانی قیمت فلزات و کالاها")
				.fields(commodityFields)
				.build());

		// ۵. ثوابت و ضرایب سیستم
		List<FormulaVariableMetadataDto.FieldInfo> constantFields = Arrays.asList(
				FormulaVariableMetadataDto.FieldInfo.builder().name("poundToKg").title("ضریب تبدیل پوند به کیلوگرم (2.20462262)").type("BigDecimal").unit("kg/lb").targetCalculated(false).build(),
				FormulaVariableMetadataDto.FieldInfo.builder().name("troyOunceToGram").title("ضریب تبدیل تروی اونس به گرم (31.1034768)").type("BigDecimal").unit("g/oz").targetCalculated(false).build()
		);
		list.add(FormulaVariableMetadataDto.builder()
				.category("PRICING_CONSTANTS")
				.categoryTitle("ثوابت و ضرایب تبدیل متالورژیکی")
				.fields(constantFields)
				.build());

		return list;
	}

	private void mapDtoToModel(PricingFormulaDto dto, PricingFormulaModel model) {
		model.setCode(dto.getCode());
		model.setName(dto.getName());
		model.setSpelExpression(dto.getSpelExpression());
		model.setConditionExpression(normalizeBlankToNull(dto.getConditionExpression()));
		model.setDescription(dto.getDescription());
		model.setTargetEntity(normalizeBlankToNull(dto.getTargetEntity()));
		model.setTargetField(normalizeBlankToNull(dto.getTargetField()));
		model.setStartDate(dto.getStartDate());
		model.setEndDate(dto.getEndDate());
		if (dto.getActive() != null) {
			model.setActive(dto.getActive());
		}
	}

	private PricingFormulaDto mapModelToDto(PricingFormulaModel model) {
		return new PricingFormulaDto()
				.setId(model.getId())
				.setCode(model.getCode())
				.setName(model.getName())
				.setSpelExpression(model.getSpelExpression())
				.setConditionExpression(model.getConditionExpression())
				.setDescription(model.getDescription())
				.setActive(model.getActive())
				.setTargetEntity(model.getTargetEntity())
				.setTargetField(model.getTargetField())
				.setStartDate(model.getStartDate())
				.setEndDate(model.getEndDate())
				.setCreatedDate(model.getCreatedDate())
				.setLastModifiedDate(model.getLastModifiedDate())
				.setCreatedBy(model.getCreatedBy())
				.setLastModifiedBy(model.getLastModifiedBy());
	}
}
