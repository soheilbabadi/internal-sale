package com.nicico.internal.sales.pricing.controller;

import com.nicico.copper.common.domain.criteria.NICICOCriteria;
import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import com.nicico.internal.sales.pricing.dto.QCAnalysisMasterDto;
import com.nicico.internal.sales.pricing.service.ImeOfferingExcelExportService;
import com.nicico.internal.sales.pricing.service.QCAnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@Slf4j
@RestController
@RequestMapping("/api/v1/ins/qc-analysis")
@PreAuthorize("@secUtil.hasAuthority('R_INS_PRICING')")
@RequiredArgsConstructor
@Tag(name = "QC Analysis", description = "مدیریت و ثبت نامه‌های آنالیز کنترل کیفیت و آزمایشگاه (قبل عرضه، بعد عرضه و اصلاحی)")
public class QCAnalysisController {

	private final QCAnalysisService service;
	private final ImeOfferingExcelExportService imeOfferingExcelExportService;

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PostMapping("/save")
	@Operation(summary = "ثبت یا ویرایش نامه آنالیز آزمایشگاه", description = "ایجاد یا به‌روزرسانی مستر نامه و ردیف‌های عیار به صورت تراکنشی")
	public ResponseEntity<QCAnalysisMasterDto.Info> save(@Valid @RequestBody QCAnalysisMasterDto.SaveRequest request) {
		QCAnalysisMasterDto.Info response = service.save(request);
		return new ResponseEntity<>(response, HttpStatus.CREATED);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PostMapping("/master")
	@Operation(summary = "ثبت مجزای مستر نامه آنالیز", description = "ایجاد تنها اطلاعات مستر نامه بدون وابستگی به آیتم‌ها")
	public ResponseEntity<QCAnalysisMasterDto.Info> createMaster(@Valid @RequestBody QCAnalysisMasterDto.SaveRequest request) {
		QCAnalysisMasterDto.Info response = service.createMaster(request);
		return new ResponseEntity<>(response, HttpStatus.CREATED);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PutMapping("/master/{id}")
	@Operation(summary = "ویرایش مجزای مستر نامه آنالیز", description = "به‌روزرسانی اختصاصی اطلاعات مستر نامه با شناسه")
	public ResponseEntity<QCAnalysisMasterDto.Info> updateMaster(@PathVariable Long id, @Valid @RequestBody QCAnalysisMasterDto.SaveRequest request) {
		QCAnalysisMasterDto.Info response = service.updateMaster(id, request);
		return ResponseEntity.ok(response);
	}

	@PostMapping("/search")
	@Operation(summary = "جستجوی پیشرفته گرید آنالیز", description = "جستجوی نامه‌ها بر اساس کالا، تاریخ، شماره اندیکاتور و مرحله آنالیز")
	public ResponseEntity<SearchDTO.SearchRs<QCAnalysisMasterDto.Info>> search(
			@RequestBody(required = false) SearchDTO.SearchRq request,
			@RequestParam(required = false) MultiValueMap<String, String> criteria) {
		if (criteria != null && !criteria.isEmpty()) {
			request = SearchUtil.createSearchRq(NICICOCriteria.of(criteria));
		}
		SearchDTO.SearchRs<QCAnalysisMasterDto.Info> response = service.search(request);
		return ResponseEntity.ok(response);
	}

	@GetMapping("/{id}")
	@Operation(summary = "دریافت جزئیات نامه با شناسه", description = "بازیابی اطلاعات مستر نامه به همراه ردیف‌های عیار و میانگین‌ها")
	public ResponseEntity<QCAnalysisMasterDto.Info> findById(@PathVariable Long id) {
		return ResponseEntity.ok(service.findById(id));
	}

	@GetMapping("/by-indicator")
	@Operation(summary = "دریافت نامه بر اساس شماره اندیکاتور", description = "جستجوی نامه آزمایشگاه بر اساس شماره اندیکاتور ثبت شده")
	public ResponseEntity<QCAnalysisMasterDto.Info> findByIndicatorNo(@RequestParam String indicatorNo) {
		return ResponseEntity.ok(service.findByIndicatorNo(indicatorNo));
	}

	@PostMapping("/items/search")
	@Operation(summary = "جستجوی آیتم‌های آنالیز", description = "جستجوی ردیف‌های عیار و بشکه‌ها با فیلتر روی analysisMasterId یا مشخصات دیگر")
	public ResponseEntity<SearchDTO.SearchRs<QCAnalysisItemDto>> searchItems(
			@RequestBody(required = false) SearchDTO.SearchRq request,
			@RequestParam(required = false) MultiValueMap<String, String> criteria) {
		if (criteria != null && !criteria.isEmpty()) {
			request = SearchUtil.createSearchRq(NICICOCriteria.of(criteria));
		}
		SearchDTO.SearchRs<QCAnalysisItemDto> response = service.searchItems(request);
		return ResponseEntity.ok(response);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@DeleteMapping("/{id}")
	@Operation(summary = "حذف نامه آنالیز", description = "حذف نامه در صورت عدم استفاده در مراحل بعدی")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/{id}/export-ime-excel")
	@Operation(summary = "خروجی اکسل رسمی عرضه در بورس کالا با شناسه نامه", description = "تولید فایل اکسل رسمی فرمول‌ها و ردیف‌های عرضه بورس با قابلیت دانلود")
	public ResponseEntity<byte[]> exportImeOfferingExcel(
			@PathVariable Long id,
			@RequestParam(required = false) java.math.BigDecimal competitionPct) throws java.io.IOException {
		byte[] excelBytes = imeOfferingExcelExportService.exportImeOfferingExcel(id, competitionPct);
		return ResponseEntity.ok()
				.header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=ime-offering-" + id + ".xlsx")
				.contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.body(excelBytes);
	}

	@GetMapping("/export-ime-excel-by-date")
	@Operation(summary = "خروجی اکسل تجمیعی کلیه نامه‌های عرضه در یک تاریخ", description = "تجمیع تمام نامه‌ها و ردیف‌های عرضه بورس در یک روز مشخص با محاسبه مالیات ارزش افزوده و فرمول‌ها")
	public ResponseEntity<byte[]> exportImeOfferingExcelByDate(
			@RequestParam String offerDate,
			@RequestParam(required = false) java.math.BigDecimal competitionPct) throws java.io.IOException {
		byte[] excelBytes = imeOfferingExcelExportService.exportImeOfferingExcelByOfferDate(offerDate, competitionPct);
		String safeDate = offerDate.replace("/", "-");
		return ResponseEntity.ok()
				.header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=ime-offerings-" + safeDate + ".xlsx")
				.contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.body(excelBytes);
	}

	// ==========================================
	// تفکیک عملیات CRUD برای ردیف‌ها و آیتم‌ها (Detail Items)
	// ==========================================

	@GetMapping("/items/{itemId}")
	@Operation(summary = "دریافت یک آیتم عیار با شناسه", description = "مشاهده جزئیات یک ردیف عیار یا بشکه")
	public ResponseEntity<QCAnalysisItemDto> findItemById(@PathVariable Long itemId) {
		return ResponseEntity.ok(service.findItemById(itemId));
	}


	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PostMapping("/{masterId}/items")
	@Operation(summary = "افزودن و ذخیره ردیف عیار با محاسبه خودکار", description = "ایجاد یک آیتم جدید برای نامه مستر مشخص با محاسبه خودکار فیلدهای دارای فرمول")
	public ResponseEntity<QCAnalysisItemDto> createItem(@PathVariable Long masterId, @Valid @RequestBody QCAnalysisItemDto itemDto) {
		QCAnalysisItemDto created = service.calculateAndSaveItem(masterId, itemDto);
		return new ResponseEntity<>(created, HttpStatus.CREATED);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PostMapping("/items/{masterId}/calculate-and-save")
	@Operation(summary = "محاسبه خودکار نرخ و ذخیره ردیف عیار (نام مستعار جهت backward compatibility)")
	public ResponseEntity<QCAnalysisItemDto> calculateAndSaveItem(@PathVariable Long masterId, @Valid @RequestBody QCAnalysisItemDto itemDto) {
		QCAnalysisItemDto created = service.calculateAndSaveItem(masterId, itemDto);
		return new ResponseEntity<>(created, HttpStatus.CREATED);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@PutMapping("/items/{itemId}")
	@Operation(summary = "ویرایش ردیف عیار", description = "به‌روزرسانی مقادیر و عیارهای یک ردیف مشخص")
	public ResponseEntity<QCAnalysisItemDto> updateItem(@PathVariable Long itemId, @Valid @RequestBody QCAnalysisItemDto itemDto) {
		QCAnalysisItemDto updated = service.updateItem(itemId, itemDto);
		return ResponseEntity.ok(updated);
	}

	@PreAuthorize("@secUtil.hasAuthority('C_INS_PRICING')")
	@DeleteMapping("/items/{itemId}")
	@Operation(summary = "حذف ردیف عیار", description = "حذف یک ردیف مشخص از نامه مستر")
	public ResponseEntity<Void> deleteItem(@PathVariable Long itemId) {
		service.deleteItem(itemId);
		return ResponseEntity.noContent().build();
	}
}
