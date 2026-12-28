package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;
import com.nicico.internal.sales.wf.dto.RemittanceVariablesInput;

public interface RemittanceProcessService extends ProcessWorkflowService {
	ProcessInstance startProcess(Long masterId);

	ProcessInstance startProcess(RemittanceVariablesInput input);

	//GridDTO getUserTasks(Pageable pageable);
}
