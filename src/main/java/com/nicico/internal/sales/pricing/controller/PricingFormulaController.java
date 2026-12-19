package com.nicico.internal.sales.pricing.controller;

import com.nicico.internal.sales.pricing.dto.FormulaVariableMetadataDto;
import com.nicico.internal.sales.pricing.dto.PricingFormulaDto;
import com.nicico.internal.sales.pricing.service.PricingFormulaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/ins/pricing/formula")
@PreAuthorize("@secUtil.hasAuthority('R_INS_PRICING')")
@RequiredArgsConstructor
@Tag(name = "Pricing Formula", description = "مدیریت و اجرای فرمول‌های محاسباتی قیمت‌گذاری (SpEL)")
public class PricingFormulaController {

	private final PricingFormulaService service;

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PostMapping("/save")
	@Operation(summary = "ثبت یا ویرایش فرمول قیمت‌گذاری")
	public ResponseEntity<PricingFormulaDto> save(@Valid @RequestBody PricingFormulaDto dto) {
		PricingFormulaDto response = dto.getId() != null ?
				service.update(dto.getId(), dto) : service.save(dto);
		return new ResponseEntity<>(response, HttpStatus.CREATED);
	}

	@GetMapping("/list")
	@Operation(summary = "لیست تمام فرمول‌های تعریف شده")
	public ResponseEntity<List<PricingFormulaDto>> findAll() {
		return ResponseEntity.ok(service.findAll());
	}

	@GetMapping("/active")
	@Operation(summary = "دریافت لیست فرمول‌های فعال بر اساس موجودیت، فیلد هدف و تاریخ")
	public ResponseEntity<List<PricingFormulaDto>> findActive(
			@RequestParam(required = false) String targetEntity,
			@RequestParam(required = false) String targetField,
			@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date date) {
		return ResponseEntity.ok(service.findActiveFormulas(targetEntity, targetField, date));
	}

	@GetMapping("/ready")
	@Operation(summary = "دریافت لیست فرمول‌های آماده (بدون موجودیت و فیلد هدف)")
	public ResponseEntity<List<PricingFormulaDto>> findReady(
			@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") Date date) {
		return ResponseEntity.ok(service.findReadyFormulas(date));
	}

	@GetMapping("/{id}")
	@Operation(summary = "دریافت فرمول با شناسه")
	public ResponseEntity<PricingFormulaDto> findById(@PathVariable Long id) {
		return ResponseEntity.ok(service.findById(id));
	}

	@GetMapping("/by-code")
	@Operation(summary = "دریافت فرمول بر اساس کد")
	public ResponseEntity<PricingFormulaDto> findByCode(@RequestParam String code) {
		return ResponseEntity.ok(service.findByCode(code));
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@DeleteMapping("/{id}")
	@Operation(summary = "حذف فرمول قیمت‌گذاری")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/evaluate")
	@Operation(summary = "ارزیابی و تست فرمول قیمت‌گذاری با پارامترهای ورودی")
	public ResponseEntity<CalculationResponse> evaluate(@RequestBody EvaluationRequest request) {
		BigDecimal result = service.evaluateCustomExpression(request.getSpelExpression(), request.getParameters());
		return ResponseEntity.ok(new CalculationResponse(result));
	}

	@GetMapping("/variables-metadata")
	@Operation(summary = "فهرست متادیتای متغیرهای فرمول برای فرانت‌اند", description = "دسته‌بندی کلیه متغیرها و فیلدهای قابل استفاده در فرمول‌ساز به همراه عنوان فارسی و نوع داده")
	public ResponseEntity<List<FormulaVariableMetadataDto>> getVariablesMetadata() {
		return ResponseEntity.ok(service.getFormulaVariablesMetadata());
	}

	@Data
	public static class EvaluationRequest {
		private String spelExpression;
		private Map<String, Object> parameters;
	}

	public record CalculationResponse(BigDecimal result) {
	}
}
