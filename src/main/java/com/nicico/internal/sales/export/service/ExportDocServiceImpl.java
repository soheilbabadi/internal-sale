package com.nicico.internal.sales.export.service;

import com.nicico.copper.common.util.date.DateUtil;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.gaam.repository.GaamRepository;
import com.nicico.internal.sales.goods.repository.GoodsRepository;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.notification.dto.MultipartInputStreamFileResource;
import com.nicico.internal.sales.proforma.dto.DocumentReplacement;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.remittance.enums.IssueSourceType;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import com.nicico.internal.sales.remittance.repository.RemittanceMasterRepository;
import com.nicico.internal.sales.util.TextUtility;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.RequestEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExportDocServiceImpl implements ExportDocService {
	private static final String PROFORMA_NOT_FOUND_MESSAGE = "پیش فاکتور وجود ندارد";
	private static final String PROFORMA_NOT_ISSUABLE_MESSAGE = "فیش واریز نقدی فایل خروجی ندارد";

	private static final String FILE_WRITE_ERROR_MESSAGE = "خطایی در هنگام نوشتن فایل اتفاق افتاد";
	private static final String DECIMAL_FORMAT_PATTERN = "#,###.#####";
	private static final String EMPTY_STRING = "";
	private static final String DEFAULT_PLACEHOLDER = "-";
	private static final String MSG_PROFORMA_CANCELED_EXPORT = "پیش فاکتور با شناسه %s ابطال شده است و نمی‌توان آن را صادر کرد.";
	private static final String MSG_PDF_EMPTY_RESPONSE = "پاسخ خالی از سرویس تبدیل PDF دریافت شد";
	private static final String MSG_GOOD_NOT_FOUND = "کالای مورد نظر وجود ندارد";
	private final DateUtil dateUtil;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ExecutorService executorService = Executors.newCachedThreadPool();
	private final RestTemplate restTemplate;
	private final DecimalFormat formatter = new DecimalFormat(DECIMAL_FORMAT_PATTERN);
	private final DecimalFormat floatFormatter = new DecimalFormat("#,##0.00");
	private final RemittanceMasterRepository remittanceMasterRepository;
	private final LcRepository lcRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final ExtraBillRepository extraBillRepository;
	private final GaamRepository gaamRepository;
	private final GoodsRepository goodsRepository;


	@Value("${nicico.static-files.internal-sale-pre-invoice}")
	private String preInvoiceFileAddress;
	@Value("${nicico.static-files.internal-sale-pre-invoice-signed}")
	private String preInvoiceFileAddressSigned;
	@Value("${nicico.static-files.internal-sale-pre-invoice-cash}")
	private String preInvoiceCashFileAddress;
	@Value("${nicico.static-files.internal-sale-pre-invoice-cash-signed}")
	private String preInvoiceCashFileAddressSigned;

	@Value("${nicico.static-files.internal-sale-remittance}")
	private String remittanceFile;

	@Value("${nicico.static-files.internal-sale-remittance-signed}")
	private String remittanceFileSigned;
	@Value("${nicico.static-files.internal-sale-remittance-acid-signed}")
	private String remittanceAcidFileSigned;

	@Value("${nicico.static-files.internal-sale-remittance-lc-signed}")
	private String remittanceFileLcSigned;

	@Value("${nicico.static-files.internal-sale-gaam-sign-zero}")
	private String gaamSignZeroFile;


	@Value("${nicico.static-files.internal-sale-gaam-sign}")
	private String gaamSignFile;

	@Value("${nicico.static-files.internal-sale-extra-bill-signed-zero}")
	private String extraBillFileSignedZero;

	@Value("${nicico.static-files.internal-sale-extra-bill-signed}")
	private String extraBillFileSigned;


	@Value("${nicico.pdf-api}")
	private String pdfConvertorUrl;

	// ---------------------------------------------------------------------
	// Null-safety helpers (with logging)
	// ---------------------------------------------------------------------

	private String nonNull(Long proformaDetailId, String fieldName, String value) {
		if (value == null) {
			log.warn("proformaDetailId={} DocumentReplacement field '{}' is null; using '{}'",
					proformaDetailId, fieldName, DEFAULT_PLACEHOLDER);
			return DEFAULT_PLACEHOLDER;
		}
		return value;
	}

	private String nonNull(Long proformaDetailId, String fieldName, Object value) {
		if (value == null) {
			log.warn("proformaDetailId={} DocumentReplacement field '{}' is null; using '{}'",
					proformaDetailId, fieldName, DEFAULT_PLACEHOLDER);
			return DEFAULT_PLACEHOLDER;
		}
		return value.toString();
	}

	private String nonNullRemittance(String fieldName, String value) {
		if (value == null) {
			log.warn("Remittance DocumentReplacement field '{}' is null; using '{}'",
					fieldName, DEFAULT_PLACEHOLDER);
			return DEFAULT_PLACEHOLDER;
		}
		return value;
	}

	private String nonNullRemittance(String fieldName, Object value) {
		if (value == null) {
			log.warn("Remittance DocumentReplacement field '{}' is null; using '{}'",
					fieldName, DEFAULT_PLACEHOLDER);
			return DEFAULT_PLACEHOLDER;
		}
		return value.toString();
	}

	@Override
	public byte[] exportProformaDoc(Long detailId) {

		ProformaDetailModel proforma = findProformaDetail(detailId);
		if (proforma.getProformaReversalStatus() == ProformaReversalStatus.CANCELED) {
			log.warn("Proforma with ID {} is canceled, returning empty byte array", detailId);
			throw new InternalSaleCustomException.ValidationException(String.format(MSG_PROFORMA_CANCELED_EXPORT, detailId));
		}

		String filePath = determineTemplatePath(proforma);

		try (FileInputStream fileInputStream = new FileInputStream(filePath)) {
			List<DocumentReplacement> replacements = createDocumentReplacements(detailId);
			return processDocument(fileInputStream, replacements);
		} catch (IOException e) {
			log.error("Failed to process proforma document, detailId={}", detailId, e);
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}

	@Override
	public byte[] exportProformaPdf(Long proformaDetailId) {
		log.debug("Exporting PDF for proforma detail ID: {}", proformaDetailId);
		try {
			byte[] docBytes = exportProformaDoc(proformaDetailId);
			XWPFDocument xwpfDocument = new XWPFDocument(new ByteArrayInputStream(docBytes));
			MultiValueMap<String, Object> requestBody = createMultipartRequestBody(List.of(xwpfDocument));
			RequestEntity<MultiValueMap<String, Object>> request = createPdfConversionRequest(requestBody);
			return restTemplate.exchange(request, byte[].class).getBody();
		} catch (Exception ex) {
			log.error("Error converting proforma {} to PDF", proformaDetailId, ex);
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}

	private ProformaDetailModel findProformaDetail(Long detailId) {
		var detailModel = proformaDetailRepository.findById(detailId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(PROFORMA_NOT_FOUND_MESSAGE));
		if (detailModel.getProformaIssueType() == ProformaIssueType.CASH_DEPOSIT_RECEIPT) {
			throw new InternalSaleCustomException.FileContentException(PROFORMA_NOT_ISSUABLE_MESSAGE);
		}
		return detailModel;
	}

	private String determineTemplatePath(ProformaDetailModel detailModel) {
		ProformaMasterModel master = proformaMasterRepository.findById(detailModel.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(PROFORMA_NOT_FOUND_MESSAGE));
		boolean isApproved = true;
		boolean isZeroExtraBillPercent = detailModel.getExtraBillOfPercent() != null && detailModel.getExtraBillOfPercent().longValue() == 0L;

		ProformaIssueType issueType = master.getProformaIssueType();

		String templatePath = switch (issueType) {
			case FROM_CREDIT_FACILITIES -> isApproved ? preInvoiceCashFileAddressSigned : preInvoiceCashFileAddress;
			case LETTER_OF_CREDIT_OPENING -> isApproved ? preInvoiceFileAddressSigned : preInvoiceFileAddress;
			case EXTRA_BILL_OF_EXCHANGE -> isZeroExtraBillPercent ? extraBillFileSignedZero : extraBillFileSigned;
			case GAM_BONDS -> isZeroExtraBillPercent ? gaamSignZeroFile : gaamSignFile;
			case CASH -> isApproved ? preInvoiceCashFileAddressSigned : preInvoiceCashFileAddress;
			case CASH_DEPOSIT_RECEIPT -> {
				log.warn("تعیین مسیر تمپلیت پیش فاکتور {}: issueType={} نیاز به خروجی فایل ندارد",
						detailModel.getId(), issueType);
				throw new InternalSaleCustomException.ValidationException(
						"برای نوع صدور " + issueType + " خروجی فایل صادر نمی‌شود");
			}
			case BANK_GUARANTEE -> {
				log.warn("تعیین مسیر تمپلیت پیش فاکتور {}: issueType={} هنوز پیاده‌سازی نشده است",
						detailModel.getId(), issueType);
				throw new InternalSaleCustomException.ValidationException(
						"نوع صدور پیش فاکتور (" + issueType + ") هنوز پشتیبانی نمی‌شود");
			}
		};

		log.info("تعیین مسیر تمپلیت پیش فاکتور {}: issueType={}, templatePath={}",
				detailModel.getId(), issueType, templatePath);

		return templatePath;
	}

	private MultiValueMap<String, Object> createMultipartRequestBody(List<XWPFDocument> documents) {
		MultiValueMap<String, Object> bodyMap = new LinkedMultiValueMap<>();
		for (int i = 0; i < documents.size(); i++) {
			XWPFDocument doc = documents.get(i);
			PipedInputStream inputStream = new PipedInputStream();
			CompletableFuture.runAsync(() -> writeDocumentToStream(doc, inputStream), executorService);
			bodyMap.add("files", new MultipartInputStreamFileResource(inputStream, (i + 1) + ".doc"));
		}
		bodyMap.add("merge", "true");
		return bodyMap;
	}

	private void writeDocumentToStream(XWPFDocument doc, PipedInputStream inputStream) {
		try (PipedOutputStream outputStream = new PipedOutputStream(inputStream)) {
			doc.write(outputStream);
		} catch (IOException ex) {
			log.error("Error writing document to stream: {}", ex.getMessage());
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}

	private RequestEntity<MultiValueMap<String, Object>> createPdfConversionRequest(MultiValueMap<String, Object> body) {
		return RequestEntity.post(URI.create(pdfConvertorUrl)).contentType(MediaType.MULTIPART_FORM_DATA).body(body);
	}

	private List<DocumentReplacement> createDocumentReplacements(Long proformaDetailId) {
		ProformaDetailModel detailModel = findProformaDetail(proformaDetailId);
		ProformaMasterModel masterModel = proformaMasterRepository.findById(detailModel.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(PROFORMA_NOT_FOUND_MESSAGE));
		if (detailModel.getProformaReversalStatus() == ProformaReversalStatus.CANCELED) {
			throw new InternalSaleCustomException.ValidationException(String.format(MSG_PROFORMA_CANCELED_EXPORT, proformaDetailId));
		}
		List<DocumentReplacement> replacements = new ArrayList<>();
		addBasicReplacements(replacements, detailModel, masterModel);
		addReversalTextReplacement(replacements, detailModel);
		return replacements;
	}

	private BigDecimal ceilToInteger(BigDecimal value) {
		return value.setScale(0, RoundingMode.CEILING);
	}

	private void addBasicReplacements(
			List<DocumentReplacement> replacements,
			ProformaDetailModel detailModel,
			ProformaMasterModel masterModel) {

		Long detailId = detailModel.getId();
		try {

			BigDecimal quantity = detailModel.getProformaGoodItemModels().get(0).getCreditQuantity(); // not rounded
			
			BigDecimal unitPrice = detailModel.getProformaGoodItemModels().get(0).getUnitPriceCredit();

			if (masterModel.getProformaIssueType() == ProformaIssueType.CASH || masterModel.getProformaIssueType() == ProformaIssueType.FROM_CREDIT_FACILITIES) {
				unitPrice = detailModel.getProformaGoodItemModels().get(0).getUnitPriceCash();
			}
			BigDecimal totalAmount = quantity.multiply(unitPrice);
			BigDecimal tax = detailModel.getProformaGoodItemModels().get(0).getVatCreditAmount();
			BigDecimal finalAmount = totalAmount.add(tax);

			unitPrice = unitPrice.setScale(2, RoundingMode.CEILING);
			totalAmount = totalAmount.setScale(2, RoundingMode.CEILING);
			tax = tax.setScale(2, RoundingMode.CEILING);
			finalAmount = finalAmount.setScale(2, RoundingMode.CEILING);

			String buyerAddress = TextUtility.shortenAddress(masterModel.getAddress());
			String contractNo = String.valueOf(masterModel.getContractNo());
			String proformaDate = DateUtility.getJalaliDate(detailModel.getPerformaDate());
			String storageCost = floatFormatter.format(detailModel.getStorageCost());
			String goodName=detailModel.getProformaGoodItemModels().get(0).getGoodName();

			BigDecimal extraPercent = detailModel.getExtraBillOfPercent() != null ? detailModel.getExtraBillOfPercent() : BigDecimal.ZERO;
			extraPercent = extraPercent.setScale(2, RoundingMode.CEILING);
			BigDecimal extraMultiplier = BigDecimal.ONE.add(extraPercent.movePointLeft(2));
			BigDecimal finalAmountWithExtra = finalAmount.multiply(extraMultiplier).setScale(2, RoundingMode.CEILING);
			replacements.addAll(List.of(
					new DocumentReplacement("BUYER_NAME", nonNull(detailId, "BUYER_NAME", masterModel.getCustomerName())),
					new DocumentReplacement("BUYER_ADDRESS", nonNull(detailId, "BUYER_ADDRESS", buyerAddress)),
					new DocumentReplacement("PHONE", nonNull(detailId, "PHONE", masterModel.getPhone())),
					new DocumentReplacement("BUYER_ECONOMIC_CODE", nonNull(detailId, "BUYER_ECONOMIC_CODE", masterModel.getEconomicCode())),
					new DocumentReplacement("BUYER_REGISTER_CODE", nonNull(detailId, "BUYER_REGISTER_CODE", masterModel.getNationalCode())),
					new DocumentReplacement("CONTRACT_NO", nonNull(detailId, "CONTRACT_NO", contractNo)),
					new DocumentReplacement("PRODUCT_NAME", goodName ),
					new DocumentReplacement("VALUE", formatter.format(quantity)),
					new DocumentReplacement("UNIT_PRICE", formatter.format(ceilToInteger(unitPrice))),
					new DocumentReplacement("VALIDITY_DAYS", nonNull(detailId, "VALIDITY_DAYS", detailModel.getDeadlineDays())),
					new DocumentReplacement("N_STORAGE_DEAD", nonNull(detailId, "N_STORAGE_DEAD", detailModel.getStorageDeadline())),
					new DocumentReplacement("STORAGE_COST", nonNull(detailId, "STORAGE_COST", storageCost)),
					new DocumentReplacement("TOTAL_CHARACTER_PRICE", numberToString(ceilToInteger(finalAmountWithExtra))),
					new DocumentReplacement("N_PAYMENT_DEFERRAL", nonNull(detailId, "N_PAYMENT_DEFERRAL", detailModel.getPaymentDeferral())),
					new DocumentReplacement("N_CREDIT_EXPIRE_PERIOD", nonNull(detailId, "N_CREDIT_EXPIRE_PERIOD", detailModel.getCreditExpirePeriod())),
					new DocumentReplacement("TOTAL_PRICE", formatter.format(ceilToInteger(totalAmount))),
					new DocumentReplacement("FINAL_PRICE", formatter.format(ceilToInteger(finalAmount))),
					new DocumentReplacement("TAX", formatter.format(ceilToInteger(tax))),
					new DocumentReplacement("C_PERFORMA_DATE", nonNull(detailId, "C_PERFORMA_DATE", proformaDate)),
					new DocumentReplacement("C_PERFORMA_NO", nonNull(detailId, "C_PERFORMA_NO", detailModel.getPerformaNo())),
					new DocumentReplacement("CONTRACT_DATE", nonNull(detailId, "CONTRACT_DATE", DateUtility.getJalaliDate(detailModel.getOrderDate()))),
					new DocumentReplacement("N_EXTRA_BILL_OF_PERCENT", formatter.format(ceilToInteger(extraPercent))),
					new DocumentReplacement("N_EXTRA_BILL_OF_AMOUNT", formatter.format(ceilToInteger(finalAmountWithExtra))),
					new DocumentReplacement("N_GAM_CERTIFICATE_COUNT", formatter.format(finalAmountWithExtra.divide(BigDecimal.valueOf(1_000_000), 0, RoundingMode.UP).intValue())),
					new DocumentReplacement("N_SHIPPING_DEAD", nonNull(detailId, "N_SHIPPING_DEAD", detailModel.getShippingDeadline())),
					new DocumentReplacement("N_DISPUTED_DAYS_FEE", "3.58")
			));

		} catch (InternalSaleCustomException.FileContentException ex) {
			throw ex;
		} catch (Exception exception) {
			log.error("Failed to build replacements for proforma detailId={}", detailId, exception);
			throw new InternalSaleCustomException.FileContentException(
					exception.getMessage());
		}
	}

	private void addRemittanceBasicReplacements(List<DocumentReplacement> replacements, RemittanceMasterModel masterModel) {
		String lcDate = DEFAULT_PLACEHOLDER;
		String dueDate = DEFAULT_PLACEHOLDER;
		String IssueSource = masterModel.getIssueSourceType().getValue();
		String lcNo = masterModel.getLcNo();
		ProformaDetailModel detailModel=proformaDetailRepository.findAllByProformaMasterId(masterModel.getProformaMasterId()).get(0);
		String goodName=detailModel.getProformaGoodItemModels().get(0).getGoodName();

		if (masterModel.getIssueSourceType() == IssueSourceType.LETTER_OF_CREDIT_OPENING) {
			var lc = lcRepository.findById(masterModel.getLcId()).get();
			lcDate = DateUtility.getJalaliDate(lc.getLcDate());

		}

		if (masterModel.getIssueSourceType() == IssueSourceType.EXTRA_BILL_OF_EXCHANGE) {
			var lc = extraBillRepository.findById(masterModel.getLcId()).get();
			lcDate = DateUtility.getJalaliDate(lc.getIssueDate());
			dueDate = DateUtility.getJalaliDate(lc.getDueDate());

		}

		if (masterModel.getIssueSourceType() == IssueSourceType.GAM_BONDS) {
			var lc = gaamRepository.findById(masterModel.getLcId()).get();
			lcDate = DateUtility.getJalaliDate(lc.getIssueDate());
			dueDate = DateUtility.getJalaliDate(lc.getDueDate());

		}


		String proformaDate = DateUtility.getJalaliDate(masterModel.getProformaDate());
		proformaDate = proformaDate.contains("1348") ? DEFAULT_PLACEHOLDER : proformaDate;
		String description = masterModel.getDescription() != null ? masterModel.getDescription() : DEFAULT_PLACEHOLDER;
		String remittanceIssueDate = DateUtility.getJalaliDate(masterModel.getRemittanceDate());
		remittanceIssueDate = remittanceIssueDate.contains("1348") ? DEFAULT_PLACEHOLDER : remittanceIssueDate;
		String tradingBankName = DEFAULT_PLACEHOLDER;
		String issuerBank = DEFAULT_PLACEHOLDER;

		String remittanceN = DEFAULT_PLACEHOLDER;
		if (!(masterModel.getPmsId() == null)) {
			remittanceN = masterModel.getPmsId();
		}

		BigDecimal remittanceUnitPriceCredit;
		BigDecimal remittanceQuantityCredit;
		BigDecimal remittanceQuantityCash = masterModel.getRemittanceQuantityCash();
		String formattedRemittanceUnitPriceCredit = DEFAULT_PLACEHOLDER;
		String formattedRemittanceQuantityCredit = DEFAULT_PLACEHOLDER;
		String remittanceUnitPriceCreditWord = DEFAULT_PLACEHOLDER;
		String remittanceQuantityCreditWord = DEFAULT_PLACEHOLDER;
		BigDecimal cashPercentage = masterModel.getCashPercentage().setScale(2, RoundingMode.CEILING);
		BigDecimal creditPercentage = masterModel.getCreditPercentage().setScale(2, RoundingMode.CEILING);
		String proformaNo = DEFAULT_PLACEHOLDER;


		if (masterModel.getIssueSourceType() == IssueSourceType.CASH || masterModel.getIssueSourceType() == IssueSourceType.CASH_DEPOSIT_RECEIPT) {
			remittanceQuantityCash = masterModel.getTotalQuantity();
			remittanceUnitPriceCreditWord = numberToString(ceilToInteger(masterModel.getRemittanceUnitPriceCash()));
			formattedRemittanceQuantityCredit = DEFAULT_PLACEHOLDER;
			remittanceQuantityCredit = BigDecimal.ZERO;
			remittanceQuantityCreditWord = DEFAULT_PLACEHOLDER;
			remittanceUnitPriceCredit = masterModel.getRemittanceUnitPriceCash();
			formattedRemittanceUnitPriceCredit = DEFAULT_PLACEHOLDER;
			remittanceQuantityCreditWord = numberToString(remittanceQuantityCredit);
			cashPercentage = BigDecimal.valueOf(100);
			creditPercentage = BigDecimal.ZERO;
			formattedRemittanceUnitPriceCredit = DEFAULT_PLACEHOLDER;
			remittanceUnitPriceCreditWord = DEFAULT_PLACEHOLDER;
			proformaDate = DEFAULT_PLACEHOLDER;
			dueDate = DEFAULT_PLACEHOLDER;
			lcDate = DEFAULT_PLACEHOLDER;
			lcNo = DEFAULT_PLACEHOLDER;
			issuerBank = DEFAULT_PLACEHOLDER;

		} else {
			remittanceUnitPriceCredit = masterModel.getRemittanceUnitPriceCredit();
			remittanceQuantityCredit = masterModel.getRemittanceQuantityCredit();
			remittanceUnitPriceCredit = remittanceUnitPriceCredit.setScale(2, RoundingMode.CEILING);
			formattedRemittanceUnitPriceCredit = formatter.format(ceilToInteger(remittanceUnitPriceCredit));
			formattedRemittanceQuantityCredit = formatter.format(remittanceQuantityCredit);
			remittanceQuantityCash = masterModel.getRemittanceQuantityCash();
			remittanceUnitPriceCreditWord = numberToString(ceilToInteger(remittanceUnitPriceCredit));
			remittanceQuantityCreditWord = numberToString(remittanceQuantityCredit);
			proformaNo = masterModel.getProformaNo();
			issuerBank = masterModel.getIssuerBankName() + " " + masterModel.getIssuerBankBranchName();
			tradingBankName = masterModel.getTradingBankTitle() + " " + masterModel.getTradingBankBranchTitle();

		}


		BigDecimal remittanceUnitPriceCash = masterModel.getRemittanceUnitPriceCash().setScale(2, RoundingMode.CEILING);

		replacements.addAll(List.of(
				new DocumentReplacement("C_REMITTANCE_DATE", nonNullRemittance("C_REMITTANCE_DATE", remittanceIssueDate))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY_CASH_W", nonNullRemittance("N_REMITTANCE_QUANTITY_CASH_W", numberToString(remittanceQuantityCash)))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY_W", nonNullRemittance("N_REMITTANCE_QUANTITY_W", this.numberToString(masterModel.getTotalQuantity())))
				, new DocumentReplacement("C_CASH_UNITPRICE_W", nonNullRemittance("C_CASH_UNITPRICE_W", numberToString(ceilToInteger(remittanceUnitPriceCash))))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY_CASH", formatter.format(remittanceQuantityCash))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY_CREDIT_W", nonNullRemittance("N_REMITTANCE_QUANTITY_CREDIT_W", remittanceQuantityCreditWord))
				, new DocumentReplacement("N_REMITTANCE_UNIT_PRICE_CREDIT_W", nonNullRemittance("N_REMITTANCE_UNIT_PRICE_CREDIT_W", remittanceUnitPriceCreditWord))
				, new DocumentReplacement("N_REMITTANCE_UNIT_PRICE_CREDIT", nonNullRemittance("N_REMITTANCE_UNIT_PRICE_CREDIT", formattedRemittanceUnitPriceCredit))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY_CREDIT", nonNullRemittance("N_REMITTANCE_QUANTITY_CREDIT", formattedRemittanceQuantityCredit))
				, new DocumentReplacement("C_REMITTANCE_NO", nonNullRemittance("C_REMITTANCE_NO", remittanceN))
				, new DocumentReplacement("C_VALIDITY_DATE", nonNullRemittance("C_VALIDITY_DATE", DateUtility.getJalaliDate(masterModel.getValidityDate())))
				, new DocumentReplacement("C_ISSUE_SOURCE_TYPE", nonNullRemittance("C_ISSUE_SOURCE_TYPE", IssueSource))
				, new DocumentReplacement("BUYER_NAME", nonNullRemittance("BUYER_NAME", masterModel.getCustomerName()))
				, new DocumentReplacement("BUYER_REGISTER_CODE", nonNullRemittance("BUYER_REGISTER_CODE", masterModel.getNationalCode()))
				, new DocumentReplacement("BUYER_ECONOMIC_CODE", nonNullRemittance("BUYER_ECONOMIC_CODE", masterModel.getEconomicCode()))
				, new DocumentReplacement("C_LOADING_PORT", nonNullRemittance("C_LOADING_PORT", masterModel.getLoadingPort()))
				, new DocumentReplacement("PRODUCT_NAME",goodName)
				, new DocumentReplacement("CONTRACT_DATE", nonNullRemittance("CONTRACT_DATE", DateUtility.getJalaliDate(masterModel.getContractDate())))
				, new DocumentReplacement("CONTRACT_NO", nonNullRemittance("CONTRACT_NO", masterModel.getContractNo()))
				, new DocumentReplacement("C_SELLER_BROKER_NAME", nonNullRemittance("C_SELLER_BROKER_NAME", masterModel.getSellerBrokerName()))
				, new DocumentReplacement("C_PACKING_NAME", nonNullRemittance("C_PACKING_NAME", masterModel.getPackingName()))
				, new DocumentReplacement("C_LOT_NUMBER", nonNullRemittance("C_LOT_NUMBER", masterModel.getLotNumber()))
				, new DocumentReplacement("N_CASH_PERCENTAGE", formatter.format(ceilToInteger(cashPercentage)))
				, new DocumentReplacement("N_CREDIT_PERCENTAGE", formatter.format(ceilToInteger(creditPercentage)))
				, new DocumentReplacement("C_BUYER_BROKER_NAME", nonNullRemittance("C_BUYER_BROKER_NAME", masterModel.getBuyerBrokerName()))
				, new DocumentReplacement("N_REMITTANCE_QUANTITY", formatter.format(masterModel.getTotalQuantity()))
				, new DocumentReplacement("UNIT_PRICE", formatter.format(ceilToInteger(remittanceUnitPriceCash)))
				, new DocumentReplacement("C_ISSUER_BANK_NAME", nonNullRemittance("C_ISSUER_BANK_NAME", issuerBank))
				, new DocumentReplacement("C_TRADER_BANK_NAME", nonNullRemittance("C_TRADER_BANK_NAME", tradingBankName))
				, new DocumentReplacement("C_LC_NO", nonNullRemittance("C_LC_NO", lcNo))
				, new DocumentReplacement("C_PROFORMA_NO", nonNullRemittance("C_PROFORMA_NO", proformaNo))
				, new DocumentReplacement("C_LC_ISSUE_DATE", nonNullRemittance("C_LC_ISSUE_DATE", lcDate))
				, new DocumentReplacement("C_PROFORMA_DATE", nonNullRemittance("C_PROFORMA_DATE", proformaDate))
				, new DocumentReplacement("C_REMITTANCE_DATE", nonNullRemittance("C_REMITTANCE_DATE", remittanceIssueDate))
				, new DocumentReplacement("C_DESCRIPTION", nonNullRemittance("C_DESCRIPTION", description))
				, new DocumentReplacement("C_ISSUER_NAME", nonNullRemittance("C_ISSUER_NAME", masterModel.getIssuerName()))
				, new DocumentReplacement("C_DUE_DATE", nonNullRemittance("C_DUE_DATE", dueDate))
				, new DocumentReplacement("C_ISSUE_PLACE", nonNullRemittance("C_ISSUE_PLACE", masterModel.getIssuePlace()))

		));
	}

	private void addReversalTextReplacement(List<DocumentReplacement> replacements, ProformaDetailModel detailModel) {
		String reversalText = EMPTY_STRING;

		if (detailModel.getProformaReversalStatus() == ProformaReversalStatus.NORMAL) {
			replacements.add(new DocumentReplacement("C_REVERSAL_TEXT", EMPTY_STRING));

		} else if (detailModel.getProformaReversalStatus() == ProformaReversalStatus.EDITED) {
			reversalText = processReversalText(detailModel);
		}
		replacements.add(new DocumentReplacement("C_REVERSAL_TEXT", reversalText));
	}

	private String processReversalText(ProformaDetailModel detailModel) {

		List<String> proformaList = getCanceledProformaNo(detailModel.getProformaMasterId());
		if (proformaList.isEmpty()) {
			return EMPTY_STRING;
		}
		return buildReversalMessage(proformaList, detailModel);
	}

	private String buildReversalMessage(List<String> proformaList, ProformaDetailModel detailModel) {
		if (detailModel.getProformaReversalStatus() == ProformaReversalStatus.NORMAL) return EMPTY_STRING;
		String proformaNumbers = String.join("، ", proformaList);
		String proformaDate = DateUtility.getJalaliDate(detailModel.getPerformaDate());
		String baseMessage = "شایان ذکر است پیش فاکتور%s صادره قبلی به شماره%s %s مورخ %s ابطال و کان لم یکن می باشد.";
		if (proformaList.size() == 1) {
			return String.format(baseMessage, EMPTY_STRING, EMPTY_STRING, proformaNumbers, proformaDate);
		} else {
			return String.format(baseMessage, "های", " های", proformaNumbers, proformaDate);
		}
	}

	private List<String> getCanceledProformaNo(Long masterId) {
		var masterModel = proformaMasterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException("پیش فاکتور پیدا نشد"));
		return masterModel.getProformaDetailModelLists().stream()
				.filter(detailModel -> detailModel.getProformaReversalStatus() == ProformaReversalStatus.CANCELED)
				.map(ProformaDetailModel::getPerformaNo)
				.collect(Collectors.toSet()).stream().toList();
	}

	private byte[] processDocument(FileInputStream fileInputStream, List<DocumentReplacement> replacements) throws IOException {
		try (XWPFDocument document = new XWPFDocument(fileInputStream)) {
			for (DocumentReplacement replacement : replacements) {
				replaceTextInDocument(document, replacement);
			}
			try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
				document.write(outputStream);
				return outputStream.toByteArray();
			}
		}
	}

	private void replaceTextInDocument(XWPFDocument document, DocumentReplacement replacement) {
		String searchKey = replacement.keyForReplace();
		String replaceValue = replacement.valueToReplace();

		// Replace in paragraphs
		document.getParagraphs().stream().flatMap(p -> p.getRuns().stream()).forEach(run -> replaceTextInRun(run, searchKey, replaceValue));

		// Replace in tables
		document.getTables().stream().flatMap(table -> table.getRows().stream()).flatMap(row -> row.getTableCells().stream()).flatMap(cell -> cell.getParagraphs().stream()).flatMap(paragraph -> paragraph.getRuns().stream()).forEach(run -> replaceTextInRun(run, searchKey, replaceValue));

		// Replace in headers
		document.getHeaderList().stream().flatMap(header -> header.getTables().stream()).flatMap(table -> table.getRows().stream()).flatMap(row -> row.getTableCells().stream()).flatMap(cell -> cell.getParagraphs().stream()).flatMap(paragraph -> paragraph.getRuns().stream()).forEach(run -> replaceTextInRun(run, searchKey, replaceValue));
	}

	private void replaceTextInRun(XWPFRun run, String searchKey, String replaceValue) {
		String text = run.getText(0);
		if (text != null && text.contains(searchKey)) {
			if (replaceValue == null) {
				// Safety net: should not happen since replacements are guarded,
				// but if it does, do not let the whole PDF fail.
				log.warn("Unexpected null replacement value for key '{}'; falling back to empty string", searchKey);
				replaceValue = EMPTY_STRING;
			}
			run.setText(text.replace(searchKey, replaceValue), 0);
		}
	}

	private List<DocumentReplacement> createRemittanceDocumentReplacements(RemittanceMasterModel remittanceMasterModel) {
		List<DocumentReplacement> replacements = new ArrayList<>();
		addRemittanceBasicReplacements(replacements, remittanceMasterModel);
		return replacements;
	}

	@Override
	public String numberToString(BigDecimal price) {
		String result = dateUtil.numberToString(price.toString());
		return Optional.of(result).filter(r -> r.startsWith("صد")).map(r -> r.replaceFirst("صد", "یکصد")).orElse(result);
	}

	@Override
	public byte[] exportRemittanceDoc(long remittanceId) {

		log.debug("Exporting document for remittance ID: {}", remittanceId);

		RemittanceMasterModel masterModel = remittanceMasterRepository.findById(remittanceId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						"حواله پیدا نشد"));
		String templatePath = remittanceFileSigned;
		if (masterModel.getIssueSourceType() == IssueSourceType.LETTER_OF_CREDIT_OPENING)
			templatePath = remittanceFileLcSigned;

		if (masterModel.getGoodName().contains("سولفوریک") && masterModel.getIssueSourceType() == IssueSourceType.CASH)
			templatePath = remittanceAcidFileSigned;

		try (FileInputStream fileInputStream = new FileInputStream(templatePath)) {
			List<DocumentReplacement> replacements = createRemittanceDocumentReplacements(masterModel);
			return processDocument(fileInputStream, replacements);
		} catch (IOException e) {
			log.error("Error processing document for detail ID {}: {}", masterModel.getId(), e.getMessage());
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}

	@Override
	public byte[] exportRemittancePdf(long remittanceId) {
		log.debug("Exporting PDF for remittance detail ID: {}", remittanceId);

		try {
			byte[] docBytes = exportRemittanceDoc(remittanceId);
			XWPFDocument xwpfDocument = new XWPFDocument(new ByteArrayInputStream(docBytes));
			MultiValueMap<String, Object> requestBody = createMultipartRequestBody(List.of(xwpfDocument));
			RequestEntity<MultiValueMap<String, Object>> request = createPdfConversionRequest(requestBody);
			return restTemplate.exchange(request, byte[].class).getBody();

		} catch (Exception ex) {
			log.error("Error converting to PDF for proforma detail ID {}: {}", remittanceId, ex.getMessage());
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}

	@Override
	public byte[] convertDocListToPdf(List<XWPFDocument> docList) {
		if (docList.isEmpty()) {
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
		MultiValueMap<String, Object> requestBody = createMultipartRequestBody(docList);
		RequestEntity<MultiValueMap<String, Object>> request = createPdfConversionRequest(requestBody);
		return restTemplate.exchange(request, byte[].class).getBody();
	}

	@Override
	public byte[] mergePdfs(List<byte[]> pdfDocuments) {
		log.info("mergePdfs start, {} document(s)", pdfDocuments.size());

		MultiValueMap<String, Object> bodyMap = new LinkedMultiValueMap<>();
		int fileCounter = 0;
		for (byte[] pdfBytes : pdfDocuments) {
			fileCounter++;
			String fileName = fileCounter + ".pdf";
			bodyMap.add("files", new ByteArrayResource(pdfBytes) {
				@Override
				public String getFilename() {
					return fileName;
				}
			});
		}

		log.info("mergePdfs all documents written to memory, sending to pdf convertor");
		bodyMap.add("merge", "true");

		RequestEntity<MultiValueMap<String, Object>> request = RequestEntity
				.post(URI.create(pdfConvertorUrl))
				.contentType(MediaType.MULTIPART_FORM_DATA)
				.body(bodyMap);

		try {
			log.info("mergePdfs calling pdf convertor at {}", pdfConvertorUrl);
			byte[] response = restTemplate.exchange(request, byte[].class).getBody();
			log.info("mergePdfs received response, {} bytes", response == null ? 0 : response.length);
			if (response == null || response.length == 0) {
				throw new InternalSaleCustomException.FileContentException(MSG_PDF_EMPTY_RESPONSE);
			}
			return response;
		} catch (Exception ex) {
			log.error("Error merging PDFs: {}", ex.getMessage(), ex);
			throw new InternalSaleCustomException.FileContentException(FILE_WRITE_ERROR_MESSAGE);
		}
	}
}