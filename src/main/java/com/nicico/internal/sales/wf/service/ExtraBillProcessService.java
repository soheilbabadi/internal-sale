package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.flowable.process.ProcessInstance;

public interface ExtraBillProcessService extends ProcessWorkflowService {
	ProcessInstance startProcess(Long masterId);
}
