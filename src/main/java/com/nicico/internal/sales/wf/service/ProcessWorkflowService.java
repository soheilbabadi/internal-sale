package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;
import com.nicico.bpmsclient.model.flowable.process.StartProcessWithDataDTO;
import com.nicico.internal.sales.wf.dto.TaskActionDto;

/**
 * Common lifecycle contract implemented by BPMN-backed process services.
 *
 * <p>Captures the operations whose signatures are identical across the proforma, extra bill,
 * gaam, LC, remittance and reversal process services. Process-specific operations (starting a
 * process by entity id, refreshing a single record, flow-specific input overloads) remain on
 * the corresponding service interfaces.</p>
 */
public interface ProcessWorkflowService {

	ProcessInstance startProcessWithData(StartProcessWithDataDTO dto);

	void approveTask(TaskActionDto dto);

	void rejectTask(TaskActionDto dto);

	boolean canStartProcess();

	void refreshStatus();
}
