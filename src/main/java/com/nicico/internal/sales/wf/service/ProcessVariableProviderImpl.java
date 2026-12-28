package com.nicico.internal.sales.wf.service;

import com.nicico.bpmsclient.model.enumuration.ProcessInstanceStatus;
import com.nicico.bpmsclient.model.flowable.process.ProcessInstanceHistory;
import com.nicico.bpmsclient.model.flowable.task.TaskDetail;
import com.nicico.bpmsclient.model.flowable.task.TaskHistory;
import com.nicico.bpmsclient.model.request.ReviewTaskRequest;
import com.nicico.bpmsclient.service.BpmsClientService;
import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import com.nicico.internal.sales.util.date.DateUtility;
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
import com.nicico.internal.sales.wf.dto.RemittanceVariablesInput;
import com.nicico.internal.sales.wf.dto.TaskActionDto;
import com.nicico.internal.sales.wf.enums.*;
import com.nicico.internal.sales.wf.model.ProcessUserAccessModel;
import com.nicico.internal.sales.wf.model.WorkflowModel;
import com.nicico.internal.sales.wf.repository.ProcessUserAccessRepository;
import com.nicico.internal.sales.wf.repository.WorkflowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProcessVariableProviderImpl implements ProcessVariableProvider {
	private static final String MSG_BPMS_CONNECTION_ERROR = "خطا در اتصال به کارتابل";

	private final WorkflowRepository workflowRepository;
	private final ProcessUserAccessRepository processUserAccessRepository;
	private final BpmsClientService bpmsClientService;

	public Map<String, String> resolveUserAccess(List<ProcessUserAccessModel> accessList, List<String> requiredVariables) {
		return requiredVariables.stream()
				.collect(Collectors.toMap(variable -> variable, variable -> {
					List<ProcessUserAccessModel> matches = accessList.stream()
							.filter(a -> a.getProcessVariable().equals(variable))
							.toList();

					String title = matches.stream()
							.findFirst()
							.map(ProcessUserAccessModel::getProcessVariableTitle)
							.orElse(variable);

					return matches.stream()
							.min(Comparator.comparing(a -> !a.getUsername().equals(SecurityUtil.getUsername())))
							.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
									"متغیر " + title + " به هیچ کاربری تخصیص نیافته است"))
							.getUserId().toString();
				}));
	}

	@Override
	public WorkflowModel getProformaWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.PREINVOICE.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند پیش فاکتور وجود ندارد"));
	}

	@Override
	public WorkflowModel getReversalWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.REVERSAL.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند برگشت پیش فاکتور وجود ندارد"));
	}

	@Override
	public WorkflowModel getGaamWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.GAAM_BOUND.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند بثبت اوراق گام وجود ندارد"));
	}

	@Override
	public WorkflowModel getLcWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.LC.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند اعتبار اسنادی وجود ندارد"));
	}

	@Override
	public WorkflowModel getExtraBillWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.EXTRA_BILL.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند ثبت برات وجود ندارد"));
	}

	@Override
	public WorkflowModel getRemittanceWorkflowByTitle() {
		return workflowRepository.findByProcessTitleIgnoreCase(ProcessTitleEnum.REMITTANCE.getValue())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException("فرایند حواله وجود ندارد"));
	}

	@Override
	public Map<String, Object> createProformaRequestVariables(ProformaVariablesInput input) {
		return createRequestVariables(input, getProformaUserAccess());
	}

	@Override
	public Map<String, Object> createReversalRequestVariables(ProformaVariablesInput input) {
		return createRequestVariables(input, getReversalUserAccess());
	}

	@Override
	public Map<String, Object> createExtraBillRequestVariables(ProformaVariablesInput input) {
		return createRequestVariables(input, getExtraBillUserAccess());
	}

	@Override
	public Map<String, Object> createLCRequestVariables(ProformaVariablesInput input) {
		return createRequestVariables(input, getLcUserAccess());
	}

	@Override
	public Map<String, Object> createRemittanceRequestVariable(RemittanceVariablesInput input) {
		return createRequestVariables(input, getRemittanceUserAccess());
	}

	@Override
	public Map<String, Object> createGaamRequestVariables(ProformaVariablesInput input) {
		return createRequestVariables(input, getGaamUserAccess());
	}

	private Map<String, Object> createRequestVariables(RemittanceVariablesInput input, Map<String, String> userAccess) {
		Map<String, Object> variables = new HashMap<>();
		variables.put("remittanceMasterId", input.getRemittanceMasterId());
		variables.put("contractDate", input.getContractDate());
		variables.put("remittanceDate", input.getRemittanceDate());
		variables.put("remittanceNo", input.getRemittanceNumber());
		variables.put("goodId", input.getGoodId());
		variables.put("goodName", input.getGoodName());
		variables.put("customerName", input.getCustomerName());
		variables.put("contractNo", input.getContractNo());
		variables.put("issuerName", SecurityUtil.getFirstName() + " " + SecurityUtil.getLastName());
		variables.put("issuerId", SecurityUtil.getUserId());
		variables.put("settlementType", input.getSettlementType());
		variables.put("proformaType", input.getProformaType());
		variables.put("proformaIssueDate", input.getProformaIssueDate());
		variables.put("proformaNo", input.getProformaNo());
		variables.put("tradingBank", input.getTradingBank());
		variables.put("lcNo", input.getLcNo());
		variables.put("issuerBank", input.getIssuerBank());
		variables.put("lcDate", input.getLcDate());


		variables.putAll(userAccess);
		Map<String, Object> wrapped = new HashMap<>(variables);
		wrapped.put("INSTANCE_DETAILS", variables);
		return wrapped;
	}

	private Map<String, Object> createRequestVariables(ProformaVariablesInput input, Map<String, String> userAccess) {
		Map<String, Object> variables = new HashMap<>();
		variables.put("proformaMasterId", input.getProformaMasterId());
		variables.put("contractDate", input.getContractDate());
		variables.put("goodId", input.getGoodId());
		variables.put("goodName", input.getGoodName());
		variables.put("customerName", input.getCustomerName());
		variables.put("contractNo", input.getContractNo());
		variables.put("commission", input.getCommission());
		variables.put("issuerName", SecurityUtil.getFirstName() + " " + SecurityUtil.getLastName());
		variables.put("issuerId", SecurityUtil.getUserId());
		variables.put("issueSource", input.getIssueSource());

		variables.putAll(userAccess);
		Map<String, Object> wrapped = new HashMap<>(variables);
		wrapped.put("INSTANCE_DETAILS", variables);
		return wrapped;
	}

	private <E extends Enum<E>> Map<String, String> buildUserAccess(WorkflowModel workflow, E[] variables) {
		List<ProcessUserAccessModel> accessList = processUserAccessRepository.findAllByProcessTitle(workflow.getProcessTitle());
		Map<String, String> userAccess = new HashMap<>(resolveUserAccess(
				accessList,
				Arrays.stream(variables).map(Enum::name).toList()));
		userAccess.put("starter", SecurityUtil.getUserId().toString());
		userAccess.put("processName", workflow.getProcessTitle());
		userAccess.put("processLocalName", workflow.getProcessLocalTitle());
		return userAccess;
	}

	@Override
	public Map<String, String> getGaamUserAccess() {
		return buildUserAccess(getGaamWorkflowByTitle(), GaamProcessVariable.values());
	}

	@Override
	public Map<String, String> getProformaUserAccess() {
		return buildUserAccess(getProformaWorkflowByTitle(), ProformaProcessVariable.values());
	}

	@Override
	public Map<String, String> getRemittanceUserAccess() {
		return buildUserAccess(getRemittanceWorkflowByTitle(), RemittanceProcessVariable.values());
	}

	@Override
	public Map<String, String> getReversalUserAccess() {
		return buildUserAccess(getReversalWorkflowByTitle(), ReversalProcessVariable.values());
	}

	@Override
	public Map<String, String> getLcUserAccess() {
		return buildUserAccess(getLcWorkflowByTitle(), LcProcessVariable.values());
	}

	@Override
	public Map<String, String> getExtraBillUserAccess() {
		return buildUserAccess(getExtraBillWorkflowByTitle(), ExtraBillProcessVariable.values());
	}

	@Override
	public Map<String, String> getProcessVariablesByTitle(ProcessTitleEnum title) {
		return switch (title) {
			case PREINVOICE ->
					buildProcessVariableMap(ProformaProcessVariable.values(), ProformaProcessVariable::getValue);
			case LC -> buildProcessVariableMap(LcProcessVariable.values(), LcProcessVariable::getValue);
			case REVERSAL ->
					buildProcessVariableMap(ReversalProcessVariable.values(), ReversalProcessVariable::getValue);
			case REMITTANCE ->
					buildProcessVariableMap(RemittanceProcessVariable.values(), RemittanceProcessVariable::getValue);
			case EXTRA_BILL ->
					buildProcessVariableMap(ExtraBillProcessVariable.values(), ExtraBillProcessVariable::getValue);
			case GAAM_BOUND -> buildProcessVariableMap(GaamProcessVariable.values(), GaamProcessVariable::getValue);
		};
	}

	private <E extends Enum<E>> Map<String, String> buildProcessVariableMap(E[] values, Function<E, String> valueExtractor) {
		return Arrays.stream(values)
				.collect(Collectors.toMap(Enum::name, valueExtractor));
	}

	@Override
	public ProformaVariablesInput buildProformaVariablesInput(ProformaMasterModel masterModel) {
		ProformaDetailModel detail = masterModel.getProformaDetailModelLists().get(0);
		ProformaVariablesInput input = new ProformaVariablesInput();
		input.setProformaMasterId(masterModel.getId());
		input.setContractDate(detail.getContractDate());
		input.setGoodId(masterModel.getGoodId());
		input.setGoodName(masterModel.getGoodName());
		input.setCustomerName(masterModel.getCustomerName());
		input.setContractNo(String.valueOf(masterModel.getContractNo()));
		input.setCommission(masterModel.getCommissionPercentage());
		input.setIssueSource(masterModel.getProformaIssueType());
		return input;
	}

	@Override
	public RemittanceVariablesInput buildRemittanceVariablesInput(RemittanceMasterModel masterModel) {

		RemittanceVariablesInput input = new RemittanceVariablesInput();
		input.setRemittanceMasterId(masterModel.getId());
		input.setContractDate(masterModel.getContractDateJalali());
		input.setRemittanceDate(masterModel.getRemittanceDate());
		input.setGoodId(masterModel.getGoodId());
		input.setGoodName(masterModel.getGoodName());
		input.setCustomerName(masterModel.getCustomerName());
		input.setContractNo(String.valueOf(masterModel.getContractNo()));
		input.setRemittanceNumber(masterModel.getRemittanceNumber());
		input.setIssuerId(masterModel.getIssuerId());
		input.setIssuerName(masterModel.getIssuerName());
		input.setSettlementType(masterModel.getSettlementType());
		input.setIssuerId(SecurityUtil.getUserId());
		input.setIssuerName(SecurityUtil.getFirstName() + " " + SecurityUtil.getLastName());
		input.setIssuerBank(masterModel.getIssuerBankName());
		input.setTradingBank(masterModel.getTradingBankTitle());
		input.setContractDate(DateUtility.getJalaliDate(masterModel.getContractDate()));

		return input;
	}

	@Override
	public ProformaVariablesInput buildExtraBillVariablesInput(ProformaMasterModel proformaMaster) {
		ProformaVariablesInput input = new ProformaVariablesInput();
		input.setProformaMasterId(proformaMaster.getId());
		input.setContractDate(proformaMaster.getContractDate());
		input.setGoodId(proformaMaster.getGoodId());
		input.setGoodName(proformaMaster.getGoodName());
		input.setCustomerName(proformaMaster.getCustomerName());
		input.setContractNo(String.valueOf(proformaMaster.getContractNo()));
		input.setCommission(proformaMaster.getCommissionPercentage());
		input.setIssueSource(proformaMaster.getProformaIssueType());
		return input;
	}

	@Override
	public ProformaVariablesInput buildGaamVariablesInput(ProformaMasterModel proformaMaster) {
		ProformaVariablesInput input = new ProformaVariablesInput();
		input.setProformaMasterId(proformaMaster.getId());
		input.setContractDate(proformaMaster.getContractDate());
		input.setGoodId(proformaMaster.getGoodId());
		input.setGoodName(proformaMaster.getGoodName());
		input.setCustomerName(proformaMaster.getCustomerName());
		input.setContractNo(String.valueOf(proformaMaster.getContractNo()));
		input.setCommission(proformaMaster.getCommissionPercentage());
		input.setIssueSource(proformaMaster.getProformaIssueType());
		return input;
	}

	@Override
	public ReviewTaskRequest prepareReviewTaskRequest(TaskActionDto taskActionDto) {

		TaskDetail taskInfo = bpmsClientService.getTaskDetail(taskActionDto.getTaskId());
		String action = taskActionDto.getApprove() ? "تایید" : "رد";
		ReviewTaskRequest reviewTaskRequest = new ReviewTaskRequest();
		reviewTaskRequest.setProcessInstanceId(taskInfo.getProcessInstanceId());
		reviewTaskRequest.setUserId(SecurityUtil.getUserId().toString());
		reviewTaskRequest.setUserName(SecurityUtil.getUsername());
		reviewTaskRequest.setTaskId(taskActionDto.getTaskId());
		reviewTaskRequest.setApprove(taskActionDto.getApprove());
		reviewTaskRequest.setDescription(action + " پروسه ");
		return reviewTaskRequest;
	}

	@Override
	public boolean isProcessFinished(String processId) {
		if (!isValidUUID(processId)) {
			return true;
		}
		try {

			var processInstance = bpmsClientService.getProcessInstanceHistoryById(processId);
			return processInstance.getStatus() != ProcessInstanceStatus.ACTIVE;
		} catch (Exception exception) {
			return false;
		}
	}

	private boolean isValidUUID(String processId) {
		try {
			UUID.fromString(processId);
			return true;
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	@Override
	public boolean isProcessAcceptedFinally(String processId) {
		if (processId == null || processId.isBlank() || !isValidUUID(processId)) {
			return false;
		}
		ProcessInstanceHistory processInstance;
		try {
			processInstance = bpmsClientService.getProcessInstanceHistoryById(processId);
		} catch (Exception e) {
			log.warn("Could not fetch process instance history for processId={}", processId, e);
			throw new InternalSaleCustomException.BpmsClientException(
					MSG_BPMS_CONNECTION_ERROR,
					List.of(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
		}
		return isAcceptedFinally(processInstance);
	}

	/**
	 * Returns true only when the process instance is FINISHED, has a non-empty task history,
	 * and every recorded task has {@code approved == Boolean.TRUE}. A null or false approval
	 * anywhere makes the result false.
	 */
	boolean isAcceptedFinally(ProcessInstanceHistory processInstance) {
		if (processInstance == null) {
			return false;
		}
		if (processInstance.getStatus() != ProcessInstanceStatus.FINISHED) {
			return false;
		}
		List<TaskHistory> tasks = processInstance.getTaskHistoryDetailList();
		if (tasks == null || tasks.isEmpty()) {
			return false;
		}
		for (TaskHistory task : tasks) {
			if (task == null || !Boolean.TRUE.equals(task.getApproved())) {
				return false;
			}
		}
		return true;
	}
}
