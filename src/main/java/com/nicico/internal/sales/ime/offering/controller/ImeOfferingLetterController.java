package com.nicico.internal.sales.ime.offering.controller;

import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.ime.offering.dto.ImeOfferingLetterDto;
import com.nicico.internal.sales.ime.offering.service.ImeOfferingLetterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "نامه های عرضه به بورس کالا", description = "مدیریت و ثبت نهایی نامه‌های عرضه بورس کالا و قفل محاسبات")
@RestController
@RequestMapping("/api/v1/ins/ime-offering-letter")
@PreAuthorize("@secUtil.hasAuthority('R_INS_PRICING')")
@RequiredArgsConstructor
public class ImeOfferingLetterController {

	private final ImeOfferingLetterService offeringLetterService;

	@Operation(summary = "ایجاد مستر نامه عرضه جدید")
	@PostMapping("/master")
	public ResponseEntity<ImeOfferingLetterDto.MasterInfo> createMaster(@RequestBody ImeOfferingLetterDto.MasterSaveRequest request) {
		return new ResponseEntity<>(offeringLetterService.createMaster(request), HttpStatus.CREATED);
	}

	@Operation(summary = "دریافت اطلاعات تک ردیف مستر نامه عرضه")
	@GetMapping("/master/get/{id}")
	public ResponseEntity<ImeOfferingLetterDto.MasterInfo> getMaster(@PathVariable Long id) {
		return ResponseEntity.ok(offeringLetterService.getMaster(id));
	}

	@Operation(summary = "جستجوی مسترهای نامه عرضه با پیجینیشن و فیلتر")
	@PostMapping("/master/search")
	public ResponseEntity<SearchDTO.SearchRs<ImeOfferingLetterDto.MasterInfo>> searchMasters(
			@RequestBody(required = false) SearchDTO.SearchRq request,
			@RequestParam(required = false) org.springframework.util.MultiValueMap<String, String> criteria) {
		if (criteria != null && !criteria.isEmpty()) {
			request = com.nicico.copper.common.domain.criteria.SearchUtil.createSearchRq(com.nicico.copper.common.domain.criteria.NICICOCriteria.of(criteria));
		}
		return ResponseEntity.ok(offeringLetterService.searchMasters(request));
	}

	@Operation(summary = "افزودن ردیف به نامه عرضه با ارجاع به ردیف آنالیز آزمایشگاه")
	@PostMapping("/master/{id}/items")
	public ResponseEntity<ImeOfferingLetterDto.ItemInfo> addItem(@PathVariable Long id, @RequestBody ImeOfferingLetterDto.ItemSaveRequest request) {
		return new ResponseEntity<>(offeringLetterService.addItem(id, request), HttpStatus.CREATED);
	}

	@Operation(summary = "جستجوی ردیف‌های نامه عرضه با پیجینیشن و فیلتر (مثلاً با فیلتر offeringMasterId)")
	@PostMapping("/items/search")
	public ResponseEntity<SearchDTO.SearchRs<ImeOfferingLetterDto.ItemInfo>> searchItems(
			@RequestBody(required = false) SearchDTO.SearchRq request,
			@RequestParam(required = false) org.springframework.util.MultiValueMap<String, String> criteria) {
		if (criteria != null && !criteria.isEmpty()) {
			request = com.nicico.copper.common.domain.criteria.SearchUtil.createSearchRq(com.nicico.copper.common.domain.criteria.NICICOCriteria.of(criteria));
		}
		return ResponseEntity.ok(offeringLetterService.searchItems(request));
	}

	@Operation(summary = "ثبت نهایی و قفل محاسبات نامه عرضه")
	@PostMapping("/master/{id}/finalize")
	public ResponseEntity<ImeOfferingLetterDto.MasterInfo> finalizeOfferingLetter(@PathVariable Long id) {
		return ResponseEntity.ok(offeringLetterService.finalizeOfferingLetter(id));
	}
}
