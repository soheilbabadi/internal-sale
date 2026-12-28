package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;

public interface GaamProcessService extends ProcessWorkflowService {
	ProcessInstance startProcess(Long masterId);

	void refreshOne(Long masterId);
}
