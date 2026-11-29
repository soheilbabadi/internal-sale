package com.nicico.internal.sales.export.service;

import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.dto.ExportConfigMapper;
import com.nicico.internal.sales.export.dto.ExportNotificationConfigDto;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.model.ExportNotificationConfigModel;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Service
public class ExportNotificationConfigServiceImp implements ExportNotificationConfigService {

	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private final ExportConfigMapper mapper;
	private final ExportNotificationConfigRepository configRepository;

	@Override
	public SearchDTO.SearchRs<ExportNotificationConfigDto.Info> search(SearchDTO.SearchRq request) {
		return SearchUtil.search(configRepository, request, mapper::toDTO);
	}

	@Override
	public ExportNotificationConfigDto.Info getById(long id) {
		var exportConfig = configRepository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(CONFIG_NOT_FOUND_MESSAGE));
		return mapper.toDTO(exportConfig);
	}

	@Override
	public ExportNotificationConfigDto.Info getByEntityType(EntityTypeEnum entityTypeEnum) {
		return switch (entityTypeEnum) {
			case PROFORMA -> getProformaConfig();
			case LETTER_OF_CREDIT -> getLetterOfCreditConfig();
			case SALES_SLIP -> getSalesSlipConfig();
			case CUSTOMER -> getCustomerConfig();
			case BANK -> getBankConfig();
			case GOODS -> getGoodsConfig();
		};
	}

	@Override
	public ExportNotificationConfigDto.Info getProformaConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findProformaConfig());
	}

	@Override
	public ExportNotificationConfigDto.Info getLetterOfCreditConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findLetterOfCreditConfig());
	}

	@Override
	public ExportNotificationConfigDto.Info getSalesSlipConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findSalesSlipConfig());
	}

	@Override
	public ExportNotificationConfigDto.Info getCustomerConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findCustomerConfig());
	}

	@Override
	public ExportNotificationConfigDto.Info getBankConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findBankConfig());
	}

	@Override
	public ExportNotificationConfigDto.Info getGoodsConfig() {
		initializeDefaultConfigurations();
		return toInfo(configRepository.findGoodsConfig());
	}

	private ExportNotificationConfigDto.Info toInfo(Optional<ExportNotificationConfigModel> exportConfig) {
		return mapper.toDTO(exportConfig
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(CONFIG_NOT_FOUND_MESSAGE)));
	}

	@Override
	public ExportNotificationConfigDto.Info save(ExportNotificationConfigDto.Create request) {
		request.setId((long) request.getEntityType().getPersianName().hashCode());
		configRepository.findById(request.getId())
				.ifPresent(configModel -> {
					configRepository.deleteById(request.getId());
					configRepository.flush();
				});

		var exportConfig = mapper.fromDTO(request);
		configRepository.save(exportConfig);
		return mapper.toDTO(exportConfig);
	}

	@Override
	public void initializeDefaultConfigurations() {
		try {
			EntityTypeEnum[] allEntityTypes = EntityTypeEnum.values();
			for (EntityTypeEnum entityType : allEntityTypes) {
				Optional<ExportNotificationConfigModel> existingConfig = configRepository.findByEntityType(entityType);
				if (existingConfig.isEmpty()) {
					ExportNotificationConfigModel newConfig = new ExportNotificationConfigModel();
					newConfig.setId((long) entityType.getPersianName().hashCode());
					newConfig.setEntityType(entityType);
					newConfig.setSendEmail(false);
					newConfig.setSendSms(false);
					newConfig.setSendPms(false);
					configRepository.save(newConfig);
				}
			}
		} catch (Exception exception) {
			log.error(exception.getMessage());
		}
	}
}
