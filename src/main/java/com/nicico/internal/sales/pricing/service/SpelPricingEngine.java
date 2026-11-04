package com.nicico.internal.sales.pricing.service;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.model.PricingFormulaModel;
import com.nicico.internal.sales.pricing.repository.PricingFormulaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.expression.MapAccessor;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
public class SpelPricingEngine {

	private static final ThreadLocal<StandardEvaluationContext> currentContext = new ThreadLocal<>();
	private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("\\b[a-zA-Z_][a-zA-Z0-9_]*\\b");
	private static final Set<String> RESERVED_KEYWORDS = Set.of(
			"and", "or", "not", "eq", "ne", "lt", "gt", "le", "ge", "div", "mod", "true", "false", "null", "instanceof", "new", "round", "formula"
	);
	private final ExpressionParser parser = new SpelExpressionParser();
	private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>();
	private final Map<String, String> customFormulas = new ConcurrentHashMap<>();
	private final PricingFormulaRepository pricingFormulaRepository;

	public SpelPricingEngine(@Lazy PricingFormulaRepository pricingFormulaRepository) {
		this.pricingFormulaRepository = pricingFormulaRepository;
	}


	public SpelPricingEngine() {
		this.pricingFormulaRepository = null;
	}

	public static BigDecimal round(BigDecimal value, int scale) {
		return value.setScale(scale, RoundingMode.HALF_UP);
	}

	public static BigDecimal evaluateFormulaByCode(String code) {
		StandardEvaluationContext context = currentContext.get();
		if (context == null) {
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت",
					new ArrayList<>(Collections.singleton("کانتکست ارزیابی در ترد جاری یافت نشد")));
		}
		SpelPricingEngine engine = (SpelPricingEngine) context.lookupVariable("pricingEngine");
		if (engine == null) {
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت",
					new ArrayList<>(Collections.singleton("موتور قیمت‌گذاری در کانتکست یافت نشد")));
		}
		String formulaExpr = engine.customFormulas.get(code);
		if (formulaExpr == null && engine.pricingFormulaRepository != null) {
			PricingFormulaModel dbModel = engine.pricingFormulaRepository.findByCodeAndActiveTrue(code).orElse(null);
			if (dbModel != null && dbModel.getSpelExpression() != null) {
				formulaExpr = dbModel.getSpelExpression();
				engine.registerCustomFormula(code, formulaExpr);
			}
		}
		if (formulaExpr == null) {
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت",
					new ArrayList<>(Collections.singleton("زیرفرمول با کد " + code + " پیدا نشد")));
		}
		Expression expression = engine.expressionCache.computeIfAbsent(formulaExpr, engine.parser::parseExpression);
		Object result = expression.getValue(context);
		if (result instanceof BigDecimal) {
			return (BigDecimal) result;
		} else if (result instanceof Number) {
			return BigDecimal.valueOf(((Number) result).doubleValue());
		} else {
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت",
					new ArrayList<>(Collections.singleton("نتیجه زیرفرمول " + code + " معتبر نیست")));
		}
	}

	public void registerCustomFormula(String code, String spelExpression) {
		customFormulas.put(code, spelExpression);
		try {
			expressionCache.put(code, parser.parseExpression(spelExpression));
		} catch (Exception e) {
			log.error("خطا در ثبت فرمول پویا {}: {}", code, spelExpression, e);
		}
	}

	public BigDecimal calculate(String formulaKey, PricingContext context) {
		Expression expression = expressionCache.get(formulaKey);
		if (expression == null) {
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت", new ArrayList<>(Collections.singleton("فرمول پیدا نشد")));
		}

		return calculate(expression, context);
	}

	public BigDecimal calculate(String formula, PricingContext context, boolean cacheFormula) {
		Expression expression;
		if (cacheFormula) {
			expression = expressionCache.computeIfAbsent(formula, parser::parseExpression);
		} else {
			expression = parser.parseExpression(formula);
		}

		return calculate(expression, context);
	}

	public BigDecimal calculate(Expression expression, PricingContext context) {
		try {
			Map<String, Object> varMap = new HashMap<>(context.toVariableMap());
			StandardEvaluationContext evalContext = new StandardEvaluationContext(varMap);
			evalContext.addPropertyAccessor(new MapAccessor());
			evalContext.setVariables(varMap);

			evalContext.registerFunction("round",
					SpelPricingEngine.class.getDeclaredMethod("round", BigDecimal.class, int.class));
			evalContext.registerFunction("formula",
					SpelPricingEngine.class.getDeclaredMethod("evaluateFormulaByCode", String.class));
			evalContext.setVariable("pricingEngine", this);

			currentContext.set(evalContext);
			Object result;
			try {
				result = expression.getValue(evalContext);
			} finally {
				currentContext.remove();
			}

			if (result instanceof BigDecimal) {
				return ((BigDecimal) result).setScale(2, RoundingMode.HALF_UP);
			} else if (result instanceof Number) {
				return BigDecimal.valueOf(((Number) result).doubleValue())
						.setScale(2, RoundingMode.HALF_UP);
			} else {
				throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت", new ArrayList<>(Collections.singleton("نتیجه فرمول معتبر نیست: " + result)));
			}

		} catch (Exception e) {
			log.error("خطا در محاسبه فرمول: {}", expression.getExpressionString(), e);
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت", new ArrayList<>(Collections.singleton(e.getMessage())));
		}
	}

	public void updateFormula(String key, String newFormula) {
		try {
			Expression expression = parser.parseExpression(newFormula);
			expressionCache.put(key, expression);
			customFormulas.put(key, newFormula);
			log.info("فرمول {} با موفقیت به روزرسانی شد", key);
		} catch (Exception e) {
			log.error("خطا در به روزرسانی فرمول {}: {}", key, newFormula, e);
			throw new InternalSaleCustomException.ValidationException("خطا در محاسبه قیمت", new ArrayList<>(Collections.singleton(e.getMessage())));
		}
	}

	public boolean validateFormula(String formula, PricingContext sampleContext) {
		try {
			Expression expression = parser.parseExpression(formula);
			calculate(expression, sampleContext);
			return true;
		} catch (Exception e) {
			log.error("فرمول نامعتبر: {}", formula, e);
			return false;
		}
	}

	/**
	 * استخراج متغیرها/فیلدهای استفاده شده در فرمول
	 */
	public Set<String> extractVariableDependencies(String formula) {
		Set<String> variables = new LinkedHashSet<>();
		if (formula == null || formula.isBlank()) return variables;

		Matcher matcher = IDENTIFIER_PATTERN.matcher(formula);
		while (matcher.find()) {
			String token = matcher.group();
			if (!RESERVED_KEYWORDS.contains(token.toLowerCase())) {
				variables.add(token);
			}
		}
		return variables;
	}

	/**
	 * محاسبه بازگشتی فیلدهای وابسته و تشخیص لوپ (Circular Dependency)
	 */
	public void evaluateAndApplyFormulas(
			Object targetObject,
			Map<String, String> fieldToFormulaMap,
			PricingContext baseContext) {

		if (targetObject == null || fieldToFormulaMap == null || fieldToFormulaMap.isEmpty()) {
			return;
		}

		BeanWrapper wrapper = new BeanWrapperImpl(targetObject);
		Map<String, Object> dynamicValues = new HashMap<>();

		// مقداردهی اولیه متغیرهای کانتکست با فیلدهای فعلی آبجکت
		for (java.beans.PropertyDescriptor pd : wrapper.getPropertyDescriptors()) {
			String name = pd.getName();
			if (wrapper.isReadableProperty(name)) {
				Object val = wrapper.getPropertyValue(name);
				if (val != null) {
					dynamicValues.put(name, val);
				}
			}
		}

		Set<String> resolved = new HashSet<>();
		Set<String> visiting = new LinkedHashSet<>();

		for (String targetField : fieldToFormulaMap.keySet()) {
			resolveFieldFormula(targetField, fieldToFormulaMap, dynamicValues, wrapper, baseContext, visiting, resolved);
		}
	}

	private void resolveFieldFormula(
			String field,
			Map<String, String> fieldToFormulaMap,
			Map<String, Object> dynamicValues,
			BeanWrapper wrapper,
			PricingContext baseContext,
			Set<String> visiting,
			Set<String> resolved) {

		if (resolved.contains(field)) {
			return;
		}

		if (visiting.contains(field)) {
			List<String> cycleList = new ArrayList<>(visiting);
			cycleList.add(field);
			throw new InternalSaleCustomException.ValidationException(
					"خطا در ساختار فرمول‌ها",
					Collections.singletonList("در ساختار فرمول‌ها و جایگزینی حلقه (Circular Dependency) موجود است: " + String.join(" -> ", cycleList))
			);
		}

		visiting.add(field);

		String formula = fieldToFormulaMap.get(field);
		if (formula != null) {
			Set<String> dependencies = extractVariableDependencies(formula);
			for (String dep : dependencies) {
				if (fieldToFormulaMap.containsKey(dep)) {
					resolveFieldFormula(dep, fieldToFormulaMap, dynamicValues, wrapper, baseContext, visiting, resolved);
				}
			}

			// ساخت کانتکست با آخرین مقادیر محاسبه شده و ترکیب تمام منابع
			Map<String, Object> mergedItems = new HashMap<>();
			if (baseContext.getItemData() != null) {
				mergedItems.putAll(baseContext.getItemData());
			}
			mergedItems.putAll(dynamicValues);

			PricingContext context = PricingContext.builder()
					.lmeCopperPrice(baseContext.getLmeCopperPrice())
					.goldPrice(baseContext.getGoldPrice())
					.silverPrice(baseContext.getSilverPrice())
					.platinumPrice(baseContext.getPlatinumPrice())
					.palladiumPrice(baseContext.getPalladiumPrice())
					.molybdenumPrice(baseContext.getMolybdenumPrice())
					.seleniumPrice(baseContext.getSeleniumPrice())
					.usdToIrr(baseContext.getUsdToIrr())
					.poundToKg(baseContext.getPoundToKg())
					.troyOunceToGram(baseContext.getTroyOunceToGram())
					.discount(baseContext.getDiscount())
					.smeltingCost(baseContext.getSmeltingCost())
					.refiningCost(baseContext.getRefiningCost())
					.itemData(mergedItems)
					.build();

			BigDecimal result = calculate(formula, context, true);
			dynamicValues.put(field, result);
			log.info("ارزیابی فیلد {} با فرمول {} -> {}", field, formula, result);

			if (wrapper.isWritableProperty(field)) {
				wrapper.setPropertyValue(field, result);
			}
		}

		visiting.remove(field);
		resolved.add(field);
	}
}