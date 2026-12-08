package com.nicico.internal.sales.notification.service;

import com.nicico.internal.sales.lc.dto.request.BrokerEmailRequest;

import java.io.IOException;
import java.nio.file.Path;

public interface NotificationService {
	void sendEmailWithProformaAttachment(Long proformaMasterId);

	void retrySendEmailWithProformaAttachment(Long proformaMasterId);

	void sendEmailWithEditedRemittanceAttachment(Long remittanceId);

	void sendEmailForLcBroker(BrokerEmailRequest brokerEmailRequest, String emailContent);

	Path createTempFile(String prefix, String contractNo, byte[] content) throws IOException;
}
