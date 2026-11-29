package com.nicico.internal.sales.export.service;

import com.fgostar.fms.sdk.model.FmsFile;

public interface FmsDocumentService {
	FmsFile getOrCreateProformaPdf(Long detailId);

	byte[] getProformaPdfBytes(Long detailId);

	FmsFile downloadProformaPdfFromFms(Long detailId);

	FmsFile uploadRemittancePdfToFms(Long masterId);

	FmsFile getOrCreateRemittancePdf(Long masterId);

	byte[] getRemittancePdfBytes(Long masterId);

	boolean testConnection();
}
