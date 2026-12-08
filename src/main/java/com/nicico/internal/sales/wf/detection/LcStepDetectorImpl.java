package com.nicico.internal.sales.wf.detection;

import com.nicico.bpmsclient.model.enumuration.ProcessInstanceStatus;
import com.nicico.bpmsclient.model.flowable.process.ProcessInstanceHistory;
import com.nicico.bpmsclient.model.flowable.task.UserTaskReportDTO;
import com.nicico.bpmsclient.service.BpmsClientService;
import com.nicico.internal.sales.lc.enums.Acknowledgment;
import com.nicico.internal.sales.lc.model.LcModel;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.wf.enums.LcProcessVariable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LcStepDetectorImpl implements LcStepDetector {

	private static final String APPROVED_KEY = "approved";
	private final LcRepository lcRepository;
	private final BpmsClientService bpmsClientService;

	@Override
	public void updateAllAcknowledgments() {
		List<LcModel> all = lcRepository.findAll();
		for (LcModel item : all) {
			if (item.getAcknowledgment() == Acknowledgment.CANCELED || item.getAcknowledgment() == Acknowledgment.FINISHED)
				return;
			updateStep(item);
		}
	}

	@Override
	public Acknowledgment updateStep(LcModel lcModel) {
		Acknowledgment acknowledgment = detectStep(lcModel);
		if (lcModel.getAcknowledgment() == acknowledgment) return acknowledgment;
		lcModel.setAcknowledgment(acknowledgment);
		lcRepository.saveAndFlush(lcModel);
		return acknowledgment;
	}

	@Override
	public Acknowledgment detectStep(LcModel LcModel) {

		WorkflowApproveStatus status = LcModel.getWorkflowApproveStatus();
		if (status == WorkflowApproveStatus.ACCEPTED) {
			return Acknowledgment.FINISHED;
		}
		if (status == WorkflowApproveStatus.CANCELED || status == WorkflowApproveStatus.REVERSAL) {
			return Acknowledgment.CANCELED;
		}

		ProcessInstanceHistory report = bpmsClientService.getProcessInstanceHistoryById(LcModel.getProcessId());
		if (report.getStatus() == ProcessInstanceStatus.FINISHED) return Acknowledgment.FINISHED;
		if (report.getStatus() == ProcessInstanceStatus.CANCELED) return Acknowledgment.CANCELED;

		var userTasksReport = bpmsClientService.getUserTasksReport(Collections.singletonList(LcModel.getProcessId()));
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

	private Acknowledgment resolveCurrentAcknowledgment(LcProcessVariable step) {
		return switch (step) {
			case CreditBridge -> Acknowledgment.RECKONING;
			case SettleSure -> Acknowledgment.RECKONING;    // تسویه
			case RemitSure -> Acknowledgment.REMITTANCE;   // حواله
			case FinalCheck -> Acknowledgment.FINAL_CHECK;  // بررسی نهایی
			default -> Acknowledgment.FINAL_CHECK;
		};
	}

	private Acknowledgment resolveFromLatestCompletedTask(List<UserTaskReportDTO> activities) {
		boolean hasFinalCheck = activities.stream().anyMatch(t ->
				isActivityType(t, LcProcessVariable.FinalCheck) && isApproved(t));
		if (hasFinalCheck) {
			return Acknowledgment.FINISHED;
		}

		boolean hasRemittanceApproved = activities.stream().anyMatch(t ->
				isActivityType(t, LcProcessVariable.RemitSure) && isApproved(t));
		if (hasRemittanceApproved) {
			return Acknowledgment.FINAL_CHECK;
		}

		boolean hasSettleApproved = activities.stream().anyMatch(t ->
				isActivityType(t, LcProcessVariable.SettleSure) && isApproved(t));
		if (hasSettleApproved) {
			return Acknowledgment.REMITTANCE;
		}

		return Acknowledgment.RECKONING;
	}

	private boolean isActivityType(UserTaskReportDTO activity, LcProcessVariable processVariable) {
		LcProcessVariable detected = resolveActivityVariable(activity);
		return detected == processVariable;
	}

	private LcProcessVariable resolveActivityVariable(UserTaskReportDTO activity) {
		if (activity == null || activity.getActivityName() == null) {
			return null;
		}
		String activityName = activity.getActivityName().trim();
		for (LcProcessVariable variable : LcProcessVariable.values()) {
			if (variable.getValue().equals(activityName)) {
				return variable;
			}
		}
		return LcProcessVariable.FinalCheck;
	}

	private boolean isApproved(UserTaskReportDTO activity) {
		Map<String, Object> localVars = activity.getLocalVariable();
		return localVars != null
				&& localVars.containsKey(APPROVED_KEY)
				&& Boolean.TRUE.equals(localVars.get(APPROVED_KEY));
	}


}