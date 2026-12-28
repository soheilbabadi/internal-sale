package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;

public interface ReversalProformaProcessService extends ProcessWorkflowService {
	ProcessInstance startReversal(Long masterId);

	void refreshOne(Long masterId);
}
