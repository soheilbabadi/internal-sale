package com.nicico.internal.sales.export.service;

import com.fgostar.fms.sdk.FmsFileService;
import com.fgostar.fms.sdk.auth.FmsCredentials;
import com.fgostar.fms.sdk.model.FmsFile;
import com.fgostar.fms.sdk.model.UploadRequest;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import com.nicico.internal.sales.remittance.repository.RemittanceMasterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.client.OAuth2RestTemplate;
import org.springframework.security.oauth2.common.OAuth2AccessToken;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;

import javax.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class FmsDocumentServiceImpl implements FmsDocumentService {

	private static final String PROFORMA_FILE_NAME_PREFIX = "proforma_";

	private static final String PROFORMA_TAG_TYPE = "entityType";
	private static final String PROFORMA_TAG_ID = "id";
	private static final String PROFORMA_TAG_ID_CLASS = "idClass";

	private static final String PROFORMA_TAG_TYPE_VALUE = "proforma";
	private static final String PROFORMA_TAG_ID_CLASS_VALUE = "com.nicico.internal.sales.proforma.model.ProformaMasterModel";
	private static final String PDF_CONTENT_TYPE = "application/pdf";

	private static final String REMITTANCE_TAG_TYPE = "entityType";
	private static final String REMITTANCE_TAG_ID = "id";
	private static final String REMITTANCE_TAG_ID_CLASS = "idClass";

	private static final String REMITTANCE_TAG_TYPE_VALUE = "remittance";
	private static final String REMITTANCE_TAG_ID_CLASS_VALUE = "com.nicico.internal.sales.remittance.model.RemittanceMasterModel";

	private static final String ERR_PROFORMA_NOT_FOUND = "پیش فاکتور پیدا نشد";
	private static final String ERR_AUTH_TOKEN_NOT_FOUND = "توکن احراز هویت یافت نشد";
	private static final String ERR_INVALID_AUTH_HEADER = "فرمت توکن احراز هویت نامعتبر است";
	private static final String MSG_PROFORMA_CANCELED_EXPORT = "پیش فاکتور با شناسه %s ابطال شده است و نمی‌توان آن را صادر کرد.";
	private static final String MSG_REMITTANCE_CANCELED_EXPORT = "حواله با شناسه %s ابطال شده است و نمی‌توان آن را صادر کرد.";
	private static final String ERR_PDF_GENERATION_FAILED = "خطا در تولید فایل PDF حواله برای شناسه: ";
	private static final String MSG_REMITTANCE_INFO_NOT_FOUND = "اطلاعات حواله وجود ندارد";
	private static final String MSG_FILE_LIST_EMPTY = "لیست فایلها خالی است";
	private static final String MSG_PROFORMA_FILE_LOAD_ERROR = "خطا در بارگذاری فایل پیش فاکتور";

	private final FmsFileService fmsFileService;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final ExportDocService exportDocService;
	private final RemittanceMasterRepository remittanceMasterRepository;
	private final ObjectProvider<OAuth2RestTemplate> interSystemCallProvider;
	private final HttpServletRequest request;

	@Value("${nicico.fms.group-id}")
	private String fmsGroupId;

	public FmsFile getOrCreateProformaPdf(Long detailId) {
		FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());
		ProformaDetailModel detailModel = proformaDetailRepository.findById(detailId)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(ERR_PROFORMA_NOT_FOUND));

		ProformaMasterModel masterModel = proformaMasterRepository.findById(detailModel.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(ERR_PROFORMA_NOT_FOUND));

//		if (masterModel.getWorkflowApproveStatus() == WorkflowApproveStatus.IN_PROGRESS) {
//			return new FmsFile(UUID.randomUUID().toString(), detailId + ".pdf", PDF_CONTENT_TYPE, exportDocService.exportProformaPdf(detailId));
//		}
		if (masterModel.getWorkflowApproveStatus() == WorkflowApproveStatus.CANCELED || detailModel.getProformaReversalStatus() == ProformaReversalStatus.CANCELED) {
			throw new InternalSaleCustomException.ValidationException(String.format(MSG_PROFORMA_CANCELED_EXPORT, detailModel.getPerformaNo()));

		}

		if (detailModel.getProformaMasterModel().getWorkflowApproveStatus() == WorkflowApproveStatus.ACCEPTED && detailModel.getProformaFileId() != null) {
			return fmsFileService.download(fmsGroupId, detailModel.getProformaFileId(), credentials);
		}
//		Map<String, Object> searchTags = Map.of(
//				PROFORMA_TAG_TYPE,
//				PROFORMA_TAG_TYPE_VALUE,
//				PROFORMA_TAG_ID,
//				detailId,
//				PROFORMA_TAG_ID_CLASS,
//				PROFORMA_TAG_ID_CLASS_VALUE
//		);
//
//		FilePage page = fmsFileService.searchInGroup(fmsGroupId, searchTags, true, 0, 1, credentials);
//		if (!page.isEmpty()) {
//			FileDto existing = page.getFiles().get(0);
//			log.info("منبع فایل پیش فاکتور {}: FMS (از قبل موجود بود). uuid={}", detailId, existing.getUuid());
//			return fmsFileService.download(fmsGroupId, existing.getUuid(), credentials);
//		}

		log.info("فایل پیش فاکتور {} در FMS یافت نشد، در حال ساخت...", detailId);

		byte[] pdfContent = buildSignedProformaPdf(List.of(detailModel.getId()));
		String fileName = PROFORMA_FILE_NAME_PREFIX + detailModel.getPerformaNo() + ".pdf";

		String uuid = uploadProformaToFms(detailId, fileName, pdfContent, credentials);
		saveProformaFileIdToDetails(List.of(detailId), uuid);
		log.info("منبع فایل پیش فاکتور {}: تازه ساخته و در FMS آپلود شد. uuid={}", detailId, uuid);
		return new FmsFile(uuid, fileName, PDF_CONTENT_TYPE, pdfContent);
//		return new FmsFile(UUID.randomUUID().toString(), fileName, PDF_CONTENT_TYPE, pdfContent);
	}

	public byte[] getProformaPdfBytes(Long detailId) {

		return getOrCreateProformaPdf(detailId).getContent();
//		return exportDocService.exportProformaPdf(detailId);

	}

	@Override
	public FmsFile downloadProformaPdfFromFms(Long detailId) {
		ProformaDetailModel detail = proformaDetailRepository.findById(detailId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("جزئیات پیش فاکتور وجود ندارد"));
		if (detail.getProformaFileId() == null || detail.getProformaFileId().isEmpty()) return null;
		FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());
		return fmsFileService.download(fmsGroupId, detail.getProformaFileId(), credentials);
	}

	@Override
	public FmsFile uploadRemittancePdfToFms(Long masterId) {

		try {
			byte[] pdfContent = exportDocService.exportRemittancePdf(masterId);
			if (pdfContent == null || pdfContent.length == 0) {
				throw new IllegalStateException(ERR_PDF_GENERATION_FAILED + masterId);
			}
			String fileName = "remittance_" + masterId + ".pdf";
			FmsFile fmsFile = uploadRemittanceToFmsAndGetFile(masterId, fileName, pdfContent);
			saveRemittanceFileIdToMaster(masterId, fmsFile.getUuid());
			return fmsFile;

		} catch (Exception ex) {
			log.error("خطا در آپلود فایل حواله {} در FMS: {}", masterId, ex.getMessage(), ex);
			return null;
		}
	}

	public FmsFile getOrCreateRemittancePdf(Long masterId) {
		FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());
		var masterModel = remittanceMasterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_REMITTANCE_INFO_NOT_FOUND));

//		if (masterModel.getWorkflowApproveStatus() == WorkflowApproveStatus.IN_PROGRESS) {
//			// TODO(confirm) نام فایل بر اساس الگوی موجود در همین کلاس (remittance_{id}.pdf) اصلاح شد؛ قبلاً masterModel + ".pdf" بود که فراخوانی toString روی موجودیت، باعث StackOverflowError می‌شد
//			return new FmsFile(UUID.randomUUID().toString(), "remittance_" + masterId + ".pdf", PDF_CONTENT_TYPE, exportDocService.exportRemittancePdf(masterId));
//		}
		if (masterModel.getWorkflowApproveStatus() == WorkflowApproveStatus.CANCELED) {
			throw new InternalSaleCustomException.ValidationException(String.format(MSG_REMITTANCE_CANCELED_EXPORT, masterModel.getId()));

		}

//		if (masterModel.getWorkflowApproveStatus() == WorkflowApproveStatus.ACCEPTED && masterModel.getRemittanceFileId() != null) {
//			return fmsFileService.download(fmsGroupId, masterModel.getRemittanceFileId(), credentials);
//		}

		log.info("فایل حواله {} در FMS یافت نشد، در حال ساخت...", masterId);

		byte[] pdfContent = exportDocService.exportRemittancePdf(masterId);
		if (pdfContent == null || pdfContent.length == 0) {
			throw new IllegalStateException(ERR_PDF_GENERATION_FAILED + masterId);
		}
		String fileName = "remittance_" + masterId + ".pdf";
		String uuid = uploadRemittanceToFms(masterId, fileName, pdfContent, credentials);
		log.info("منبع فایل حواله {}: تازه ساخته و در FMS آپلود شد. uuid={}", masterId, uuid);
		return new FmsFile(uuid, fileName, PDF_CONTENT_TYPE, pdfContent);
	}

	@Override
	public byte[] getRemittancePdfBytes(Long masterId) {
		return getOrCreateRemittancePdf(masterId).getContent();
//		return exportDocService.exportRemittancePdf(masterId);
	}

	@Override
	public boolean testConnection() {
		try {
			FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());
			fmsFileService.searchInGroup(fmsGroupId, Map.of("health-check", "true"), true, 0, 1, credentials);
			return true;
		} catch (Exception exception) {
			return false;
		}
	}

	/**
	 * دریافت Bearer Token از درخواست جاری.
	 * <p>
	 * در نخ‌های پس‌زمینه مانند مصرف‌کننده‌های Rabbit هیچ درخواست HTTP وجود ندارد، بنابراین توکن
	 * کاربر سیستمی از bean آماده کوپر خوانده می‌شود.
	 */
	private String getCurrentUserToken() {
		if (RequestContextHolder.getRequestAttributes() == null) {
			return getSystemUserToken();
		}

		String authorization = request.getHeader("Authorization");

		if (authorization == null || authorization.isBlank()) {
			throw new InternalSaleCustomException.ValidationException(ERR_AUTH_TOKEN_NOT_FOUND);
		}

		if (!authorization.startsWith("Bearer ")) {
			throw new InternalSaleCustomException.ValidationException(ERR_INVALID_AUTH_HEADER);
		}

		String token = authorization.substring("Bearer ".length()).trim();

		if (token.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(ERR_AUTH_TOKEN_NOT_FOUND);
		}

		return token;
	}

	/**
	 * توکن کاربر سیستمی از OAuth2RestTemplate کوپر که خودش توکن را می‌گیرد و نگه می‌دارد.
	 */
	private String getSystemUserToken() {
		OAuth2RestTemplate restTemplate = interSystemCallProvider.getIfAvailable();
		if (restTemplate == null) {
			log.error("Copper interSystemCall bean is not available, cannot resolve a system user token for the FMS call");
			throw new InternalSaleCustomException.ValidationException(ERR_AUTH_TOKEN_NOT_FOUND);
		}

		OAuth2AccessToken accessToken = restTemplate.getAccessToken();
		if (accessToken == null || accessToken.getValue() == null || accessToken.getValue().isBlank()) {
			throw new InternalSaleCustomException.ValidationException(ERR_AUTH_TOKEN_NOT_FOUND);
		}

		log.info("Using the system user token from the copper interSystemCall bean for the FMS call");
		return accessToken.getValue();
	}

	private String uploadProformaToFms(Long detailId, String fileName, byte[] pdfContent, FmsCredentials credentials) {

		UploadRequest uploadRequest = UploadRequest.of(fmsGroupId, fileName, pdfContent)
				.contentType(PDF_CONTENT_TYPE)
				.tag(PROFORMA_TAG_TYPE, PROFORMA_TAG_TYPE_VALUE)
				.tag(PROFORMA_TAG_ID, detailId)
				.tag(PROFORMA_TAG_ID_CLASS, PROFORMA_TAG_ID_CLASS_VALUE);

		String uuid = fmsFileService.upload(uploadRequest, credentials);

		log.info("فایل پیش فاکتور {} با موفقیت در FMS آپلود شد. uuid={}", detailId, uuid);

		return uuid;
	}

	private FmsFile uploadProformaToFmsAndGetFile(Long detailId, String fileName, byte[] pdfContent) {
		FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());
		UploadRequest uploadRequest = UploadRequest.of(fmsGroupId, fileName, pdfContent)
				.contentType(PDF_CONTENT_TYPE)
				.tag(PROFORMA_TAG_TYPE, PROFORMA_TAG_TYPE_VALUE)
				.tag(PROFORMA_TAG_ID, detailId)
				.tag(PROFORMA_TAG_ID_CLASS, PROFORMA_TAG_ID_CLASS_VALUE);
		String uuid = fmsFileService.upload(uploadRequest, credentials);
		return new FmsFile(uuid, fileName, PDF_CONTENT_TYPE, pdfContent);
	}

	private void saveProformaFileIdToDetails(List<Long> detailIds, String fileId) {

		if (fileId == null || detailIds == null || detailIds.isEmpty()) {
			return;
		}
		List<ProformaDetailModel> details = proformaDetailRepository.findAllById(detailIds);
		for (ProformaDetailModel detail : details) {
			detail.setProformaFileId(fileId);
		}
		proformaDetailRepository.saveAll(details);
		log.info("شناسه فایل FMS برای {} جزئیات پیش فاکتور ذخیره شد: {}", details.size(), fileId);
	}

	private byte[] buildSignedProformaPdf(List<Long> detailIds) {

		List<XWPFDocument> documents = detailIds.stream()
				.map(exportDocService::exportProformaDoc)
				.filter(bytes -> bytes != null && bytes.length > 0)
				.map(this::toXwpfDocument)
				.toList();

		if (documents.isEmpty()) {
			throw new InternalSaleCustomException.FileContentException(MSG_FILE_LIST_EMPTY);
		}

		return exportDocService.convertDocListToPdf(documents);
	}

	private XWPFDocument toXwpfDocument(byte[] docBytes) {
		try {
			return new XWPFDocument(new ByteArrayInputStream(docBytes));
		} catch (IOException ex) {
			throw new InternalSaleCustomException.FileContentException(MSG_PROFORMA_FILE_LOAD_ERROR);
		}
	}

	private RemittanceMasterModel findRemittanceMaster(Long masterId) {
		return remittanceMasterRepository.findById(masterId)
				.orElseThrow(() -> new IllegalArgumentException("Remittance Master not found with ID: " + masterId));
	}

	private String uploadRemittanceToFms(Long masterId, String fileName, byte[] pdfContent, FmsCredentials credentials) {

		UploadRequest uploadRequest = UploadRequest.of(fmsGroupId, fileName, pdfContent)
				.contentType(PDF_CONTENT_TYPE)
				.tag(REMITTANCE_TAG_TYPE, REMITTANCE_TAG_TYPE_VALUE)
				.tag(REMITTANCE_TAG_ID, masterId)
				.tag(REMITTANCE_TAG_ID_CLASS, REMITTANCE_TAG_ID_CLASS_VALUE);

		String uuid = fmsFileService.upload(uploadRequest, credentials);

		log.info("فایل حواله {} با موفقیت در FMS آپلود شد. uuid={}", masterId, uuid);

		return uuid;
	}

	private FmsFile uploadRemittanceToFmsAndGetFile(Long masterId, String fileName, byte[] pdfContent) {

		FmsCredentials credentials = FmsCredentials.oauth(getCurrentUserToken());

		UploadRequest uploadRequest = UploadRequest.of(fmsGroupId, fileName, pdfContent)
				.contentType(PDF_CONTENT_TYPE)
				.tag(REMITTANCE_TAG_TYPE, REMITTANCE_TAG_TYPE_VALUE)
				.tag(REMITTANCE_TAG_ID, masterId)
				.tag(REMITTANCE_TAG_ID_CLASS, REMITTANCE_TAG_ID_CLASS_VALUE);

		String uuid = fmsFileService.upload(uploadRequest, credentials);

		return new FmsFile(uuid, fileName, PDF_CONTENT_TYPE, pdfContent);
	}

	private void saveRemittanceFileIdToMaster(Long masterId, String fileId) {
		RemittanceMasterModel master = findRemittanceMaster(masterId);
		if (!Objects.equals(master.getRemittanceFileId(), fileId)) {
			master.setRemittanceFileId(fileId);
			remittanceMasterRepository.save(master);
			log.info("Saved Remittance File ID {} to Master {}", fileId, masterId);
		}
	}
}