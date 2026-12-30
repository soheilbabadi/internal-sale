package com.nicico.internal.sales.reversal.controller;

import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.reversal.service.ReissueCanceledProformaService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/ins/reissue-canceled-proforma")
@PreAuthorize("@secUtil.hasAuthority('C_INS_PROFORMA')")
public class ReissueCanceledProformaController {

	private final ReissueCanceledProformaService reissueCanceledProformaService;

	@Operation(summary = "صدور مجدد پیش فاکتور ابطال شده",
			description = "صدور مجدد پیش فاکتور ابطال شده بر اساس مستر موجود قرارداد؛ ردیف های جدید تولید و روی همان مستر ثبت می شوند و مستر جدیدی ساخته نمی شود")
	@PostMapping
	public ResponseEntity<String> reissueCanceledProforma(@RequestBody ProformaReversalCreateRequest requestDto) {
		log.info("Reissuing canceled proforma for contractNo: {}", requestDto.getContractNo());
		return ResponseEntity.ok(reissueCanceledProformaService.reissueCanceledProforma(requestDto));
	}
}