package com.nicico.internal.sales.pricing.service;

import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pricing.model.PricingCommodityModel;
import com.nicico.internal.sales.pricing.model.PricingCurrencyModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisItemModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisMasterModel;
import com.nicico.internal.sales.pricing.repository.PricingCommodityRepository;
import com.nicico.internal.sales.pricing.repository.PricingCurrencyRepository;
import com.nicico.internal.sales.pricing.repository.QCAnalysisItemRepository;
import com.nicico.internal.sales.pricing.repository.QCAnalysisMasterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImeOfferingExcelExportServiceImpl implements ImeOfferingExcelExportService {
	private static final String MSG_ANALYSIS_NOT_FOUND = "نامه آنالیز مورد نظر یافت نشد";
	private static final String MSG_ANALYSIS_NO_ITEMS = "نامه آنالیز فاقد ردیف‌های آزمایشی است";
	private static final String MSG_PERSIAN_DATE_REQUIRED = "تاریخ عرضه شمسی الزامی است";
	private static final String MSG_NO_ANALYSIS_FOR_DATE = "هیچ نامه آنالیزی برای تاریخ عرضه %s یافت نشد";
	private static final String MSG_ANALYSES_NO_ITEMS = "نامه‌های آنالیز تاریخ %s فاقد ردیف می‌باشند";

	private static final BigDecimal DEFAULT_BARREL_WEIGHT_KG = BigDecimal.valueOf(17);
	private static final BigDecimal DEFAULT_BARREL_SURCHARGE_PER_KG = BigDecimal.valueOf(145765);
	private static final BigDecimal VAT_RATE = BigDecimal.valueOf(0.10); // نرخ مالیات ارزش افزوده ۱۰٪
	private static final BigDecimal ZERO = BigDecimal.ZERO;
	private static final BigDecimal ONE = BigDecimal.ONE;

	private final QCAnalysisMasterRepository masterRepository;
	private final QCAnalysisItemRepository itemRepository;
	private final PricingCurrencyRepository pricingCurrencyRepository;
	private final PricingCommodityRepository pricingCommodityRepository;

	@Override
	@Transactional(readOnly = true)
	public byte[] exportImeOfferingExcel(Long masterId, BigDecimal competitionPct) throws IOException {
		QCAnalysisMasterModel master = masterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_ANALYSIS_NOT_FOUND));

		List<QCAnalysisItemModel> items = itemRepository.findByAnalysisMasterIdOrderByRowNoAsc(masterId);
		if (items.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_ANALYSIS_NO_ITEMS);
		}

		return generateExcelFromMastersAndItems(Collections.singletonList(master), items, competitionPct, "قیمتگذاری لاتهای عرضه شده");
	}

	@Override
	@Transactional(readOnly = true)
	public byte[] exportImeOfferingExcelByOfferDate(String persianOfferDate, BigDecimal competitionPct) throws IOException {
		if (persianOfferDate == null || persianOfferDate.isBlank()) {
			throw new InternalSaleCustomException.ValidationException(MSG_PERSIAN_DATE_REQUIRED);
		}

		List<QCAnalysisMasterModel> masters = masterRepository.findByPersianOfferDateOrderByRegisterDateAsc(persianOfferDate);
		if (masters.isEmpty()) {
			throw new InternalSaleCustomException.ResourceNotFoundException(String.format(MSG_NO_ANALYSIS_FOR_DATE, persianOfferDate));
		}

		List<QCAnalysisItemModel> allItems = new ArrayList<>();
		for (QCAnalysisMasterModel m : masters) {
			List<QCAnalysisItemModel> items = itemRepository.findByAnalysisMasterIdOrderByRowNoAsc(m.getId());
			allItems.addAll(items);
		}

		if (allItems.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(String.format(MSG_ANALYSES_NO_ITEMS, persianOfferDate));
		}

		return generateExcelFromMastersAndItems(masters, allItems, competitionPct, "عرضه بورس کالا - " + persianOfferDate.replace("/", "-"));
	}

	private byte[] generateExcelFromMastersAndItems(
			List<QCAnalysisMasterModel> masters,
			List<QCAnalysisItemModel> items,
			BigDecimal competitionPct,
			String sheetTitle) throws IOException {

		BigDecimal compPct = competitionPct != null ? competitionPct : ZERO;
		QCAnalysisMasterModel sampleMaster = masters.get(0);

		BigDecimal usdRate = fetchUsdRate(sampleMaster);
		BigDecimal commodityRate = fetchCommodityRate(sampleMaster);

		try (XSSFWorkbook workbook = new XSSFWorkbook()) {
			Sheet sheet = workbook.createSheet(sheetTitle);
			sheet.setRightToLeft(true);

			CellStyle headerStyle = createHeaderStyle(workbook);
			CellStyle dataStyle = createDataStyle(workbook);
			CellStyle numberStyle = createNumberStyle(workbook);
			CellStyle currencyStyle = createCurrencyStyle(workbook);

			// عناوین ستون‌ها دقیقاً منطبق بر شیت رسمی اکسل امور فروش و صورت‌های عرضه بورس
			String[] headers = {
					"تاریخ عرضه",
					"شماره اندیکاتور نامه",
					"محل بارگیری",
					"ردیف",
					"شماره لات",
					"وزن عرضه (تن)",
					"وزن خالص واقعی (کیلوگرم)",
					"Mo%",
					"Cu%",
					"S%",
					"Pb%",
					"نرخ تسعیر ارز (ریال)",
					"شاخص جهانی (USD)",
					"ضریب تعدیل",
					"قیمت واحد پایه (ریال)",
					"بهای سرشکن بشکه در هر کیلو (ریال)",
					"قیمت پایه با احتساب بشکه (ریال)",
					"میانگین قیمت روز عرضه (ریال)",
					"درصد رقابت تابلوی بورس",
					"قیمت نهایی با رقابت (ریال)",
					"ارزش ناخالص محموله بدون مالیات (ریال)",
					"مالیات و عوارض ارزش افزوده (۱۰٪)",
					"ارزش کل معامله با ارزش افزوده (ریال)"
			};

			Row headerRow = sheet.createRow(0);
			for (int i = 0; i < headers.length; i++) {
				Cell cell = headerRow.createCell(i);
				cell.setCellValue(headers[i]);
				cell.setCellStyle(headerStyle);
			}

			// محاسبه میانگین قیمت پایه لات‌ها
			BigDecimal totalPrice = ZERO;
			int priceCount = 0;
			for (QCAnalysisItemModel item : items) {
				BigDecimal unitPrice = item.getPricePerKgBarrel() != null
						? item.getPricePerKgBarrel()
						: (item.getProposedBasePrice() != null ? item.getProposedBasePrice() : ZERO);
				if (unitPrice.compareTo(ZERO) > 0) {
					totalPrice = totalPrice.add(unitPrice);
					priceCount++;
				}
			}
			BigDecimal avgPrice = priceCount > 0
					? totalPrice.divide(BigDecimal.valueOf(priceCount), 0, RoundingMode.HALF_UP)
					: ZERO;

			int rowIndex = 1;
			for (QCAnalysisItemModel item : items) {
				Row row = sheet.createRow(rowIndex++);

				QCAnalysisMasterModel parentMaster = masters.stream()
						.filter(m -> m.getId().equals(item.getAnalysisMasterId()))
						.findFirst()
						.orElse(sampleMaster);

				BigDecimal basePrice = item.getPricePerKgBarrel() != null
						? item.getPricePerKgBarrel()
						: (item.getProposedBasePrice() != null ? item.getProposedBasePrice() : ZERO);

				BigDecimal barrelSurcharge = DEFAULT_BARREL_SURCHARGE_PER_KG;
				BigDecimal priceWithBarrel = basePrice.add(barrelSurcharge);

				BigDecimal multiplier = ONE.add(compPct.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
				BigDecimal finalUnitPrice = priceWithBarrel.multiply(multiplier).setScale(0, RoundingMode.HALF_UP);

				BigDecimal actualKg = item.getActualWeightKg() != null
						? item.getActualWeightKg()
						: (item.getNetDryWeight() != null ? item.getNetDryWeight() : BigDecimal.valueOf(2980));

				BigDecimal grossValue = actualKg.multiply(finalUnitPrice).setScale(0, RoundingMode.HALF_UP);
				BigDecimal vatAmount = grossValue.multiply(VAT_RATE).setScale(0, RoundingMode.HALF_UP);
				BigDecimal totalContractValue = grossValue.add(vatAmount);

				// ۱. تاریخ عرضه
				Cell c0 = row.createCell(0);
				c0.setCellValue(parentMaster.getPersianOfferDate() != null ? parentMaster.getPersianOfferDate() : "-");
				c0.setCellStyle(dataStyle);

				// ۲. شماره اندیکاتور نامه
				Cell c1 = row.createCell(1);
				c1.setCellValue(parentMaster.getQcIndicatorNo() != null ? parentMaster.getQcIndicatorNo() : "-");
				c1.setCellStyle(dataStyle);

				// ۳. محل بارگیری
				Cell c2 = row.createCell(2);
				c2.setCellValue(parentMaster.getLoadingPlace() != null ? parentMaster.getLoadingPlace() : "-");
				c2.setCellStyle(dataStyle);

				// ۴. ردیف
				Cell c3 = row.createCell(3);
				c3.setCellValue(item.getRowNo() != null ? item.getRowNo() : rowIndex - 1);
				c3.setCellStyle(dataStyle);

				// ۵. شماره لات / بازه بشکه
				Cell c4 = row.createCell(4);
				String lotDisplay = item.getLotNo() != null && !item.getLotNo().isBlank()
						? item.getLotNo()
						: (item.getFromBarrelNo() != null ? String.valueOf(item.getFromBarrelNo()) : "-");
				c4.setCellValue(lotDisplay);
				c4.setCellStyle(dataStyle);

				// ۶. وزن عرضه (تن)
				Cell c5 = row.createCell(5);
				c5.setCellValue(item.getOfferLotWeightMt() != null ? item.getOfferLotWeightMt().doubleValue() : 3.0);
				c5.setCellStyle(numberStyle);

				// ۷. وزن واقعی (کیلوگرم)
				Cell c6 = row.createCell(6);
				c6.setCellValue(actualKg.doubleValue());
				c6.setCellStyle(numberStyle);

				// ۸ الی ۱۱. عیارها Mo%, Cu%, S%, Pb%
				Cell c7 = row.createCell(7);
				c7.setCellValue(item.getMoPct() != null ? item.getMoPct().doubleValue() : 0.0);
				c7.setCellStyle(numberStyle);

				Cell c8 = row.createCell(8);
				c8.setCellValue(item.getCuPct() != null ? item.getCuPct().doubleValue() : 0.0);
				c8.setCellStyle(numberStyle);

				Cell c9 = row.createCell(9);
				c9.setCellValue(item.getSPct() != null ? item.getSPct().doubleValue() : 0.0);
				c9.setCellStyle(numberStyle);

				Cell c10 = row.createCell(10);
				c10.setCellValue(item.getPbPct() != null ? item.getPbPct().doubleValue() : 0.0);
				c10.setCellStyle(numberStyle);

				// ۱۲. نرخ تسعیر ارز
				Cell c11 = row.createCell(11);
				c11.setCellValue(usdRate.doubleValue());
				c11.setCellStyle(currencyStyle);

				// ۱۳. شاخص جهانی
				Cell c12 = row.createCell(12);
				c12.setCellValue(commodityRate.doubleValue());
				c12.setCellStyle(numberStyle);

				// ۱۴. ضریب تعدیل (مثلاً 0.95 طبق اکسل رسمی اکسید)
				Cell c13 = row.createCell(13);
				c13.setCellValue(0.95);
				c13.setCellStyle(numberStyle);

				// ۱۵. قیمت واحد پایه
				Cell c14 = row.createCell(14);
				c14.setCellValue(basePrice.doubleValue());
				c14.setCellStyle(currencyStyle);

				// ۱۶. بهای سرشکن بشکه
				Cell c15 = row.createCell(15);
				c15.setCellValue(barrelSurcharge.doubleValue());
				c15.setCellStyle(currencyStyle);

				// ۱۷. قیمت پایه با احتساب بشکه
				Cell c16 = row.createCell(16);
				c16.setCellValue(priceWithBarrel.doubleValue());
				c16.setCellStyle(currencyStyle);

				// ۱۸. میانگین قیمت روز عرضه
				Cell c17 = row.createCell(17);
				c17.setCellValue(avgPrice.doubleValue());
				c17.setCellStyle(currencyStyle);

				// ۱۹. درصد رقابت
				Cell c18 = row.createCell(18);
				c18.setCellValue(compPct.doubleValue());
				c18.setCellStyle(numberStyle);

				// ۲۰. قیمت نهایی با رقابت
				Cell c19 = row.createCell(19);
				c19.setCellValue(finalUnitPrice.doubleValue());
				c19.setCellStyle(currencyStyle);

				// ۲۱. ارزش ناخالص محموله بدون مالیات
				Cell c20 = row.createCell(20);
				c20.setCellValue(grossValue.doubleValue());
				c20.setCellStyle(currencyStyle);

				// ۲۲. مالیات و عوارض ارزش افزوده ۱۰٪
				Cell c21 = row.createCell(21);
				c21.setCellValue(vatAmount.doubleValue());
				c21.setCellStyle(currencyStyle);

				// ۲۳. ارزش کل معامله با ارزش افزوده
				Cell c22 = row.createCell(22);
				c22.setCellValue(totalContractValue.doubleValue());
				c22.setCellStyle(currencyStyle);
			}

			for (int i = 0; i < headers.length; i++) {
				sheet.autoSizeColumn(i);
			}

			try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
				workbook.write(out);
				return out.toByteArray();
			}
		}
	}

	private BigDecimal fetchUsdRate(QCAnalysisMasterModel master) {
		if (master.getOfferDate() != null) {
			Optional<PricingCurrencyModel> cur = pricingCurrencyRepository.findByShortDate(master.getOfferDate());
			if (cur.isPresent() && cur.get().getUsdIrrSell() != null) {
				return cur.get().getUsdIrrSell();
			}
		}
		if (master.getPersianOfferDate() != null) {
			Optional<PricingCurrencyModel> cur = pricingCurrencyRepository.findByPersianShortDate(master.getPersianOfferDate());
			if (cur.isPresent() && cur.get().getUsdIrrSell() != null) {
				return cur.get().getUsdIrrSell();
			}
		}
		return pricingCurrencyRepository.findTopByOrderByShortDateDesc()
				.map(PricingCurrencyModel::getUsdIrrSell)
				.orElse(BigDecimal.valueOf(618000));
	}

	private BigDecimal fetchCommodityRate(QCAnalysisMasterModel master) {
		if (master.getOfferDate() != null) {
			Optional<PricingCommodityModel> comm = pricingCommodityRepository.findByShortDate(master.getOfferDate());
			if (comm.isPresent()) {
				BigDecimal val = extractCommodityPrice(comm.get());
				if (val != null) return val;
			}
		}
		if (master.getPersianOfferDate() != null) {
			Optional<PricingCommodityModel> comm = pricingCommodityRepository.findByPersianShortDate(master.getPersianOfferDate());
			if (comm.isPresent()) {
				BigDecimal val = extractCommodityPrice(comm.get());
				if (val != null) return val;
			}
		}
		return pricingCommodityRepository.findTopByOrderByShortDateDesc()
				.map(this::extractCommodityPrice)
				.orElse(BigDecimal.valueOf(24.0));
	}

	private BigDecimal extractCommodityPrice(PricingCommodityModel comm) {
		if (comm.getMolybdenumLow() != null) {
			return comm.getMolybdenumLow();
		}
		if (comm.getUsdPerMtCu() != null) {
			return comm.getUsdPerMtCu();
		}
		return BigDecimal.valueOf(24.0);
	}

	private CellStyle createHeaderStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
		style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
		style.setAlignment(HorizontalAlignment.CENTER);
		style.setVerticalAlignment(VerticalAlignment.CENTER);
		Font font = workbook.createFont();
		font.setBold(true);
		font.setFontName("Tahoma");
		style.setFont(font);
		return style;
	}

	private CellStyle createDataStyle(Workbook workbook) {
		CellStyle style = workbook.createCellStyle();
		style.setAlignment(HorizontalAlignment.CENTER);
		style.setVerticalAlignment(VerticalAlignment.CENTER);
		Font font = workbook.createFont();
		font.setFontName("Tahoma");
		style.setFont(font);
		return style;
	}

	private CellStyle createNumberStyle(Workbook workbook) {
		CellStyle style = createDataStyle(workbook);
		DataFormat format = workbook.createDataFormat();
		style.setDataFormat(format.getFormat("#,##0.00"));
		return style;
	}

	private CellStyle createCurrencyStyle(Workbook workbook) {
		CellStyle style = createDataStyle(workbook);
		DataFormat format = workbook.createDataFormat();
		style.setDataFormat(format.getFormat("#,##0"));
		return style;
	}
}
