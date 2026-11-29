package com.nicico.internal.sales.wf.detection;

import com.nicico.bpmsclient.model.enumuration.ProcessInstanceStatus;
import com.nicico.bpmsclient.model.flowable.process.ProcessInstanceHistory;
import com.nicico.bpmsclient.service.BpmsClientService;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.lc.enums.Acknowledgment;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraBillStepDetectorImpl implements ExtraBillStepDetector {

	private static final String APPROVED_KEY = "approved";
	private final ProcessHistoryService processHistoryService;
	private final ExtraBillRepository extraBillRepository;
	private final BpmsClientService bpmsClientService;

	@Override
	public void updateAllAcknowledgments() {
		List<ExtraBankBillModel> all = extraBillRepository.findAll();
		for (ExtraBankBillModel item : all) {
			if (item.getAcknowledgment() == Acknowledgment.CANCELED || item.getAcknowledgment() == Acknowledgment.FINISHED)
				return;
			updateStep(item);
		}
	}

	@Override
	public Acknowledgment detectStep(ExtraBankBillModel extraBankBillModel) {

		WorkflowApproveStatus status = extraBankBillModel.getWorkflowApproveStatus();
		if (status == WorkflowApproveStatus.ACCEPTED) {
			return Acknowledgment.FINISHED;
		}
		if (status == WorkflowApproveStatus.CANCELED || status == WorkflowApproveStatus.REVERSAL) {
			return Acknowledgment.CANCELED;
		}
		ProcessInstanceHistory report = bpmsClientService.getProcessInstanceHistoryById(extraBankBillModel.getProcessId());
		if (report.getStatus() == ProcessInstanceStatus.FINISHED) return Acknowledgment.FINISHED;
		if (report.getStatus() == ProcessInstanceStatus.CANCELED) return Acknowledgment.CANCELED;

		var userTasksReport = bpmsClientService.getUserTasksReport(Collections.singletonList(extraBankBillModel.getProcessId()));
		switch (userTasksReport.size()) {
			case 1, 2:
				return Acknowledgment.RECKONING;
			case 3:
				return Acknowledgment.REMITTANCE;
			case 4:
				return Acknowledgment.FINAL_CHECK;
		}
		return Acknowledgment.FINISHED;
	}

	@Override
	public Acknowledgment updateStep(ExtraBankBillModel extraBankBillModel) {
		Acknowledgment acknowledgment = detectStep(extraBankBillModel);
		if (extraBankBillModel.getAcknowledgment() == acknowledgment) return acknowledgment;
		extraBankBillModel.setAcknowledgment(acknowledgment);
		extraBillRepository.saveAndFlush(extraBankBillModel);
		return acknowledgment;
	}

}