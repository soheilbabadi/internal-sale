package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;

public interface LcProcessService extends ProcessWorkflowService {
	ProcessInstance startLcProcess(Long masterId);
}
